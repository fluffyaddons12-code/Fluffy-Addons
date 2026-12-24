package com.fluffyaddons.features.missingaccessories;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/** Which accessory to get next in each upgrade family, and what its Magical Power costs. No game classes. */
final class AccessoryMath {
   /**
    * @param from  the owned accessory this one upgrades, or null
    * @param gain  Magical Power added
    * @param price coins, 0 when it can't be bought
    */
   record Missing(String id, String name, String tier, String from, int gain, double price) {
      double perMp() {
         return this.price / this.gain;
      }
   }

   private AccessoryMath() {
   }

   static int power(String id, String tier) {
      int mp = switch (tier) {
         case "UNCOMMON" -> 5;
         case "RARE" -> 8;
         case "EPIC" -> 12;
         case "LEGENDARY" -> 16;
         case "MYTHIC" -> 22;
         case "VERY_SPECIAL" -> 5;
         default -> 3; // common (the list leaves the tier out) and special
      };
      if (id.equals("HEGEMONY_ARTIFACT")) return mp * 2;
      return id.equals("RIFT_PRISM") ? 11 : mp;
   }

   private static String str(JsonObject o, String key, String def) {
      JsonElement e = o.get(key);
      return e != null && e.isJsonPrimitive() ? e.getAsString() : def;
   }

   private static boolean no(JsonObject o, String key) {
      JsonElement e = o.get(key);
      return e != null && e.isJsonPrimitive() && !e.getAsBoolean();
   }

   private static String root(Map<String, String> parent, String id) {
      String p;
      while ((p = parent.get(id)) != null) id = p;
      return id;
   }

   /**
    * @param items  Hypixel's item list by id
    * @param misc   the item repo's constants/misc.json
    * @param owned  ids of the accessories the player has
    * @return one entry per family that can still gain Magical Power: bought ones by coins per MP, then the rest by MP
    */
   static List<Missing> find(Map<String, JsonObject> items, JsonObject misc, Set<String> owned, ToDoubleFunction<String> price) {
      Map<String, Set<String>> higher = new HashMap<>();
      Map<String, String> parent = new HashMap<>();
      if (misc.get("talisman_upgrades") instanceof JsonObject up) {
         for (Map.Entry<String, JsonElement> e : up.entrySet()) {
            Set<String> set = new HashSet<>();
            for (JsonElement x : e.getValue().getAsJsonArray()) {
               String id = x.getAsString();
               set.add(id);
               String a = root(parent, e.getKey()), b = root(parent, id);
               if (!a.equals(b)) parent.put(a, b);
            }
            higher.put(e.getKey(), set);
         }
      }
      Set<String> ignored = new HashSet<>();
      if (misc.get("ignored_talisman") instanceof JsonArray a) a.forEach(x -> ignored.add(x.getAsString()));

      Map<String, List<String>> families = new HashMap<>();
      Map<String, Integer> have = new HashMap<>();
      Map<String, String> haveId = new HashMap<>();
      for (Map.Entry<String, JsonObject> e : items.entrySet()) {
         String id = e.getKey();
         JsonObject o = e.getValue();
         if (!str(o, "category", "").equals("ACCESSORY")) continue;
         String family = root(parent, id);
         if (owned.contains(id)) {
            int mp = power(id, str(o, "tier", "COMMON"));
            if (mp > have.getOrDefault(family, 0)) {
               have.put(family, mp);
               haveId.put(family, id);
            }
         }
         // Rift-only ones give no power outside the Rift.
         if (ignored.contains(id) || id.startsWith("TEST_") || str(o, "origin", "").equals("RIFT") && !o.has("rift_transferrable")) continue;
         families.computeIfAbsent(family, k -> new ArrayList<>()).add(id);
      }

      List<Missing> out = new ArrayList<>();
      families.forEach((family, ids) -> {
         int mine = have.getOrDefault(family, 0);
         Missing bought = null, other = null;
         for (String id : ids) {
            if (owned.contains(id) || higher.getOrDefault(id, Set.of()).stream().anyMatch(owned::contains)) continue;
            JsonObject o = items.get(id);
            String tier = str(o, "tier", "COMMON");
            int gain = power(id, tier) - mine;
            if (gain <= 0) continue;
            double coins = no(o, "can_trade") || o.has("soulbound") ? 0 : price.applyAsDouble(id);
            Missing m = new Missing(id, str(o, "name", id), tier, haveId.get(family), gain, coins);
            if (coins > 0) {
               if (bought == null || m.perMp() < bought.perMp() || m.perMp() == bought.perMp() && gain > bought.gain) bought = m;
            } else if (other == null || gain < other.gain || gain == other.gain && id.compareTo(other.id) < 0) {
               other = m; // the first step of the family
            }
         }
         if (bought != null) out.add(bought);
         else if (other != null) out.add(other);
      });
      out.sort((a, b) -> {
         if (a.price > 0 != b.price > 0) return a.price > 0 ? -1 : 1;
         int c = a.price > 0 ? Double.compare(a.perMp(), b.perMp()) : Integer.compare(b.gain, a.gain);
         return c != 0 ? c : a.name.compareTo(b.name);
      });
      return out;
   }
}
