package com.fluffyaddons.features.profileviewer;

import com.fluffyaddons.core.util.Http;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Collection names and tier thresholds from Hypixel's public resources endpoint (no key needed), loaded once. */
final class PvCollections {
   record Coll(String id, String name, long[] tiers) {
   }

   /** Category name to its collections, in Hypixel's order. Empty until loaded. */
   static final Map<String, List<Coll>> CATEGORIES = new LinkedHashMap<>();
   private static volatile boolean started;
   private static long tried;

   private PvCollections() {
   }

   static void load() {
      long now = System.currentTimeMillis();
      if (started || now - tried < 60_000L) {
         return;
      }
      started = true;
      tried = now;
      HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.hypixel.net/v2/resources/skyblock/collections")).timeout(Duration.ofSeconds(15)).GET().build();
      Http.CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
         try {
            JsonObject root = JsonParser.parseString(res.body()).getAsJsonObject().getAsJsonObject("collections");
            Map<String, List<Coll>> out = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> c : root.entrySet()) {
               JsonObject cat = c.getValue().getAsJsonObject();
               List<Coll> list = new ArrayList<>();
               for (Map.Entry<String, JsonElement> it : cat.getAsJsonObject("items").entrySet()) {
                  JsonObject o = it.getValue().getAsJsonObject();
                  var arr = o.getAsJsonArray("tiers");
                  long[] t = new long[arr.size()];
                  for (int i = 0; i < t.length; i++) {
                     t[i] = arr.get(i).getAsJsonObject().get("amountRequired").getAsLong();
                  }
                  list.add(new Coll(it.getKey(), o.get("name").getAsString(), t));
               }
               out.put(cat.get("name").getAsString(), list);
            }
            synchronized (CATEGORIES) {
               CATEGORIES.putAll(out);
            }
         } catch (Exception e) {
            started = false;
         }
      });
   }
}
