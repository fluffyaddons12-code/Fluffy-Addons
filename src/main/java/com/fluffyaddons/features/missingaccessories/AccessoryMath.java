package com.fluffyaddons.features.missingaccessories;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The ways to gain Magical Power: each step up every upgrade family and recombobulating what you end up with. No game classes. */
final class AccessoryMath {
   static final String RECOMB = "RECOMBOBULATOR_3000";
   private static final String[] RARITIES = {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC"};

   /**
    * @param from  the accessory this one upgrades (yours, or an earlier row), or null
    * @param gain  Magical Power added
    * @param price coins, 0 when it can't be bought
    * @param owned for a recomb row, the names of the accessories to recombobulate; otherwise empty
    */
   record Missing(String id, String name, String tier, String from, int gain, double price, List<String> owned) {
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

   /** The rarity a recombobulator turns this one into, or null when that adds no power. */
   private static String recombed(String tier) {
      if (tier.equals("SPECIAL")) return "VERY_SPECIAL";
      for (int i = 0; i < RARITIES.length - 1; i++) if (RARITIES[i].equals(tier)) return RARITIES[i + 1];
      return null;
   }

   private static String words(String tier) {
      return tier.charAt(0) + tier.substring(1).toLowerCase(java.util.Locale.ROOT);
   }

   private static String str(JsonObject o, String key, String def) {
      JsonElement e = o.get(key);
      return e != null && e.isJsonPrimitive() ? e.getAsString() : def;
   }

   private static boolean no(JsonObject o, String key) {
      JsonElement e = o.get(key);
      return e != null && e.isJsonPrimitive() && !e.getAsBoolean();
   }

   private static final Pattern TIERED = Pattern.compile("^(.+) (?:Talisman|Ring|Artifact|Relic|Heirloom)$");

   /**
    * "X Talisman", "X Ring", "X Artifact" and so on are one family, lowest rarity first. The item repo's list misses some
    * of them (Fish Affinity).
    */
   private static void byName(Map<String, JsonObject> items, Map<String, String> parent, Map<String, Set<String>> higher) {
      Map<String, List<String>> named = new HashMap<>();
      items.forEach((id, o) -> {
         if (!str(o, "category", "").equals("ACCESSORY")) return;
         Matcher m = TIERED.matcher(str(o, "name", ""));
         if (m.find()) named.computeIfAbsent(m.group(1), k -> new ArrayList<>()).add(id);
      });
      for (List<String> ids : named.values()) {
         ids.sort(Comparator.comparingInt((String id) -> power(id, str(items.get(id), "tier", "COMMON"))));
         for (int i = 1; i < ids.size(); i++) {
            for (int j = 0; j < i; j++) higher.computeIfAbsent(ids.get(j), k -> new HashSet<>()).add(ids.get(i));
            join(parent, ids.get(0), ids.get(i));
         }
      }
   }

   private static void join(Map<String, String> parent, String x, String y) {
      String a = root(parent, x), b = root(parent, y);
      if (!a.equals(b)) parent.put(a, b);
   }

   private static String root(Map<String, String> parent, String id) {
      String p;
      while ((p = parent.get(id)) != null) id = p;
      return id;
   }

   /**
    * @param items  Hypixel's item list by id
    * @param misc   the item repo's constants/misc.json
    * @param owned  ids of the accessories the player has, true for recombobulated ones
    * @return one entry per upgrade step still to take and one per rarity to recombobulate, adding up to all the power still
    *         to get: bought ones by coins per MP, then the rest by MP
    */
   static List<Missing> find(Map<String, JsonObject> items, JsonObject misc, Map<String, Boolean> owned, ToDoubleFunction<String> price) {
      Map<String, Set<String>> higher = new HashMap<>();
      Map<String, String> parent = new HashMap<>();
      if (misc.get("talisman_upgrades") instanceof JsonObject up) {
         for (Map.Entry<String, JsonElement> e : up.entrySet()) {
            Set<String> set = new HashSet<>();
            for (JsonElement x : e.getValue().getAsJsonArray()) {
               String id = x.getAsString();
               set.add(id);
               join(parent, e.getKey(), id);
            }
            higher.put(e.getKey(), set);
         }
      }
      byName(items, parent, higher);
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
         // Rift-only ones give no power outside the Rift.
         if (str(o, "origin", "").equals("RIFT") && !o.has("rift_transferrable")) continue;
         Boolean mine = owned.get(id);
         if (mine != null) {
            String tier = str(o, "tier", "COMMON"), up = mine ? recombed(tier) : null;
            int mp = power(id, up != null ? up : tier);
            if (mp > have.getOrDefault(family, 0)) {
               have.put(family, mp);
               haveId.put(family, id);
            }
         }
         if (ignored.contains(id) || id.startsWith("TEST_")) continue;
         families.computeIfAbsent(family, k -> new ArrayList<>()).add(id);
      }

      // Every step to the top of each family, then a recombobulator on what you end up with, so the rows add up to
      // all the power still to get.
      List<Missing> out = new ArrayList<>();
      Map<String, List<String>> names = new HashMap<>();
      Map<String, Integer> gains = new HashMap<>();
      families.forEach((family, ids) -> {
         int mine = have.getOrDefault(family, 0);
         String from = haveId.get(family);
         while (true) {
            Missing bought = null, other = null;
            for (String id : ids) {
               if (owned.containsKey(id) || higher.getOrDefault(id, Set.of()).stream().anyMatch(owned::containsKey)) continue;
               JsonObject o = items.get(id);
               String tier = str(o, "tier", "COMMON");
               int gain = power(id, tier) - mine;
               if (gain <= 0) continue;
               double coins = no(o, "can_trade") || o.has("soulbound") ? 0 : price.applyAsDouble(id);
               Missing m = new Missing(id, str(o, "name", id), tier, from, gain, coins, List.of());
               if (coins > 0) {
                  if (bought == null || m.perMp() < bought.perMp() || m.perMp() == bought.perMp() && gain > bought.gain) bought = m;
               } else if (other == null || gain < other.gain || gain == other.gain && id.compareTo(other.id) < 0) {
                  other = m; // the first step of the family
               }
            }
            Missing step = bought != null ? bought : other;
            if (step == null) break;
            out.add(step);
            mine += step.gain;
            from = step.id;
         }
         // Only the accessory that counts in its family is worth a recombobulator.
         if (from == null) return;
         JsonObject o = items.get(from);
         String tier = str(o, "tier", "COMMON"), up = recombed(tier);
         // A Rift Prism is used up, so there is nothing to put the recombobulator on.
         if (up == null || owned.getOrDefault(from, false) || no(o, "can_recombobulate") || from.equals("RIFT_PRISM")) return;
         int gain = power(from, up) - mine;
         if (gain <= 0) return;
         names.computeIfAbsent(tier, k -> new ArrayList<>()).add(str(o, "name", from) + (owned.containsKey(from) ? "" : " §7(once you have it)"));
         gains.merge(tier, gain, Integer::sum);
      });
      double recomb = price.applyAsDouble(RECOMB);
      names.forEach((tier, list) -> {
         // Yours first: they can be done now.
         list.sort(Comparator.comparing((String n) -> n.contains("§7")).thenComparing(n -> n));
         out.add(new Missing(RECOMB, "Recomb " + words(tier) + " Accessories (" + list.size() + ")", tier, null, gains.get(tier), recomb * list.size(), list));
      });
      out.sort((a, b) -> {
         if (a.price > 0 != b.price > 0) return a.price > 0 ? -1 : 1;
         int c = a.price > 0 ? Double.compare(a.perMp(), b.perMp()) : Integer.compare(b.gain, a.gain);
         return c != 0 ? c : a.name.compareTo(b.name);
      });
      return out;
   }
}
