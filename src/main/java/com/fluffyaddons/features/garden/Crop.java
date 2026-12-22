package com.fluffyaddons.features.garden;

import java.util.Locale;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** The Garden's crops and what the farming modules need to know about them. Numbers from SkyHanni-REPO (MIT). */
enum Crop {
   WHEAT("Wheat", "THEORETICAL_HOE_WHEAT", 1.0, 0, false, 90.0F, 0.0F, 93, 100000.0, 1, "wheat",
      "WHEAT", "ENCHANTED_WHEAT", "ENCHANTED_HAY_BALE"),
   CARROT("Carrot", "THEORETICAL_HOE_CARROT", 3.0, 0, true, -90.0F, 2.8F, 93, 300000.0, 0, "carrot",
      "CARROT_ITEM", "ENCHANTED_CARROT", "ENCHANTED_GOLDEN_CARROT"),
   POTATO("Potato", "THEORETICAL_HOE_POTATO", 3.0, 0, true, -90.0F, 2.8F, 93, 298328.17, 0, "potato",
      "POTATO_ITEM", "ENCHANTED_POTATO", "ENCHANTED_BAKED_POTATO"),
   NETHER_WART("Nether Wart", "THEORETICAL_HOE_WARTS", 2.5, 2, true, 90.0F, 0.0F, 93, 248606.81, 3, "warts",
      "NETHER_STALK", "ENCHANTED_NETHER_STALK", "MUTANT_NETHER_STALK"),
   PUMPKIN("Pumpkin", "PUMPKIN_DICER", 1.0, 1, false, 90.0F, -58.5F, 155, 99236.12, 1, "pumpkin",
      "PUMPKIN", "ENCHANTED_PUMPKIN", "POLISHED_PUMPKIN"),
   MELON("Melon Slice", "MELON_DICER", 5.0, 1, false, 90.0F, -58.5F, 155, 488435.88, 4, "melon",
      "MELON", "ENCHANTED_MELON", "ENCHANTED_MELON_BLOCK"),
   COCOA("Cocoa Beans", "COCO_CHOPPER", 3.0, 1, true, 180.0F, -45.0F, 155, 276733.75, 3, "coco",
      "INK_SACK:3", "ENCHANTED_COCOA", "ENCHANTED_COOKIE"),
   CANE("Sugar Cane", "THEORETICAL_HOE_CANE", 2.0, 2, false, -135.0F, 0.0F, 328, 198885.45, 2, "cane",
      "SUGAR_CANE", "ENCHANTED_SUGAR", "ENCHANTED_SUGAR_CANE"),
   CACTUS("Cactus", "CACTUS_KNIFE", 2.0, 2, false, -90.0F, 0.0F, 464, 178730.65, 2, "cactus",
      "CACTUS", "ENCHANTED_CACTUS_GREEN", "ENCHANTED_CACTUS"),
   MUSHROOM("Mushroom", "FUNGI_CUTTER", 1.0, 2, false, 116.5F, 0.0F, 233, 90944.27, 1, "mushrooms",
      "RED_MUSHROOM", "ENCHANTED_RED_MUSHROOM", "ENCHANTED_HUGE_MUSHROOM_2"),
   SUNFLOWER("Sunflower", "THEORETICAL_HOE_SUNFLOWER", 2.0, 3, true, 45.0F, 0.0F, 328, 200000.0, 1, "sunflower",
      "DOUBLE_PLANT", "ENCHANTED_SUNFLOWER", "COMPACTED_SUNFLOWER"),
   /** Shares the Sunflower's hoe: it grows at night. */
   MOONFLOWER("Moonflower", null, 2.0, 3, true, 45.0F, 0.0F, 328, 200000.0, 5, "moonflower",
      "MOONFLOWER", "ENCHANTED_MOONFLOWER", "COMPACTED_MOONFLOWER"),
   WILD_ROSE("Wild Rose", "THEORETICAL_HOE_WILD_ROSE", 2.0, 3, true, 45.0F, 0.0F, 328, 200000.0, 2, "rose",
      "WILD_ROSE", "ENCHANTED_WILD_ROSE", "COMPACTED_WILD_ROSE");

