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

   private static Identifier tex(String name) {
      return FluffyAddons.id("textures/mogslayers/" + name + ".png");
   }

   static int rainbow(float offset, float alpha) {
      float hue = (System.currentTimeMillis() % 1500L) / 1500F + offset;
      return (int) (alpha * 255) << 24 | Color.HSBtoRGB(hue, 0.85F, 1F) & 0xFFFFFF;
   }

   void clear() {
      this.bits.clear();
      this.popup = "";
      this.hitAt = this.popupAt = 0L;
   }

   void popup(String text, int color) {
      this.popup = text;
      this.popupColor = color;
      this.popupAt = System.currentTimeMillis();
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
    * @param fill meter 0-1; mog: mog mode is on; mogAge: ms since it began; bpm: speed of the song playing
    */
   void draw(GuiGraphicsExtractor g, Font f, int w, int h, float fill, boolean mog, long mogAge, long beatStart, float bpm, boolean crazy, boolean flashes, float intensity) {
      long now = System.currentTimeMillis();
      float dt = Math.min(0.05F, (now - this.last) / 1000F);
      this.last = now;
      boolean hit = now - this.hitAt < 250L;
      boolean pop = now - this.popupAt < 1400L;
      if (!mog && fill < 0.35F && this.bits.isEmpty() && !hit && !pop) return;
      float beats = (now - beatStart) / 60000F * bpm;
      long beat = (long) Math.floor(beats);
      float pulse = (float) Math.exp(-(beats - beat) * 4);
      if (mog) {
         this.backdrop(g, w, h, beat, beats - beat, pulse, mogAge, crazy, flashes, intensity);
         this.spawnDue += dt * (crazy ? 26 : 6);
         while (this.spawnDue >= 1) {
            this.spawnDue--;
            int r = this.rnd.nextInt(10);
            if (r < 4) this.rain(CAN, w, h, crazy);
            else if (r < 5) this.rain(CHIP, w, h, crazy);
            else if (r < 7) this.word(w, h, crazy);
            else this.hitmarker(w, h, crazy);
         }
      } else if (fill >= 0.35F) {
         // The edges light up more and more as the meter fills.
         float a = (fill - 0.35F) / 0.65F * 0.55F * (0.75F + 0.25F * (float) Math.sin(now / 220.0)) * intensity;
         FxTextures.draw(g, FxTextures.VIGNETTE, FxTextures.VIG_SIZE, FxTextures.VIG_SIZE, 0, 0, w, h, rainbow(0, a));
      }
      this.bits(g, f, h, dt);
      if (hit) {
         float t = (now - this.hitAt) / 250F;
         float s = 1.6F - 0.5F * Math.min(1, t * 3);
         sprite(g, TEX[HIT], 15, 15, w / 2F, h / 2F, s, 0, alpha(1 - t * t) | (mog ? rainbow(0, 0) : 0xFFFFFF));
      }
      if (mog) this.stars(g, f, w, h, pulse, mogAge);
      if (pop) {
         float t = (now - this.popupAt) / 1400F;
         float s = 2.4F + 1.8F * (float) Math.exp(-t * 14);
         big(g, f, this.popup, w / 2F, h * 0.33F, s, alpha(Math.min(1, (1 - t) * 4)), this.popupColor, 1);
      }
   }

   private void backdrop(GuiGraphicsExtractor g, int w, int h, long beat, float phase, float pulse, long age, boolean crazy, boolean flashes, float k) {
      if (crazy) {
         // Slow turning light rays that start well away from the crosshair.
         float turn = (System.currentTimeMillis() % 24000L) / 24000F * 360;
         float len = (float) Math.hypot(w, h) / 2;
         for (int i = 0; i < 10; i++) {
            g.pose().pushMatrix();
            g.pose().translate(w / 2F, h / 2F);
            g.pose().rotate((float) Math.toRadians(turn + i * 36));
            FxTextures.draw(g, FxTextures.RAY, FxTextures.RAY_W, FxTextures.RAY_H, 55, -26, len, 52, rainbow(i * 0.1F, (0.16F + 0.16F * pulse) * k));
            g.pose().popMatrix();
         }
         if (beat % 4 == 0 && beat != this.boltBeat) {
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
      FxTextures.draw(g, FxTextures.VIGNETTE, FxTextures.VIG_SIZE, FxTextures.VIG_SIZE, 0, 0, w, h, rainbow(0, (0.55F + 0.4F * pulse) * k));
      if (flashes) {
         // One bright frame on entry, then a faint colour every second beat (under 2 a second).
         if (age < 220L) g.fill(0, 0, w, h, alpha((1 - age / 220F) * 0.85F * k) | 0xFFFFFF);
         else if (beat % 2 == 0) g.fill(0, 0, w, h, rainbow(0.5F, 0.16F * pulse * k));
      }
      int bar = Math.round(h * 0.055F * Math.min(1, age / 250F));
      g.fill(0, 0, w, bar, 0xE0000000);
      g.fill(0, h - bar, w, h, 0xE0000000);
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

   /** The title, and your own face on both sides with the sunglasses dropping onto it. */
   private void stars(GuiGraphicsExtractor g, Font f, int w, int h, float pulse, long age) {
      float in = Math.min(1, age / 350F);
      big(g, f, "MOG MODE", w / 2F, h * 0.19F, (3.2F + 0.5F * pulse) * (2 - in), 0xFF000000, rainbow(0, 0), 1.5F + pulse);
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) return;
      float size = Math.min(w, h) / 5.2F;
      float drop = Math.min(1, Math.max(0, (age - 300L) / 900F));
      for (int side = -1; side <= 1; side += 2) {
         g.pose().pushMatrix();
         g.pose().translate(w / 2F + side * w * 0.37F, h * 0.56F - pulse * 5);
         g.pose().rotate((float) Math.toRadians(side * (4 + pulse * 6)));
         g.pose().scale(size / 32 * in, size / 32 * in);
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
