package com.fluffyaddons.features.mogslayers;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.features.gambling.FxTextures;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Everything Mogblock draws over the game. Each picture is one small textured quad and the number of flying things is
 * capped, so even mog mode is cheap; with nothing going on, draw() returns at once.
 */
final class MogFx {
   private static final int CAN = 0, CHIP = 1, HIT = 2, WORD = 3;
   private static final Identifier[] TEX = {tex("can"), tex("chip"), tex("hitmarker")};
   private static final int[] TW = {26, 16, 15};
   private static final int[] TH = {44, 16, 15};
   private static final Identifier GLASSES = tex("glasses");
   private static final Identifier BOLT = tex("bolt");
   private static final String[] WORDS = {"MOGGED", "GET MOGGED", "REKT", "360 NO SCOPE", "WOW", "+100 AURA", "SIGMA", "MLG PRO", "MOG", "EZ", "TOO SLAY", "OH BABY"};
   private static final int MAX_CRAZY = 70, MAX_LIGHT = 20;

   private static final class Bit {
      int kind, color;
      float x, y, vx, vy, rot, spin, scale, age, life, gravity;
      String text;
   }

   private final List<Bit> bits = new ArrayList<>();
   private final Random rnd = new Random();
   private long last;
   private long hitAt;
   private long popupAt;
   private String popup = "";
   private int popupColor;
   private float spawnDue;
   private long boltBeat = -1;
   private float boltX;
   private String over = "", overSub = "";
   private int overStage;
   private long overAt;

   private static Identifier tex(String name) {
      return FluffyAddons.id("textures/mogslayers/" + name + ".png");
   }

   /** A stage's colour, moving over time: toxic green, then blue to purple, red to gold, and the whole rainbow. */
   static int hue(int stage, float offset) {
      float t = (System.currentTimeMillis() % 1500L) / 1500F + offset;
      if (stage != 1 && stage != 2 && stage != 3) return Color.HSBtoRGB(t, 0.85F, 1F) & 0xFFFFFF;
      float wave = 0.5F + 0.5F * (float) Math.sin(t * Math.PI * 2);
      float h = stage == 1 ? 0.24F + 0.14F * wave : stage == 2 ? 0.52F + 0.28F * wave : 0.97F + 0.16F * wave;
      return Color.HSBtoRGB(h, 0.85F, 1F) & 0xFFFFFF;
   }

   private static int hue(int stage, float offset, float alpha) {
      return alpha(alpha) | hue(stage, offset);
   }

   void clear() {
      this.bits.clear();
      this.popup = "";
      this.hitAt = this.popupAt = this.overAt = 0L;
   }

   void popup(String text, int color) {
      this.popup = text;
      this.popupColor = color;
      this.popupAt = System.currentTimeMillis();
   }

   /** A new stage: its own title takes over from whatever was up. */
   void stage() {
      this.popupAt = this.overAt = 0L;
      this.boltBeat = -1;
   }

   /** Shown for a moment when mog mode ends. */
   void result(String title, String line, int stage) {
      this.over = title;
      this.overSub = line;
      this.overStage = stage;
      this.overAt = System.currentTimeMillis();
      this.popupAt = 0L;
   }

   /** Hitmarker on the crosshair, more of them and flying cans the fuller the meter is. gain = the aura earned, or null. */
   void kill(String gain, float fill, boolean crazy, int w, int h) {
      this.hitAt = System.currentTimeMillis();
      int cans = (crazy ? 1 : 0) + Math.round(fill * (crazy ? 4 : 1));
      for (int i = 0; i < cans; i++) this.toss(i % 3 == 2 ? CHIP : CAN, w, h, crazy);
      for (int i = 0; i < (crazy ? 1 + Math.round(fill * 4) : 1); i++) this.hitmarker(w, h, crazy);
      Bit b = gain == null ? null : this.add(WORD, crazy);
      if (b == null) return;
      b.text = gain;
      b.color = 0x7CFF5A;
      b.x = w / 2F + 26 + this.rnd.nextInt(20);
      b.y = h / 2F - 6 + this.rnd.nextInt(20);
      b.vy = -28;
      b.scale = 1.1F;
      b.life = 0.9F;
   }

   /** A shower for big moments: a boss dying, the timer restarting. */
   void burst(boolean crazy, int w, int h) {
      for (int i = 0; i < (crazy ? 16 : 5); i++) this.toss(i % 3 == 0 ? CHIP : CAN, w, h, crazy);
   }