   static final Crop[] ALL = values();
   /** The rare crops farming armour drops. */
   static final String[] SPECIAL = {"CROPIE", "SQUASH", "FERMENTO", "HELIANTHUS"};
   /** The armour that starts to drop each one, and the chance in percent per block with 1 to 4 pieces. */
   static final String[] ARMOR = {"MELON", "CROPIE", "SQUASH", "FERMENTO", "HELIANTHUS"};
   static final double[][] CHANCE = {{0, 0, 0.03, 0.04, 0.05}, {0, 0, 0.01, 0.02, 0.03}, {0, 0, 0.005, 0.006, 0.007}, {0, 0, 0.002, 0.003, 0.004}};
   private static final int[][] TIERS = {
      {100, 150, 250, 500, 1000, 2000, 4500, 9000, 12000, 15000, 20000, 25000, 35000, 70000, 120000, 180000, 250000, 350000, 600000, 850000, 1100000, 1400000, 1800000, 2200000, 2600000},
      {30, 50, 80, 200, 350, 700, 1500, 2500, 3500, 5000, 6500, 8000, 10000, 20000, 35000, 50000, 75000, 100000, 175000, 250000, 325000, 400000, 500000, 650000, 800000},
      {60, 100, 160, 400, 700, 1400, 3000, 5000, 7000, 10000, 13000, 16000, 20000, 40000, 70000, 100000, 150000, 200000, 350000, 500000, 650000, 800000, 1000000, 1300000, 1600000},
      {90, 150, 250, 500, 1000, 2000, 4000, 7500, 10000, 15000, 20000, 25000, 30000, 50000, 100000, 150000, 200000, 300000, 500000, 750000, 1000000, 1300000, 1600000, 2000000, 2400000},
      {150, 250, 400, 1000, 1800, 3500, 7500, 12500, 17500, 25000, 32500, 40000, 50000, 100000, 175000, 250000, 375000, 500000, 875000, 1200000, 1600000, 2000000, 2500000, 3200000, 4000000},
      {30, 50, 80, 200, 700, 700, 1500, 2500, 3500, 5000, 6500, 8000, 10000, 20000, 35000, 50000, 75000, 100000, 175000, 250000, 325000, 400000, 500000, 650000, 800000},
   };
   static final int MAX_TIER = 46;

   final String label;
   final String tool;
   final double base;
   /** Index in {@link #SPECIAL}. */
   final int special;
   final boolean replenish;
   final float yaw;
   final float pitch;
   final int speed;
   /** Collection for one farming weight, used when the server's list can't be read. */
   final double weight;
   private final int table;
   final String turbo;
   /** One crop, 160 of it and 25,600 of it. */
   final String[] items;

   Crop(String label, String tool, double base, int special, boolean replenish, float yaw, float pitch, int speed, double weight, int table, String turbo, String... items) {
      this.label = label;
      this.tool = tool;
      this.base = base;
      this.special = special;
      this.replenish = replenish;
      this.yaw = yaw;
      this.pitch = pitch;
      this.speed = speed;
      this.weight = weight;
      this.table = table;
      this.turbo = turbo;
      this.items = items;
   }

   static Crop byName(String name) {
      String n = name.trim().toLowerCase(Locale.ROOT);
      for (Crop c : ALL) if (c.label.toLowerCase(Locale.ROOT).equals(n)) return c;
      return switch (n) {
         case "carrots" -> CARROT;
         case "potatoes" -> POTATO;
         case "melon" -> MELON;
         case "mushrooms" -> MUSHROOM;
         default -> null;
      };
   }

   static Crop byTool(String id, boolean night) {
      if (id == null || id.isEmpty()) return null;
      for (Crop c : ALL) if (c.tool != null && id.startsWith(c.tool)) return c == SUNFLOWER && night ? MOONFLOWER : c;
      return null;
   }

   /** Crops needed to go from the tier before to this one (1-46 and above). */
   long need(int tier) {
      int[] t = TIERS[this.table];
      return t[Math.min(Math.max(tier, 1), t.length) - 1];
   }

   /** Crops needed in all to reach a tier. */
   long total(int tier) {
      long sum = 0L;
      for (int i = 1; i <= tier; i++) sum += this.need(i);
      return sum;
   }

   int tier(long count) {
      int t = 0;
      while (t < 10_000 && count >= this.need(t + 1)) count -= this.need(++t);
      return t;
   }

   static boolean isCrop(Block b) {
      return b == Blocks.WHEAT || b == Blocks.CARROTS || b == Blocks.POTATOES || b == Blocks.NETHER_WART || b == Blocks.CARVED_PUMPKIN || b == Blocks.PUMPKIN
         || b == Blocks.MELON || b == Blocks.COCOA || b == Blocks.SUGAR_CANE || b == Blocks.CACTUS || b == Blocks.RED_MUSHROOM || b == Blocks.BROWN_MUSHROOM
         || b == Blocks.SUNFLOWER || b == Blocks.ROSE_BUSH;
   }
}
