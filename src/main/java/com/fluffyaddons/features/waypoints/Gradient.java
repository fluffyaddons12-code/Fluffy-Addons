package com.fluffyaddons.features.waypoints;

/** Colours between two others, going the short way around the colour wheel. */
record Gradient(float[] from, float[] to) {
   static Gradient of(int from, int to) {
      return new Gradient(hsl(from), hsl(to));
   }

   int at(int i, int count) {
      float t = count < 2 ? 0 : i / (float)(count - 1);
      float turn = this.to[0] - this.from[0];
      turn -= 360 * Math.round(turn / 360);
      float hue = this.from[0] + turn * t;
      return rgb((hue + 360) % 360, this.from[1] + (this.to[1] - this.from[1]) * t, this.from[2] + (this.to[2] - this.from[2]) * t);
   }

   /** Hue 0-360, saturation and lightness 0-1. */
   private static float[] hsl(int rgb) {
      float r = (rgb >> 16 & 255) / 255F;
      float g = (rgb >> 8 & 255) / 255F;
      float b = (rgb & 255) / 255F;
      float high = Math.max(r, Math.max(g, b));
      float low = Math.min(r, Math.min(g, b));
      float range = high - low;
      float light = (high + low) / 2;
      if (range == 0) {
         return new float[]{0, 0, light};
      }
      float hue = high == r ? (g - b) / range : high == g ? 2 + (b - r) / range : 4 + (r - g) / range;
      return new float[]{(hue * 60 + 360) % 360, range / (light > 0.5F ? 2 - high - low : high + low), light};
   }

   private static int rgb(float hue, float saturation, float light) {
      float strength = saturation * Math.min(light, 1 - light);
      int out = 0;
      for (int shift : new int[]{0, 8, 4}) {
         float k = (shift + hue / 30) % 12;
         float v = light - strength * Math.max(-1, Math.min(Math.min(k - 3, 9 - k), 1));
         out = out << 8 | Math.clamp(Math.round(v * 255), 0, 255);
      }
      return out;
   }
}
