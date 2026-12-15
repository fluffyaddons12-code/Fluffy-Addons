package com.fluffyaddons.features.profileviewer;

import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.features.itemvalue.ItemValue;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/**
 * Networth estimate for a profile: item base prices (Bazaar sell / lowest BIN through Item Value's price lists) plus the
 * main upgrades (recombobulator, hot/fuming potato books, art of war, enchantments, gemstones), pets, sacks, essence,
 * purse and bank. Our own calculation, so it won't match other sites exactly.
 */
final class PvNetworth {
   record Valued(ItemStack stack, double value) {
   }

   final Map<String, Double> categories = new LinkedHashMap<>();
   final List<Valued> top = new ArrayList<>();
   double total;

   void add(String cat, double v) {
      if (v > 0) {
         this.categories.merge(cat, v, Double::sum);
         this.total += v;
      }
   }

   void items(String cat, List<ItemStack> list) {
      for (ItemStack s : list) {
         double v = value(s);
         if (v > 0) {
            this.add(cat, v);
            this.top.add(new Valued(s, v));
         }
      }
   }

   void done() {
      this.top.sort((a, b) -> Double.compare(b.value(), a.value()));
      if (this.top.size() > 60) {
         this.top.subList(60, this.top.size()).clear();
      }
   }

   static double price(String key) {
      return ItemValue.unitPrice(key, false);
   }

   static double value(ItemStack s) {
      if (s == null || s.isEmpty()) {
         return 0;
      }
      String key = ItemValue.priceKey(s);
      if (key == null) {
         return 0;
      }
      double v = price(key) * s.getCount();
      CompoundTag t = ItemData.tag(s);
      if (t.getIntOr("rarity_upgrades", 0) > 0) {
         v += price("RECOMBOBULATOR_3000");
      }
      int hpb = t.getIntOr("hot_potato_count", 0);
      if (hpb > 0) {
         v += Math.min(10, hpb) * price("HOT_POTATO_BOOK") + Math.max(0, hpb - 10) * price("FUMING_POTATO_BOOK");
      }
      if (t.getIntOr("art_of_war_count", 0) > 0) {
         v += price("THE_ART_OF_WAR");
      }
      if (!key.contains(";")) {
         CompoundTag ench = t.getCompoundOrEmpty("enchantments");
         for (String e : ench.keySet()) {
            v += price(e.toUpperCase(Locale.ROOT) + ";" + ench.getIntOr(e, 1));
         }
      }
      CompoundTag gems = t.getCompoundOrEmpty("gems");
      for (String slot : gems.keySet()) {
         String q = gems.getStringOr(slot, "");
         if (q.isEmpty() || slot.endsWith("_gem")) {
            continue;
         }
         String type = slot.replaceAll("_\\d+$", "");
         String typeOverride = gems.getStringOr(slot + "_gem", "");
         if (!typeOverride.isEmpty()) {
            type = typeOverride;
         }
         v += price(q + "_" + type + "_GEM");
      }
      return v;
   }
}
