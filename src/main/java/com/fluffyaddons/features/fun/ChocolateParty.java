package com.fluffyaddons.features.fun;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ContainerHooks;
import java.awt.Color;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;

/** Moving rainbow behind every slot of the Chocolate Factory. The idea is SkyHanni's Party Mode. */
public final class ChocolateParty extends Feature {
   public static final ChocolateParty INSTANCE = new ChocolateParty();
   private static final String ID = "chocolateparty";
   /** The menu last checked, so the title is only read once per menu. */
   private AbstractContainerScreen<?> checked;
   private boolean factory;

   private ChocolateParty() {
      super(ID, "Chocolate Factory Party Mode", "Rainbow lights all over the Chocolate Factory. Warning: moving bright colours, don't use it if you have epilepsy", Category.FUN, false);
   }

   @Override
   public String icon() {
      return "🎉";
   }

   @Override
   public int iconColor() {
      return 0xFFFF6BD6;
   }

   @Override
   public void init() {
      ContainerHooks.SLOT_PRE.add((screen, g, slot) -> {
         if (!this.isEnabled()) return;
         if (screen != this.checked) {
            this.checked = screen;
            this.factory = screen.getTitle().getString().contains("Chocolate Factory");
         }
         if (!this.factory || slot.container instanceof Inventory && !Opts.b(ID, "inventory", true)) return;
         long cycle = Math.max(500L, Math.round(Opts.n(ID, "cycle", 3) * 1000));
         float t = (System.currentTimeMillis() % cycle) / (float) cycle;
         int col = slot.x / 18, row = slot.y / 18;
         float hue = switch (Opts.i(ID, "style", 0)) {
            case 1 -> t + ((col * 7 + row * 13) % 10) / 10F;
            case 2 -> t;
            default -> t + (col + row) / 14F;
         };
         int a = (int) Math.round(Opts.n(ID, "strength", 70) * 2.55);
         g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, a << 24 | Color.HSBtoRGB(hue, 0.85F, 1F) & 0xFFFFFF);
      });
      ContainerHooks.CLOSE.add(() -> this.checked = null);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .dropdown("style", "Style", new String[]{"Rainbow wave", "Disco floor", "One colour"}, 0)
         .slider("cycle", "Time for all colours", 1, 10, 0.5, 3, v -> String.format(java.util.Locale.ROOT, "%.1fs", v))
         .slider("strength", "Colour strength", 10, 100, 5, 70, v -> Math.round(v) + "%")
         .toggle("inventory", "Your inventory slots too", true));
   }
}
