package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.ItemData;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/** DNA Solver: marks the two colours to swap next in the Greenhouse's DNA Analyzer. */
public final class DnaSolver extends Feature {
   public static final DnaSolver INSTANCE = new DnaSolver();
   private static final String ID = "dnasolver";
   private static final int CLOSE_SLOT = 49;
   private static final String[] COLORS = {"§cDNA", "§eDNA", "§9DNA", "§aDNA"};
   private static int[][] board;
   private static List<int[]> swaps;
   private static int tick;

   private DnaSolver() {
      super(ID, "DNA Solver", "Shows which two colours to swap in the Greenhouse's DNA Analyzer, with the fewest swaps", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "⚛";
   }

   @Override
   public int iconColor() {
      return 0xFF7BC7FF;
   }

   private boolean menu(AbstractContainerScreen<?> s) {
      return this.isEnabled() && s.getTitle().getString().endsWith(" DNA") && s.getMenu().slots.size() == 54 + 36;
   }

   private static void read(AbstractContainerScreen<?> s) {
      int[][] now = new int[9][4];
      for (int c = 0; c < 9; c++) {
         int seen = 0;
         for (int r = 0; r < 4; r++) {
            String name = ItemData.formatted(s.getMenu().getSlot((r + 1) * 9 + c).getItem().getHoverName());
            int color = -1;
            for (int i = 0; i < 4; i++) if (name.replace("§r", "").startsWith(COLORS[i])) color = i;
            // Between two clicks the menu can be half filled; the last answer stays until it is whole again.
            if (color < 0) return;
            now[c][r] = color;
            seen |= 1 << color;
         }
         if (seen != 15) return;
      }
      if (board != null && Arrays.deepEquals(board, now)) return;
      board = now;
      swaps = DnaBoard.solve(now);
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (++tick % 2 == 0 && mc.gui.screen() instanceof AbstractContainerScreen<?> s && this.menu(s)) read(s);
      });
      ContainerHooks.CLOSE.add(() -> {
         board = null;
         swaps = null;
      });
      ContainerHooks.SLOT_PRE.add((s, g, slot) -> {
         if (swaps == null || swaps.isEmpty() || !this.menu(s)) return;
         int[] w = swaps.get(0);
         if (slot.index == (w[1] + 1) * 9 + w[0] || slot.index == (w[2] + 1) * 9 + w[0]) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0xFF55FF55);
      });
      ContainerHooks.OVERLAYS.add((s, g, mx, my) -> {
         if (swaps == null || !Opts.b(ID, "left", true) || !this.menu(s)) return;
         String text = swaps.isEmpty() ? "§aSolved" : "§f" + swaps.size() + (swaps.size() == 1 ? " swap left" : " swaps left");
         int w = Minecraft.getInstance().font.width(text) + 12;
         int x = Math.max(2, ContainerHooks.left(s) - w - 4);
         Theme.panel(g, x, ContainerHooks.top(s), w, 16);
         g.text(Minecraft.getInstance().font, text, x + 6, ContainerHooks.top(s) + 4, 0xFFFFFFFF, false);
      });
      // Closing by accident throws the puzzle away.
      ContainerHooks.SLOT_INPUTS.add((s, slot, button, input) -> slot == CLOSE_SLOT && swaps != null && !swaps.isEmpty() && this.menu(s) && Opts.b(ID, "block", true));
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("left", "Show how many swaps are left", true)
         .toggle("block", "Block the close button until it's solved", true));
   }
}
