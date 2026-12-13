// Ported from NoammAddons 1.3.7 by Noamm9 (https://github.com/Noamm9/NoammAddons), CC0-1.0.
package com.fluffyaddons.features.darkmode;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Dark Mode: a black tint over the world, and optionally the HUD. */
public final class DarkMode extends Feature {
   public static final DarkMode INSTANCE = new DarkMode();

   private DarkMode() {
      super("darkmode", "Dark Mode", "Darkens the screen with an adjustable tint", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "☾";
   }

   @Override
   public int iconColor() {
      return 0xFFAAAAAA;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new DarkModeScreen(parent);
   }

   @Override
   public void init() {
      DarkModeConfig.get();
   }

   /** Draws the tint; {@code afterHud} is true for the call after the HUD has been drawn. */
   public static void draw(GuiGraphicsExtractor g, boolean afterHud) {
      if (!INSTANCE.isEnabled()) {
         return;
      }
      DarkModeConfig c = DarkModeConfig.get();
      if (c.tintHud != afterHud) {
         return;
      }
      var w = Minecraft.getInstance().getWindow();
      int a = Math.max(0, Math.min(255, Math.round(c.opacity * 2.55F)));
      g.fill(0, 0, w.getGuiScaledWidth(), w.getGuiScaledHeight(), a << 24);
   }
}
