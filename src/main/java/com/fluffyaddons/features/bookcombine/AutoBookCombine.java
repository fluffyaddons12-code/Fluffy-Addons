package com.fluffyaddons.features.bookcombine;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ItemData;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Auto Book Combine: with SkyBlock's Anvil open, looks for two books with the same enchantment and level in your
 * inventory, lines up the clicks that merge them, and starts over until no two books match.
 */
public final class AutoBookCombine extends Feature {
   public static final AutoBookCombine INSTANCE = new AutoBookCombine();
   /** The Anvil's middle slot: click it once to merge, once more to take the book. */
   private static final int MERGE = 22;

   private record Click(int slot, ContainerInput how, int ticksAfter) {
   }

   private final Deque<Click> clicks = new ArrayDeque<>();
   private AbstractContainerMenu anvil;
   private int pause;
   private int merged;
   private boolean done;

   private AutoBookCombine() {
      super("bookcombine", "Auto Book Combine", "Combines matching enchanted books in the Anvil for you", Category.INVENTORY, false);
   }

   @Override
   public String icon() {
      return "📖";
   }

   @Override
   public int iconColor() {
      return 0xFFB197FC;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      Config.get();
      Guard.endTick(mc -> {
         AbstractContainerScreen<?> screen = this.isEnabled() && mc.player != null && mc.gameMode != null ? openAnvil(mc) : null;
         try {
            this.watch(screen == null ? null : screen.getMenu());
            if (screen != null && !this.done) this.work(mc, screen);
         } catch (Throwable t) {
            this.watch(null);
         }
      });
   }

   private static AbstractContainerScreen<?> openAnvil(Minecraft mc) {
      return mc.gui.screen() instanceof AbstractContainerScreen<?> s && s.getTitle().getString().equals("Anvil") ? s : null;
   }

   /** Every newly opened Anvil starts from nothing. */
   private void watch(AbstractContainerMenu menu) {
      if (menu == this.anvil) return;
      this.anvil = menu;
      this.clicks.clear();
      this.pause = 0;
      this.merged = 0;
      this.done = false;
   }

   private void work(Minecraft mc, AbstractContainerScreen<?> screen) {
      if (this.pause > 1) {
         this.pause--;
         return;
      }
      if (this.clicks.isEmpty() && !this.plan(mc)) {
         this.done = true;
         if (this.merged > 0) this.finish(screen);
         return;
      }
      Click c = this.clicks.poll();
      mc.gameMode.handleContainerInput(this.anvil.containerId, c.slot, 0, c.how, mc.player);
      this.pause = c.ticksAfter;
      if (this.clicks.isEmpty()) this.merged++;
   }

   private void finish(AbstractContainerScreen<?> screen) {
      Config c = Config.get();
      Chat.mod("§aFinished combining books!");
      if (c.closeAfter) screen.onClose();
      if (c.disableAfter) this.setEnabled(false);
   }

   /** Lines up the clicks for the first two books that match. False when none do. */
   private boolean plan(Minecraft mc) {
      Map<String, Slot> books = new HashMap<>();
      for (Slot slot : this.anvil.slots) {
         String book = slot.container == mc.player.getInventory() ? mergeable(slot.getItem()) : null;
         Slot twin = book == null ? null : books.put(book, slot);
         if (twin == null) continue;
         Config c = Config.get();
         this.clicks.add(new Click(twin.index, ContainerInput.QUICK_MOVE, c.clickDelay));
         this.clicks.add(new Click(slot.index, ContainerInput.QUICK_MOVE, c.resultDelay));
         this.clicks.add(new Click(MERGE, ContainerInput.PICKUP, c.resultDelay));
         this.clicks.add(new Click(MERGE, ContainerInput.PICKUP, c.resultDelay));
         return true;
      }
      return false;
   }

   /** What a book has to share with another to merge, or null for other items, mixed books and finished levels (5 and 10). */
   private static String mergeable(ItemStack item) {
      if (!item.is(Items.ENCHANTED_BOOK)) return null;
      CompoundTag enchants = ItemData.tag(item).getCompoundOrEmpty("enchantments");
      if (enchants.size() != 1) return null;
      String name = enchants.keySet().iterator().next();
      int level = enchants.getIntOr(name, 0);
      return level > 0 && level != 5 && level != 10 ? name + " " + level : null;
   }

   public static final class Config {
      private static Config instance;
      public int clickDelay = 4;
      public int resultDelay = 10;
      public boolean disableAfter = true;
      public boolean closeAfter = false;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("bookcombine", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("bookcombine", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Auto Book Combine", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Slider("Click delay", 1, 20, 1, () -> c.clickDelay, v -> c.clickDelay = (int)Math.round(v), v -> Math.round(v) + " ticks"));
         this.rows.add(new Slider("Result delay", 2, 40, 1, () -> c.resultDelay, v -> c.resultDelay = (int)Math.round(v), v -> Math.round(v) + " ticks"));
         this.rows.add(new Toggle("Turn off when done", () -> c.disableAfter, v -> c.disableAfter = v));
         this.rows.add(new Toggle("Close the Anvil when done", () -> c.closeAfter, v -> c.closeAfter = v));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
