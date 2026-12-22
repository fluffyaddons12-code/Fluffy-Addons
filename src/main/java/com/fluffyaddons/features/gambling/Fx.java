package com.fluffyaddons.features.gambling;

import com.fluffyaddons.features.gambling.FxBatch.Shape;
import java.util.Random;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

/** Colours, easing, particles and giant text shared by the gambling animations. */
final class Fx {
   static final int[] GOLD = {0xFFF2D04A, 0xFFFFE680, 0xFFFFF4C0, 0xFFFFB52E};
   static final int WHITE = 0xFFFFFFFF, BLACK = 0xFF000000;

   private Fx() {
   }

   static int withAlpha(int argb, float a) {
      return (int) ((argb >>> 24) * Mth.clamp(a, 0F, 1F)) << 24 | (argb & 0xFFFFFF);
   }

   static int mix(int a, int b, float t) {
      t = Mth.clamp(t, 0F, 1F);
      int r = (int) Mth.lerp(t, a >> 16 & 255, b >> 16 & 255), g = (int) Mth.lerp(t, a >> 8 & 255, b >> 8 & 255), bl = (int) Mth.lerp(t, a & 255, b & 255);
      return (a & 0xFF000000) | r << 16 | g << 8 | bl;
   }

   /** 0 to 1 over len milliseconds, starting at from. */
   static float at(long t, long from, float len) {
      return Mth.clamp((t - from) / len, 0F, 1F);
   }

   static float outCubic(float x) {
      float y = 1 - Mth.clamp(x, 0F, 1F);
      return 1 - y * y * y;
   }

   static float outBack(float x) {
      float y = Mth.clamp(x, 0F, 1F) - 1;
      return 1 + 2.70158F * y * y * y + 1.70158F * y * y;
   }

   static float smooth(float x) {
      x = Mth.clamp(x, 0F, 1F);
      return x * x * (3 - 2 * x);
   }

   // ---------------------------------------------------------------- lights

   /** Two layers of rays turning against each other. */
   static void rays(FxBatch b, float cx, float cy, float len, int count, int color, long t, float alpha) {
      if (len < 1 || alpha <= 0.01F) return;
      int pale = mix(color, WHITE, 0.65F);
      for (int i = 0; i < count; i++) {
         float wave = 0.75F + 0.25F * Mth.sin(t / 240F + i * 1.7F);
         b.ray(cx, cy, len * wave, len * 0.17F, t / 3000F + i * Mth.TWO_PI / count, withAlpha(color, 0.6F * alpha));
         b.ray(cx, cy, len * 0.68F * (1.75F - wave), len * 0.09F, 0.2F - t / 1900F + i * Mth.TWO_PI / count, withAlpha(pale, 0.42F * alpha));
      }
   }

   /** A shockwave: grows to radius r over len milliseconds and fades away. */
   static void wave(FxBatch b, float cx, float cy, float r, long t, float len, int color) {
      if (t < 0 || t >= len) return;
      float k = t / len, d = 2 * r * outCubic(k) / 0.9F;
      b.light(Shape.RING, cx, cy, d, d, 0, withAlpha(color, (1 - k) * (1 - k)));
   }

   /** The hit of light when something bursts: a spiky star and a long lens flare. */
   static void impact(FxBatch b, float cx, float cy, float size, long t, int color) {
      if (t < 0 || t >= 520) return;
      float k = t / 520F, a = (1 - k) * (1 - k), s = size * (0.7F + 0.8F * outCubic(k));
      b.light(Shape.BURST, cx, cy, s, s, k * 0.25F, withAlpha(mix(color, WHITE, 0.45F), a));
      b.light(Shape.BURST, cx, cy, s * 0.7F, s * 0.7F, 2 - k * 0.3F, withAlpha(WHITE, a * 0.8F));
      b.light(Shape.FLARE, cx, cy, size * (2.6F - 0.9F * k), size * 0.16F * (1 - k), 0, withAlpha(mix(color, WHITE, 0.35F), a));
   }

   // ---------------------------------------------------------------- particles, all worked out from the time alone

