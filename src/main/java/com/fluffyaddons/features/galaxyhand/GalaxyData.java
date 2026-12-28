package com.fluffyaddons.features.galaxyhand;

import com.fluffyaddons.mixin.galaxyhand.OverlayTextureAccessor;
import com.fluffyaddons.core.ui.Palette;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;

public final class GalaxyData {
   private static long lastNanos = -1L;
   private static final double[] slotPhase = new double[GalaxySync.ROWS.length];
   private static final int MARKER = 43981;
   private static boolean openMenu;

   private GalaxyData() {
   }

   public static double vaporAngle01(GalaxySettings s) {
      return s.vaporDirection >= 8 ? 1.0 : s.vaporDirection / 8.0;
   }

   public static void requestOpenMenu() {
      openMenu = true;
   }

   public static void update() {
      Minecraft mc = Minecraft.getInstance();
      GalaxySettings s = GalaxySettings.get();
      if (openMenu && mc.gui.screen() == null) {
         openMenu = false;
         mc.gui.setScreen(new GalaxyScreen(null));
      }

      HandPreview.render();
      if (!GalaxyHandFeature.INSTANCE.isEnabled() && !GalaxySync.anyOthers()) {
         return;
      }

      long now = System.nanoTime();
      double dt = lastNanos < 0L ? 0.0 : Math.min(0.25, (now - lastNanos) / 1.0E9);
      lastNanos = now;
      if (mc.player != null) {
         HandMotion.look(mc.player);
      }
      HandMotion.HAND.update(mc.player, s, dt);
      GalaxySettings items = s.forItems();
      if (items != s) {
         HandMotion.ITEM.update(mc.player, items, dt);
      }

      try {
         DynamicTexture tex = ((OverlayTextureAccessor)mc.gameRenderer.overlayTexture()).galaxyhand$getTexture();
         NativeImage img = tex.getPixels();
         if (img == null) {
            return;
         }

         writeOwn(img, 0, s, HandMotion.HAND);
         if (items != s) {
            writeOwn(img, 1, items, HandMotion.ITEM);
         }
         GalaxySettings[] others = GalaxySync.slotSettings();
         for (int i = 0; i < GalaxySync.ROWS.length; i++) {
            GalaxySettings o = others[i];
            if (o != null) {
               slotPhase[i] = (slotPhase[i] + dt * o.vaporSpeed) % 600.0;
               writeRow(img, GalaxySync.ROWS[i], o, slotPhase[i], 1.0, 0.0, HandMotion.look(o));
            }
         }
         tex.upload();
      } catch (Throwable var14) {
      }
   }

   /** Your hand (0) or your held items (1): rows 0 and 8, and what doesn't fit there in row 9. */
   private static void writeOwn(NativeImage img, int which, GalaxySettings s, HandMotion m) {
      writeRow(img, which * 8, s, m.time, m.wave, m.strength, m.before);
      img.setPixel(which, 9, 0xFF000000 | m.beforeOptions);
   }

   /** Writes one set of galaxy settings into a row of the overlay texture. */
   private static void writeRow(NativeImage img, int y, GalaxySettings s, double phase, double wave, double strength, int before) {
      write(img, 0, y, HandMotion.look(s) / 511.0, s.brightness / 3.0);
      double time = phase / 600.0 * 65535.0;
      write(img, 1, y, Math.floor(time) / 65535.0, s.vaporOpacity);
      write(img, 2, y, s.galaxyOpacity, HandMotion.yaw);
      writeRaw(img, 3, y, u16(HandMotion.pitch), MARKER);
      write(img, 4, y, s.starDensity / 0.5, vaporAngle01(s));
      writeRaw(img, 5, y, s.outline ? 65535 : 0, (s.backgroundMode == 0 ? 1 : 0) + 2 * Math.round(s.outlineWidth * 16));
      write(img, 6, y, s.twinkleBrightness, s.twinkle ? 1.0 : 0.0);
      write(img, 7, y, s.starDrift / 15.0, s.bodyOutline ? 1.0 : 0.0);
      write(img, 8, y, s.outlineBrightness / 2.0, s.effects ? 1.0 : 0.0);
      img.setPixel(9, y, 0xFF000000 | Palette.rgb(s.color1));
      img.setPixel(10, y, 0xFF000000 | Palette.rgb(s.color2));
      img.setPixel(11, y, 0xFF000000 | Palette.rgb(s.color3));
      write(img, 12, y, s.patternSize / 4.0, time - Math.floor(time));
      write(img, 13, y, s.light() / 3.0, wave);
      write(img, 14, y, strength / 2.0, before / 511.0);
      img.setPixel(15, y, 0xFF000000 | s.packedOptions());
   }

   private static int u16(double v) {
      return (int)Math.round(Math.max(0.0, Math.min(1.0, v)) * 65535.0);
   }

   private static void write(NativeImage img, int x, int y, double a, double b) {
      writeRaw(img, x, y, u16(a), u16(b));
   }

   private static void writeRaw(NativeImage img, int x, int y, int a, int b) {
      int r = a >> 8 & 0xFF;
      int g = a & 0xFF;
      int bl = b >> 8 & 0xFF;
      int al = b & 0xFF;
      img.setPixel(x, y, al << 24 | r << 16 | g << 8 | bl);
   }
}
