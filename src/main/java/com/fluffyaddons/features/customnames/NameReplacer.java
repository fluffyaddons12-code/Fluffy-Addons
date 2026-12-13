package com.fluffyaddons.features.customnames;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** Swaps usernames for their dashboard names in any rendered text. */
public final class NameReplacer {
   private static final Object SAME = new Object();
   private static final Map<Object, Object> CACHE = new WeakHashMap<>();
   private static volatile Map<String, List<NameFormat.Glyph>> names = Map.of();
   private static volatile Pattern pattern;

   private NameReplacer() {
   }

   /** Installs a new lowercase-username to name map. */
   static void setNames(Map<String, List<NameFormat.Glyph>> map) {
      Pattern p = null;
      if (!map.isEmpty()) {
         StringBuilder sb = new StringBuilder("(?<![A-Za-z0-9_])(?:");
         map.keySet().stream().sorted((a, b) -> b.length() - a.length()).forEach(k -> sb.append(Pattern.quote(k)).append('|'));
         sb.setLength(sb.length() - 1);
         sb.append(")(?![A-Za-z0-9_])");
         p = Pattern.compile(sb.toString(), Pattern.CASE_INSENSITIVE);
      }
      synchronized (CACHE) {
         names = map;
         pattern = p;
         CACHE.clear();
      }
   }

   private static boolean active() {
      return pattern != null && CustomNames.INSTANCE.isEnabled();
   }

   public static FormattedCharSequence replace(FormattedCharSequence seq) {
      if (seq == null || !active()) {
         return seq;
      }
      Object hit;
      synchronized (CACHE) {
         hit = CACHE.get(seq);
      }
      if (hit != null) {
         return hit == SAME ? seq : (FormattedCharSequence)hit;
      }
      // Most text has no username in it: check with one cheap pass before collecting styles.
      StringBuilder plain = new StringBuilder();
      seq.accept((idx, style, cp) -> {
         appendKey(plain, cp);
         return true;
      });
      if (!mayMatch(plain)) {
         store(seq, seq);
         return seq;
      }
      List<Integer> cps = new ArrayList<>();
      List<Style> styles = new ArrayList<>();
      seq.accept((idx, style, cp) -> {
         cps.add(cp);
         styles.add(style);
         return true;
      });
      FormattedCharSequence result = seq;
      if (rewrite(cps, styles)) {
         int[] outCp = cps.stream().mapToInt(Integer::intValue).toArray();
         Style[] outSt = styles.toArray(new Style[0]);
         result = sink -> {
            for (int k = 0; k < outCp.length; k++) {
               if (!sink.accept(k, outSt[k], outCp[k])) {
                  return false;
               }
            }
            return true;
         };
      }
      store(seq, result);
      return result;
   }

   public static Component replace(Component c) {
      if (c == null || !active()) {
         return c;
      }
      Object hit;
      synchronized (CACHE) {
         hit = CACHE.get(c);
      }
      if (hit != null) {
         return hit == SAME ? c : (Component)hit;
      }
      StringBuilder plain = new StringBuilder();
      c.visit((style, text) -> {
         text.codePoints().forEach(cp -> appendKey(plain, cp));
         return Optional.empty();
      }, Style.EMPTY);
      if (!mayMatch(plain)) {
         store(c, c);
         return c;
      }
      List<Integer> cps = new ArrayList<>();
      List<Style> styles = new ArrayList<>();
      c.visit((style, text) -> {
         text.codePoints().forEach(cp -> {
            cps.add(cp);
            styles.add(style);
         });
         return Optional.empty();
      }, Style.EMPTY);
      Component result = c;
      if (rewrite(cps, styles)) {
         MutableComponent out = Component.empty();
         StringBuilder run = new StringBuilder();
         Style runStyle = null;
         for (int k = 0; k < cps.size(); k++) {
            Style s = styles.get(k);
            if (runStyle != null && !s.equals(runStyle)) {
               out.append(Component.literal(run.toString()).setStyle(runStyle));
               run.setLength(0);
            }
            runStyle = s;
            run.appendCodePoint(cps.get(k));
         }
         if (runStyle != null) {
            out.append(Component.literal(run.toString()).setStyle(runStyle));
         }
         result = out;
      }
      store(c, result);
      return result;
   }

   private static void store(Object key, Object value) {
      synchronized (CACHE) {
         if (CACHE.size() > 4000) {
            CACHE.clear();
         }
         CACHE.put(key, value == key ? SAME : value);
      }
   }

   /** One char per code point, so match positions line up with code point indices. */
   private static void appendKey(StringBuilder sb, int cp) {
      sb.append(Character.isBmpCodePoint(cp) ? (char)cp : '\uffff');
   }

   /** False when {@link #rewrite} would find nothing to replace in this text. */
   private static boolean mayMatch(CharSequence text) {
      Pattern p = pattern;
      return p != null && text.length() > 0 && p.matcher(text).find();
   }

   /** Replaces every username in place. Returns false if nothing matched. */
   private static boolean rewrite(List<Integer> cps, List<Style> styles) {
      Pattern p = pattern;
      Map<String, List<NameFormat.Glyph>> map = names;
      if (p == null || cps.isEmpty()) {
         return false;
      }
      StringBuilder sb = new StringBuilder(cps.size());
      for (int cp : cps) {
         appendKey(sb, cp);
      }
      Matcher m = p.matcher(sb);
      if (!m.find()) {
         return false;
      }
      List<Integer> newCps = new ArrayList<>(cps.size() + 16);
      List<Style> newStyles = new ArrayList<>(cps.size() + 16);
      int last = 0;
      do {
         List<NameFormat.Glyph> glyphs = map.get(m.group().toLowerCase());
         if (glyphs == null) {
            continue;
         }
         for (int k = last; k < m.start(); k++) {
            newCps.add(cps.get(k));
            newStyles.add(styles.get(k));
         }
         Style base = styles.get(m.start());
         for (NameFormat.Glyph g : glyphs) {
            newCps.add(g.codePoint());
            newStyles.add(g.apply(base));
         }
         last = m.end();
      } while (m.find());
      if (last == 0) {
         return false;
      }
      for (int k = last; k < cps.size(); k++) {
         newCps.add(cps.get(k));
         newStyles.add(styles.get(k));
      }
      cps.clear();
      cps.addAll(newCps);
      styles.clear();
      styles.addAll(newStyles);
      return true;
   }
}
