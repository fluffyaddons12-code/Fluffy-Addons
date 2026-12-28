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
      HandMotion.update(mc.player, s, dt);
      float yaw = 0.0F;
      float pitch = 0.0F;
      if (mc.player != null) {
         yaw = mc.player.getYRot();
         pitch = mc.player.getXRot();
      }

      double yaw01 = (yaw / 360.0 % 1.0 + 1.0) % 1.0;
      double pitch01 = (pitch + 90.0) / 180.0;

      try {
         DynamicTexture tex = ((OverlayTextureAccessor)mc.gameRenderer.overlayTexture()).galaxyhand$getTexture();
         NativeImage img = tex.getPixels();
         if (img == null) {
            return;
         }

         writeRow(img, 0, s, HandMotion.time, HandMotion.yaw, HandMotion.pitch, HandMotion.wave, HandMotion.strength, HandMotion.before);
         GalaxySettings[] others = GalaxySync.slotSettings();
         for (int i = 0; i < GalaxySync.ROWS.length; i++) {
            GalaxySettings o = others[i];
            if (o != null) {
               slotPhase[i] = (slotPhase[i] + dt * o.vaporSpeed) % 600.0;
               writeRow(img, GalaxySync.ROWS[i], o, slotPhase[i], yaw01, pitch01, 1.0, 0.0, HandMotion.look(o));
            }
         }
         tex.upload();
      } catch (Throwable var14) {
      }
   }

   /** Writes one set of galaxy settings into texels 0..14 of a row of the overlay texture. */
   private static void writeRow(NativeImage img, int y, GalaxySettings s, double phase, double yaw01, double pitch01,
      double wave, double strength, int before) {
      write(img, 0, y, HandMotion.look(s) / 511.0, s.brightness / 3.0);
      double time = phase / 600.0 * 65535.0;
      write(img, 1, y, Math.floor(time) / 65535.0, s.vaporOpacity);
      write(img, 2, y, s.galaxyOpacity, yaw01);
      writeRaw(img, 3, y, u16(pitch01), MARKER);
      write(img, 4, y, s.starDensity / 0.5, vaporAngle01(s));
      write(img, 5, y, s.outline ? 1.0 : 0.0, s.backgroundMode == 0 ? 1.0 : 0.0);
      write(img, 6, y, s.twinkleBrightness, s.twinkle ? 1.0 : 0.0);
      write(img, 7, y, s.starDrift / 15.0, s.bodyOutline ? 1.0 : 0.0);
      write(img, 8, y, s.outlineBrightness / 2.0, s.effects ? 1.0 : 0.0);
      img.setPixel(9, y, 0xFF000000 | Palette.rgb(s.color1));
      img.setPixel(10, y, 0xFF000000 | Palette.rgb(s.color2));
      img.setPixel(11, y, 0xFF000000 | Palette.rgb(s.color3));
      write(img, 12, y, s.patternSize / 4.0, time - Math.floor(time));
      write(img, 13, y, s.glow / 3.0, wave);
      write(img, 14, y, strength / 2.0, before / 511.0);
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
