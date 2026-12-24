package com.fluffyaddons.features.minion;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.Ticks;
import com.fluffyaddons.features.itemvalue.ItemValue;
import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Minion Helper: in a minion's menu, shows what its stored items are worth, how full it is, and its next upgrade cost if shown. */
public final class MinionHelper extends Feature {
   public static final MinionHelper INSTANCE = new MinionHelper();

   /** "Cobblestone Minion XI", not "Crafted Minions" or a recipe. */
   private static final Pattern MENU = Pattern.compile(".+ Minion [IVX]+");

   private MinionHelper() {
      super("minionhelper", "Minion Helper", "In a minion's menu, shows the bazaar value of its stored items and how full its storage is", Category.HELPERS, false);
   }

   @Override
   public String icon() {
      return "⚒";
   }

   static String coins(double v) {
      if (v >= 1e6) return String.format(Locale.ROOT, "%.2fm", v / 1e6);
      if (v >= 1e3) return String.format(Locale.ROOT, "%.1fk", v / 1e3);
      return String.format(Locale.ROOT, "%.0f", v);
   }

   private long tick = -1;
   private String text = "";

   /** The line for this menu, or "" when it has no storage. */
   private static String line(AbstractContainerScreen<?> cs) {
      double total = 0;
      int filled = 0, storage = 0;
      for (Slot slot : cs.getMenu().slots) {
         if (slot.container instanceof Inventory) continue;
         // Storage area of the minion menu: rows 3-5 (below the top two), columns 4-8.
         int r = slot.index / 9, c = slot.index % 9;
         if (r < 2 || r > 4 || c < 3 || c > 7) continue;
         ItemStack st = slot.getItem();
         boolean item = !ItemData.id(st).isBlank();
         if (!st.isEmpty() && !item) continue; // a glass pane: this slot isn't unlocked yet
         storage++;
         if (!item) continue;
         filled++;
         total += st.getCount() * ItemValue.unitPrice(ItemValue.priceKey(st), false);
      }
      if (storage == 0) return "";
      return "§6Stored: §e" + coins(total) + " coins §8| §7" + filled + "/" + storage + " slots" + (filled >= storage ? " §c§lFULL" : "");
   }

   @Override
   public void init() {
      com.fluffyaddons.core.util.ScreenLayer.LAYERS.add((screen, g, mx, my) -> {
         if (!(screen instanceof AbstractContainerScreen<?> cs)) return;
         if (!this.isEnabled() || !MENU.matcher(Skyblock.strip(cs.getTitle().getString()).trim()).matches()) return;
         if (this.tick != Ticks.now()) {
            this.tick = Ticks.now();
            this.text = line(cs);
         }
         String t = this.text;
         if (t.isEmpty()) return;
         int tw = Minecraft.getInstance().font.width(t) + 12;
         int x = (screen.width - tw) / 2;
         Theme.panel(g, x, 4, tw, 16);
         g.text(Minecraft.getInstance().font, t, x + 6, 8, 0xFFFFFFFF, true);
      });
   }
}
