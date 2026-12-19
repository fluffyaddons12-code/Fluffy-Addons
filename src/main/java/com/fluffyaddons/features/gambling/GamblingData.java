package com.fluffyaddons.features.gambling;

import com.fluffyaddons.features.itemlist.ItemRepo;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Loot pools for the gambling animations: dungeon chest drops per floor / chest (gambling/dungeon_chests.json) and
 * Vanguard corpse loot (gambling/vanguard.json). Ids are "item:x", "enchantment:x:level" or "pet:x:TIER".
 */
final class GamblingData {
   record Weighted(String id, double weight) {
   }

   private static Map<String, Map<String, List<Weighted>>> dungeon;
   private static List<Weighted> vanguard;
   static final List<String> VANGUARD_VALUABLES = new ArrayList<>();
   private static final String[] TIERS = {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC"};

   private GamblingData() {
   }

   private static JsonObject read(String name) {
      try (InputStream in = GamblingData.class.getResourceAsStream("/assets/fluffyaddons/gambling/" + name)) {
         return in == null ? new JsonObject() : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
      } catch (Exception e) {
         return new JsonObject();
      }
   }

   static synchronized List<Weighted> dungeon(String floor, String chest) {
      if (dungeon == null) {
         dungeon = new HashMap<>();
         for (Map.Entry<String, JsonElement> f : read("dungeon_chests.json").entrySet()) {
            Map<String, List<Weighted>> chests = new HashMap<>();
            for (Map.Entry<String, JsonElement> c : f.getValue().getAsJsonObject().entrySet()) {
               List<Weighted> list = new ArrayList<>();
               for (JsonElement e : c.getValue().getAsJsonArray()) {
                  JsonObject o = e.getAsJsonObject();
                  list.add(new Weighted(o.get("id").getAsString(), o.get("weight").getAsDouble()));
               }
               chests.put(c.getKey().toLowerCase(Locale.ROOT), list);
            }
            dungeon.put(f.getKey(), chests);
         }
      }
      Map<String, List<Weighted>> m = dungeon.get(floor);
      return m == null ? null : m.get(chest.toLowerCase(Locale.ROOT));
   }

   static synchronized List<Weighted> vanguard() {
      if (vanguard == null) {
         vanguard = new ArrayList<>();
         JsonObject o = read("vanguard.json");
         if (o.has("items")) {
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("items").entrySet()) {
               vanguard.add(new Weighted(e.getKey(), e.getValue().getAsDouble()));
            }
         }
         if (o.has("valuables")) {
            o.getAsJsonArray("valuables").forEach(e -> VANGUARD_VALUABLES.add(e.getAsString()));
         }
      }
      return vanguard;
   }

   static String random(List<Weighted> pool) {
      double total = 0;
      for (Weighted w : pool) total += w.weight();
      double r = ThreadLocalRandom.current().nextDouble(total);
      for (Weighted w : pool) {
         r -= w.weight();
         if (r < 0) return w.id();
      }
      return pool.get(pool.size() - 1).id();
   }

   /** NEU repo id for a pool id. */
   static String repoId(String id) {
      String[] p = id.split(":");
      String name = p.length > 1 ? p[1].toUpperCase(Locale.ROOT) : id.toUpperCase(Locale.ROOT);
      return switch (p[0]) {
         case "enchantment" -> name + ";" + (p.length > 2 ? p[2] : "1");
         case "pet" -> {
            int tier = 4;
            for (int i = 0; i < TIERS.length; i++) if (p.length > 2 && TIERS[i].equalsIgnoreCase(p[2])) tier = i;
            yield name + ";" + tier;
         }
         default -> name;
      };
   }

   private static final Map<String, ItemStack> STACKS = new LinkedHashMap<>();

   /** Item for a pool id (or a plain SkyBlock id), from the item repository; a paper with its name when not loaded. */
   static ItemStack stack(String id) {
      String key = id.contains(":") ? repoId(id) : id;
      ItemStack cached = STACKS.get(key);
      if (cached != null) return cached;
      if (!ItemRepo.ready()) {
         ItemRepo.load(false);
      } else {
         ItemRepo.Entry e = ItemRepo.get(key);
         if (e != null) {
            ItemStack s = e.stack();
            STACKS.put(key, s);
            return s;
         }
      }
      ItemStack s = new ItemStack(Items.PAPER);
      s.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal(key));
      return s;
   }
}
