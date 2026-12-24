package com.fluffyaddons.features.customsky;

import java.util.stream.IntStream;

/**
 * The clouds of a custom sky, worked out once on the CPU into a picture wrapped around the sphere, so the graphics card
 * only has to look them up. Red = first cloud colour, green = second, blue = dark dust. Colours are added in the shader.
 * The noise is taken from the 3D direction, so there is no seam and nothing pinches at the top.
 */
final class SkyTexture {
   private SkyTexture() {
   }

   /** Pixels as ABGR, width * width / 2 of them. Row 0 looks straight up. */
   static int[] bake(int style, int width, double size, int seed) {
      int height = width / 2;
      int[] out = new int[width * height];
      double f = 2.2 / Math.max(0.25, size);
      IntStream.range(0, height).parallel().forEach(row -> {
         double lat = Math.PI * (0.5 - (row + 0.5) / height);
         double y = Math.sin(lat);
         double flat = Math.cos(lat);
         for (int col = 0; col < width; col++) {
            double lon = (col + 0.5) / width * Math.PI * 2 - Math.PI;
            out[row * width + col] = pixel(style, flat * Math.cos(lon), y, flat * Math.sin(lon), f, seed);
         }
      });
      return out;
   }

   private static int pixel(int style, double x, double y, double z, double f, int seed) {
      // The noise is pushed around by more noise, which turns round blobs into wisps.
      double wx = fbm(x * f + 3.1, y * f, z * f, seed + 11, 3) - 0.5;
      double wy = fbm(x * f, y * f + 7.7, z * f, seed + 23, 3) - 0.5;
      double px = x * f + wx * 2.2;
      double py = y * f + wy * 2.2;
      double pz = z * f - wx * 1.4 + wy;
      double a = fbm(px, py, pz, seed, 5);
      double b = fbm(px * 1.3 + 9.2, py * 1.3, pz * 1.3 + 4.4, seed + 41, 5);
      double dust = fbm(px * 2.4, py * 2.4 + 5.0, pz * 2.4, seed + 67, 4);
      double red;
      double green;
      double blue = step(0.5, 0.75, dust);
      if (style == CustomSky.GALAXY) {
         // A band around the sky with a bright bulge on one side.
         double band = Math.exp(-sq((y + wy * 0.25) / 0.2));
         double bulge = Math.exp(-((x - 1) * (x - 1) + y * y * 5 + z * z) * 1.6);
         red = clamp(band * step(0.3, 0.8, a) * 0.8 + bulge * (0.6 + a * 0.6));
         green = clamp(Math.exp(-sq(y / 0.42)) * step(0.3, 0.75, b));
         blue = step(0.45, 0.65, dust) * Math.exp(-sq((y + wx * 0.2) / 0.07));
      } else if (style == CustomSky.VOID) {
         // Thin threads where the noise crosses the middle.
         red = Math.pow(clamp(1 - Math.abs(a - 0.5) * 9), 3) * step(0.45, 0.7, b);
         green = Math.pow(clamp(1 - Math.abs(b - 0.5) * 11), 3) * step(0.45, 0.7, a);
      } else {
         red = step(0.42, 0.78, a);
         green = step(0.45, 0.8, b);
      }
      int r = (int)(red * 255);
      int g = (int)(green * 255);
      int bl = (int)(blue * 255);
      return 0xFF000000 | bl << 16 | g << 8 | r;
   }

   private static double sq(double v) {
      return v * v;
   }

   private static double clamp(double v) {
      return v < 0 ? 0 : v > 1 ? 1 : v;
   }

   private static double step(double from, double to, double v) {
      double t = clamp((v - from) / (to - from));
      return t * t * (3 - 2 * t);
   }

   private static double fbm(double x, double y, double z, int seed, int octaves) {
      double sum = 0;
      double amp = 0.5;
      double total = 0;
      for (int i = 0; i < octaves; i++) {
         sum += amp * noise(x, y, z, seed + i);
         total += amp;
         amp *= 0.55;
         x *= 2.03;
         y *= 2.03;
         z *= 2.03;
      }
      return sum / total;
   }

   private static double noise(double x, double y, double z, int seed) {
      int ix = (int)Math.floor(x);
      int iy = (int)Math.floor(y);
      int iz = (int)Math.floor(z);
      double fx = x - ix;
      double fy = y - iy;
      double fz = z - iz;
      fx = fx * fx * (3 - 2 * fx);
      fy = fy * fy * (3 - 2 * fy);
      fz = fz * fz * (3 - 2 * fz);
      double low = lerp(fy, lerp(fx, hash(ix, iy, iz, seed), hash(ix + 1, iy, iz, seed)),
         lerp(fx, hash(ix, iy + 1, iz, seed), hash(ix + 1, iy + 1, iz, seed)));
      double high = lerp(fy, lerp(fx, hash(ix, iy, iz + 1, seed), hash(ix + 1, iy, iz + 1, seed)),
         lerp(fx, hash(ix, iy + 1, iz + 1, seed), hash(ix + 1, iy + 1, iz + 1, seed)));
      return lerp(fz, low, high);
   }

   private static double lerp(double t, double a, double b) {
      return a + (b - a) * t;
   }

   private static double hash(int x, int y, int z, int seed) {
      int h = x * 374761393 + y * 668265263 + z * 1274126177 + seed * 1103515245;
      h = (h ^ h >>> 13) * 1274126177;
      return ((h ^ h >>> 16) & 0xFFFF) / 65535.0;
   }
}
