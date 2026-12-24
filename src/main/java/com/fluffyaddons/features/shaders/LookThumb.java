package com.fluffyaddons.features.shaders;

import com.fluffyaddons.core.ui.Scenery;
import com.fluffyaddons.core.ui.Thumbs;

/** A small still of each ready-made look, close to what its filters do to the game. */
final class LookThumb {
   private static final int W = 96;
   private static final int H = 54;

   private LookThumb() {
   }

   static Thumbs.Pixels paint(int look) {
      int[] in = Scenery.day(W, H);
      int[] out = new int[in.length];
      for (int y = 0; y < H; y++) {
         for (int x = 0; x < W; x++) {
            int c = look == 7 ? in[y / 3 * 3 * W + x / 3 * 3] : in[y * W + x];
            double r = c >> 16 & 255;
            double g = c >> 8 & 255;
            double b = c & 255;
            double grey = r * 0.3 + g * 0.59 + b * 0.11;
            double edge = Math.hypot((x - W / 2.0) / W * 2, (y - H / 2.0) / H * 2);
            double noise = Math.abs(Math.sin(x * 12.98 + y * 78.23) * 43758.5) % 1 - 0.5;
            switch (look) {
               case 0 -> {
                  r = lift(grey + (r - grey) * 1.55, 1.15);
                  g = lift(grey + (g - grey) * 1.55, 1.15);
                  b = lift(grey + (b - grey) * 1.55, 1.15);
               }
               case 1 -> {
                  double k = grey / 255;
                  r = lift(r * (0.75 + 0.4 * k), 1.2) * dim(edge, 0.45);
                  g = lift(g * 0.95, 1.2) * dim(edge, 0.45);
                  b = lift(b * (1.15 - 0.3 * k) + 10, 1.2) * dim(edge, 0.45);
               }
               case 2 -> {
                  r = r * 1.12 + 26;
                  g = g * 1.02 + 10;
                  b = b * 0.72;
               }
               case 3 -> {
                  r = r * 0.5 * dim(edge, 0.4);
                  g = g * 0.62 * dim(edge, 0.4);
                  b = (b * 0.85 + 18) * dim(edge, 0.4);
               }
               case 4 -> {
                  double glow = Math.max(0, grey - 110) * 0.35;
                  r = grey + (r - grey) * 1.5 + glow + 16;
                  g = grey + (g - grey) * 1.45 + glow;
                  b = grey + (b - grey) * 1.45 + glow + 20;
               }
               case 5 -> {
                  double k = grey + noise * 46;
                  r = (k * 1.07 + 16) * dim(edge, 0.45);
                  g = (k * 0.93 + 6) * dim(edge, 0.45);
                  b = k * 0.68 * dim(edge, 0.45);
               }
               case 6 -> r = g = b = lift(grey, 1.6) * dim(edge, 0.6);
               default -> {
                  double line = y % 3 == 2 ? 0.7 : 1;
                  r = Math.round(r / 42) * 42 * line;
                  g = Math.round(g / 42) * 42 * line;
                  b = Math.round(b / 42) * 42 * line;
               }
            }
            out[y * W + x] = look == 1 && (y < 5 || y >= H - 5) ? 0xFF000000 : Scenery.rgb(r, g, b);
         }
      }
      return new Thumbs.Pixels(out, W, H);
   }

   private static double lift(double v, double contrast) {
      return (v - 128) * contrast + 128;
   }

   private static double dim(double edge, double amount) {
      return 1 - amount * Math.max(0, Math.min(1, edge - 0.35));
   }
}
