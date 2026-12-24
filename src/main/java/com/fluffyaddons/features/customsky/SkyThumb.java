package com.fluffyaddons.features.customsky;

import com.fluffyaddons.core.ui.Scenery;
import com.fluffyaddons.core.ui.Thumbs;

/** A small still of each sky style over a night landscape, for the choices in the settings. */
final class SkyThumb {
   private static final int W = 96;
   private static final int H = 56;

   private SkyThumb() {
   }

   static Thumbs.Pixels paint(int style, int first, int second, int back) {
      int[] out = Scenery.land(W, H, true);
      for (int y = 0; y < H; y++) {
         for (int x = 0; x < W; x++) {
            if (out[y * W + x] != 0) {
               continue;
            }
            double lon = (x - W / 2.0) / W * 1.7;
            double lat = 0.05 + (H * 0.62 - y) / H * 1.1;
            out[y * W + x] = sky(style, lon, lat, first, second, back, x, y);
         }
      }
      return new Thumbs.Pixels(out, W, H);
   }

   private static int sky(int style, double lon, double lat, int first, int second, int back, int px, int py) {
      double cx = Math.cos(lat);
      int c = back;
      int texel = SkyTexture.pixel(style, cx * Math.cos(lon), Math.sin(lat) - (style == CustomSky.GALAXY ? 0.38 - lon * 0.35 : 0), cx * Math.sin(lon), 2.2, 7);
      double r = (texel & 255) / 255.0;
      double g = (texel >> 8 & 255) / 255.0;
      double dust = (texel >> 16 & 255) / 255.0;
      if (style == CustomSky.GRADIENT) {
         c = Scenery.mix(first, back, lat / 0.75);
      } else if (style == CustomSky.AURORA) {
         for (int i = 0; i < 3; i++) {
            double base = 0.2 + 0.13 * i + 0.08 * Math.sin(lon * (4 + i) + i * 2);
            double up = lat - base;
            double curtain = up < 0 ? Math.exp(up * 45) : Math.exp(-up * 7);
            double rays = 0.5 + 0.5 * Math.sin(lon * 60 + 9 * Math.sin(lon * 11 + i));
            c = Scenery.add(c, Scenery.mix(first, second, up * 4), curtain * (0.3 + 0.6 * rays) * 0.8);
         }
      } else {
         double strength = style == CustomSky.VOID ? 1.9 : style == CustomSky.BLACK_HOLE ? 0.5 : style == CustomSky.STARRY ? 0.4 : 1.1;
         c = Scenery.add(c, first, r * strength * 0.85);
         c = Scenery.add(c, second, g * strength * 0.7);
         c = Scenery.scale(c, 1 - dust * 0.4);
      }
      double amount = style == CustomSky.STARRY ? 0.05 : style == CustomSky.VOID || style == CustomSky.GRADIENT ? 0.004 : 0.018;
      double star = Math.abs(Math.sin(px * 127.1 + py * 311.7) * 43758.5453) % 1;
      if (star < amount) {
         c = Scenery.add(c, 0xFFFFFFFF, 0.35 + star / amount * 0.65);
      }
      if (style == CustomSky.BLACK_HOLE) {
         double dx = lon;
         double dy = lat - 0.36;
         double far = Math.sqrt(dx * dx + dy * dy) / 0.2;
         double disc = Math.sqrt(dx * dx * 0.22 + Math.pow(dy + dx * 0.18, 2) * 9) / 0.2;
         double ring = Math.exp(-Math.pow((far - 1.12) * 6, 2)) + Math.exp(-Math.pow((disc - 1.0) * 2.6, 2)) * 0.8;
         if (far < 1 && !(disc < 1.5 && dy + dx * 0.18 < 0)) {
            c = 0xFF000000;
            ring *= 0.3;
         }
         c = Scenery.add(c, Scenery.mix(0xFFFFE9C8, first, far - 0.7), ring);
      }
      return c;
   }
}
