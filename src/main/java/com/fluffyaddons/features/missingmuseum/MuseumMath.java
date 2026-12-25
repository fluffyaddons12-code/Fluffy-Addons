package com.fluffyaddons.features.missingmuseum;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/**
 * What the Museum still lacks, from the item repo's constants/museum.json. An entry is an item or a whole armor or
 * equipment set, and donating a higher tier also counts the lower ones. No game classes.
 */
final class MuseumMath {
   /** The category that gives no SkyBlock XP and doesn't count towards completion. */
   static final String SPECIAL = "special";

   /**
    * @param item   the item to show and search for (a set's first piece)
    * @param pieces the items that make it up, one for a single item
    * @param xp     SkyBlock XP for donating it, with the lower tiers it counts too
    * @param also   the missing lower tiers donating it counts
    * @param price  coins, 0 when it can't be bought
    * @param have   you already own all of it
    */
   record Missing(String id, String item, String category, List<String> pieces, int xp, List<String> also, double price, boolean have) {
      double perXp() {
         return this.price / Math.max(1, this.xp);
      }
   }

   /** The parts of museum.json that are used. */
   static final class Data {
      final Map<String, String> category = new LinkedHashMap<>();
      private final Map<String, List<String>> sets = new HashMap<>();
      private final Map<String, String> icon = new HashMap<>();
      private final Map<String, String> lower = new HashMap<>();
      private final Map<String, String> mapped = new HashMap<>();
      private final Map<String, String> renamed = new HashMap<>();
      private final Map<String, String> setOf = new HashMap<>();
      private final Map<String, Integer> xp = new HashMap<>();

      Data(JsonObject o) {
         for (Map.Entry<String, JsonElement> c : object(o, "items").entrySet()) {
            for (JsonElement id : c.getValue().getAsJsonArray()) this.category.put(id.getAsString(), c.getKey());
         }
         for (Map.Entry<String, JsonElement> s : object(o, "sets_to_items").entrySet()) {
            List<String> pieces = new ArrayList<>();
            for (JsonElement id : (JsonArray) s.getValue()) pieces.add(id.getAsString());
            this.sets.put(s.getKey(), pieces);
            for (String p : pieces) this.setOf.put(p, s.getKey());
         }
         strings(o, "armor_to_id", this.icon);
         strings(o, "children", this.lower);
         strings(o, "mapped_ids", this.mapped);
         strings(o, "set_exceptions", this.renamed);
         object(o, "itemToXp").entrySet().forEach(e -> this.xp.put(e.getKey(), e.getValue().getAsInt()));
      }

      private static JsonObject object(JsonObject o, String key) {
         return o.get(key) instanceof JsonObject x ? x : new JsonObject();
      }

      private static void strings(JsonObject o, String key, Map<String, String> into) {
         object(o, key).entrySet().forEach(e -> into.put(e.getKey(), e.getValue().getAsString()));
      }

      int xp(String id) {
         return this.xp.getOrDefault(id, 0);
      }

      /** The plain item id: a starred item counts as its base one. */
      String plain(String id) {
         return this.mapped.getOrDefault(id, id);
      }

      List<String> pieces(String id) {
         return this.sets.getOrDefault(id, List.of(id));
      }

      /**
       * The museum entries donated.
       *
       * @param names ids the profile lists as donated (items, or sets under Hypixel's own names)
       * @param items ids of the items seen as donated
       */
      Set<String> donated(Set<String> names, Set<String> items) {
         Set<String> out = new HashSet<>();
         for (String n : names) {
            String id = this.plain(this.renamed.getOrDefault(n, n));
            out.add(this.category.containsKey(id) ? id : this.setOf.getOrDefault(id, id));
         }
         for (String n : items) {
            String id = this.plain(n);
            out.add(this.category.containsKey(id) ? id : this.setOf.getOrDefault(id, id));
         }
         for (String id : List.copyOf(out)) {
            // The data has a few loops, so stop at anything already counted.
            for (String l = this.lower.get(id); l != null && out.add(l); l = this.lower.get(l)) {
            }
         }
         return out;
      }
   }

   private MuseumMath() {
   }

   /**
    * @param donated from {@link Data#donated}
    * @param owned   plain ids of the items the player has
    * @return every missing entry not covered by one you have, bought ones by coins per XP first
    */
   static List<Missing> find(Data d, Set<String> donated, Set<String> owned, ToDoubleFunction<String> price) {
      List<Missing> out = new ArrayList<>();
      d.category.forEach((id, category) -> {
         if (donated.contains(id)) return;
         List<String> pieces = d.pieces(id);
         int xp = d.xp.getOrDefault(id, 0);
         List<String> also = new ArrayList<>();
         Set<String> seen = new HashSet<>(Set.of(id));
         for (String l = d.lower.get(id); l != null && seen.add(l); l = d.lower.get(l)) {
            if (donated.contains(l) || !d.category.containsKey(l)) continue;
            also.add(l);
            xp += d.xp.getOrDefault(l, 0);
         }
         boolean have = owned.containsAll(pieces);
         double coins = 0;
         for (String p : pieces) {
            double one = price.applyAsDouble(p);
            if (one <= 0) {
               coins = 0;
               break;
            }
            coins += one;
         }
         out.add(new Missing(id, d.icon.getOrDefault(id, pieces.get(0)), category, pieces, xp, also, coins, have));
      });
      // Donating a higher tier you already have counts the lower ones, so they aren't listed to get as well.
      Set<String> covered = new HashSet<>();
      for (Missing m : out) if (m.have()) covered.addAll(m.also());
      out.removeIf(m -> covered.contains(m.id()));
      out.sort((a, b) -> {
         if (a.have != b.have) return a.have ? -1 : 1;
         if (a.price > 0 != b.price > 0) return a.price > 0 ? -1 : 1;
         int c = a.price > 0 ? Double.compare(a.xp > 0 ? a.perXp() : a.price, b.xp > 0 ? b.perXp() : b.price) : Integer.compare(b.xp, a.xp);
         return c != 0 ? c : a.id.compareTo(b.id);
      });
      return out;
   }
}
