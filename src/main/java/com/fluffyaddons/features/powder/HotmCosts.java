package com.fluffyaddons.features.powder;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.Skyblock;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;

/** HOTM Upgrade Costs: under a perk's Cost in the Heart of the Mountain menu, the powder for the next 10 and 100 levels. */
public final class HotmCosts extends Feature {
   public static final HotmCosts INSTANCE = new HotmCosts();
   private static final Pattern LEVEL = Pattern.compile("^Level (\\d+)/(\\d+)");
   private static final Pattern COST = Pattern.compile("^([0-9,]+) (Mithril|Gemstone|Glacite) Powder$");
   private static final int[] STEPS = {10, 100};
   /** Going from level n to n + 1 costs (n + 2)^exponent powder, rounded down. Summed up these give {@link Powder#MAX}. */
   private static final Map<String, Double> EXPONENT = Map.ofEntries(
      Map.entry("Mining Speed", 3.0), Map.entry("Mining Fortune", 3.05), Map.entry("Titanium Insanium", 3.1),
      Map.entry("Luck of the Cave", 3.07), Map.entry("Efficient Miner", 2.6), Map.entry("Quick Forge", 3.2),
      Map.entry("Old-School", 4.0), Map.entry("Professional", 2.3), Map.entry("Mole", 2.17883), Map.entry("Gem Lover", 4.0),
      Map.entry("Seasoned Mineman", 2.3), Map.entry("Blockhead", 4.0), Map.entry("Subterranean Fisher", 3.07),
      Map.entry("Keep It Cool", 3.07), Map.entry("Lonesome Miner", 3.07), Map.entry("Great Explorer", 4.0),
      Map.entry("Powder Buff", 3.2), Map.entry("Speedy Mineman", 3.2), Map.entry("Fortunate Mineman", 3.2),
      Map.entry("Warm Heart", 3.1), Map.entry("No Stone Unturned", 3.05), Map.entry("Strong Arm", 2.3),
      Map.entry("Steady Hand", 2.6), Map.entry("Surveyor", 4.0), Map.entry("Metal Head", 4.0),
      Map.entry("Rags to Riches", 3.05), Map.entry("Eager Adventurer", 2.3), Map.entry("Crystalline", 3.3),
      Map.entry("Gifts from the Departed", 2.45), Map.entry("Mining Master", 5.0), Map.entry("Dead Man's Chest", 3.2),
      Map.entry("Vanguard Seeker", 3.1));

   private HotmCosts() {
      super("hotmcosts", "HOTM Upgrade Costs", "Shows the powder needed for the next 10 and 100 upgrades of a perk in the Heart of the Mountain menu", Category.MINING, true);
   }

   @Override
   public String icon() {
      return "⛏";
   }

   @Override
   public void init() {
      ItemTooltipCallback.EVENT.register((stack, ctx, flag, lines) -> {
         if (this.isEnabled() && Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> s
            && s.getTitle().getString().contains("Heart of the Mountain")) {
            add(lines);
         }
      });
   }

   static void add(List<Component> lines) {
      if (lines.isEmpty()) return;
      Double exponent = EXPONENT.get(text(lines, 0));
      if (exponent == null) return;
      int level = 0, max = 0;
      for (int i = 1; i < lines.size(); i++) {
         String line = text(lines, i);
         Matcher m;
         if (max == 0 && (m = LEVEL.matcher(line)).find()) {
            level = Integer.parseInt(m.group(1));
            max = Integer.parseInt(m.group(2));
         } else if (max > 0 && (m = COST.matcher(line)).find() && text(lines, i - 1).startsWith("Cost")) {
            int base = text(lines, 0).equals("Mining Master") ? 8 : 2;
            long shown = Long.parseLong(m.group(1).replace(",", ""));
            // A drill part can show the level one higher than what was paid for; the shown cost tells which it is.
            if (!matches(level, base, exponent, shown) && !matches(--level, base, exponent, shown)) return;
            insert(lines, i + 1, level, max, base, exponent, m.group(2));
            return;
         }
      }
   }

   private static void insert(List<Component> lines, int at, int level, int max, int base, double exponent, String kind) {
      int left = max - level;
      if (left < 2) return;
      String color = Powder.COLORS[List.of(Powder.KINDS).indexOf(kind)];
      for (int step : STEPS) {
         int count = Math.min(step, left);
         long sum = 0;
         for (int n = level; n < level + count; n++) sum += cost(n, base, exponent);
         lines.add(at++, Component.literal("§7" + count + " upgrades" + (count == left ? " (max)" : "") + ": " + color + Powder.fmt(sum) + " " + kind + " Powder"));
         if (count == left) return;
      }
   }

   private static long cost(int level, int base, double exponent) {
      return (long) Math.pow(level + base, exponent);
   }

   private static boolean matches(int level, int base, double exponent, long shown) {
      return level > 0 && Math.abs(cost(level, base, exponent) - shown) <= 1;
   }

   private static String text(List<Component> lines, int i) {
      return Skyblock.strip(lines.get(i).getString()).trim();
   }
}