   private String word() {
      String s = WORDS[this.rnd.nextInt(WORDS.length)];
      return s.endsWith("AURA") && !Aura.on() ? "MOGGED" : s;
   }

   private Bit add(int kind, boolean crazy) {
      if (this.bits.size() >= (crazy ? MAX_CRAZY : MAX_LIGHT)) return null;
      Bit b = new Bit();
      b.kind = kind;
      this.bits.add(b);
      return b;
   }

   /** Thrown up from a bottom corner. */
   private void toss(int kind, int w, int h, boolean crazy) {
      Bit b = this.add(kind, crazy);
      if (b == null) return;
      boolean left = this.rnd.nextBoolean();
      b.x = left ? -10 : w + 10;
      b.y = h * (0.7F + this.rnd.nextFloat() * 0.3F);
      b.vx = (left ? 1 : -1) * w * (0.08F + this.rnd.nextFloat() * 0.22F);
      b.vy = -h * (0.7F + this.rnd.nextFloat() * 0.5F);
      b.gravity = h * 1.3F;
      b.spin = (this.rnd.nextFloat() - 0.5F) * 720;
      b.scale = kind == CAN ? 0.7F + this.rnd.nextFloat() * 0.5F : 1.2F + this.rnd.nextFloat();
      b.life = 3;
   }

   private void rain(int kind, int w, int h, boolean crazy) {
      Bit b = this.add(kind, crazy);
      if (b == null) return;
      b.x = this.sideX(w);
      b.y = -30;
      b.vy = h * (0.35F + this.rnd.nextFloat() * 0.4F);
      b.spin = (this.rnd.nextFloat() - 0.5F) * 500;
      b.rot = this.rnd.nextInt(360);
      b.scale = kind == CAN ? 0.6F + this.rnd.nextFloat() * 0.8F : 1 + this.rnd.nextFloat() * 1.2F;
      b.life = 4;
   }

   private void word(int w, int h, boolean crazy) {
      Bit b = this.add(WORD, crazy);
      if (b == null) return;
      b.text = this.word();
      b.color = Color.HSBtoRGB(this.rnd.nextFloat(), 0.8F, 1F) & 0xFFFFFF;
      b.x = this.sideX(w);
      b.y = h * (0.15F + this.rnd.nextFloat() * 0.7F);
      b.vy = -14;
      b.rot = this.rnd.nextInt(41) - 20;
      b.scale = 1.2F + this.rnd.nextFloat() * 1.3F;
      b.life = 0.9F;
   }

   private void hitmarker(int w, int h, boolean crazy) {
      Bit b = this.add(HIT, crazy);
      if (b == null) return;
      b.x = this.sideX(w);
      b.y = h * (0.1F + this.rnd.nextFloat() * 0.8F);
      b.scale = 1 + this.rnd.nextFloat();
      b.life = 0.3F;
   }

   /** Anywhere across the screen but the middle, so nothing sits on the crosshair or the mob you're fighting. */
   private float sideX(int w) {
      float x = this.rnd.nextFloat() * 0.36F * w;
      return this.rnd.nextBoolean() ? x : w - x;
   }

