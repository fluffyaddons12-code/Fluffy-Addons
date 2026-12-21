package com.fluffyaddons.features.gambling;

import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The RNG drop animation: a totem pops up like Minecraft's totem of undying animation, cracks, snaps in half and the
 * dropped item comes out of it with giant text in the colour of its rarity.
 */
final class TotemSnap {
   static final long RISE = 700, SNAP = 1350;
   private static final int BANDS = 8;
   private static final int[] TOTEM_COLORS = {0xFFF2D04A, 0xFF7CC94A, 0xFFB8E86A, 0xFFFFF4A8};

   final ItemStack drop;
   final String dropText;
   final int dropColor;
   final RngDropTotem.Rarity rarity;
   private final long show;
   private final float textSize;
   private final boolean sounds;
   private final ItemStack totem = new ItemStack(Items.TOTEM_OF_UNDYING);
   private final float offX, offY;
   private final float[] crack = new float[BANDS + 1];
   private final float[][] parts;
   private int soundStep;

   TotemSnap(ItemStack drop, String dropText, int dropColor, RngDropTotem.Rarity rarity, double showSeconds, double textSize, boolean sounds) {
      this.drop = drop;
      this.dropText = dropText;
      this.dropColor = dropColor;
      this.rarity = rarity;
      this.show = (long) (showSeconds * 1000);
      this.textSize = (float) textSize;
      this.sounds = sounds;
      Random r = new Random();
      this.offX = r.nextFloat() * 2 - 1;
      this.offY = r.nextFloat() * 2 - 1;
      for (int i = 0; i <= BANDS; i++) this.crack[i] = (i % 2 == 0 ? -1 : 1) * (0.04F + r.nextFloat() * 0.08F);
      int count = 40 + rarity.ordinal() * 12;
      this.parts = new float[count][];
      for (int i = 0; i < count; i++) {
         double a = r.nextDouble() * Math.PI * 2;
         float speed = 0.15F + r.nextFloat() * 0.45F;
         int col = r.nextInt(3) == 0 ? rarity.color : TOTEM_COLORS[r.nextInt(TOTEM_COLORS.length)];
         this.parts[i] = new float[]{(float) Math.cos(a) * speed, (float) Math.sin(a) * speed - 0.15F, col, 600 + r.nextInt(900), 1 + r.nextInt(3)};
      }
   }

   long duration() {
      return SNAP + this.show;
   }

