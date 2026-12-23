package com.fluffyaddons.features.bazaar;

import com.fluffyaddons.core.util.Http;
import com.fluffyaddons.features.profittracker.ProfitTracker;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.stream.JsonReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * The sell offers on the Bazaar right now, cheapest first, from Hypixel's public list. Only loaded while somebody asks
 * for it (the orders menu is open); downloaded compressed and read as a stream on a background thread.
 */
final class BazaarBook {
   private static final String BAZAAR = "https://api.hypixel.net/v2/skyblock/bazaar";
   private static final String NAMES = "https://sky.coflnet.com/api/items";
   private static final long REFRESH = 20_000L;
   /** Hypixel lists at most this many prices per item. */
   static final int MAX_LEVELS = 30;
   private static final Pattern COLOR = Pattern.compile("§.|%%.*?%%");
   private static final Pattern OTHER = Pattern.compile("[^a-z0-9]+");
   private static final Pattern ROMAN = Pattern.compile("(.+) ([ivx]+)");

   /** Offers at one price. */
   record Level(double price, long amount, int orders) {
   }

   /** Product id → offers, cheapest first; empty until loaded. */
   static volatile Map<String, List<Level>> offers = Map.of();
   /** When Hypixel made the list. */
   static volatile long updatedAt;
   private static volatile Map<String, String> names;
   /** Product id → SkyCofl's name for everything sold on the Bazaar; empty until loaded. */
   static volatile Map<String, String> products = Map.of();
   /** The same for the auction house. */
   static volatile Map<String, String> auctioned = Map.of();
   private static volatile boolean busy;
   private static volatile boolean namesBusy;
   private static volatile long askedAt;
   private static volatile long namesAt;

   private BazaarBook() {
   }

   /** Keeps the list fresh; call while it is being shown. */
   static void refresh() {
      long now = System.currentTimeMillis();
      if (!busy && now - askedAt > REFRESH) {
         busy = true;
         askedAt = now;
         CompletableFuture.runAsync(BazaarBook::load).whenComplete((v, t) -> busy = false);
      }
      refreshNames();
   }

   /** Loads the item names, once. */
   static void refreshNames() {
      long now = System.currentTimeMillis();
      if (names == null && !namesBusy && now - namesAt > 60_000L) {
         namesBusy = true;
         namesAt = now;
         CompletableFuture.runAsync(BazaarBook::loadNames).whenComplete((v, t) -> namesBusy = false);
      }
   }

   /** The product id of an item name as the orders menu shows it, or null while unknown. */
   static String product(String name) {
      String n = plain(name);
      if (n.startsWith("enchanted book ")) {
         n = n.substring(15);
      }
      Map<String, String> known = names;
      if (known != null) {
         String id = known.get(n);
         if (id == null) id = known.get(digits(n));
         if (id == null) id = known.get(n + " shard");
         if (id != null) return id;
      }
      // SkyCofl's names are missing: Hypixel's own list knows everything but enchants, shards and essence.
      Map<String, String> items = known == null ? ProfitTracker.names() : null;
      return items == null ? null : items.get(name.trim().toLowerCase(Locale.ROOT));
   }

   private static String plain(String s) {
      return OTHER.matcher(COLOR.matcher(s).replaceAll("").toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
   }

   /** "sharpness vii" → "sharpness 7". */
   static String digits(String n) {
      var m = ROMAN.matcher(n);
      if (!m.matches()) return n;
      int total = 0, last = 0;
      for (int i = m.group(2).length() - 1; i >= 0; i--) {
         int v = switch (m.group(2).charAt(i)) {
            case 'x' -> 10;
            case 'v' -> 5;
            default -> 1;
         };
         total += v < last ? -v : v;
         last = Math.max(last, v);
      }
      return m.group(1) + " " + total;
   }

   private static InputStreamReader open(String url) throws Exception {
      HttpResponse<InputStream> r = Http.CLIENT.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
         .header("User-Agent", "FluffyAddons").header("Accept-Encoding", "gzip").GET().build(), HttpResponse.BodyHandlers.ofInputStream());
      InputStream in = r.body();
      if (r.statusCode() != 200) {
         in.close();
         throw new java.io.IOException("HTTP " + r.statusCode());
      }
      boolean zipped = r.headers().firstValue("Content-Encoding").orElse("").equalsIgnoreCase("gzip");
      return new InputStreamReader(zipped ? new GZIPInputStream(in, 8192) : in, StandardCharsets.UTF_8);
   }