   /**
    * @param fill meter 0-1; stage: of mog mode, 0 = off; age: ms since the stage began; left: of its time, 0-1; bpm: speed of the song playing
    */
   void draw(GuiGraphicsExtractor g, Font f, int w, int h, float fill, int stage, long age, float left, long beatStart, float bpm, boolean crazy, boolean flashes, float intensity) {
      long now = System.currentTimeMillis();
      float dt = Math.min(0.05F, (now - this.last) / 1000F);
      this.last = now;
      boolean mog = stage > 0;
      boolean hit = now - this.hitAt < 250L;
      boolean pop = now - this.popupAt < 1400L;
      boolean over = !mog && now - this.overAt < 3500L;
      if (!mog && fill < 0.35F && this.bits.isEmpty() && !hit && !pop && !over) return;
      float beats = (now - beatStart) / 60000F * bpm;
      long beat = (long) Math.floor(beats);
      float pulse = (float) Math.exp(-(beats - beat) * 4);
      if (mog) {
         this.backdrop(g, f, w, h, stage, beat, beats - beat, pulse, age, crazy, flashes, intensity);
         // Every stage throws more around.
         this.spawnDue += dt * (crazy ? 8 + stage * 7 : 3 + stage);
         while (this.spawnDue >= 1) {
            this.spawnDue--;
            int r = this.rnd.nextInt(10);
            if (r < 4) this.rain(CAN, w, h, crazy);
            else if (r < 5) this.rain(CHIP, w, h, crazy);
            else if (r < 7) this.word(w, h, crazy);
            else this.hitmarker(w, h, crazy);
         }
      } else if (fill >= 0.35F) {
         // The edges light up more and more as the meter fills, in the colour of what's coming.
         float a = (fill - 0.35F) / 0.65F * 0.55F * (0.75F + 0.25F * (float) Math.sin(now / 220.0)) * intensity;
         FxTextures.draw(g, FxTextures.VIGNETTE, FxTextures.VIG_SIZE, FxTextures.VIG_SIZE, 0, 0, w, h, hue(1, 0, a));
      }
      this.bits(g, f, h, dt);
      if (hit) {
         float t = (now - this.hitAt) / 250F;
         float s = 1.6F - 0.5F * Math.min(1, t * 3);
         sprite(g, TEX[HIT], 15, 15, w / 2F, h / 2F, s, 0, alpha(1 - t * t) | (mog ? hue(stage, 0) : 0xFFFFFF));
      }
      if (mog) this.stars(g, f, w, h, stage, pulse, age, left);
      if (pop) {
         float t = (now - this.popupAt) / 1400F;
         float s = 2.4F + 1.8F * (float) Math.exp(-t * 14);
         big(g, f, this.popup, w / 2F, over ? h * 0.24F + 46 : h * 0.33F, s, alpha(Math.min(1, (1 - t) * 4)), this.popupColor, 1);
      }
      if (over) {
         float t = (now - this.overAt) / 3500F;
         int a = alpha(Math.min(1, (1 - t) * 5));
         float slam = (float) Math.exp(-t * 30);
         big(g, f, this.over, w / 2F, h * 0.24F, 2.6F + 2 * slam, a, hue(this.overStage, 0), 1);
         big(g, f, this.overSub, w / 2F, h * 0.24F + 22, 1.5F, a, 0xFFFFFF, 0);
      }
   }

   private void backdrop(GuiGraphicsExtractor g, Font f, int w, int h, int stage, long beat, float phase, float pulse, long age, boolean crazy, boolean flashes, float k) {
      if (crazy && stage >= 2) {
         // Slow turning light rays that start well away from the crosshair.
         float turn = (System.currentTimeMillis() % 24000L) / 24000F * 360;
         float len = (float) Math.hypot(w, h) / 2;
         int rays = 6 + stage * 2;
         for (int i = 0; i < rays; i++) {
            g.pose().pushMatrix();
            g.pose().translate(w / 2F, h / 2F);
            g.pose().rotate((float) Math.toRadians(turn + i * 360F / rays));
            FxTextures.draw(g, FxTextures.RAY, FxTextures.RAY_W, FxTextures.RAY_H, 55, -26, len, 52, hue(stage, i / (float) rays, (0.12F + 0.04F * stage + 0.16F * pulse) * k));
            g.pose().popMatrix();
         }
      }
      if (crazy && stage >= 3) {
         int every = stage == Mogslayers.STAGES ? 2 : 4;
         if (beat % every == 0 && beat != this.boltBeat) {
            this.boltBeat = beat;
            this.boltX = this.sideX(w);
         }
         if (beat == this.boltBeat && phase < 0.6F) {
            g.pose().pushMatrix();
            g.pose().translate(this.boltX, 0);
            g.pose().scale(h / 64F * 0.7F, h / 64F);
            g.blit(RenderPipelines.GUI_TEXTURED, BOLT, -12, 0, 0F, 0F, 24, 64, 24, 64, 24, 64, alpha((1 - phase / 0.6F) * k) | 0xFFFFFF);
            g.pose().popMatrix();
         }
      }
      FxTextures.draw(g, FxTextures.VIGNETTE, FxTextures.VIG_SIZE, FxTextures.VIG_SIZE, 0, 0, w, h, hue(stage, 0, (0.4F + 0.05F * stage + 0.4F * pulse) * k));
      if (flashes) {
         // One bright frame on every new stage, then a faint colour every second beat (under 2 a second).
         if (age < 220L) g.fill(0, 0, w, h, alpha((1 - age / 220F) * 0.85F * k) | 0xFFFFFF);
         else if (stage >= 2 && beat % 2 == 0) g.fill(0, 0, w, h, hue(stage, 0.5F, 0.05F * stage * pulse * k));
      }
      int bar = Math.round(h * 0.06F * (stage > 1 ? 1 : Math.min(1, age / 250F)));
      if (crazy) this.bars(g, w, h, bar, stage, beat, phase, k);
      g.fill(0, 0, w, bar, 0xE8000000);
      g.fill(0, h - bar, w, h, 0xE8000000);
      if (bar > 7) this.tape(g, f, w, h, bar, stage);
   }

