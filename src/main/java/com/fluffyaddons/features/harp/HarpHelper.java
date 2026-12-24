package com.fluffyaddons.features.harp;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Melody's Harp: notes are wool falling down seven columns towards a row of buttons, and a button turns into a quartz
 * block when its note is due. This only marks the slots; the player does the clicking.
 */
public final class HarpHelper extends Feature {
   public static final HarpHelper INSTANCE = new HarpHelper();
   /** The buttons, the fifth row of the menu. */
   private static final int FIRST_BUTTON = 37, LAST_BUTTON = 43;
   private static final int CLICK = 0xFF33FF33, NEXT = 0xFFFFDD33, LATER = 0x90FFAA33;
   private final Map<Item, Boolean> wool = new IdentityHashMap<>();
   private Screen lastScreen;
   private boolean harp;

   private HarpHelper() {
      super("harphelper", "Harp Helper", "Highlights the next notes in Melody's Harp; you do the clicking", Category.HELPERS, false);
   }

   @Override
   public String icon() {
      return "♫";
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("later", "Show the note after next", true)
         .toggle("middle", "Click buttons without picking them up", true));
   }

   private boolean inHarp(AbstractContainerScreen<?> screen) {
      if (!this.isEnabled()) return false;
      if (screen != this.lastScreen) {
         this.lastScreen = screen;
         this.harp = Skyblock.strip(PlainText.of(screen.getTitle())).startsWith("Harp - ");
      }
      return this.harp;
   }

   private boolean isWool(ItemStack st) {
      return !st.isEmpty() && this.wool.computeIfAbsent(st.getItem(), i -> BuiltInRegistries.ITEM.getKey(i).getPath().endsWith("_wool"));
   }

   private static boolean button(Slot slot) {
      return slot.index >= FIRST_BUTTON && slot.index <= LAST_BUTTON && slot.container != Minecraft.getInstance().player.getInventory();
   }

   @Override
   public void init() {
      ContainerHooks.SLOT_POST.add(this::draw);
      // A middle click keeps the button off the cursor while the server answers, so a fast next note still registers.
      ContainerHooks.CLICKS.add((screen, e) -> {
         if (!this.inHarp(screen) || e.button() != 1 || !Opts.b("harphelper", "middle", true)) return false;
         Slot h = ContainerHooks.hovered(screen);
         Minecraft mc = Minecraft.getInstance();
         if (h == null || !button(h) || mc.gameMode == null) return false;
         mc.gameMode.handleContainerInput(screen.getMenu().containerId, h.index, 2, ContainerInput.CLONE, mc.player);
         return true;
      });
   }

   private void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, Slot slot) {
      if (!this.inHarp(screen) || !button(slot)) return;
      var menu = screen.getMenu();
      if (slot.getItem().is(Items.QUARTZ_BLOCK)) {
         g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x8033FF33);
         outline(g, slot.x - 1, slot.y - 1, 18, CLICK);
      } else if (this.isWool(menu.getSlot(slot.index - 9).getItem())) {
         outline(g, slot.x - 1, slot.y - 1, 18, NEXT);
         outline(g, slot.x, slot.y, 16, NEXT);
      } else if (this.isWool(menu.getSlot(slot.index - 18).getItem()) && Opts.b("harphelper", "later", true)) {
         outline(g, slot.x, slot.y, 16, LATER);
      }
   }

   private static void outline(GuiGraphicsExtractor g, int x, int y, int size, int c) {
      g.fill(x, y, x + size, y + 1, c);
      g.fill(x, y + size - 1, x + size, y + size, c);
      g.fill(x, y + 1, x + 1, y + size - 1, c);
      g.fill(x + size - 1, y + 1, x + size, y + size - 1, c);
   }
}
