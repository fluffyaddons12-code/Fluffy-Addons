// Ported from NoammAddons 1.3.7 by Noamm9 (https://github.com/Noamm9/NoammAddons), CC0-1.0.
package com.fluffyaddons.features.itemrarity;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.render.Gui2D;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.Skyblock;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Item Rarity: draws each SkyBlock item's rarity color behind its slot, in containers and on the hotbar. */
public final class ItemRarityFeature extends Feature {
   public static final ItemRarityFeature INSTANCE = new ItemRarityFeature();
   public static final String[] STYLES = {"Filled", "Outline", "Filled Outline", "Circle"};
   public static final String[] COLOR_STYLES = {"Default", "Hypixel"};
   private static final Identifier CIRCLE = FluffyAddons.id("textures/gui/circle.png");

   private ItemRarityFeature() {
      super("itemrarity", "Item Rarity", "Draws each item's rarity color behind its slot", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "◆";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAA00;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new ItemRarityScreen(parent);
   }

   @Override
   public void init() {
      ItemRarityConfig.get();
      ContainerHooks.SLOT_PRE.add((screen, g, slot) -> draw(g, slot.getItem(), slot.x, slot.y));
   }

   /** Called from the hotbar mixin. */
   public static void drawHotbar(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
      if (ItemRarityConfig.get().drawOnHotbar) {
         draw(g, stack, x, y);
      }
   }

   public static void draw(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
      if (!INSTANCE.isEnabled() || stack == null || stack.isEmpty() || !Skyblock.inSkyblock()) {
         return;
      }
      ItemRarity r = ItemRarity.of(stack);
      if (r == ItemRarity.NONE) {
         return;
      }
      ItemRarityConfig c = ItemRarityConfig.get();
      int rgb = c.colorStyle == 1 ? r.hypixelRgb : r.rgb;
      int a = Math.max(0, Math.min(255, Math.round(c.opacity * 2.55F)));
      int color = a << 24 | rgb;
      switch (c.style) {
         case 1 -> Gui2D.border(g, x, y, 16, 16, color);
         case 2 -> {
            g.fill(x, y, x + 16, y + 16, color);
            Gui2D.border(g, x, y, 16, 16, 0xFF000000 | rgb);
         }
         case 3 -> g.blit(RenderPipelines.GUI_TEXTURED, CIRCLE, x, y, 0.0F, 0.0F, 16, 16, 16, 16, color);
         default -> g.fill(x, y, x + 16, y + 16, color);
      }
   }
}
