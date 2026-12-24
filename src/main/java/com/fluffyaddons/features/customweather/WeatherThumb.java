package com.fluffyaddons.features.customweather;

import com.fluffyaddons.core.ui.Scenery;
import com.fluffyaddons.core.ui.Thumbs;
import java.util.Random;

/** A small still of each weather over a landscape, for the choices in the settings. */
final class WeatherThumb {
   private static final int W = 96;
   private static final int H = 54;

   private WeatherThumb() {
   }

   static Thumbs.Pixels paint(int type) {
      int[] kind = Scenery.shapes(W, H);
      int[] px = Scenery.day(W, H);
      boolean snow = type == CustomWeather.SNOW || type == CustomWeather.BLIZZARD;
      double dark = switch (type) {
         case CustomWeather.STORM -> 0.42;
         case CustomWeather.RAIN -> 0.62;
         case CustomWeather.CLOUDY -> 0.84;
         case CustomWeather.ASH -> 0.6;
         default -> 1;
      };
      int cloud = type == CustomWeather.ASH ? 0xFF6A5550 : snow ? 0xFFC9CCDC : 0xFFA9B0C2;
      boolean grey = type >= CustomWeather.CLOUDY && type <= CustomWeather.FOG || type == CustomWeather.ASH;
      for (int i = 0; i < px.length; i++) {
         int k = kind[i];
         int x = i % W;
         int y = i / W;
         int c = px[i];
         if (k == Scenery.SKY && grey) {
            c = Scenery.scale(cloud, 0.93 + 0.12 * Math.sin(x * 0.13 + Math.sin(y * 0.5) * 2) * Math.sin(y * 0.4 + x * 0.05));
         } else if (snow && k != Scenery.TRUNK && k != Scenery.WATER) {
            boolean top = i >= W && kind[i - W] == Scenery.SKY || k == Scenery.GROUND || k == Scenery.HILL;
            c = Scenery.mix(c, 0xFFF0F2FA, top ? 0.85 : 0.45);
         } else if (type == CustomWeather.PETALS && k == Scenery.TREE) {
            c = Scenery.mix(c, 0xFFF6A8CC, 0.85);
         } else if (type == CustomWeather.LEAVES && k == Scenery.TREE) {
            c = Scenery.mix(c, 0xFFD77A2B, 0.8);
         }
         c = Scenery.scale(c, dark);
         double fog = type == CustomWeather.FOG ? 0.72 : type == CustomWeather.BLIZZARD ? 0.55 : type == CustomWeather.ASH ? 0.2 : 0;
         if (fog > 0) {
            c = Scenery.mix(c, type == CustomWeather.ASH ? 0xFF5A4A46 : 0xFFCFD3DE, k == Scenery.GROUND ? fog * (1.3 - 0.9 * y / H) : fog);
         }
         px[i] = c;
      }
      Random random = new Random(type * 31L + 5);
      int n = switch (type) {
         case CustomWeather.RAIN -> 70;
         case CustomWeather.STORM -> 100;
         case CustomWeather.SNOW -> 60;
         case CustomWeather.BLIZZARD -> 170;
         case CustomWeather.PETALS, CustomWeather.LEAVES, CustomWeather.ASH -> 34;
         default -> 0;
      };
      int color = switch (type) {
         case CustomWeather.RAIN, CustomWeather.STORM -> 0xFFA9C8FF;
         case CustomWeather.PETALS -> 0xFFFFB9DA;
         case CustomWeather.LEAVES -> 0xFFE58A34;
         case CustomWeather.ASH -> 0xFF2C2524;
         default -> 0xFFFFFFFF;
      };
      boolean wet = type == CustomWeather.RAIN || type == CustomWeather.STORM;
      for (int d = 0; d < n; d++) {
         int x = random.nextInt(W);
         int y = random.nextInt(H);
         int length = wet ? 4 + random.nextInt(3) : 1;
         for (int l = 0; l < length; l++) {
            int at = (y + l) * W + x - l / 3;
            if (y + l < H && at >= 0 && at < px.length) {
               px[at] = Scenery.mix(px[at], color, wet ? 0.5 : 0.95);
            }
         }
      }
      if (type == CustomWeather.STORM) {
         int x = 46;
         for (int y = 0; y < 27; y++) {
            x += y % 5 == 4 ? -4 : 1;
            px[y * W + x] = 0xFFFFFFFF;
            px[y * W + x + 1] = 0xFFFFF3B0;
         }
      }
      return new Thumbs.Pixels(px, W, H);
   }
}
