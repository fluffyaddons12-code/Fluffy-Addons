package com.fluffyaddons.features.chocolate;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Chocolate Factory helper: in the Chocolate Factory menu, marks the rabbit upgrade that gives the most chocolate per
 * second for its cost in green, and flashes stray rabbits ("CLICK ME!") in gold so you don't miss them.
 */
public final class ChocolateFactory extends Feature {
   public static final ChocolateFactory INSTANCE = new ChocolateFactory();
   private static final Pattern COST = Pattern.compile("^([0-9,]+) Chocolate$");
   /** The seven rabbits: each level of the first gives 1 chocolate per second, of the second 2, up to 7. */
   private static final int FIRST_RABBIT = 28, RABBITS = 7;
   private int bestSlot = -1;
   private long bestAt;

   private ChocolateFactory() {
      super("chocolatefactory", "Chocolate Factory Helper", "Marks the best-value rabbit upgrade and highlights stray rabbits", Category.HELPERS, false);
   }

   @Override
   public String icon() {
      return "🍫";
   }

   @Override
   public int iconColor() {
      return 0xFFAA5500;
   }

   private static boolean inFactory(AbstractContainerScreen<?> s) {
      return s.getTitle().getString().contains("Chocolate Factory");
   }

   @Override
   public void init() {
      ContainerHooks.SLOT_POST.add((screen, g, slot) -> {
         if (!this.isEnabled() || !inFactory(screen) || slot.container == Minecraft.getInstance().player.getInventory() || !slot.hasItem()) return;
         if (System.currentTimeMillis() - this.bestAt > 500L) {
            this.bestAt = System.currentTimeMillis();
            this.bestSlot = best(screen);
         }
         String name = Skyblock.strip(slot.getItem().getHoverName().getString());
         if (name.contains("CLICK ME")) {
            boolean on = (System.currentTimeMillis() / 300) % 2 == 0;
            g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, on ? 0xA0FFAA00 : 0x50FFAA00);
         } else if (slot.index == this.bestSlot) {
            g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x6055FF55);
         }
      });
   }

   /** The upgrade slot with the lowest cost per extra chocolate/second. */
   private static int best(AbstractContainerScreen<?> s) {
      int best = -1;
      double bestRatio = Double.MAX_VALUE;
      for (Slot slot : s.getMenu().slots) {
         if (slot.container == Minecraft.getInstance().player.getInventory() || !slot.hasItem()) continue;
         int gain = slot.index - FIRST_RABBIT + 1;
         if (gain < 1 || gain > RABBITS) continue;
         double cost = cost(slot.getItem());
         if (cost <= 0) continue; // maxed or still locked
         double r = cost / gain;
         if (r < bestRatio) {
            bestRatio = r;
            best = slot.index;
         }
      }
      return best;
   }

   /** Price of the next level, or -1 when there is none. */
   private static double cost(ItemStack st) {
      boolean afterCost = false;
      for (String raw : ItemData.lore(st)) {
         String l = Skyblock.strip(raw).trim();
         if (afterCost) {
            Matcher c = COST.matcher(l);
            return c.find() ? Double.parseDouble(c.group(1).replace(",", "")) : -1;
         }
         afterCost = l.equals("Cost");
      }
      return -1;
   }
}