   /** Comets thrown out of the middle, slowing down and falling. {angle, speed, colour, life, size, start} */
   static float[][] makeSparks(Random rnd, int count, java.util.function.IntSupplier color, long spread) {
      float[][] out = new float[count][];
      for (int i = 0; i < count; i++) {
         float speed = 0.35F + rnd.nextFloat() * 1.35F;
         out[i] = new float[]{rnd.nextFloat() * Mth.TWO_PI, speed, color.getAsInt() & 0xFFFFFF, 500 + rnd.nextInt(1000), 1.6F + rnd.nextFloat() * 2F,
            rnd.nextInt((int) Math.max(1, spread))};
      }
      return out;
   }

   static void sparks(FxBatch b, float[][] sparks, float cx, float cy, float big, long t) {
      if (t < 0 || t > 1600) return;
      for (float[] p : sparks) {
         float life = t - p[5];
         if (life < 0 || life > p[3]) continue;
         float sec = life / 1000F, slow = (float) Math.exp(-sec * 3.2F), reach = big * 0.5F * p[1];
         float cos = Mth.cos(p[0]), sin = Mth.sin(p[0]);
         float x = cx + cos * reach * (1 - slow), y = cy + sin * reach * (1 - slow) + 0.3F * big * sec * sec;
         float vx = cos * reach * 3.2F * slow, vy = sin * reach * 3.2F * slow + 0.6F * big * sec;
         float a = 1 - life / p[3];
         int c = BLACK | (int) p[2];
         float len = p[4] * 2 + (float) Math.sqrt(vx * vx + vy * vy) * 0.075F;
         b.comet(x, y, len, p[4] * 1.8F, (float) Mth.atan2(vy, vx), withAlpha(c, a));
         b.light(Shape.SPARK, x, y, p[4] * 3.4F, p[4] * 3.4F, 0, withAlpha(mix(c, WHITE, 0.5F), a));
      }
   }

   /** Comets pulled into the middle. {angle, distance, colour, life, size, start} */
   static float[][] makeInward(Random rnd, int count, java.util.function.IntSupplier color, long from, long to) {
      float[][] out = new float[count][];
      for (int i = 0; i < count; i++) {
         out[i] = new float[]{rnd.nextFloat() * Mth.TWO_PI, 0.55F + rnd.nextFloat() * 0.6F, color.getAsInt() & 0xFFFFFF, 340 + rnd.nextInt(220),
            1.4F + rnd.nextFloat() * 1.4F, from + rnd.nextInt((int) (to - from))};
      }
      return out;
   }

   static void inward(FxBatch b, float[][] parts, float cx, float cy, float big, long t) {
      for (float[] p : parts) {
         float k = (t - p[5]) / p[3];
         if (k < 0 || k > 1) continue;
         // Swirls in: the angle turns while the distance shrinks.
         float ang = p[0] + k * k * 1.3F, r = big * 0.5F * p[1] * (1 - k * k);
         float x = cx + Mth.cos(ang) * r, y = cy + Mth.sin(ang) * r;
         float a = Math.min(1, k * 4);
         b.comet(x, y, big * (0.03F + 0.1F * k), p[4] * 1.8F, ang + Mth.PI + 0.45F * k, withAlpha(BLACK | (int) p[2], a));
      }
   }

   /** Paper falling from the top. {x, speed, colour, turn, size, start, flip} */
   static float[][] makeConfetti(Random rnd, int count, java.util.function.IntSupplier color) {
      float[][] out = new float[count][];
      for (int i = 0; i < count; i++) {
         out[i] = new float[]{rnd.nextFloat(), 0.2F + rnd.nextFloat() * 0.3F, color.getAsInt() & 0xFFFFFF, rnd.nextFloat() * Mth.TWO_PI, 3 + rnd.nextFloat() * 4,
            rnd.nextInt(1500), 2 + rnd.nextFloat() * 5};
      }
      return out;
   }

   static void confetti(FxBatch b, float[][] parts, int w, int h, long t, float alpha) {
      for (float[] p : parts) {
         float life = (t - p[5]) / 1000F;
         if (life < 0) continue;
         float y = -10 + life * h * p[1];
         if (y > h + 10) continue;
         float x = p[0] * w + Mth.sin(life * 2.4F + p[3]) * w * 0.03F, flip = Mth.cos(life * p[6] + p[3]);
         int c = BLACK | (int) p[2];
         b.solid(Shape.SOLID, x, y, Math.max(0.2F, Math.abs(flip)) * p[4], p[4] * 0.55F, p[3] + life * 2F,
            withAlpha(flip > 0 ? mix(c, WHITE, 0.15F) : mix(c, BLACK, 0.35F), alpha));
      }
   }

