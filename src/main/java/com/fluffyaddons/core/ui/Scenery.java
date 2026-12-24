package com.fluffyaddons.core.ui;

/** A small blocky landscape painted in code, as the example view behind weather, sky, filter and crosshair choices. */
public final class Scenery {
   public static final int SKY = 0;
   public static final int HILL = 1;
   public static final int TREE = 2;
   public static final int GROUND = 3;
   public static final int WATER = 4;
   public static final int TRUNK = 5;
   private static final int[] DAY = {0, 0x5E8F4E, 0x3C7A34, 0x64A548, 0x4B78C8, 0x5B4026};
   private static final int[] NIGHT = {0, 0x232B40, 0x182033, 0x1F2C34, 0x232F58, 0x1B1822};

   private Scenery() {
   }

   private static double hash(int x, int y) {
      int h = x * 374761393 + y * 668265263;
      h = (h ^ h >>> 13) * 1274126177;
      return ((h ^ h >>> 16) & 0xFFFF) / 65535.0;
   }

   /** What stands at each pixel, one of the numbers above. */
   public static int[] shapes(int w, int h) {
      int[] out = new int[w * h];
      double u = w / 64.0;
      int[] hill = new int[w];
      int[] tree = new int[w];
      int land = Math.round(h * 0.68F);
      for (int x = 0; x < w; x++) {
         int step = (int)(x / (2 * u));
         hill[x] = (int)(h * (0.56 - 0.11 * Math.sin(step * 0.23 + 0.6) - 0.05 * Math.sin(step * 0.61 + 2)));
         tree[x] = h;
      }
      // Trees: blocks of leaves on a trunk, left and right of the middle.
      double[][] trees = {{3, 0.34, 7}, {12, 0.46, 5}, {49, 0.45, 5}, {58, 0.36, 7}};
      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            int kind = y >= land ? GROUND : y >= hill[x] ? HILL : SKY;
            double bx = x / u;
            double by = (double)y / h;
            if (kind == GROUND && by < 0.8 && bx > 25 && bx < 42) {
               kind = WATER;
            }
            for (double[] t : trees) {
               double dx = Math.abs(bx - t[0]);
               double top = t[1];
               double leaves = 0.036 * t[2];
               if (dx <= t[2] / 2 && by >= top + (dx > t[2] / 2 - 1.2 ? 0.07 : 0) && by < top + leaves) {
                  kind = TREE;
               } else if (dx <= 0.9 && by >= top + leaves && by < 0.74) {
                  kind = TRUNK;
               }
            }
            out[y * w + x] = kind;
         }
      }
      return out;
   }

   /** The landscape without its sky (left clear) by day or night, with a little grain so it reads as blocks. */
   public static int[] land(int w, int h, boolean night) {
      int[] kind = shapes(w, h);
      int[] out = new int[w * h];
      int block = Math.max(1, w / 64);
      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            int k = kind[y * w + x];
            if (k == SKY) {
               continue;
            }
            double grain = 0.9 + 0.2 * hash(x / block, y / block);
            if (k == GROUND) {
               grain *= 0.82 + 0.35 * y / h;
            }
            out[y * w + x] = scale(0xFF000000 | (night ? NIGHT : DAY)[k], grain);
         }
      }
      return out;
   }

   /** The whole view on a clear day. */
   public static int[] day(int w, int h) {
      int[] out = land(w, h, false);
      for (int y = 0; y < h; y++) {
         int sky = mix(0xFF6FA6F2, 0xFFC4DCFA, Math.min(1, y / (h * 0.6)));
         for (int x = 0; x < w; x++) {
            if (out[y * w + x] == 0) {
               out[y * w + x] = sky;
            }
         }
      }
      return out;
   }

   public static int scale(int argb, double k) {
      return rgb((argb >> 16 & 255) * k, (argb >> 8 & 255) * k, (argb & 255) * k);
   }

   public static int mix(int a, int b, double t) {
      t = Math.max(0, Math.min(1, t));
      return rgb((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t, (a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t,
         (a & 255) + ((b & 255) - (a & 255)) * t);
   }

   public static int add(int a, int b, double t) {
      return rgb((a >> 16 & 255) + (b >> 16 & 255) * t, (a >> 8 & 255) + (b >> 8 & 255) * t, (a & 255) + (b & 255) * t);
   }

   public static int rgb(double r, double g, double b) {
      return 0xFF000000 | part(r) << 16 | part(g) << 8 | part(b);
   }

   private static int part(double v) {
      return v < 0 ? 0 : v > 255 ? 255 : (int)v;
   }
}