   /** Sound bars standing on the black strips, tallest on the beat. They only look like the song. */
   private void bars(GuiGraphicsExtractor g, int w, int h, int bar, int stage, long beat, float phase, float k) {
      int n = 32;
      float bw = w / (float) n, tall = h * (0.03F + 0.02F * stage);
      float drop = (float) Math.exp(-phase * 3);
      for (int i = 0; i < n; i++) {
         // Another height for every bar on every beat, lower towards the middle of the screen.
         int noise = (int) ((i * 73856093L ^ beat * 19349663L) >>> 3 & 255);
         float side = Math.abs(i - n / 2F + 0.5F) / (n / 2F);
         int up = Math.round(tall * (0.15F + 0.85F * noise / 255F * drop) * (0.35F + 0.65F * side));
         int x0 = Math.round(i * bw) + 1, x1 = Math.round((i + 1) * bw) - 1;
         int c = hue(stage, i / (float) n, 0.75F * k);
         g.fill(x0, bar, x1, bar + up, c);
         g.fill(x0, h - bar - up, x1, h - bar, c);
      }
   }

   private int tapeStage = -1;
   private boolean tapeAura;
   private String tape = "";

   /** Words running along the black strips, one way above and the other below. */
   private void tape(GuiGraphicsExtractor g, Font f, int w, int h, int bar, int stage) {
      boolean aura = Aura.on();
      if (stage != this.tapeStage || aura != this.tapeAura) {
         this.tapeStage = stage;
         this.tapeAura = aura;
         this.tape = Mogslayers.STAGE[stage] + "  +  " + (aura ? "x" + (stage + 1) + " AURA  +  " : "") + "GET MOGGED  +  ";
      }
      float s = Math.min(1.5F, bar / 11F);
      float one = Fonts.width(f, this.tape) * s;
      if (one < 20) return;
      float move = System.currentTimeMillis() % 100000L / 1000F * (30 + 20 * stage) % one;
      int c = hue(stage, 0, 1);
      for (int side = 0; side < 2; side++) {
         float y = side == 0 ? bar / 2F : h - bar / 2F;
         for (float x = side == 0 ? -move : move - one; x < w; x += one) {
            g.pose().pushMatrix();
            g.pose().translate(x, y - 4 * s);
            g.pose().scale(s, s);
            Fonts.text(g, f, this.tape, 0, 0, c, false);
            g.pose().popMatrix();
         }
      }
   }

   private void bits(GuiGraphicsExtractor g, Font f, int h, float dt) {
      for (int i = this.bits.size() - 1; i >= 0; i--) {
         Bit b = this.bits.get(i);
         b.age += dt;
         b.vy += b.gravity * dt;
         b.x += b.vx * dt;
         b.y += b.vy * dt;
         b.rot += b.spin * dt;
         if (b.age >= b.life || b.y > h + 40 && b.vy > 0) {
            this.bits.set(i, this.bits.getLast());
            this.bits.removeLast();
            continue;
         }
         float a = Math.min(1, (b.life - b.age) / Math.min(0.3F, b.life));
         if (b.kind == WORD) {
            g.pose().pushMatrix();
            g.pose().translate(b.x, b.y);
            g.pose().rotate((float) Math.toRadians(b.rot));
            g.pose().scale(b.scale, b.scale);
            Fonts.text(g, f, b.text, -Fonts.width(f, b.text) / 2, -4, alpha(a) | b.color, true);
            g.pose().popMatrix();
         } else {
            sprite(g, TEX[b.kind], TW[b.kind], TH[b.kind], b.x, b.y, b.scale, b.rot, alpha(a) | 0xFFFFFF);
         }
      }
   }

