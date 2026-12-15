package com.fluffyaddons.features.experiments;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.ContainerHooks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Experimentation Table solvers: Chronomatron (remembers the flashed order), Ultrasequencer (remembers the numbered
 * order) and Superpairs (remembers every revealed item and marks pairs).
 */
public final class ExperimentSolver extends Feature {
   public static final ExperimentSolver INSTANCE = new ExperimentSolver();
   private enum Game { NONE, CHRONO, ULTRA, PAIRS }

   private Game game = Game.NONE;
   /** Chronomatron: slots in flash order. Ultrasequencer: slot for each number. */
   private final List<Integer> order = new ArrayList<>();
   private final Map<Integer, Integer> ultra = new HashMap<>();
   private int lastLit = -1;
   private boolean showing;
   private int clicks;
   /** Superpairs: slot -> revealed item. */
   private final Map<Integer, ItemStack> pairs = new HashMap<>();

   private ExperimentSolver() {
      super("experimentsolver", "Experiment Solvers", "Solves Chronomatron, Ultrasequencer and Superpairs at the Experimentation Table", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "✎";
   }

   @Override
   public int iconColor() {
      return 0xFF55FFFF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new FluffyScreen("Experiment Solvers", parent) {
         @Override
         protected void buildRows() {
            this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         }

         @Override
         protected void save() {
         }
      };
   }

   private static Game gameOf(String title) {
      if (title.startsWith("Chronomatron (")) return Game.CHRONO;
      if (title.startsWith("Ultrasequencer (")) return Game.ULTRA;
      if (title.startsWith("Superpairs (")) return Game.PAIRS;
      return Game.NONE;
   }

   private static String status(AbstractContainerScreen<?> s) {
      var slots = s.getMenu().slots;
      return slots.size() > 49 ? slots.get(49).getItem().getHoverName().getString() : "";
   }

   private static boolean top(AbstractContainerScreen<?> s, Slot slot) {
      return slot.container != Minecraft.getInstance().player.getInventory();
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         try {
            this.tick(mc);
         } catch (Throwable ignored) {
         }
      });
      ContainerHooks.CLICKS.add((screen, e) -> {
         Slot h = ContainerHooks.hovered(screen);
         if (this.game != Game.NONE && h != null && top(screen, h) && h.index < 45) this.clicked();
         return false;
      });
      ContainerHooks.SLOT_POST.add((screen, g, slot) -> {
         if (!this.isEnabled() || this.game == Game.NONE || !top(screen, slot)) return;
         int i = slot.index;
         if (this.game == Game.CHRONO && !this.showing && this.clicks < this.order.size()) {
            if (this.order.get(this.clicks) == i) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x8055FF55);
            else if (this.clicks + 1 < this.order.size() && this.order.get(this.clicks + 1) == i) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x60FFFF55);
         } else if (this.game == Game.ULTRA && !this.showing) {
            for (Map.Entry<Integer, Integer> e : this.ultra.entrySet()) {
               if (e.getValue() == i) {
                  int n = e.getKey();
                  if (n == this.clicks + 1) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x8055FF55);
                  if (n > this.clicks) g.text(Minecraft.getInstance().font, String.valueOf(n), slot.x + 1, slot.y + 1, 0xFFFFFFFF, true);
               }
            }
         } else if (this.game == Game.PAIRS) {
            ItemStack known = this.pairs.get(i);
            if (known != null && isHidden(slot.getItem())) {
               g.item(known, slot.x, slot.y);
               g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, this.hasMatch(i) ? 0x5055FF55 : 0x30000000);
            }
         }
      });
   }

   private static boolean isHidden(ItemStack s) {
      String id = s.getItem().toString();
      return id.contains("stained_glass") && !id.contains("pane");
   }

   private boolean hasMatch(int slot) {
      ItemStack a = this.pairs.get(slot);
      for (Map.Entry<Integer, ItemStack> e : this.pairs.entrySet()) {
         if (e.getKey() != slot && ItemStack.isSameItemSameComponents(a, e.getValue())) return true;
      }
      return false;
   }

   private void reset() {
      this.order.clear();
      this.ultra.clear();
      this.pairs.clear();
      this.lastLit = -1;
      this.clicks = 0;
      this.showing = false;
   }

   private void tick(Minecraft mc) {
      if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> s) || !this.isEnabled()) {
         if (this.game != Game.NONE) {
            this.game = Game.NONE;
            this.reset();
         }
         return;
      }
      Game g = gameOf(s.getTitle().getString());
      if (g != this.game) {
         this.game = g;
         this.reset();
      }
      if (g == Game.NONE) return;
      boolean remember = status(s).contains("Remember");
      if (g == Game.CHRONO) {
         if (remember && !this.showing) {
            // a new round: the sequence grows by one, replay from the start
            this.showing = true;
            this.clicks = 0;
            this.lastLit = -1;
         }
         if (remember) {
            int lit = -1;
            for (Slot slot : s.getMenu().slots) {
               if (top(s, slot) && slot.index < 45 && slot.getItem().hasFoil()) {
                  lit = slot.index;
                  break;
               }
            }
            if (lit != -1 && lit != this.lastLit) {
               // record only the newest flash (the pattern repeats the old ones first)
               int pos = this.seen++;
               if (pos >= this.order.size()) this.order.add(lit);
            }
            this.lastLit = lit;
         } else if (this.showing) {
            this.showing = false;
            this.seen = 0;
         }
      } else if (g == Game.ULTRA) {
         if (remember) {
            if (!this.showing) {
               this.ultra.clear();
               this.clicks = 0;
            }
            this.showing = true;
            for (Slot slot : s.getMenu().slots) {
               if (top(s, slot) && slot.index < 45 && slot.hasItem() && slot.getItem().getItem().toString().contains("dye")) {
                  this.ultra.put(slot.getItem().getCount(), slot.index);
               }
            }
         } else {
            this.showing = false;
         }
      } else {
         for (Slot slot : s.getMenu().slots) {
            if (!top(s, slot) || slot.index >= 45 || !slot.hasItem()) continue;
            ItemStack st = slot.getItem();
            String id = st.getItem().toString();
            if (!isHidden(st) && !id.contains("glass_pane")) this.pairs.put(slot.index, st.copy());
         }
      }
   }

   private int seen;

   /** Called when a top-inventory slot is clicked, to advance the solver. */
   public void clicked() {
      if (!this.showing) this.clicks++;
   }
}
