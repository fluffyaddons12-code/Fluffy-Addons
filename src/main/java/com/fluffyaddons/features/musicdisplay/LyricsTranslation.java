package com.fluffyaddons.features.musicdisplay;

import com.fluffyaddons.FluffyAddons;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Translates the current song's lyrics into the chosen language, once per song, through Google Translate's free
 * web endpoint (no key). The whole song goes in one or two requests, each lyric line as its own text.
 */
public final class LyricsTranslation {
   /** Shown in settings; codes are what the translator expects. */
   public static final String[] NAMES = {
      "English", "Spanish", "Portuguese", "French", "German", "Italian", "Dutch", "Polish", "Russian", "Ukrainian",
      "Turkish", "Arabic", "Hindi", "Indonesian", "Vietnamese", "Thai", "Filipino", "Japanese", "Korean",
      "Chinese (Simplified)", "Chinese (Traditional)", "Swedish", "Norwegian", "Danish", "Finnish", "Greek", "Romanian",
      "Czech", "Hungarian", "Hebrew"
   };
   public static final String[] CODES = {
      "en", "es", "pt", "fr", "de", "it", "nl", "pl", "ru", "uk", "tr", "ar", "hi", "id", "vi", "th", "tl", "ja", "ko",
      "zh-CN", "zh-TW", "sv", "no", "da", "fi", "el", "ro", "cs", "hu", "iw"
   };
   /** Characters per request (form POST, so no URL length limit; kept modest to be polite). */
   private static final int CHUNK = 4000;

   private static volatile List<Lyrics.Line> forLines;
   private static volatile String forLang = "";
   /** Translation per lyric line (same index), null for lines with none; null array = nothing to show. */
   private static volatile String[] result;
   private static long retryAt;

   private LyricsTranslation() {
   }

   /** Translation of line {@code i} of the current lyrics, or null. */
   public static String get(List<Lyrics.Line> ls, int i) {
      String[] r = result;
      return r != null && ls == forLines && i >= 0 && i < r.length ? r[i] : null;
   }

   static String code(int lang) {
      return CODES[Math.max(0, Math.min(CODES.length - 1, lang))];
   }

   /** Called every tick; starts a translation when the lyrics or the language change. */
   static void tick(boolean wanted, int lang) {
      Lyrics.State st = Lyrics.state();
      if (!wanted || st != Lyrics.State.SYNCED && st != Lyrics.State.PLAIN) {
         return;
      }
      List<Lyrics.Line> ls = Lyrics.lines();
      String code = code(lang);
      boolean same = ls == forLines && code.equals(forLang);
      if (same && (result != null || System.currentTimeMillis() < retryAt)) {
         return;
      }
      if (same && retryAt == 0L) {
         return; // done: same language as the song, nothing to show
      }
      forLines = ls;
      forLang = code;
      result = null;
      retryAt = Long.MAX_VALUE; // in progress
      Thread th = new Thread(() -> run(ls, code), "Fluffy Lyrics Translate");
      th.setDaemon(true);
      th.start();
   }

   private static void run(List<Lyrics.Line> ls, String code) {
      try {
         List<Integer> idx = new ArrayList<>();
         List<String> texts = new ArrayList<>();
         for (int i = 0; i < ls.size(); i++) {
            Lyrics.Line l = ls.get(i);
            String s = l.text().replace('\n', ' ').trim();
            if (!l.instrumental() && !s.isEmpty() && s.chars().anyMatch(Character::isLetter)) {
               idx.add(i);
               texts.add(s);
            }
         }
         String[] out = new String[ls.size()];
         boolean any = false;
         int from = 0;
         while (from < texts.size()) {
            int to = from;
            int len = 0;
            while (to < texts.size() && (to == from || len + texts.get(to).length() + 1 <= CHUNK)) {
               len += texts.get(to).length() + 1;
               to++;
            }
            List<String> part = texts.subList(from, to);
            List<String> tr = translate(part, code);
            for (int k = 0; k < part.size() && k < tr.size(); k++) {
               String t = tr.get(k).trim();
               // Skip lines that come back unchanged (names, "oh oh", lines already in the target language).
               if (!t.isEmpty() && !t.equalsIgnoreCase(part.get(k))) {
                  out[idx.get(from + k)] = t;
                  any = true;
               }
            }
            from = to;
         }
         if (ls == forLines && code.equals(forLang)) {
            result = any ? out : null;
            retryAt = 0L;
         }
      } catch (Exception e) {
         if (ls == forLines && code.equals(forLang)) {
            retryAt = System.currentTimeMillis() + 30000L;
         }
      }
   }

   /**
    * One translation per input line ("" for a line already in {@code code}). Uses the multi-text endpoint so every
    * line comes back separately with its own detected language.
    */
   private static List<String> translate(List<String> lines, String code) throws Exception {
      StringBuilder body = new StringBuilder();
      for (String l : lines) {
         body.append(body.isEmpty() ? "" : "&").append("q=").append(URLEncoder.encode(l, StandardCharsets.UTF_8));
      }
      HttpRequest req = HttpRequest.newBuilder(URI.create(
            "https://translate.googleapis.com/translate_a/t?client=gtx&sl=auto&tl=" + code))
         .timeout(Duration.ofSeconds(15))
         .header("User-Agent", "FluffyAddons/" + FluffyAddons.version())
         .header("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8")
         .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
         .build();
      HttpResponse<String> r = com.fluffyaddons.core.util.Http.CLIENT.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      if (r.statusCode() != 200) {
         throw new Exception("HTTP " + r.statusCode());
      }
      return parse(r.body(), code, lines.size());
   }

   /** Response: [[translation, detectedLang], ...] (or plain strings when the source language is fixed). */
   static List<String> parse(String json, String code, int expected) throws Exception {
      JsonArray root = JsonParser.parseString(json).getAsJsonArray();
      List<String> out = new ArrayList<>();
      for (JsonElement e : root) {
         if (e.isJsonArray() && !e.getAsJsonArray().isEmpty()) {
            JsonArray p = e.getAsJsonArray();
            String lang = p.size() > 1 && p.get(1).isJsonPrimitive() ? p.get(1).getAsString() : "";
            out.add(sameLang(lang, code) ? "" : p.get(0).getAsString());
         } else if (e.isJsonPrimitive()) {
            out.add(e.getAsString());
         }
      }
      if (out.size() != expected) {
         throw new Exception("got " + out.size() + " lines, expected " + expected);
      }
      return out;
   }

   private static boolean sameLang(String detected, String code) {
      String a = detected.toLowerCase();
      String b = code.toLowerCase();
      return a.equals(b) || !b.startsWith("zh") && a.startsWith(b + "-");
   }
}
