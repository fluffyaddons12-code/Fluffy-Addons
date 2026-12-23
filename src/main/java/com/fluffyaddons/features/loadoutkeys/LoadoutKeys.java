package com.fluffyaddons.features.loadoutkeys;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

/** Loadout Keys: in the Loadouts menu, a key equips a loadout of the open page. One key press is one click. */
public final class LoadoutKeys extends Feature {
   public static final LoadoutKeys INSTANCE = new LoadoutKeys();
   /** Where the menu keeps the twelve loadouts of a page, in order. */
   private static final int[] SLOTS = {14, 15, 16, 23, 24, 25, 32, 33, 34, 41, 42, 43};
   private static final String[] OPTION = new String[SLOTS.length];
   private static final int[] DEFAULT = {
      InputConstants.KEY_1, InputConstants.KEY_2, InputConstants.KEY_3, InputConstants.KEY_4, InputConstants.KEY_5, InputConstants.KEY_6,
      InputConstants.KEY_7, InputConstants.KEY_8, InputConstants.KEY_9, InputConstants.KEY_0, InputConstants.KEY_MINUS, InputConstants.KEY_EQUALS
   };
   /** A held key repeats faster than the menu answers. */
   private static final long PAUSE_MS = 250L;
   /** Closes the menu after this many ticks if the server didn't answer. The click was sent first, so it still counts. */
   private static final int CLOSE_TICKS = 10;
   private long lastClick;
   /** Slot whose loadout was just picked, or -1 when no menu has to close. */
   private int picked = -1;
   private int waited;

   static {
      for (int i = 0; i < OPTION.length; i++) {
         OPTION[i] = "key" + (i + 1);
      }
   }

   private LoadoutKeys() {
      super("loadoutkeys", "Loadout Keys", "In the Loadouts menu, press a number key to equip that loadout", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⚙";
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.toggle("close", "Close the menu after picking", true);
         s.header("Keys (in the Loadouts menu)");
         for (int i = 0; i < SLOTS.length; i++) {
            int at = i;
            s.keyCode("Loadout " + (i + 1), () -> keyOf(at), k -> bind(at, k));
         }
      });
   }

   private static int keyOf(int i) {
      return Opts.i(INSTANCE.id, OPTION[i], DEFAULT[i]);
   }

   /** Gives loadout i a key. If another loadout had it, that one gets the old key of loadout i. */
   private static void bind(int i, int key) {
      int old = keyOf(i);
      int other = key < 0 ? -1 : indexOf(key);
      if (other >= 0 && other != i) {
         Opts.set(INSTANCE.id, OPTION[other], old);
      }
      Opts.set(INSTANCE.id, OPTION[i], key);
   }

   private static int indexOf(int key) {
      for (int i = 0; i < SLOTS.length; i++) {
         if (keyOf(i) == key) return i;
      }
      return -1;
   }

   @Override
   public void init() {
      ContainerHooks.KEYS.add((screen, e) -> this.isEnabled() && Skyblock.inSkyblock() && this.key(screen, e.key()));
      Guard.endTick(mc -> {
         if (this.picked >= 0) this.closeWhenPicked(mc);
      });
   }

   /** The server answers a pick by giving the item back without its "Left-click to equip" line. */
   private void closeWhenPicked(Minecraft mc) {
      if (mc.player == null || !(mc.gui.screen() instanceof AbstractContainerScreen<?> screen) || !isLoadouts(screen.getTitle().getString())) {
         this.picked = -1;
         return;
      }
      var menu = screen.getMenu();
      ItemStack item = menu.slots.size() > this.picked ? menu.getSlot(this.picked).getItem() : ItemStack.EMPTY;
      boolean answered = menu.getCarried().isEmpty() && !item.isEmpty() && !canEquip(item);
      if (answered || ++this.waited >= CLOSE_TICKS) {
         this.picked = -1;
         mc.player.closeContainer();
      }
   }

   private boolean key(AbstractContainerScreen<?> screen, int key) {
      if (key < 0 || !isLoadouts(screen.getTitle().getString())) return false;
      int i = indexOf(key);
      Minecraft mc = Minecraft.getInstance();
      if (i < 0 || mc.gameMode == null || mc.player == null || screen.getMenu().slots.size() <= SLOTS[i]) return false;
      // From here the key is ours, so the game doesn't also swap the hovered slot with the hotbar.
      long now = System.currentTimeMillis();
      if (this.picked < 0 && now - this.lastClick >= PAUSE_MS && screen.getMenu().getCarried().isEmpty() && canEquip(screen.getMenu().getSlot(SLOTS[i]).getItem())) {
         this.lastClick = now;
         mc.gameMode.handleContainerInput(screen.getMenu().containerId, SLOTS[i], 0, ContainerInput.PICKUP, mc.player);
         if (Opts.b(this.id, "close", true)) {
            this.picked = SLOTS[i];
            this.waited = 0;
         }
      }
      return true;
   }

   /** "Loadouts", or "(1/3) Loadouts" with more than one page. */
   private static boolean isLoadouts(String title) {
      return title.equals("Loadouts") || title.startsWith("(") && title.endsWith(") Loadouts");
   }

   /** Empty, locked and already worn loadouts don't have this line. */
   private static boolean canEquip(ItemStack stack) {
      for (String line : ItemData.lore(stack)) {
         if (line.contains("Left-click to equip")) return true;
      }
      return false;
   }
}
