package com.fluffyaddons.features.itemquality;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.Skyblock;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.CustomData;

/**
 * Item Quality: dungeon drops carry a stat boost (baseStatBoostPercentage, 0-50) and the floor they dropped from
 * (item_tier). Both are added at the bottom of the item's lore.
 */
public final class ItemQuality extends Feature {
   public static final ItemQuality INSTANCE = new ItemQuality();

   private ItemQuality() {
      super("itemquality", "Item Quality", "Shows a dungeon item's quality (stat boost) and the floor it dropped from at the bottom of its lore", Category.LORE, true);
   }

   @Override
   public String icon() {
      return "★";
   }

   @Override
   public void init() {
      ItemTooltipCallback.EVENT.register((stack, ctx, flag, lines) -> {
         try {
            if (!this.isEnabled() || !Skyblock.inSkyblock()) {
               return;
            }
            CustomData data = stack.get(DataComponents.CUSTOM_DATA);
            if (data == null) {
               return;
            }
            CompoundTag tag = data.tag;
            if (!tag.contains("baseStatBoostPercentage")) {
               return;
            }
            int boost = tag.getIntOr("baseStatBoostPercentage", 0);
            int pct = Math.round(boost * 2f); // 50 is the max, show as % of max
            String col = pct >= 100 ? "§6" : pct >= 80 ? "§a" : pct >= 50 ? "§e" : "§c";
            lines.add(Component.literal("§7Item Quality: " + col + pct + "/100" + (pct >= 100 ? " §6§lMAX" : "")));
            if (tag.contains("item_tier")) {
               int tier = tag.getIntOr("item_tier", -1);
               String floor = tier <= 0 ? "Entrance" : tier <= 7 ? "Floor " + tier : "Master " + (tier - 7);
               lines.add(Component.literal("§7Obtained From: §b" + floor));
            }
         } catch (Throwable ignored) {
         }
      });
   }
}
