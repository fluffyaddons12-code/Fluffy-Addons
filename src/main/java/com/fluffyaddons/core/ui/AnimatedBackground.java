package com.fluffyaddons.core.ui;

import com.fluffyaddons.features.galaxyhand.GalaxySettings;
import com.fluffyaddons.features.galaxyhand.HandPreview;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Animated backdrop for Fluffy-Addons screens: Hand Customization's galaxy with randomly picked colors, star drift and
 * vapor direction. A new look is rolled each time the menu is opened.
 */
public final class AnimatedBackground {
   private static GalaxySettings look;

   private AnimatedBackground() {
   }

   /** Picks a new random look. Called when the menu is opened fresh (not when moving between Fluffy screens). */
   public static void reroll() {
      GalaxySettings s = new GalaxySettings();
      ThreadLocalRandom r = ThreadLocalRandom.current();
      s.style = r.nextInt(GalaxySettings.STYLE_NAMES.length);
      s.vaporDirection = r.nextInt(8);
      s.starDrift = r.nextInt(8);
      s.starDensity = 0.08F + r.nextFloat() * 0.2F;
      s.twinkle = true;
      s.twinkleBrightness = 0.5F + r.nextFloat() * 0.5F;
      s.vaporOpacity = 0.25F + r.nextFloat() * 0.35F;
      s.vaporSpeed = 0.5F + r.nextFloat();
      s.brightness = 0.8F + r.nextFloat() * 0.5F;
      s.clamp();
      look = s;
   }

   /** Draws the animated galaxy stretched over a rectangle, then a darkening overlay on top. */
   public static void drawIn(GuiGraphicsExtractor g, int x, int y, int w, int h, int overlay) {
      if (look == null) reroll();
      g.fill(x, y, x + w, y + h, 0xFF050A0C);
      if (HandPreview.backdrop(g, look, x, y, w, h)) {
         g.fill(x, y, x + w, y + h, overlay);
      }
   }
}