   /** Glowing dust drifting up. {x, speed, colour, height, size, sway} */
   static float[][] makeEmbers(Random rnd, int count, java.util.function.IntSupplier color) {
      float[][] out = new float[count][];
      for (int i = 0; i < count; i++) {
         out[i] = new float[]{rnd.nextFloat(), 0.08F + rnd.nextFloat() * 0.14F, color.getAsInt() & 0xFFFFFF, rnd.nextFloat(), 3 + rnd.nextFloat() * 5, rnd.nextFloat() * Mth.TWO_PI};
      }
      return out;
   }

   static void embers(FxBatch b, float[][] parts, int w, int h, long t, float alpha) {
      float sec = t / 1000F, a = alpha * Math.min(1, sec * 2);
      if (a <= 0.01F) return;
      for (float[] p : parts) {
         float y = h * 1.1F - ((sec * p[1] + p[3]) % 1.2F) * h, x = p[0] * w + Mth.sin(sec * 1.7F + p[5]) * w * 0.02F;
         b.light(Shape.SPARK, x, y, p[4], p[4], 0, withAlpha(BLACK | (int) p[2], a * (0.6F + 0.4F * Mth.sin(sec * 9 + p[5] * 3))));
      }
   }

   /** Twinkles around the drop. {angle, distance, colour, life, size, start} */
   static float[][] makeStars(Random rnd, int count, int color) {
      float[][] out = new float[count][];
      for (int i = 0; i < count; i++) {
         out[i] = new float[]{rnd.nextFloat() * Mth.TWO_PI, 0.55F + rnd.nextFloat() * 0.95F, (rnd.nextBoolean() ? WHITE : color) & 0xFFFFFF, 600 + rnd.nextInt(700),
            0.25F + rnd.nextFloat() * 0.35F, rnd.nextInt(1300)};
      }
      return out;
   }

   static void stars(FxBatch b, float[][] parts, float cx, float cy, float r, long t, float alpha) {
      for (float[] p : parts) {
         if (t < p[5]) continue;
         float life = (t - p[5]) % (p[3] + 350);
         if (life > p[3]) continue;
         float tw = Mth.sin(life / p[3] * Mth.PI), ang = p[0] + t / 4000F, s = r * p[4] * (0.4F + 0.6F * tw);
         b.light(Shape.STAR, cx + Mth.cos(ang) * r * p[1], cy + Mth.sin(ang) * r * p[1] * 0.8F, s, s, life / 2500F, withAlpha(BLACK | (int) p[2], tw * alpha));
      }
   }

   /** Coins thrown up like a fountain, raining back down. {side, up, start, turn, size, flip} */
   static float[][] makeCoins(Random rnd, int count) {
      float[][] out = new float[count][];
      for (int i = 0; i < count; i++) {
         out[i] = new float[]{(rnd.nextFloat() * 2 - 1) * 0.55F, 0.75F + rnd.nextFloat() * 0.6F, rnd.nextInt(700), rnd.nextFloat() * Mth.TWO_PI, 0.8F + rnd.nextFloat() * 0.7F,
            6 + rnd.nextFloat() * 8};
      }
      return out;
   }

   static void coins(FxBatch b, float[][] parts, float cx, float cy, int w, int h, long t) {
      if (t > 3400) return;
      for (float[] p : parts) {
         float sec = (t - p[2]) / 1000F;
         if (sec < 0) continue;
         float y = cy - sec * h * p[1] + 0.75F * h * sec * sec;
         if (y > h + 12) continue;
         float size = h * 0.034F * p[4], flip = Mth.cos(sec * p[5] + p[3]);
         b.solid(Shape.COIN, cx + p[0] * w * sec, y, size * Math.max(0.14F, Math.abs(flip)), size, 0, flip > 0 ? WHITE : 0xFFD8B070);
      }
   }

   // ---------------------------------------------------------------- giant text

   /** Text split into bold letters for {@link #giant}. */
   static String[] letters(String plain) {
      String[] l = new String[plain.length()];
      for (int i = 0; i < l.length; i++) l[i] = "§l" + plain.charAt(i);
      return l;
   }

