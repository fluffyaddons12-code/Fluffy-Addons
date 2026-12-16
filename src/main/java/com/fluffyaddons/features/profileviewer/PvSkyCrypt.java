package com.fluffyaddons.features.profileviewer;

import com.fluffyaddons.core.util.Http;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Networth per profile id, read from the player's SkyCrypt (sky.shiiyu.moe) profile. Missing until loaded or if SkyCrypt fails. */
final class PvSkyCrypt {
   private static final Map<String, Map<String, Double>> NETWORTH = new ConcurrentHashMap<>();
   private static final Map<String, Long> TRIED = new ConcurrentHashMap<>();

   private PvSkyCrypt() {
   }

   /** SkyCrypt networth for this player's profile, or -1 while loading / unavailable. */
   static double networth(String name, String profileId, String cuteName) {
      String key = name.toLowerCase();
      Map<String, Double> m = NETWORTH.get(key);
      if (m == null) {
         if (System.currentTimeMillis() - TRIED.getOrDefault(key, 0L) > 120_000L) {
            TRIED.put(key, System.currentTimeMillis());
            load(name, key);
         }
         return -1;
      }
      Double v = m.get(profileId == null ? "" : profileId.replace("-", ""));
      if (v == null) {
         v = m.get("cute:" + cuteName.toLowerCase());
      }
      return v == null ? -1 : v;
   }

   private static void load(String name, String key) {
      HttpRequest req = HttpRequest.newBuilder(URI.create("https://sky.shiiyu.moe/api/v2/profile/" + URLEncoder.encode(name, StandardCharsets.UTF_8)))
         .timeout(Duration.ofSeconds(30)).header("User-Agent", "Mozilla/5.0 Fluffy-Addons").GET().build();
      Http.CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
         try {
            JsonObject profiles = JsonParser.parseString(res.body()).getAsJsonObject().getAsJsonObject("profiles");
            Map<String, Double> out = new ConcurrentHashMap<>();
            for (Map.Entry<String, JsonElement> e : profiles.entrySet()) {
               JsonObject p = e.getValue().getAsJsonObject();
               JsonObject nw = p.getAsJsonObject("data").getAsJsonObject("networth");
               double v = nw.get("networth").getAsDouble();
               out.put(e.getKey().replace("-", ""), v);
               if (p.has("cute_name")) {
                  out.put("cute:" + p.get("cute_name").getAsString().toLowerCase(), v);
               }
            }
            NETWORTH.put(key, out);
         } catch (Exception ignored) {
         }
      });
   }
}
