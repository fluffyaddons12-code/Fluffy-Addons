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
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * Everything Mogblock draws over the game; {@link MogWarp} bends the game's picture under it. Each picture is one small
 * textured quad and the number of flying things is capped, so even mog mode is cheap; with nothing going on, draw()
 * returns at once. If mog mode still costs too many frames, {@link #tired()} says so and it goes on with light effects.
 */
final class MogFx {
   private static final int CAN = 0, CHIP = 1, HIT = 2, WORD = 3, STICKER = 4, BOOM = 5;
   private static final Identifier[] TEX = {tex("can"), tex("chip"), tex("hitmarker")};
   private static final int[] TW = {26, 16, 15};
   private static final int[] TH = {44, 16, 15};
   private static final Identifier GLASSES = tex("glasses");
   private static final Identifier BOLT = tex("bolt");
   private static final Identifier SPEED = tex("speed");
   private static final Identifier CRACK = tex("crack");
   private static final Identifier FLAMES = tex("flames");
   private static final Identifier HAZARD = tex("hazard");
   private static final Identifier BOOMS = tex("explosion");
   /** Skull, crown, airhorn, 100 and the all-seeing chip, side by side in one picture. */
   private static final Identifier STICKERS = tex("stickers");
   private static final int STICKERS_W = 96, STICKERS_H = 18;
   private static final int[] SX = {0, 16, 32, 48, 74};
   private static final int[] SW = {16, 16, 16, 24, 20};
   private static final String[] WORDS = {"MOGGED", "GET MOGGED", "REKT", "360 NO SCOPE", "WOW", "+100 AURA", "SIGMA", "MLG PRO", "MOG", "EZ", "TOO SLAY", "OH BABY",
      "SKILL ISSUE", "L + RATIO", "BRO THINKS", "HE'S COOKING", "NO WAY", "CLIP THAT", "W", "ABSOLUTE CINEMA", "ILLEGAL AURA", "CALL AN AMBULANCE"};
   /** Title, line and button of the fake popup windows. */
   private static final String[][] WINDOWS = {
      {"mog.exe", "Too much aura. Continue?", "YES"}, {"Warning", "A boss was mogged", "OK"}, {"Mogdate", "Installing jawline 97%", "WAIT"}, {"Error 404", "Their aura was not found", "LOL"},
      {"Critical error", "Skill issue (not yours)", "NICE"}, {"Aura Defender", "1 slayer boss deleted", "GG"}, {"Free RAM", "Download more mog?", "SURE"}, {"Achievement", "Nobody asked. Mogged.", "W"},
      {"Task failed", "Task failed successfully", "OK"}, {"Mirror", "Mirror has cracked", "SORRY"}, {"Low battery", "Haters at 1%", "CHARGE"}, {"mog.exe", "mog.exe is mogging", "WAIT"}};
   private static final int[] MAX_WINDOWS = {0, 1, 3, 5, 8};
   /** How good this mog mode is going, one better every three kills. */
   private static final String[] GRADES = {"D", "C", "B", "A", "S", "SS", "SSS", "MOG"};
   private static final int MAX_CRAZY = 80, MAX_LIGHT = 20;
   private static final int SCENES = 4;

   private static final class Bit {
      int kind, color, pic;
      float x, y, vx, vy, rot, spin, scale, age, life, gravity;
      String text;
   }

   private static final class Win {
      String[] text;
      int pic, w;
      float x, y;
      long at;
   }

   private final List<Bit> bits = new ArrayList<>();
   private final Random rnd = new Random();
   private long last;
   private long hitAt;
   private long popupAt;
   private String popup = "";
   private int popupColor;
   private float spawnDue;
   private final List<Win> windows = new ArrayList<>();
   private float windowDue;
   /** Usual seconds per frame outside mog mode, and in mog mode now. */
   private float usual, current;
   private boolean tired;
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

   /** Which way the picture is bent: another one every four beats, and each stage knows one more. */
   static int scene(int stage, long beat) {
      return (int) (Math.floorDiv(beat, 4L) % Math.min(stage, SCENES));
   }

   /** Always the same number 0-1 for the same two. */
   private static float noise(long a, long b) {
      long x = a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL;
      x = (x ^ x >>> 29) * 0xBF58476D1CE4E5B9L;
      return (x >>> 40) / (float) (1 << 24);
   }

   /** Mog mode made the game clearly slower than usual here: only light effects until you leave the server. */
   boolean tired() {
      return this.tired;
   }

   private static int hue(int stage, float offset, float alpha) {
      return alpha(alpha) | hue(stage, offset);
   }

   void clear() {
      this.bits.clear();
      this.windows.clear();
      this.usual = this.current = 0F;
      this.tired = false;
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
   }

   /** Shown for a moment when mog mode ends. */
   void result(String title, String line, int stage) {
      this.windows.clear();
      this.over = title;
      this.overSub = line;
      this.overStage = stage;
      this.overAt = System.currentTimeMillis();
      this.popupAt = 0L;
   }

   /** Hitmarker on the crosshair, more of them and flying cans the fuller the meter is. */
   void kill(float fill, boolean crazy, int w, int h) {
      this.hitAt = System.currentTimeMillis();
      int cans = (crazy ? 1 : 0) + Math.round(fill * (crazy ? 4 : 1));
      for (int i = 0; i < cans; i++) this.toss(i % 3 == 2 ? CHIP : i % 3 == 1 ? STICKER : CAN, w, h, crazy);
      for (int i = 0; crazy && i < Math.round(fill * 2); i++) this.boom(w, h, true);
      for (int i = 0; i < (crazy ? 1 + Math.round(fill * 4) : 1); i++) this.hitmarker(w, h, crazy);
   }

   /** The aura just earned, floating up beside the crosshair. */
   void gain(String gain, boolean crazy, int w, int h) {
      Bit b = this.add(WORD, crazy);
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
      for (int i = 0; i < (crazy ? 16 : 5); i++) this.toss(i % 4 == 0 ? CHIP : i % 2 == 0 ? CAN : STICKER, w, h, crazy);
      for (int i = 0; crazy && i < 5; i++) this.boom(w, h, true);
   }

   private String word() {
      String s = WORDS[this.rnd.nextInt(WORDS.length)];
      return s.endsWith("AURA") && !Aura.on() ? "MOGGED" : s;
   }

   private Bit add(int kind, boolean crazy) {
      if (this.bits.size() >= (crazy ? MAX_CRAZY : MAX_LIGHT)) return null;
      Bit b = new Bit();
      b.kind = kind;
      if (kind == STICKER) b.pic = this.rnd.nextInt(SX.length);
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
      b.scale = kind == CAN ? 0.7F + this.rnd.nextFloat() * 0.5F : 1.2F + this.rnd.nextFloat() * 1.2F;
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

   private void boom(int w, int h, boolean crazy) {
      Bit b = this.add(BOOM, crazy);
      if (b == null) return;
      b.x = this.sideX(w);
      b.y = h * (0.12F + this.rnd.nextFloat() * 0.76F);
      b.rot = this.rnd.nextInt(4) * 90;
      b.scale = h / 360F * (1.5F + this.rnd.nextFloat() * 2);
      b.life = 0.5F;
   }

   /** A sticker sliding past, one side to the other at the top or bottom. */
   private void fly(int w, int h, boolean crazy) {
      Bit b = this.add(STICKER, crazy);
      if (b == null) return;
      boolean left = this.rnd.nextBoolean();
      b.x = left ? -30 : w + 30;
      b.y = h * (this.rnd.nextBoolean() ? 0.12F + this.rnd.nextFloat() * 0.2F : 0.68F + this.rnd.nextFloat() * 0.2F);
      b.vx = (left ? 1 : -1) * w * (0.5F + this.rnd.nextFloat() * 0.5F);
      b.spin = (left ? 1 : -1) * 400;
      b.scale = 1.5F + this.rnd.nextFloat() * 2;
      b.life = 2;
   }

   /** Anywhere across the screen but the middle, so nothing sits on the crosshair or the mob you're fighting. */
   private float sideX(int w) {
      float x = this.rnd.nextFloat() * 0.36F * w;
      return this.rnd.nextBoolean() ? x : w - x;
   }

   /** How long frames take before and during mog mode, to notice when it is too much for this PC. */
   private void watch(float dt, boolean mog, long age) {
      if (dt <= 0F || dt > 0.25F) return;
      if (!mog) {
         this.usual = this.usual == 0F ? dt : this.usual + (dt - this.usual) * 0.02F;
         this.current = 0F;
      } else if (!this.tired && age > 700L) {
         this.current = this.current == 0F ? dt : this.current + (dt - this.current) * 0.04F;
         // Under 45 FPS, and over a third slower than without it.
         if (age > 2000L && this.usual > 0F && this.current > 1F / 45F && this.current > this.usual * 1.35F) this.tired = true;
      }
   }

   /**
    * @param fill meter 0-1; stage: of mog mode, 0 = off; kills: in this mog mode; age: ms since the stage began; left: of its time, 0-1; bpm: speed of the song playing
    */
   void draw(GuiGraphicsExtractor g, Font f, int w, int h, float fill, int stage, int kills, long age, float left, long beatStart, float bpm, boolean crazy, boolean flashes, float intensity) {
      long now = System.currentTimeMillis();
      float dt = (now - this.last) / 1000F;
      this.last = now;
      boolean mog = stage > 0;
      this.watch(dt, mog, age);
      dt = Math.min(0.05F, dt);
      boolean hit = now - this.hitAt < 250L;
      boolean pop = now - this.popupAt < 1400L;
      boolean over = !mog && now - this.overAt < 3500L;
      if (!mog && fill < 0.35F && this.bits.isEmpty() && !hit && !pop && !over) return;
      float beats = (now - beatStart) / 60000F * bpm;
      long beat = (long) Math.floor(beats);
      float pulse = (float) Math.exp(-(beats - beat) * 4);
      if (mog) {
         this.backdrop(g, w, h, stage, beats, beat, pulse, age, crazy, flashes, intensity);
         // Every stage throws more around.
         this.spawnDue += dt * (crazy ? 8 + stage * 7 : 3 + stage);
         while (this.spawnDue >= 1) {
            this.spawnDue--;
            int r = this.rnd.nextInt(crazy ? 14 : 10);
            if (r < 3) this.rain(CAN, w, h, crazy);
            else if (r < 4) this.rain(CHIP, w, h, crazy);
            else if (r < 5) this.rain(STICKER, w, h, crazy);
            else if (r < 7) this.word(w, h, crazy);
            else if (r < 10) this.hitmarker(w, h, crazy);
            else if (r < 12) this.fly(w, h, true);
            else if (stage >= 2) this.boom(w, h, true);
         }
      } else if (fill >= 0.35F) {
         this.buildUp(g, f, w, h, fill, now, intensity);
      }
      this.bits(g, f, h, dt);
      if (mog) {
         this.tapes(g, f, w, h, stage, age, crazy);
         if (crazy) this.windows(g, f, w, h, stage, now, dt);
      }
      if (hit) {
         float t = (now - this.hitAt) / 250F;
         float s = 1.6F - 0.5F * Math.min(1, t * 3);
         sprite(g, TEX[HIT], 15, 15, w / 2F, h / 2F, s, 0, alpha(1 - t * t) | (mog ? hue(stage, 0) : 0xFFFFFF));
      }
      if (mog) {
         this.stars(g, w, h, stage, beats, beat, pulse, age, crazy, intensity);
         this.title(g, f, w, h, stage, beat, pulse, age, left);
         if (kills >= 2) this.combo(g, f, w, h, stage, kills, now, pulse);
      }
      if (pop) {
         float t = (now - this.popupAt) / 1400F;
         float s = 2.4F + 1.8F * (float) Math.exp(-t * 14);
         big(g, f, this.popup, w / 2F, over ? h * 0.24F + 46 : h * (mog ? 0.36F : 0.33F), s * Math.clamp(h / 360F, 0.75F, 1F), alpha(Math.min(1, (1 - t) * 4)), this.popupColor, 1);
      }
      if (over) {
         float t = (now - this.overAt) / 3500F;
         int a = alpha(Math.min(1, (1 - t) * 5));
         float slam = (float) Math.exp(-t * 30);
         big(g, f, this.over, w / 2F, h * 0.24F, 2.6F + 2 * slam, a, hue(this.overStage, 0), 1);
         big(g, f, this.overSub, w / 2F, h * 0.24F + 22, 1.5F, a, 0xFFFFFF, 0);
      }
   }

   /** The edges light up more and more as the meter fills, in the colour of what's coming; near the end lines rush in. */
   private void buildUp(GuiGraphicsExtractor g, Font f, int w, int h, float fill, long now, float k) {
      float a = (fill - 0.35F) / 0.65F * 0.55F * (0.75F + 0.25F * (float) Math.sin(now / 220.0)) * k;
      FxTextures.draw(g, FxTextures.VIGNETTE, FxTextures.VIG_SIZE, FxTextures.VIG_SIZE, 0, 0, w, h, hue(1, 0, a));
      if (fill > 0.6F) this.speed(g, w, h, now / 90, hue(1, 0, (fill - 0.6F) * 0.9F * k));
      if (fill > 0.8F) {
         float shake = (fill - 0.8F) * 10;
         long j = now / 45;
         big(g, f, "MOG INCOMING", w / 2F + (noise(j, 1) - 0.5F) * 3 * shake, h * 0.13F + (noise(j, 2) - 0.5F) * 3 * shake, 1.2F + shake * 0.3F, alpha((fill - 0.8F) * 5), hue(1, 0), 0.5F + shake * 0.4F);
      }
   }

   /** Comic-book lines rushing in from the edges, turned another way each step. The middle of the picture is empty. */
   private void speed(GuiGraphicsExtractor g, int w, int h, long step, int color) {
      float s = 1.02F + 0.16F * noise(step, 7);
      this.square(g, SPEED, 256, w / 2F, h / 2F, w * s, h * s, (int) (noise(step, 5) * 4), color);
   }

   /** A square picture stretched to w x h around (x, y), after quarter turns. */
   private void square(GuiGraphicsExtractor g, Identifier id, int size, float x, float y, float w, float h, int quarters, int color) {
      if ((color >>> 24) < 4) return;
      g.pose().pushMatrix();
      g.pose().translate(x, y);
      g.pose().scale(w / size, h / size);
      g.pose().rotate((float) Math.PI / 2 * quarters);
      g.blit(RenderPipelines.GUI_TEXTURED, id, -size / 2, -size / 2, 0F, 0F, size, size, size, size, size, size, color);
      g.pose().popMatrix();
   }

   private void backdrop(GuiGraphicsExtractor g, int w, int h, int stage, float beats, long beat, float pulse, long age, boolean crazy, boolean flashes, float k) {
      FxTextures.draw(g, FxTextures.VIGNETTE, FxTextures.VIG_SIZE, FxTextures.VIG_SIZE, 0, 0, w, h, hue(stage, 0, (0.4F + 0.05F * stage + 0.4F * pulse) * k));
      // Twice a beat, or slowly without flashing lights; from the third stage a second set in another colour.
      long half = (long) Math.floor(flashes ? beats * 2 : beats / 2);
      this.speed(g, w, h, half, alpha((0.16F + 0.06F * stage) * (0.5F + 0.5F * pulse) * k) | 0xFFFFFF);
      if (crazy && stage >= 3) this.speed(g, w, h, half + 1000, hue(stage, 0.4F, 0.45F * k));
      if (crazy && stage >= 2) {
         float tall = h * (0.08F + 0.035F * stage) * (0.85F + 0.3F * pulse);
         this.flames(g, w, h, tall * 1.45F, 0, hue(stage, 0.15F, 0.6F * k));
         this.flames(g, w, h, tall, 2, hue(stage, 0.4F, 0.9F * k));
      }
      if (crazy && flashes && stage >= 3) {
         // Lightning: on every fourth beat, two at a time on every second beat in the last stage.
         int every = stage == Mogslayers.STAGES ? 2 : 4;
         float phase = beats - beat;
         if (beat % every == 0 && phase < 0.6F) {
            for (int i = 0; i < every % 4 + (every == 4 ? 1 : 0); i++) {
               float at = noise(beat, 20 + i) * 0.34F;
               g.pose().pushMatrix();
               g.pose().translate((i == 0 == (beat % (every * 2) == 0) ? at : 1 - at) * w, 0);
               g.pose().scale(h / 64F * 0.7F, h / 64F);
               g.blit(RenderPipelines.GUI_TEXTURED, BOLT, -12, 0, 0F, 0F, 24, 64, 24, 64, 24, 64, alpha((1 - phase / 0.6F) * k) | 0xFFFFFF);
               g.pose().popMatrix();
            }
         }
      }
      if (crazy && stage >= 2) {
         // The screen breaks when a stage begins, and stays broken in the last one: another crack every eight beats.
         boolean stays = stage == Mogslayers.STAGES;
         float fresh = Math.clamp(1.6F - age / 1000F, 0F, 1F);
         long n = stays ? Math.floorDiv(beat, 8L) : stage;
         float a = Math.max(fresh * 0.9F, stays ? 0.4F : 0F);
         float size = Math.max(w, h) * 0.8F;
         float x = noise(n, 31) * 0.24F;
         this.square(g, CRACK, 256, (n % 2 == 0 ? x : 1 - x) * w, h * (0.2F + 0.6F * noise(n, 32)), size, size, (int) (noise(n, 33) * 4), alpha(a * k) | 0xFFFFFF);
      }
      if (flashes) {
         // The screen warp has its own flash for a new stage. Then a faint colour every second beat (under 2 a second).
         if (!crazy && age < 220L) g.fill(0, 0, w, h, alpha((1 - age / 220F) * 0.85F * k) | 0xFFFFFF);
         else if (stage >= 2 && beat % 2 == 0) g.fill(0, 0, w, h, hue(stage, 0.5F, 0.04F * stage * pulse * k));
      }
   }

   private void flames(GuiGraphicsExtractor g, int w, int h, float tall, int skip, int color) {
      int frame = (int) ((System.currentTimeMillis() / 95 + skip) % 4);
      float s = tall / 32, one = 64 * s;
      g.pose().pushMatrix();
      g.pose().translate(skip * -9 * s, h - tall);
      g.pose().scale(s, s);
      for (int i = 0; i * one < w + 18 * s; i++) g.blit(RenderPipelines.GUI_TEXTURED, FLAMES, i * 64, 0, 0F, frame * 32F, 64, 32, 64, 32, 64, 128, color);
      g.pose().popMatrix();
   }

   /** Middle across and down the screen (0-1), slant in degrees, 1 = words and 0 = hazard stripes, and the stage it comes with. */
   private static final float[][] TAPES = {
      {0.5F, 0.045F, -1.5F, 1, 1}, {0.5F, 0.955F, 1.3F, 1, 1},
      {0.09F, 0.2F, -35, 0, 2}, {0.91F, 0.8F, -35, 0, 2},
      {0.91F, 0.2F, 35, 1, 3}, {0.09F, 0.8F, 35, 1, 3},
      {0.5F, 0.1F, 3.5F, 0, 4}, {0.5F, 0.9F, -3.5F, 0, 4}};
   private int tapeStage = -1;
   private boolean tapeAura;
   private String tape = "";

   /** Crooked tapes stuck over the screen, words and stripes running along them; each stage slaps on two more. */
   private void tapes(GuiGraphicsExtractor g, Font f, int w, int h, int stage, long age, boolean crazy) {
      boolean aura = Aura.on();
      if (stage != this.tapeStage || aura != this.tapeAura) {
         this.tapeStage = stage;
         this.tapeAura = aura;
         this.tape = Mogslayers.STAGE[stage] + "  +  " + (aura ? "x" + (stage + 1) + " AURA  +  " : "") + "GET MOGGED  +  ";
      }
      float s = Math.max(0.7F, h / 330F);
      float one = Fonts.width(f, this.tape) * s;
      if (one < 20) return;
      int half = Math.round(6 * s);
      float run = System.currentTimeMillis() % 100000L / 1000F * (30 + 22 * stage);
      for (int i = 0; i < TAPES.length; i++) {
         float[] t = TAPES[i];
         if (t[4] > stage || !crazy && i > 1) break;
         boolean words = t[3] > 0;
         float in = t[4] < stage ? 1 : Math.clamp((age - i % 2 * 90) / 220F, 0F, 1F);
         if (in <= 0) continue;
         int dir = i % 2 == 0 ? -1 : 1;
         // Corner tapes only need to reach over their corner.
         float len = Math.abs(t[2]) > 20 ? w * 0.62F : w * 1.06F;
         g.pose().pushMatrix();
         g.pose().translate(t[0] * w, t[1] * h);
         g.pose().rotate((float) Math.toRadians(t[2]));
         g.pose().translate(dir * (1 - in) * (1 - in) * w * 1.3F - len / 2, 0);
         g.fill(0, -half - 1, Math.round(len), half + 1, 0xFF0E0C14);
         if (words) {
            g.fill(0, -half, Math.round(len), half, hue(stage, i * 0.13F, 1));
            float move = run % one;
            for (float x = dir < 0 ? -move : move - one; x < len; x += one) {
               // Its ends are off the screen, so words only have to be left out, never cut.
               if (x + one < 0) continue;
               g.pose().pushMatrix();
               g.pose().translate(x, -4 * s);
               g.pose().scale(s, s);
               Fonts.text(g, f, this.tape, 0, 0, 0xFF0E0C14, false);
               g.pose().popMatrix();
            }
         } else {
            g.pose().scale(half / 8F, half / 8F);
            float move = run * 8 / half % 16;
            for (float x = dir < 0 ? -move : move - 16; x < len * 8 / half; x += 128) {
               g.pose().pushMatrix();
               g.pose().translate(x, 0);
               g.blit(RenderPipelines.GUI_TEXTURED, HAZARD, 0, -8, 0F, 0F, 128, 16, 128, 16, 128, 16, 0xFFFFD61F);
               g.pose().popMatrix();
            }
         }
         g.pose().popMatrix();
      }
   }

   /** Fake popup windows piling up at the sides. */
   private void windows(GuiGraphicsExtractor g, Font f, int w, int h, int stage, long now, float dt) {
      float s = Math.clamp(h / 360F, 0.65F, 1.3F);
      this.windowDue += dt * (0.4F + 0.7F * stage);
      if (this.windowDue >= 1) {
         this.windowDue = 0;
         if (this.windows.size() >= MAX_WINDOWS[stage]) this.windows.removeFirst();
         Win n = new Win();
         n.text = WINDOWS[this.rnd.nextInt(WINDOWS.length)];
         n.pic = this.rnd.nextInt(SX.length);
         n.w = Math.max(Math.max(Fonts.width(f, n.text[1]) + 38, Fonts.width(f, n.text[0]) + 28), 96);
         float room = Math.max(0, w * 0.36F - n.w * s);
         float x = this.rnd.nextFloat() * room;
         n.x = this.rnd.nextBoolean() ? x + 2 : w - x - n.w * s - 2;
         // Above or below the big faces, so most can be read.
         n.y = this.rnd.nextBoolean() ? h * (0.08F + this.rnd.nextFloat() * 0.24F) : h * (0.68F + this.rnd.nextFloat() * 0.1F);
         n.at = now;
         this.windows.add(n);
      }
      for (int i = this.windows.size() - 1; i >= 0; i--) {
         if (now - this.windows.get(i).at > 3200L) this.windows.remove(i);
      }
      for (int i = 0; i < this.windows.size(); i++) {
         Win n = this.windows.get(i);
         float age = (now - n.at) / 1000F;
         // Pops open a bit too big, shivers, and snaps shut.
         float size = s * (1 + 0.5F * (float) Math.exp(-age * 16)) * Math.clamp((3.2F - age) * 12, 0.05F, 1F);
         long j = now / 60;
         float shiver = stage >= 3 ? stage - 1.5F : 0;
         g.pose().pushMatrix();
         g.pose().translate(n.x + n.w * s / 2 + (noise(j, i) - 0.5F) * shiver, n.y + 24 * s + (noise(j, i + 50) - 0.5F) * shiver);
         g.pose().scale(size, size);
         g.pose().translate(-n.w / 2F, -24);
         g.fill(3, 3, n.w + 3, 51, 0x70000000);
         g.fill(-1, -1, n.w + 1, 49, 0xFF15121C);
         g.fill(0, 0, n.w, 48, 0xFFF4F2F8);
         g.fill(1, 1, n.w, 48, 0xFFC4C0CE);
         g.fill(1, 1, n.w - 1, 13, hue(stage, i * 0.17F, 1));
         g.fill(n.w - 12, 3, n.w - 3, 11, 0xFFE8364A);
         Fonts.text(g, f, "x", n.w - 10, 2, 0xFFFFFFFF, false);
         Fonts.text(g, f, n.text[0], 4, 3, 0xFF15121C, false);
         sticker(g, n.pic, 15, 25, SW[n.pic] > 16 ? 0.85F : 1.1F, 0, 0xFFFFFFFF);
         Fonts.text(g, f, n.text[1], 30, 19, 0xFF15121C, false);
         int bw = Fonts.width(f, n.text[2]) + 14, bx = (n.w - bw) / 2 + 8;
         g.fill(bx - 1, 32, bx + bw + 1, 46, 0xFF15121C);
         g.fill(bx, 33, bx + bw, 45, 0xFFE4E1EC);
         Fonts.text(g, f, n.text[2], bx + 7, 35, 0xFF15121C, false);
         g.pose().popMatrix();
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
         } else if (b.kind == STICKER) {
            sticker(g, b.pic, b.x, b.y, b.scale * Math.clamp(h / 360F, 0.7F, 1.2F), b.rot, alpha(a) | 0xFFFFFF);
         } else if (b.kind == BOOM) {
            boomAt(g, b.x, b.y, b.scale, b.rot, b.age / b.life);
         } else {
            sprite(g, TEX[b.kind], TW[b.kind], TH[b.kind], b.x, b.y, b.scale, b.rot, alpha(a) | 0xFFFFFF);
         }
      }
   }

   /** Your own face on both sides with the sunglasses dropping onto it, lasers from the eyes, and small ones racing round the screen. */
   private void stars(GuiGraphicsExtractor g, int w, int h, int stage, float beats, long beat, float pulse, long age, boolean crazy, float k) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) return;
      PlayerSkin skin = mc.player.getSkin();
      if (crazy && stage >= 2) {
         int n = stage == 2 ? 2 : stage == 3 ? 4 : 7;
         for (int i = 0; i < n; i++) {
            double way = beats * 0.32 + i * Math.PI * 2 / n;
            float hop = (float) Math.abs(Math.sin((beats + i * 0.5) * Math.PI));
            float size = Math.min(w, h) / 13F * (1 + 0.25F * pulse);
            this.face(g, skin, w / 2F + w * 0.45F * (float) Math.cos(way), h / 2F + h * 0.4F * (float) Math.sin(way) - hop * h * 0.03F, size, size, (float) Math.sin(beats * Math.PI + i) * 22, 0, stage, i / (float) n);
         }
      }
      // The big ones only come in once, a little bigger each stage. Each new stage spins them round.
      float slide = stage > 1 ? 1 : Math.min(1, age / 350F);
      float drop = stage > 1 ? 1 : Math.clamp((age - 300F) / 900F, 0F, 1F);
      float spin = stage > 1 && age < 500L ? 360 * (1 - age / 500F) * (1 - age / 500F) : 0;
      float size = Math.min(w, h) / 6F * (0.9F + 0.12F * stage);
      // Squashed flat on the beat and nodding, in time with the song.
      float tall = size * (1 - (0.06F + 0.05F * stage) * pulse), wide = size * (1 + (0.06F + 0.05F * stage) * pulse);
      for (int side = -1; side <= 1; side += 2) {
         float x = w / 2F + side * w * (0.37F + 0.3F * (1 - slide));
         float y = h * 0.56F + (size - tall) / 2 + (stage >= 2 ? (beat % 2 == 0 == side > 0 ? -1 : 1) * h * 0.02F * stage * pulse : 0);
         if (crazy && stage >= 3 && beat % 4 < 2 && spin == 0) this.lasers(g, w, x, y - tall * 0.05F, size, side, stage, beats, k);
         this.face(g, skin, x, y, wide, tall, side * (4 + pulse * (4 + 3 * stage) + spin), 1 - drop, stage, side * 0.25F);
      }
      if (crazy && age < 420L) {
         // And once right in your face.
         float t = age / 420F, big = h * (0.2F + 2.2F * t * t);
         g.pose().pushMatrix();
         g.pose().translate(w / 2F, h / 2F);
         g.pose().scale(big / 32, big / 32);
         PlayerFaceExtractor.extractRenderState(g, skin, -16, -16, 32, alpha(0.5F * (1 - t)) | 0xFFFFFF);
         g.pose().popMatrix();
      }
   }

   /** up: how far the glasses still are from the face, 0 = on. */
   private void face(GuiGraphicsExtractor g, PlayerSkin skin, float x, float y, float wide, float tall, float turn, float up, int stage, float offset) {
      g.pose().pushMatrix();
      g.pose().translate(x, y);
      g.pose().rotate((float) Math.toRadians(turn));
      g.pose().scale(wide / 32, tall / 32);
      g.fill(-18, -18, 18, 18, hue(stage, offset, 1));
      PlayerFaceExtractor.extractRenderState(g, skin, -16, -16, 32);
      g.pose().translate(0, -3 - up * 60);
      g.pose().scale(1.1F, 1.1F);
      g.blit(RenderPipelines.GUI_TEXTURED, GLASSES, -16, -3, 0F, 0F, 32, 9, 32, 9, 32, 9, 0xFFFFFFFF);
      g.pose().popMatrix();
   }

   /** Two beams from the eyes, sweeping over the upper half: they pass above the crosshair, never through it. */
   private void lasers(GuiGraphicsExtractor g, int w, float x, float y, float size, int side, int stage, float beats, float k) {
      float sweep = 57 + 25 * (float) Math.sin(beats * 1.7 + side);
      int c = hue(stage, side * 0.2F, 0.75F * k), white = alpha(0.95F * k) | 0xFFFFFF;
      int thick = Math.max(1, Math.round(size / 22));
      for (int eye = -1; eye <= 1; eye += 2) {
         g.pose().pushMatrix();
         g.pose().translate(x + eye * size * 0.22F, y);
         g.pose().rotate((float) Math.toRadians(side < 0 ? -sweep - eye * 2 : sweep - 180 - eye * 2));
         g.fill(0, -thick * 2, w, thick * 2, c);
         g.fill(0, -thick, w, thick, white);
         g.pose().popMatrix();
      }
   }

   private String[] letters = {};
   private int lettersStage = -1;

   /** The stage's title, every letter dancing by itself, and its time burning down under it like a fuse. */
   private void title(GuiGraphicsExtractor g, Font f, int w, int h, int stage, long beat, float pulse, long age, float left) {
      if (stage != this.lettersStage) {
         this.lettersStage = stage;
         this.letters = Mogslayers.STAGE[stage].split("");
      }
      // Slams in big, then makes room for the fight.
      float in = Math.min(1, age / 350F);
      float calm = Math.clamp((age - 1200F) / 400F, 0F, 1F);
      // Under the top tape, and under the meter where that starts out on small screens.
      float y = h * 0.26F + (Math.max(h * 0.18F, 56) - h * 0.26F) * calm;
      int whole = 0;
      for (String l : this.letters) whole += Fonts.width(f, l);
      float scale = Math.min((4.6F - 2.3F * calm + 0.4F * pulse) * (2.5F - 1.5F * in), w * 0.86F / Math.max(1, whole));
      double t = System.currentTimeMillis() % 100000L / 1000.0;
      long jump = System.currentTimeMillis() / 70;
      float x = w / 2F - whole * scale / 2;
      for (int i = 0; i < this.letters.length; i++) {
         String l = this.letters[i];
         float lw = Fonts.width(f, l) * scale;
         float dy = (float) Math.sin(t * 9 + i * 0.8) * (0.5F + 0.45F * stage) * scale;
         float turn = (float) Math.sin(t * 6 + i * 1.3) * 3 * stage + (stage >= 3 ? (noise(jump, i) - 0.5F) * 6 * (stage - 2) : 0);
         if (!l.isBlank()) letter(g, f, l, x + lw / 2, y + dy, scale * (1 + 0.12F * stage * (i % 2 == beat % 2 ? pulse : 0)), turn, alpha(in), hue(stage, i * 0.07F), 1.2F + pulse);
         x += lw;
      }
      if (calm > 0) {
         int half = Math.round(w * 0.11F * Math.clamp(left, 0F, 1F)), by = Math.round(y + 8 + 5 * scale);
         g.fill(w / 2 - half - 1, by - 1, w / 2 + half + 1, by + 3, alpha(0.6F * calm));
         g.fill(w / 2 - half, by, w / 2 + half, by + 2, hue(stage, 0, calm));
         float spark = 0.2F + 0.2F * noise(jump, 90);
         for (int side = -1; side <= 1; side += 2) boomAt(g, w / 2F + side * half, by + 1, 0.55F * calm, jump % 4 * 90, spark);
      }
   }

   private static void letter(GuiGraphicsExtractor g, Font f, String l, float x, float y, float scale, float turn, int alpha, int rgb, float split) {
      if ((alpha >>> 24) < 8) return;
      int tw = Fonts.width(f, l);
      int faint = (alpha >>> 25) << 24;
      g.pose().pushMatrix();
      g.pose().translate(x, y);
      g.pose().rotate((float) Math.toRadians(turn));
      g.pose().scale(scale, scale);
      g.pose().translate(-tw / 2F - split, -4);
      Fonts.text(g, f, l, 0, 0, faint | 0xFF2040, false);
      g.pose().translate(split * 2, 0);
      Fonts.text(g, f, l, 0, 0, faint | 0x20E0FF, false);
      g.pose().translate(-split, 0);
      Fonts.text(g, f, l, 0, 0, alpha & 0xFF000000 | rgb & 0xFFFFFF, true);
      g.pose().popMatrix();
   }

   private int comboKills = -1;
   private String comboText = "";

   /** How this mog mode is going: a grade that slams in on every kill, and the kills under it. */
   private void combo(GuiGraphicsExtractor g, Font f, int w, int h, int stage, int kills, long now, float pulse) {
      if (kills != this.comboKills) {
         this.comboKills = kills;
         this.comboText = kills + " KILLS";
      }
      float slam = (float) Math.exp(-(now - this.hitAt) / 90F);
      int grade = Math.min(GRADES.length - 1, (kills - 2) / 3);
      float s = h / 360F;
      g.pose().pushMatrix();
      g.pose().translate(w * 0.74F, h * 0.32F);
      g.pose().rotate((float) Math.toRadians(-9 + 6 * slam + 2 * pulse));
      letter(g, f, GRADES[grade], 0, 0, s * (3.2F + 0.2F * grade + 2.5F * slam), 0, 0xFF000000, grade >= 4 ? hue(stage, 0.3F) : 0xFFFFFF, 1);
      letter(g, f, this.comboText, 0, 24 * s, s * (1.3F + 0.5F * slam), 0, 0xFF000000, 0xFFD61F, 0.6F);
      g.pose().popMatrix();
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

   private static void sticker(GuiGraphicsExtractor g, int pic, float x, float y, float scale, float rot, int color) {
      if ((color >>> 24) < 4) return;
      g.pose().pushMatrix();
      g.pose().translate(x, y);
      if (rot != 0) g.pose().rotate((float) Math.toRadians(rot));
      g.pose().scale(scale, scale);
      g.pose().translate(-SW[pic] / 2F, -8);
      g.blit(RenderPipelines.GUI_TEXTURED, STICKERS, 0, 0, SX[pic], 0F, SW[pic], STICKERS_H, SW[pic], STICKERS_H, STICKERS_W, STICKERS_H, color);
      g.pose().popMatrix();
   }

   /** One of the explosion's eight frames; t = 0-1. */
   private static void boomAt(GuiGraphicsExtractor g, float x, float y, float scale, float rot, float t) {
      g.pose().pushMatrix();
      g.pose().translate(x, y);
      if (rot != 0) g.pose().rotate((float) Math.toRadians(rot));
      g.pose().scale(scale, scale);
      g.blit(RenderPipelines.GUI_TEXTURED, BOOMS, -16, -16, 32F * Math.clamp((int) (t * 8), 0, 7), 0F, 32, 32, 32, 32, 256, 32, 0xFFFFFFFF);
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