   /** The size giant text ends up at: the wanted one, or smaller so it fits the screen. */
   static float fit(Font font, String[] letters, float size, int w) {
      int full = 0;
      for (String l : letters) full += font.width(l);
      return Math.min(size, w * 0.9F / Math.max(1, full));
   }

   /** A name in giant letters that slam in one by one, then ripple with a shine running over them. b is null for no glow. */
   static void giant(GuiGraphicsExtractor g, FxBatch b, Font font, String[] letters, float cx, float y, float size, int color, boolean rainbow, long t, float out) {
      if (t < 0 || letters.length == 0) return;
      int full = 0;
      for (String l : letters) full += font.width(l);
      float leave = 1 - out, spread = 1 + leave * 0.25F, left = -full * size / 2F;
      if (b != null) {
         // Soft light behind the whole name, with a flare running along it as the letters land.
         float k = at(t, 0, 260) * out;
         b.begin(g);
         b.light(Shape.GLOW, cx, y + 4 * size, full * size * 1.35F, 34 * size, 0, withAlpha(color, 0.5F * k));
         float run = at(t, 0, letters.length * 32 + 160);
         if (run < 1) b.light(Shape.FLARE, cx + left + full * size * run, y + 4 * size, 90 * size, 9 * size, 0, withAlpha(mix(color, WHITE, 0.6F), 1 - run * run));
         b.end(g);
      }
      float sweep = ((t + 17250) % 1800) / 1800F * (letters.length + 6) - 3, pen = 0;
      long now = System.currentTimeMillis();
      for (int i = 0; i < letters.length; i++) {
         float cw = font.width(letters[i]), k = at(t, i * 32L, 230);
         if (k <= 0) break;
         float a = Math.min(1, k * 1.8F) * out;
         if (a >= 0.03F && !letters[i].equals("§l ")) {
            float wave = k >= 1 ? Mth.sin(t / 260F + i * 0.55F) * size * 0.6F : 0;
            float scale = size * (1 + (1 - k) * 1.1F) * spread;
            int col = rainbow ? BLACK | Mth.hsvToRgb(((now % 2400) / 2400F + i * 0.05F) % 1F, 0.55F, 1F) : color;
            col = mix(col, WHITE, Math.max(0, 1 - Math.abs(i - sweep) / 2.2F) * 0.65F + (1 - k) * 0.6F);
            int edge = withAlpha(mix(color, BLACK, 0.78F), a * 0.85F);
            g.pose().pushMatrix();
            g.pose().translate(cx + (left + (pen + cw / 2F) * size) * spread, y - (1 - outBack(k)) * size * 9 + wave - leave * size * 4);
            g.pose().scale(scale, scale);
            int lx = (int) (-cw / 2);
            g.text(font, letters[i], lx - 1, 0, edge, false);
            g.text(font, letters[i], lx + 1, 0, edge, false);
            g.text(font, letters[i], lx, -1, edge, false);
            g.text(font, letters[i], lx, 1, edge, false);
            g.text(font, letters[i], lx, 0, withAlpha(col, a), false);
            g.pose().popMatrix();
         }
         pen += cw;
      }
   }

   /** One centred line at a size. */
   static void line(GuiGraphicsExtractor g, Font font, String s, float cx, float y, float size, int color, float a) {
      if (a < 0.03F) return;
      g.pose().pushMatrix();
      g.pose().translate(cx, y);
      g.pose().scale(size, size);
      g.text(font, s, -font.width(s) / 2, 0, withAlpha(color, a), true);
      g.pose().popMatrix();
   }

   /** Like {@link #line}, with a dark edge so it reads on top of bright light. */
   static void outlined(GuiGraphicsExtractor g, Font font, String s, float cx, float y, float size, int color, float a) {
      if (a < 0.03F) return;
      int x = -font.width(s) / 2, edge = withAlpha(mix(color, BLACK, 0.8F), a * 0.85F);
      g.pose().pushMatrix();
      g.pose().translate(cx, y);
      g.pose().scale(size, size);
      g.text(font, s, x - 1, 0, edge, false);
      g.text(font, s, x + 1, 0, edge, false);
      g.text(font, s, x, -1, edge, false);
      g.text(font, s, x, 1, edge, false);
      g.text(font, s, x, 0, withAlpha(color, a), false);
      g.pose().popMatrix();
   }
}