   private static void load() {
      Map<String, List<Level>> out = new HashMap<>(4096);
      long made = System.currentTimeMillis();
      try (JsonReader r = new JsonReader(open(BAZAAR))) {
         r.beginObject();
         while (r.hasNext()) {
            switch (r.nextName()) {
               case "lastUpdated" -> made = r.nextLong();
               case "products" -> {
                  r.beginObject();
                  while (r.hasNext()) {
                     out.put(r.nextName(), product(r));
                  }
                  r.endObject();
               }
               default -> r.skipValue();
            }
         }
         r.endObject();
      } catch (Exception e) {
         return; // the old list stays; asked again after the usual wait
      }
      if (!out.isEmpty()) {
         updatedAt = made;
         offers = out;
      }
   }

   /** What Hypixel calls the buy summary is what you can buy from: the sell offers. */
   private static List<Level> product(JsonReader r) throws Exception {
      List<Level> levels = List.of();
      r.beginObject();
      while (r.hasNext()) {
         if (!r.nextName().equals("buy_summary")) {
            r.skipValue();
            continue;
         }
         levels = new ArrayList<>();
         r.beginArray();
         while (r.hasNext()) {
            double price = 0;
            long amount = 0;
            int orders = 0;
            r.beginObject();
            while (r.hasNext()) {
               switch (r.nextName()) {
                  case "pricePerUnit" -> price = r.nextDouble();
                  case "amount" -> amount = r.nextLong();
                  case "orders" -> orders = r.nextInt();
                  default -> r.skipValue();
               }
            }
            r.endObject();
            levels.add(new Level(price, amount, orders));
         }
         r.endArray();
      }
      r.endObject();
      return levels;
   }

   private static void loadNames() {
      try (InputStreamReader in = open(NAMES)) {
         Map<String, String> out = new HashMap<>(4096);
         Map<String, String> ids = new HashMap<>(4096);
         Map<String, String> auctions = new HashMap<>(8192);
         for (JsonElement e : new Gson().fromJson(in, JsonArray.class)) {
            JsonObject o = e.getAsJsonObject();
            if (!o.has("name") || o.get("name").isJsonNull() || !o.has("flags") || o.get("flags").isJsonNull()) continue;
            String flags = o.get("flags").getAsString();
            if (flags.contains("AUCTION")) {
               auctions.put(o.get("tag").getAsString(), COLOR.matcher(o.get("name").getAsString()).replaceAll("").trim());
            }
            if (!flags.contains("BAZAAR")) continue;
            String name = plain(o.get("name").getAsString());
            String tag = o.get("tag").getAsString();
            if (tag.startsWith("ENCHANTMENT_") && name.endsWith(" enchant")) {
               name = name.substring(0, name.length() - 8);
               if (tag.startsWith("ENCHANTMENT_ULTIMATE_")) out.putIfAbsent("ultimate " + name, tag);
            }
            out.putIfAbsent(name, tag);
            ids.put(tag, tag.startsWith("ENCHANTMENT_") ? name : COLOR.matcher(o.get("name").getAsString()).replaceAll("").trim());
         }
         if (!out.isEmpty()) {
            products = ids;
            auctioned = auctions;
            names = out;
         }
      } catch (Exception ignored) {
         // asked again in a minute
      }
   }
}