   /** The stage's title with its time under it, and your own face on both sides with the sunglasses dropping onto it. */
   private void stars(GuiGraphicsExtractor g, Font f, int w, int h, int stage, float pulse, long age, float left) {
      // Slams in big, then makes room for the fight.
      float in = Math.min(1, age / 350F);
      float calm = Math.clamp((age - 1200F) / 400F, 0F, 1F);
      float y = h * (0.24F - 0.09F * calm);
      big(g, f, Mogslayers.STAGE[stage], w / 2F, y, (4.4F - 2.2F * calm + 0.4F * pulse) * (2.5F - 1.5F * in), alpha(in), hue(stage, 0), 1.5F + pulse);
      if (calm > 0) {
         int half = Math.round(w * 0.11F * Math.clamp(left, 0F, 1F)), by = Math.round(y + 14);
         g.fill(w / 2 - half - 1, by - 1, w / 2 + half + 1, by + 3, alpha(0.6F * calm));
         g.fill(w / 2 - half, by, w / 2 + half, by + 2, hue(stage, 0, calm));
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) return;
      // The faces only come in once, a little bigger each stage. Each new stage spins them round.
      float slide = stage > 1 ? 1 : in;
      float size = Math.min(w, h) / 6F * (0.9F + 0.12F * stage);
      float drop = stage > 1 ? 1 : Math.clamp((age - 300F) / 900F, 0F, 1F);
      float spin = stage > 1 && age < 500L ? 360 * (1 - age / 500F) * (1 - age / 500F) : 0;
      for (int side = -1; side <= 1; side += 2) {
         g.pose().pushMatrix();
         g.pose().translate(w / 2F + side * w * (0.37F + 0.3F * (1 - slide)), h * 0.56F - pulse * 5);
         g.pose().rotate((float) Math.toRadians(side * (4 + pulse * (3 + 2 * stage) + spin)));
         g.pose().scale(size / 32, size / 32);
         g.fill(-18, -18, 18, 18, hue(stage, side * 0.25F, 1));
         PlayerFaceExtractor.extractRenderState(g, mc.player.getSkin(), -16, -16, 32);
         g.pose().translate(0, -3 - (1 - drop) * 60);
         g.pose().scale(1.1F, 1.1F);
         g.blit(RenderPipelines.GUI_TEXTURED, GLASSES, -16, -3, 0F, 0F, 32, 9, 32, 9, 32, 9, 0xFFFFFFFF);
         g.pose().popMatrix();
      }
   }

   /** Big centred text with red and cyan copies beside it, like a broken screen. */
   private static void big(GuiGraphicsExtractor g, Font f, String s, float x, float y, float scale, int alpha, int rgb, float split) {
      if ((alpha >>> 24) < 8) return;
      int tw = Fonts.width(f, s);
      scale = Math.min(scale, g.guiWidth() * 0.9F / Math.max(1, tw));
      g.pose().pushMatrix();
      g.pose().translate(x, y);
      g.pose().scale(scale, scale);
      g.pose().translate(-tw / 2F, -4);
      int faint = (alpha >>> 25) << 24;
      g.pose().translate(-split, 0);
      Fonts.text(g, f, s, 0, 0, faint | 0xFF2040, false);
      g.pose().translate(split * 2, 0);
      Fonts.text(g, f, s, 0, 0, faint | 0x20E0FF, false);
      g.pose().translate(-split, 0);
      Fonts.text(g, f, s, 0, 0, alpha & 0xFF000000 | rgb & 0xFFFFFF, true);
      g.pose().popMatrix();
   }

   private static int alpha(float a) {
      return (int) (Math.max(0, Math.min(1, a)) * 255) << 24;
   }

   private static void sprite(GuiGraphicsExtractor g, Identifier id, int tw, int th, float x, float y, float scale, float rot, int color) {
      if ((color >>> 24) < 4) return;
      g.pose().pushMatrix();
      g.pose().translate(x, y);
      if (rot != 0) g.pose().rotate((float) Math.toRadians(rot));
      g.pose().scale(scale, scale);
      g.pose().translate(-tw / 2F, -th / 2F);
      g.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0F, 0F, tw, th, tw, th, tw, th, color);
      g.pose().popMatrix();
   }

   /** The can beside the meter: a dark can that fills up from the bottom. Drawn at half size (13 x 22). */
   static void can(GuiGraphicsExtractor g, int x, int y, float fill) {
      int full = Math.round(44 * Math.max(0, Math.min(1, fill)));
      g.pose().pushMatrix();
      g.pose().translate(x, y);
      g.pose().scale(0.5F, 0.5F);
      if (full < 44) g.blit(RenderPipelines.GUI_TEXTURED, TEX[CAN], 0, 0, 0F, 0F, 26, 44 - full, 26, 44 - full, 26, 44, 0xFF454550);
      if (full > 0) g.blit(RenderPipelines.GUI_TEXTURED, TEX[CAN], 0, 44 - full, 0F, 44F - full, 26, full, 26, full, 26, 44, 0xFFFFFFFF);
      g.pose().popMatrix();
   }
}