   private void sound(SoundEvent e, float pitch, float vol) {
      if (this.sounds) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch, vol));
   }

   private void sounds(long t) {
      if (this.soundStep == 0) {
         this.soundStep = 1;
         this.sound(SoundEvents.TOTEM_USE, 1F, 0.8F);
      }
      if (this.soundStep == 1 && t >= RISE + 150) {
         this.soundStep = 2;
         this.sound(SoundEvents.AMETHYST_BLOCK_BREAK, 0.7F, 1F);
      }
      if (this.soundStep == 2 && t >= RISE + 400) {
         this.soundStep = 3;
         this.sound(SoundEvents.AMETHYST_BLOCK_BREAK, 0.9F, 1F);
      }
      if (this.soundStep == 3 && t >= SNAP) {
         this.soundStep = 4;
         this.sound(SoundEvents.GLASS_BREAK, 0.6F, 1F);
         if (this.sounds) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ITEM_BREAK, 0.8F));
         this.sound(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1F, 0.8F);
      }
      if (this.soundStep == 4 && t >= SNAP + 250) {
         this.soundStep = 5;
         this.sound(this.rarity.ordinal() >= RngDropTotem.Rarity.EPIC.ordinal() ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP, 1F, 1F);
      }
   }

   void draw(GuiGraphicsExtractor g, Font font, int w, int h, long t) {
      this.sounds(t);
      float cx = w / 2F, cy = h * 0.42F;
      float full = h * 0.38F / 16F; // totem scale when it is closest to you
      if (t < SNAP) {
         float sx = 1, scale, rot;
         float px = cx, py = cy;
         if (t < RISE) {
            // Same path as Minecraft's totem animation, stopped where the totem is closest to the camera.
            float f = (t / (float) RISE) * 0.27F;
            float f1 = f * f, f2 = f * f1;
            float f3 = 10.25F * f2 * f1 - 24.95F * f1 * f1 + 25.5F * f2 - 13.8F * f1 + 4.0F * f;
            float f4 = f3 * Mth.PI;
            float z = 10F - 9F * Mth.sin(f4);
            scale = full / z;
            px += this.offX * (w / 4F) * Math.abs(Mth.sin(f4 * 2F));
            py += this.offY * (h / 4F) * Math.abs(Mth.sin(f4 * 2F));
            sx = Math.max(0.06F, Math.abs(Mth.cos(900F * Math.abs(Mth.sin(f4)) * Mth.DEG_TO_RAD)));
            rot = 6F * Mth.cos(f * 8F) * Mth.DEG_TO_RAD;
         } else {
            float k = (t - RISE) / (float) (SNAP - RISE);
            scale = full;
            float shake = k * k * full * 0.6F;
            px += (float) Math.sin(t * 0.09) * shake;
            py += (float) Math.cos(t * 0.13) * shake * 0.6F;
            rot = (float) Math.sin(t * 0.05) * 0.06F * k;
         }
         g.pose().pushMatrix();
         g.pose().translate(px, py);
         g.pose().rotate(rot);
         g.pose().scale(scale * sx, scale);
         g.item(this.totem, -8, -8);
         g.pose().popMatrix();
         if (t >= RISE + 150) this.crackLines(g, px, py, scale, Mth.clamp((t - RISE - 150) / (float) (SNAP - RISE - 250), 0F, 1F));
         return;
      }
      long s = t - SNAP;
      // Flash.
      if (s < 300) g.fill(0, 0, w, h, (int) ((1 - s / 300F) * 200) << 24 | 0xFFFFFF);
      // Light rays behind the drop.
      float appear = Mth.clamp(s / 450F, 0F, 1F);
      float out = Mth.clamp((this.show - s) / 400F, 0F, 1F);
      this.rays(g, cx, cy, Math.min(w, h) * 0.6F * appear, s, out);
      // The two halves fly apart and fall.
      this.halves(g, cx, cy, full, s, w);
      // Sparks.
      for (float[] p : this.parts) {
         if (s > p[3]) continue;
         float sec = s / 1000F;
         float x = cx + p[0] * s * full * 0.12F;
         float y = cy + p[1] * s * full * 0.12F + 0.5F * 420F * sec * sec;
         int a = (int) (255 * (1 - s / p[3]));
         int size = (int) p[4] + 1;
         g.fill((int) x, (int) y, (int) x + size, (int) y + size, a << 24 | ((int) p[2] & 0xFFFFFF));
      }
      // The drop comes out of the middle.
      float back = easeOutBack(appear);
      float itemScale = full * 0.85F * back * (0.4F + 0.6F * out);
      if (itemScale > 0.05F) {
         float bob = (float) Math.sin(s / 300.0) * full * 0.8F;
         g.pose().pushMatrix();
         g.pose().translate(cx, cy + bob);
         g.pose().rotate((float) Math.sin(s / 500.0) * 0.08F);
         g.pose().scale(itemScale, itemScale);
         g.item(this.drop, -8, -8);
         g.pose().popMatrix();
      }
      this.text(g, font, w, h, cx, cy + 9 * full, s, out);
   }

   /** Dark crack running down the totem, growing with p (0..1). */
   private void crackLines(GuiGraphicsExtractor g, float px, float py, float scale, float p) {
      float size = 16 * scale;
      float top = py - size / 2;
      float bandH = size / BANDS;
      int shown = (int) Math.ceil(p * BANDS);
      int thick = Math.max(1, (int) (scale * 0.6F));
      for (int i = 0; i < shown; i++) {
         float x0 = px + this.crack[i] * size, x1 = px + this.crack[i + 1] * size;
         float y0 = top + i * bandH;
         int steps = Math.max(2, (int) bandH);
         for (int k = 0; k < steps; k++) {
            float u = k / (float) steps;
            int x = (int) Mth.lerp(u, x0, x1), y = (int) (y0 + u * bandH);
            g.fill(x - thick, y, x + thick, y + Math.max(1, (int) (bandH / steps) + 1), 0xE0201010);
         }
      }
   }

   private void halves(GuiGraphicsExtractor g, float cx, float cy, float scale, long s, int w) {
      if (s > 1600) return;
      float sec = s / 1000F;
      float size = 16 * scale;
      float top = cy - size / 2;
      float bandH = size / BANDS;
      for (int side = -1; side <= 1; side += 2) {
         float dx = side * (sec * w * 0.55F + sec * sec * w * 0.2F);
         float dy = -sec * size * 1.2F + 0.5F * size * 9F * sec * sec;
         g.pose().pushMatrix();
         g.pose().translate(dx, dy);
         for (int i = 0; i < BANDS; i++) {
            int y0 = (int) (top + i * bandH), y1 = (int) Math.ceil(top + (i + 1) * bandH);
            int split = (int) (cx + (this.crack[i] + this.crack[i + 1]) / 2F * size);
            if (side < 0) g.enableScissor((int) (cx - size), y0, split, y1);
            else g.enableScissor(split, y0, (int) (cx + size), y1);
            g.pose().pushMatrix();
            g.pose().translate(cx, cy);
            g.pose().scale(scale, scale);
            g.item(this.totem, -8, -8);
            g.pose().popMatrix();
            g.disableScissor();
         }
         g.pose().popMatrix();
      }
   }

   private void rays(GuiGraphicsExtractor g, float cx, float cy, float len, long s, float out) {
      if (len < 1) return;
      int a = (int) (90 * out);
      if (a <= 0) return;
      int col = a << 24 | (this.rarity.color & 0xFFFFFF);
      int rays = 10 + this.rarity.ordinal() * 2;
      g.pose().pushMatrix();
      g.pose().translate(cx, cy);
      g.pose().rotate(s / 2500F);
      for (int i = 0; i < rays; i++) {
         g.pose().pushMatrix();
         g.pose().rotate(i * Mth.TWO_PI / rays);
         float width = len * 0.06F;
         for (int k = 0; k < 4; k++) {
            float wk = width * (1 - k * 0.22F);
            g.fill(0, (int) -wk, (int) (len * (1 - k * 0.15F)), (int) Math.max(1, wk), col);
         }
         g.pose().popMatrix();
      }
      g.pose().popMatrix();
   }

   private void text(GuiGraphicsExtractor g, Font font, int w, int h, float cx, float y, long s, float out) {
      if (s < 200) return;
      float k = Mth.clamp((s - 200) / 250F, 0F, 1F);
      int alpha = (int) (255 * out);
      if (alpha < 8) return;
      // Rarity name: giant, slams in, bigger and wilder for rarer items.
      String word = "§l" + this.rarity.label + "!";
      float target = this.textSize * (0.8F + 0.1F * Math.min(this.rarity.ordinal(), 6));
      target = Math.min(target, w * 0.9F / Math.max(1, font.width(word)));
      float sc = target * (2.2F - 1.2F * easeOutBack(k));
      float jitter = this.rarity.ordinal() >= RngDropTotem.Rarity.LEGENDARY.ordinal() ? (1 - k * 0.6F) * 1.2F : 0;
      int color = this.rarity.color;
      if (this.rarity.rainbow) color = 0xFF000000 | Mth.hsvToRgb((System.currentTimeMillis() % 1600) / 1600F, 0.65F, 1F);
      float jx = (float) Math.sin(s * 0.7) * jitter, jy = (float) Math.cos(s * 0.9) * jitter;
      int a = (int) (alpha * k);
      if (a >= 8) {
         g.pose().pushMatrix();
         g.pose().translate(cx + jx, y + jy);
         g.pose().scale(sc, sc);
         g.text(font, word, -font.width(word) / 2, 0, a << 24 | (color & 0xFFFFFF), true);
         g.pose().popMatrix();
      }
      float below = y + 10 * target;
      // What kind of drop and the item's name.
      if (s > 450) {
         float k2 = Mth.clamp((s - 450) / 300F, 0F, 1F);
         int a2 = (int) (alpha * k2);
         if (a2 >= 8) {
            float sc2 = Math.max(1.5F, target * 0.42F);
            Component name = this.drop.getHoverName();
            g.pose().pushMatrix();
            g.pose().translate(cx, below);
            g.pose().scale(sc2, sc2);
            g.text(font, name, -font.width(name) / 2, 0, a2 << 24 | 0xFFFFFF, true);
            g.pose().popMatrix();
            float sc3 = Math.max(1F, sc2 * 0.6F);
            String kind = "§l" + this.dropText;
            g.pose().pushMatrix();
            g.pose().translate(cx, y - 11 * sc3 - 4);
            g.pose().scale(sc3, sc3);
            g.text(font, kind, -font.width(kind) / 2, 0, a2 << 24 | (this.dropColor & 0xFFFFFF), true);
            g.pose().popMatrix();
         }
      }
   }

   private static float easeOutBack(float x) {
      float c1 = 1.70158F, c3 = c1 + 1;
      return 1 + c3 * (float) Math.pow(x - 1, 3) + c1 * (float) Math.pow(x - 1, 2);
   }
}
