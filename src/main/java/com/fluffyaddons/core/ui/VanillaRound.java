package com.fluffyaddons.core.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Minecraft's own buttons and sliders with rounded, smooth corners while Smooth edges is on (and Corner roundness
 * above 0). The shapes are cached by size, so a screen full of them costs next to nothing.
 */
public final class VanillaRound {
   private VanillaRound() {
   }

   public static boolean on() {
      return Theme.get().smooth && Theme.radius() > 0;
   }

   /** A button or slider track. {@code color} is the white tint vanilla draws with: its alpha fades screens in. */
   public static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean active, boolean hover, int color) {
      int fill = !active ? Theme.sunken() : hover ? Theme.raised() : Theme.cardHover();
      int r = Math.min(Theme.radius(), h / 2);
      Draw.roundFill(g, x, y, w, h, r, fade(fill, color));
      if (hover && active) {
         Draw.roundOutline(g, x, y, w, h, r, fade(Theme.accent(), color));
      }
   }

   /** A slider's knob. */
   public static void knob(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean active, boolean hover, int color) {
      int fill = !active ? Theme.groove() : hover ? Theme.accent() : Theme.mix(Theme.groove(), 0xFFFFFFFF, 0.22F);
      Draw.roundFill(g, x, y, w, h, Math.min(Theme.radius(), w / 2), fade(fill, color));
   }

   private static int fade(int argb, int tint) {
      int a = (argb >>> 24) * (tint >>> 24) / 255;
      return argb & 0xFFFFFF | a << 24;
   }
}
