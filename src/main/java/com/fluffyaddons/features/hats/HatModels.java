package com.fluffyaddons.features.hats;

import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayDeque;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Hats built from 1/32-block voxels (twice Minecraft's skin resolution). Units: px, y up from the top of the head, face is -z. */
final class HatModels {
   static final String[] NAMES = {
      "Top Hat", "Fedora", "Beret", "Crown", "Cowboy Hat", "Wizard Hat", "Baseball Cap", "Beanie", "Party Hat", "Chef Hat",
      "Viking Helmet", "Pirate Hat", "Santa Hat", "Halo", "Propeller Cap", "Witch Hat", "Bucket Hat", "Flower Crown",
      "Cat", "Fox", "Dog", "Bunny", "Frog", "Penguin", "Kippy Hat"
   };
   private static final float P = 1.0F / 32.0F;

   private HatModels() {
   }

   static void draw(int i, float t, B b) {
      switch (i) {
         case 0 -> topHat(b);
         case 1 -> fedora(b);
         case 2 -> beret(b);
         case 3 -> crown(b);
         case 4 -> cowboy(b);
         case 5 -> wizard(b, t);
         case 6 -> cap(b);
         case 7 -> beanie(b);
         case 8 -> party(b);
         case 9 -> chef(b);
         case 10 -> viking(b);
         case 11 -> pirate(b);
         case 12 -> santa(b, t);
         case 13 -> halo(b, t);
         case 14 -> propeller(b, t);
         case 15 -> witch(b);
         case 16 -> bucket(b);
         case 17 -> flowers(b);
         case 18 -> lying(b, t, Pet.CAT);
         case 19 -> lying(b, t, Pet.FOX);
         case 20 -> lying(b, t, Pet.DOG);
         case 21 -> lying(b, t, Pet.BUNNY);
         case 22 -> restingFrog(b, t);
         case 23 -> lying(b, t, Pet.PENGUIN);
         default -> {
         }
      }
   }

   // ---------------- hats ----------------

   private static void topHat(B b) {
      b.box(-11, 0, -11, 11, 1, 11, 0x1E1E22);
      b.box(-8, 1, -8, 8, 3, 8, 0xB0202A);
      b.box(-8, 3, -8, 8, 15, 8, 0x1E1E22);
   }

   private static void fedora(B b) {
      int c = 0x5E4E3E;
      b.box(-12, 0, -12, 12, 1, 12, c);
      b.box(-12, 1, -12, -10, 2, 12, c);
      b.box(10, 1, -12, 12, 2, 12, c);
      b.box(-8.5F, 1, -8.5F, 8.5F, 3, 8.5F, 0x222222);
      b.box(-8, 3, -8, 8, 7, 8, c);
      b.box(-7, 7, -7, -1, 9, 7, c);
      b.box(1, 7, -7, 7, 9, 7, c);
   }

   private static void beret(B b) {
      int c = 0xB0202A;
      b.box(-9, 0, -9, 9, 2, 9, 0x8E1820);
      b.box(-11, 2, -9, 9, 4, 10, c);
      b.box(-10, 4, -7, 6, 5, 8, c);
      b.box(-0.5F, 5, -0.5F, 0.5F, 6.5F, 0.5F, 0x5A0A10);
   }

   private static void crown(B b) {
      int g = 0xF2C230;
      b.box(-9, 0, -9, 9, 4, -8, g);
      b.box(-9, 0, 8, 9, 4, 9, g);
      b.box(-9, 0, -8, -8, 4, 8, g);
      b.box(8, 0, -8, 9, 4, 8, g);
      for (int k = -1; k <= 1; k++) {
         float o = k * 6;
         b.box(o - 1, 4, -9, o + 1, 7, -8, g);
         b.box(o - 1, 4, 8, o + 1, 7, 9, g);
         b.box(-9, 4, o - 1, -8, 7, o + 1, g);
         b.box(8, 4, o - 1, 9, 7, o + 1, g);
      }
      b.box(-1, 1, -9.5F, 1, 3, -9, 0xD02040);
      b.box(-7, 1.5F, -9.5F, -5, 2.5F, -9, 0x3060E0);
      b.box(5, 1.5F, -9.5F, 7, 2.5F, -9, 0x30C060);
      b.box(-1, 1, 9, 1, 3, 9.5F, 0xD02040);
   }

   private static void cowboy(B b) {
      int c = 0x8B5A2B;
      b.box(-14, 0, -12, 14, 1, 12, c);
      b.box(-14, 1, -12, -12, 3, 12, c);
      b.box(12, 1, -12, 14, 3, 12, c);
      b.box(-7.5F, 1, -7.5F, 7.5F, 2.5F, 7.5F, 0x3A2412);
      b.box(-7, 2.5F, -7, 7, 9, 7, c);
      b.box(-6, 9, -6, -1, 10, 6, c);
      b.box(1, 9, -6, 6, 10, 6, c);
   }

   private static void wizard(B b, float t) {
      int c = 0x3B2A8A;
      b.box(-13, 0, -13, 13, 1, 13, c);
      float x = 0;
      float z = 0;
      for (int k = 0; k < 8; k++) {
         float h = 8 - k;
         b.box(x - h, 1 + k * 2.5F, z - h, x + h, 3.5F + k * 2.5F, z + h, c);
         z += k * 0.35F;
      }
      b.glow(true);
      float tw = (float)Math.sin(t * 3) * 0.3F;
      b.box(-6, 3, -8.6F, -4, 5 + tw, -8.1F, 0xFFE34A);
      b.box(3, 7, -6.6F, 5, 9 + tw, -6.1F, 0xFFE34A);
      b.box(-2, 11, -4.6F, 0, 13 + tw, -4.1F, 0xFFE34A);
      b.glow(false);
   }

   private static void cap(B b) {
      int c = 0x2050C0;
      b.box(-8.5F, 0, -8.5F, 8.5F, 5, 8.5F, c);
      b.box(-7, 5, -7, 7, 6, 7, c);
      b.box(-7, 0, -16, 7, 1, -8.5F, 0x183C90);
      b.box(-1, 6, -1, 1, 7, 1, 0xFFFFFF);
      b.box(-3, 1.5F, -9, 3, 4, -8.5F, 0xFFFFFF);
   }

   private static void beanie(B b) {
      b.box(-9, 0, -9, 9, 2.5F, 9, 0x1F6B43);
      b.box(-8.5F, 2.5F, -8.5F, 8.5F, 6, 8.5F, 0x2E8B57);
      b.box(-6, 6, -6, 6, 7.5F, 6, 0x2E8B57);
      b.box(-2.5F, 7.5F, -2.5F, 2.5F, 11, 2.5F, 0xF4F4F4);
   }

   private static void party(B b) {
      for (int k = 0; k < 7; k++) {
         float h = 7 - k;
         b.box(-h, k * 2.5F, -h, h, 2.5F + k * 2.5F, h, k % 2 == 0 ? 0xF05AA0 : 0xFFD84A);
      }
      b.box(-2, 17.5F, -2, 2, 21, 2, 0x5AD0F0);
   }

   private static void chef(B b) {
      b.box(-8.5F, 0, -8.5F, 8.5F, 4, 8.5F, 0xF4F4F4);
      b.box(-10, 4, -10, 10, 10, 10, 0xFFFFFF);
      b.box(-8, 10, -8, 8, 12, 8, 0xEDEDED);
   }

   private static void viking(B b) {
      int m = 0x8A8F98;
      b.box(-9, 0, -9, 9, 4, 9, m);
      b.box(-7, 4, -7, 7, 6, 7, m);
      b.box(-9.5F, 0, -9.5F, 9.5F, 1.5F, 9.5F, 0x6B4A2A);
      int h = 0xEDE3C8;
      for (int s = -1; s <= 1; s += 2) {
         b.box(s * 9, 1, -1.5F, s * 12, 3.5F, 1.5F, h);
         b.box(s * 11, 3.5F, -1.5F, s * 13.5F, 7, 1.5F, h);
         b.box(s * 12, 7, -1, s * 13.5F, 10, 1, h);
      }
   }

   private static void pirate(B b) {
      int c = 0x1A1A1E;
      b.box(-13, 0, -8, 13, 2, 8, c);
      b.box(-9, 2, -6, 9, 7, 6, c);
      b.box(-13, 2, -8, 13, 8, -6.5F, c);
      b.box(-13, 2, 6.5F, 13, 5, 8, c);
      b.box(-1.5F, 3.5F, -8.6F, 1.5F, 6, -8, 0xF4F4F4);
      b.box(-13, 1.5F, -8.3F, 13, 2.2F, -7.9F, 0xD8B030);
   }

   private static void santa(B b, float t) {
      b.box(-9, 0, -9, 9, 2.5F, 9, 0xF4F4F4);
      b.box(-8, 2.5F, -8, 8, 6, 8, 0xC8202A);
      b.box(-6, 6, -5, 6, 9, 7, 0xC8202A);
      float sw = (float)Math.sin(t * 2) * 1.0F;
      b.box(-4, 9, -2 + sw, 4, 11, 6 + sw, 0xC8202A);
      b.box(-2, 10, 6 + sw, 2, 12, 10 + sw, 0xC8202A);
      b.box(-2.5F, 8, 9 + sw, 2.5F, 12, 13 + sw, 0xF4F4F4);
   }

   private static void halo(B b, float t) {
      float y = 5 + (float)Math.sin(t * 2) * 1.0F;
      int c = 0xFFE680;
      b.glow(true);
      b.box(-6, y, -7, 6, y + 1, -6, c);
      b.box(-6, y, 6, 6, y + 1, 7, c);
      b.box(-7, y, -6, -6, y + 1, 6, c);
      b.box(6, y, -6, 7, y + 1, 6, c);
      b.glow(false);
   }

   private static void propeller(B b, float t) {
      b.box(-8.5F, 0, -8.5F, 8.5F, 5, 8.5F, 0xE03030);
      b.box(-8.5F, 0, -8.5F, 0, 5, 0, 0xF0C020);
      b.box(0, 0, 0, 8.5F, 5, 8.5F, 0x3070E0);
      b.box(-7, 5, -7, 7, 6, 7, 0x30A050);
      b.box(-0.5F, 6, -0.5F, 0.5F, 8, 0.5F, 0x444444);
      b.push();
      b.m.translate(0, 8, 0).rotateY(t * 12.0F);
      b.box(-8, 0, -1, 8, 0.6F, 1, 0xF4F4F4);
      b.box(-1, 0, -8, 1, 0.6F, 8, 0xE03030);
      b.pop();
   }

   private static void witch(B b) {
      int c = 0x2A1A3A;
      b.box(-14, 0, -14, 14, 1, 14, c);
      b.box(-8, 1, -8, 8, 3, 8, 0x7A2AA0);
      float x = 0;
      for (int k = 0; k < 8; k++) {
         float h = 7.5F - k;
         b.box(x - h, 3 + k * 2.5F, -h, x + h, 5.5F + k * 2.5F, h, c);
         x += k * 0.4F;
      }
      b.box(-2, 1.2F, -8.4F, 2, 2.8F, -8, 0xD8B030);
   }

   private static void bucket(B b) {
      int c = 0xC8B48A;
      b.box(-11, 0, -11, 11, 1, 11, c);
      b.box(-12, -1.5F, -12, 12, 0, 12, c);
      b.box(-8.5F, 1, -8.5F, 8.5F, 6, 8.5F, c);
      b.box(-8.7F, 1, -8.7F, 8.7F, 2, 8.7F, 0x6B5A3A);
   }

   private static void flowers(B b) {
      int[] cs = {0xF05AA0, 0xFFE34A, 0xF4F4F4, 0x9A6AE0, 0xF08A3A};
      b.box(-9, 0, -9, 9, 1, -8, 0x3A8A3A);
      b.box(-9, 0, 8, 9, 1, 9, 0x3A8A3A);
      b.box(-9, 0, -8, -8, 1, 8, 0x3A8A3A);
      b.box(8, 0, -8, 9, 1, 8, 0x3A8A3A);
      int n = 0;
      for (int k = -2; k <= 2; k++) {
         float o = k * 3.6F;
         flower(b, o, -8.5F, cs[n++ % 5]);
         flower(b, o, 8.5F, cs[n++ % 5]);
         if (k > -2 && k < 2) {
            flower(b, -8.5F, o, cs[n++ % 5]);
            flower(b, 8.5F, o, cs[n++ % 5]);
         }
      }
   }

   private static void flower(B b, float x, float z, int c) {
      b.box(x - 1.5F, 0.5F, z - 1.5F, x + 1.5F, 2, z + 1.5F, c);
      b.box(x - 0.5F, 1.5F, z - 0.5F, x + 0.5F, 2.3F, z + 0.5F, 0xFFD020);
   }

   // ---------------- pets ----------------

   private enum Pet {
      // body, belly/accent, ear, tail tip, leg, snout length, long ears, tail length, size scale
      CAT(0xE8A040, 0xF8F0E0, 0xE8A040, 0xC07020, 0xF8F0E0, 1, false, 6, 1.0F),
      FOX(0xE0682A, 0xF8F0E8, 0x2A1A14, 0xF8F0E8, 0x2A1A14, 2, false, 5, 1.0F),
      DOG(0xA87848, 0xE8D0A8, 0x6A4424, 0xA87848, 0xA87848, 2, true, 3, 1.05F),
      BUNNY(0xF2F2F2, 0xF0B0C0, 0xF2F2F2, 0xFFFFFF, 0xE6E6E6, 0, true, 1, 0.9F),
      PENGUIN(0x22252A, 0xF4F4F4, 0x22252A, 0x22252A, 0xF2A020, 0, false, 1, 1.0F);

      final int body;
      final int belly;
      final int ear;
      final int tip;
      final int leg;
      final int snout;
      final boolean longEars;
      final int tail;
      final float scale;

      Pet(int body, int belly, int ear, int tip, int leg, int snout, boolean longEars, int tail, float scale) {
         this.body = body;
         this.belly = belly;
         this.ear = ear;
         this.tip = tip;
         this.leg = leg;
         this.snout = snout;
         this.longEars = longEars;
         this.tail = tail;
         this.scale = scale;
      }
   }

   /** Wanders around the top of the head: walks a slow loop, sometimes stops to sit and look around. */
   private static void pet(B b, float t, Pet p) {
      // Path time slows to a stop during rest phases (smoothstep), so the pet walks, sits, walks again.
      float cycle = (t % 14.0F) / 14.0F;
      float rest = smooth(cycle, 0.55F, 0.62F) - smooth(cycle, 0.88F, 0.95F);
      float walk = 1.0F - rest;
      float pt = (float)Math.floor(t / 14.0F) * 14.0F * 0.75F + integral(cycle) * 14.0F;
      float x = 3.0F * (float)Math.sin(pt * 0.6F);
      float z = 2.5F * (float)Math.sin(pt * 0.42F + 1.0F);
      float dx = 1.8F * (float)Math.cos(pt * 0.6F);
      float dz = 1.05F * (float)Math.cos(pt * 0.42F + 1.0F);
      float yaw = (float)Math.atan2(dx, dz);
      float swing = (float)Math.sin(t * 11.0F) * 0.7F * walk;
      boolean hop = p == Pet.BUNNY;
      float bob = hop ? Math.abs((float)Math.sin(t * 6.0F)) * 2.0F * walk : Math.abs((float)Math.sin(t * 11.0F)) * 0.3F * walk;
      float look = rest * (float)Math.sin(t * 1.3F) * 0.8F;
      float sit = rest;

      b.push();
      b.m.translate(x, bob, z).rotateY(yaw).scale(p.scale);
      if (p == Pet.PENGUIN) {
         penguin(b, p, t, swing, look);
         b.pop();
         return;
      }
      // legs (hip at y=2.5); back legs tuck when sitting
      leg(b, -1.5F, 3.0F, swing, p.leg, 0);
      leg(b, 1.5F, 3.0F, -swing, p.leg, 0);
      leg(b, -1.5F, -3.0F, -swing, p.leg, sit);
      leg(b, 1.5F, -3.0F, swing, p.leg, sit);
      // body tilts up at the front when sitting
      b.push();
      b.m.translate(0, 2.5F - sit * 1.2F, -3.5F).rotateX(-sit * 0.45F);
      b.box(-2, 0, 0, 2, 3.5F, 7.5F, p.body);
      b.box(-1.5F, -0.01F, 1.5F, 1.5F, 0.5F, 6.5F, p.belly);
      // tail
      b.push();
      b.m.translate(0, 3.0F, 0).rotateY((float)Math.sin(t * (p == Pet.DOG ? 9.0F : 2.5F)) * (p == Pet.DOG ? 0.7F : 0.45F)).rotateX(p == Pet.FOX ? 0.35F : 0.8F);
      if (p.tail > 1) {
         float w = p == Pet.FOX ? 1.5F : 0.6F;
         b.box(-w, -w, -p.tail, w, w, 0, p.body);
         b.box(-w - 0.01F, -w - 0.01F, -p.tail - 0.01F, w + 0.01F, w + 0.01F, -p.tail + 1.5F, p.tip);
      } else {
         b.box(-1, -1, -1.5F, 1, 1, 0, p.tip);
      }
      b.pop();
      b.pop();
      // head
      b.push();
      b.m.translate(0, 4.5F + sit * 1.6F, 3.5F + sit * 0.4F).rotateY(look).rotateX((float)Math.sin(t * 0.9F) * 0.08F);
      b.box(-2.5F, 0, -1, 2.5F, 4, 3, p.body);
      if (p.snout > 0) {
         b.box(-1.2F, 0, 3, 1.2F, 1.6F, 3 + p.snout, p.belly);
         b.box(-0.5F, 1.1F, 3 + p.snout, 0.5F, 1.7F, 3.3F + p.snout, 0x1A1A1A);
      } else {
         b.box(-0.5F, 1.2F, 3, 0.5F, 1.8F, 3.3F, 0xF08AA0);
      }
      // eyes (blink every few seconds)
      boolean blink = (t % 3.7F) < 0.12F;
      float eh = blink ? 0.3F : 1.0F;
      b.box(-2, 2.2F, 3, -1, 2.2F + eh, 3.2F, 0x1A1A1A);
      b.box(1, 2.2F, 3, 2, 2.2F + eh, 3.2F, 0x1A1A1A);
      if (p == Pet.CAT) {
         b.box(-2, 2.2F, 3, -1.5F, 2.7F, 3.25F, 0x60C040);
         b.box(1.5F, 2.2F, 3, 2, 2.7F, 3.25F, 0x60C040);
      }
      // ears
      float tw = (t % 5.3F) < 0.25F ? 0.3F : 0.0F;
      if (p == Pet.BUNNY) {
         for (int s = -1; s <= 1; s += 2) {
            b.push();
            b.m.translate(s * 1.3F, 4, 1).rotateZ(-s * (0.15F + tw)).rotateX(-0.25F + rest * 0.3F);
            b.box(-0.7F, 0, -0.5F, 0.7F, 5, 0.5F, p.ear);
            b.box(-0.35F, 0.5F, 0.5F, 0.35F, 4.5F, 0.55F, 0xF0B0C0);
            b.pop();
         }
      } else if (p.longEars) {
         for (int s = -1; s <= 1; s += 2) {
            b.push();
            b.m.translate(s * 2.5F, 3.8F, 1).rotateZ(s * (0.25F + (float)Math.sin(t * 11.0F) * 0.15F * walk));
            b.box(s < 0 ? -1.2F : 0, -3, -1, s < 0 ? 0 : 1.2F, 0, 1, p.ear);
            b.pop();
         }
      } else {
         for (int s = -1; s <= 1; s += 2) {
            b.push();
            b.m.translate(s * 1.6F, 4, 1).rotateZ(-s * tw);
            b.box(-0.9F, 0, -0.5F, 0.9F, 1.2F, 0.5F, p.ear);
            b.box(-0.4F, 1.2F, -0.5F, 0.4F, 2.0F, 0.5F, p.ear);
            b.pop();
         }
      }
      b.pop();
      b.pop();
   }

   private static void penguin(B b, Pet p, float t, float swing, float look) {
      float waddle = swing * 0.25F;
      b.box(-1.5F, 0, -0.5F, -0.3F, 0.6F, 2.0F, p.leg);
      b.box(0.3F, 0, -0.5F, 1.5F, 0.6F, 2.0F, p.leg);
      b.push();
      b.m.translate(0, 0.6F, 0).rotateZ(waddle);
      b.box(-2.5F, 0, -2, 2.5F, 6, 2, p.body);
      b.box(-2, 0.5F, 2, 2, 5.5F, 2.2F, p.belly);
      float flap = (float)Math.abs(Math.sin(t * 4.0F)) * 0.4F;
      b.push();
      b.m.translate(-2.5F, 5, 0).rotateZ(-0.15F - flap);
      b.box(-0.6F, -4, -1.2F, 0, 0, 1.2F, p.body);
      b.pop();
      b.push();
      b.m.translate(2.5F, 5, 0).rotateZ(0.15F + flap);
      b.box(0, -4, -1.2F, 0.6F, 0, 1.2F, p.body);
      b.pop();
      b.push();
      b.m.translate(0, 6, 0).rotateY(look);
      b.box(-2, 0, -1.8F, 2, 3.5F, 1.8F, p.body);
      b.box(-1.5F, 0.3F, 1.8F, 1.5F, 2.5F, 1.9F, p.belly);
      b.box(-0.6F, 1.2F, 1.8F, 0.6F, 1.8F, 3.0F, p.leg);
      b.box(-1.4F, 2.0F, 1.85F, -0.7F, 2.7F, 2.0F, 0x1A1A1A);
      b.box(0.7F, 2.0F, 1.85F, 1.4F, 2.7F, 2.0F, 0x1A1A1A);
      b.pop();
      b.pop();
   }

   /** A pet lying on top of the head, chin on its paws, tail hanging off the back and swinging; sometimes twitches an ear or shakes its head. */
   private static void lying(B b, float t, Pet p) {
      int fur = p.body;
      int dark = shade(fur, 0.8F);
      int white = p.belly;
      boolean cat = p == Pet.CAT;
      boolean fox = p == Pet.FOX;
      boolean dog = p == Pet.DOG;
      boolean bunny = p == Pet.BUNNY;
      boolean peng = p == Pet.PENGUIN;
      float breath = (float)Math.sin(t * 1.6F) * 0.25F;
      b.push();
      b.m.rotateY((float)Math.PI).scale(p.scale);
      // body lying flat, rounded edges
      float bw = bunny ? 3.4F : 3.0F;
      b.box(-bw, 0, -6, bw, 3.2F + breath, 3, fur);
      b.box(-bw + 0.6F, 3.2F + breath, -5.4F, bw - 0.6F, 3.7F + breath, 2.4F, fur);
      b.box(-bw - 0.3F, 0.4F, -5.4F, bw + 0.3F, 2.6F, 2.4F, fur);
      if (cat) {
         for (float z : new float[]{-4.5F, -2.5F, -0.5F}) {
            b.box(-2.4F, 3.21F + breath, z, 2.4F, 3.72F + breath, z + 0.8F, dark);
            b.box(-3.31F, 1.6F, z, 3.31F, 2.61F, z + 0.8F, dark);
         }
      }
      if (peng) {
         b.box(-2.4F, -0.02F, -5.5F, 2.4F, 1.6F, 2.8F, white);
      } else {
         b.box(-2.4F, -0.01F, -5, 2.4F, 0.6F, 2.4F, white);
      }
      // front paws (with toes) stretched forward; back legs tucked at the sides
      if (peng) {
         for (int s = -1; s <= 1; s += 2) {
            b.push();
            b.m.translate(s * 3.0F, 1.6F, 0).rotateZ(s * (0.25F + Math.abs((float)Math.sin(t * 0.8F)) * 0.15F));
            b.box(s < 0 ? -0.6F : 0, -0.4F, -3, s < 0 ? 0 : 0.6F, 0.4F, 2, fur);
            b.pop();
            b.box(s * 1.6F - 0.8F, 0, -7.5F, s * 1.6F + 0.8F, 0.6F, -5.8F, p.leg);
         }
      } else {
         int paw = fox ? p.leg : (dog ? fur : white);
         for (int s = -1; s <= 1; s += 2) {
            float x = s * 2.0F;
            b.box(x - 0.9F, 0, 3, x + 0.9F, 1.3F, 6.4F, paw);
            b.box(x - 0.9F, 0, 6.4F, x - 0.35F, 0.7F, 6.8F, shade(paw, 0.85F));
            b.box(x - 0.25F, 0, 6.4F, x + 0.25F, 0.7F, 6.8F, shade(paw, 0.85F));
            b.box(x + 0.35F, 0, 6.4F, x + 0.9F, 0.7F, 6.8F, shade(paw, 0.85F));
            b.box(s * bw + (s < 0 ? -0.9F : 0), 0, -5.5F, s * bw + (s < 0 ? 0 : 0.9F), 2.2F, -2.2F, fur);
            b.box(s * bw + (s < 0 ? -0.9F : 0), 0, -2.2F, s * bw + (s < 0 ? 0 : 0.9F), 0.8F, -0.8F, bunny ? white : paw);
         }
      }
      // tail
      float sw = dog ? 6.0F : 1.4F;
      float amp = dog ? 0.7F : 0.55F;
      b.push();
      b.m.translate(0, 1.8F, -6);
      if (bunny) {
         b.box(-1.3F, -1.3F, -1.6F, 1.3F, 1.3F, 0.2F, 0xFFFFFF);
         b.box(-1.0F, -1.0F, -2.0F, 1.0F, 1.0F, -1.6F, 0xFFFFFF);
      } else if (peng) {
         b.m.rotateY((float)Math.sin(t * 2.0F) * 0.3F);
         b.box(-1.2F, -0.4F, -1.6F, 1.2F, 0.4F, 0, fur);
      } else {
         float r = fox ? 1.5F : (dog ? 0.9F : 0.8F);
         int segs = dog ? 2 : 3;
         b.m.rotateY((float)Math.sin(t * sw) * amp).rotateX(0.15F);
         for (int k = 0; k < segs; k++) {
            float rr = fox ? r * (k == 0 ? 0.8F : (k == 1 ? 1.15F : 1.0F)) : r;
            boolean tip = k == segs - 1;
            b.box(-rr, -rr, -4, rr, rr, 0, tip && (fox || cat) ? p.tip : fur);
            if (fox && tip) {
               b.box(-rr * 0.7F, -rr * 0.7F, -5, rr * 0.7F, rr * 0.7F, -4, p.tip);
            }
            float down = k == 0 ? -0.9F : -0.4F;
            b.m.translate(0, 0, -4).rotateX(down - (float)Math.sin(t * sw + 0.8F * (k + 1)) * 0.15F).rotateY((float)Math.sin(t * sw - 0.9F * (k + 1)) * 0.4F);
         }
      }
      b.pop();
      // head resting on the paws; a short head shake every ~7 s
      float sp = (t + p.ordinal() * 1.7F) % 7.3F;
      float shake = sp < 0.6F ? (float)Math.sin(sp * 40.0F) * 0.35F * (1 - sp / 0.6F) : 0;
      float lift = sp < 0.6F ? 1.2F : 0;
      b.push();
      b.m.translate(0, 1.0F + lift, 3.5F).rotateZ(shake).rotateY((float)Math.sin(t * 0.35F) * 0.2F);
      float hw = dog ? 2.9F : 2.8F;
      b.box(-hw, 0, -1, hw, 4.2F, 3.4F, fur);
      b.box(-hw + 0.5F, 4.2F, -0.6F, hw - 0.5F, 4.6F, 3.0F, fur);
      if (cat || fox) {
         b.box(-hw - 0.5F, 0.2F, 0.5F, -hw, 1.8F, 3.0F, white);
         b.box(hw, 0.2F, 0.5F, hw + 0.5F, 1.8F, 3.0F, white);
      }
      if (peng) {
         b.box(-2.0F, 0.6F, 3.4F, 2.0F, 3.4F, 3.5F, white);
         b.box(-0.7F, 1.0F, 3.4F, 0.7F, 1.8F, 5.2F, p.leg);
      } else {
         int nose = cat || bunny ? 0xF08AA0 : 0x1A1A1A;
         float sl = cat || bunny ? 1.0F : (fox ? 2.6F : 2.0F);
         b.box(-1.4F, 0, 3.4F, 1.4F, 1.6F, 3.4F + sl, white);
         b.box(-0.55F, 1.1F, 3.4F + sl, 0.55F, 1.75F, 3.65F + sl, nose);
         b.box(-0.1F, 0.4F, 3.4F + sl, 0.1F, 1.1F, 3.5F + sl, shade(white, 0.7F));
         if (dog && ((t % 5.0F) < 2.0F)) {
            b.box(-0.6F, -0.6F, 3.6F + sl * 0.5F, 0.6F, 0.1F, 4.6F + sl * 0.5F, 0xE86A80);
         }
         if (cat) {
            for (int s = -1; s <= 1; s += 2) {
               b.box(s * 1.4F + (s < 0 ? -1.6F : 0), 0.9F, 4.3F, s * 1.4F + (s < 0 ? 0 : 1.6F), 1.0F, 4.35F, 0xF0F0F0);
            }
         }
      }
      boolean sleepy = ((t + p.ordinal() * 2.3F) % 11.0F) > 6.5F;
      boolean blink = ((t + p.ordinal()) % 3.7F) < 0.15F;
      float eh = sleepy || blink ? 0.3F : 1.1F;
      int iris = cat ? 0x60C040 : (fox ? 0xE0A020 : (dog ? 0x5A3A1A : (bunny ? 0xB03040 : 0x1A1A1A)));
      for (int s = -1; s <= 1; s += 2) {
         float x0 = s < 0 ? -2.3F : 0.9F;
         b.box(x0, 2.2F, 3.4F, x0 + 1.4F, 2.2F + eh, 3.6F, 0x1A1A1A);
         if (!sleepy && !blink) {
            b.box(x0 + (s < 0 ? 0 : 0.7F), 2.2F, 3.4F, x0 + (s < 0 ? 0.7F : 1.4F), 2.8F, 3.65F, iris);
            b.box(x0 + (s < 0 ? 0.9F : 0.2F), 2.8F, 3.4F, x0 + (s < 0 ? 1.3F : 0.6F), 3.2F, 3.7F, 0xFFFFFF);
         }
      }
      // ears
      float tw = (t % 4.9F);
      float twL = tw < 0.3F ? (float)Math.sin(tw * 30.0F) * 0.5F : 0;
      float tr = (t + 2.1F) % 6.1F;
      float twR = tr < 0.3F ? (float)Math.sin(tr * 30.0F) * 0.5F : 0;
      for (int s = -1; s <= 1; s += 2) {
         float twk = s < 0 ? twL : twR;
         b.push();
         if (peng) {
            b.pop();
            continue;
         }
         if (bunny) {
            b.m.translate(s * 1.3F, 4.4F, 0.6F).rotateZ(-s * (0.2F + twk)).rotateX(-1.1F);
            b.box(-0.8F, 0, -0.5F, 0.8F, 5.5F, 0.5F, fur);
            b.box(-0.4F, 0.6F, 0.5F, 0.4F, 5.0F, 0.55F, 0xF0B0C0);
         } else if (dog) {
            b.m.translate(s * hw, 4.0F, 1.2F).rotateZ(s * (0.15F + twk * 0.5F + shake));
            b.box(s < 0 ? -1.1F : 0, -3.4F, -1.1F, s < 0 ? 0 : 1.1F, 0.3F, 1.1F, p.ear);
         } else {
            b.m.translate(s * 1.8F, 4.4F, 1).rotateZ(-s * twk + shake * 0.5F);
            b.box(-1.1F, 0, -0.5F, 1.1F, 1.2F, 0.5F, fur);
            b.box(-0.6F, 1.2F, -0.5F, 0.6F, fox ? 2.6F : 2.1F, 0.5F, fur);
            if (fox) {
               b.box(-0.61F, 2.0F, -0.51F, 0.61F, 2.61F, 0.51F, p.ear);
            }
            b.box(-0.5F, 0.2F, 0.5F, 0.5F, 1.4F, 0.55F, cat ? 0xF0B0C0 : white);
         }
         b.pop();
      }
      b.pop();
      b.pop();
   }

   private static int shade(int c, float f) {
      return ((int)(((c >> 16) & 255) * f)) << 16 | ((int)(((c >> 8) & 255) * f)) << 8 | (int)((c & 255) * f);
   }

   /** A frog resting on top of the head: breathing throat, blinks, sometimes looks around or shakes its head. */
   private static void restingFrog(B b, float t) {
      float sp = t % 6.7F;
      float shake = sp < 0.5F ? (float)Math.sin(sp * 40.0F) * 0.3F * (1 - sp / 0.5F) : 0;
      float throat = Math.abs((float)Math.sin(t * 3.0F)) * 0.6F;
      int g = 0x4CAF50;
      int d = 0x2E7D32;
      int belly = 0xC8E6A0;
      b.push();
      b.m.rotateY((float)Math.PI + (float)Math.sin(t * 0.3F) * 0.25F);
      for (int s = -1; s <= 1; s += 2) {
         b.box(s * 2.0F - 1, 0, -3.5F, s * 4.2F, 1.2F, 0.5F, d);
         b.box(s * 3.4F - 0.7F, 0, 0.5F, s * 3.4F + 0.7F, 0.6F, 1.3F, d);
         b.box(s * 2.0F - 0.6F, 0, 2.2F, s * 2.0F + 0.6F, 1.4F, 3.6F, d);
         b.box(s * 2.0F - 0.8F, 0, 3.6F, s * 2.0F + 0.8F, 0.5F, 4.2F, d);
      }
      b.box(-3, 0.4F, -3, 3, 3.0F, 3, g);
      b.box(-2.4F, 3.0F, -2.4F, 2.4F, 3.6F, 2.0F, g);
      for (float x : new float[]{-1.5F, 1.0F}) {
         b.box(x, 3.6F, -1.5F, x + 0.6F, 3.8F, -0.8F, d);
      }
      b.push();
      b.m.translate(0, 1.0F, 2.0F).rotateZ(shake);
      b.box(-2.8F, 0, 0, 2.8F, 2.4F, 2.4F, g);
      b.box(-2.0F, -0.4F - throat, 1.0F, 2.0F, 0.4F, 2.6F + throat * 0.4F, belly);
      b.box(-2.2F, 1.0F, 2.4F, 2.2F, 1.2F, 2.45F, 0x1B4D1E);
      boolean blink = (t % 4.1F) < 0.15F;
      for (int s = -1; s <= 1; s += 2) {
         float x = s * 1.7F;
         b.box(x - 1.1F, 2.0F, 0.6F, x + 1.1F, 3.6F, 2.4F, g);
         b.box(x - 0.8F, blink ? 3.0F : 2.4F, 2.4F, x + 0.8F, 3.4F, 2.5F, blink ? g : 0xD8C040);
         if (!blink) {
            b.box(x - 0.6F, 2.6F, 2.5F, x + 0.6F, 3.0F, 2.55F, 0x1A1A1A);
            b.box(x + 0.1F, 3.0F, 2.5F, x + 0.4F, 3.3F, 2.56F, 0xFFFFFF);
         }
      }
      b.pop();
      b.pop();
   }

   /** A frog that sits, then hops to a new spot on your head. */
   private static void frog(B b, float t) {
      float cyc = 2.6F;
      int n = (int)Math.floor(t / cyc);
      float f = (t - n * cyc) / cyc;
      float hopT = smooth(f, 0.7F, 1.0F);
      float[] a = spot(n);
      float[] c = spot(n + 1);
      float x = a[0] + (c[0] - a[0]) * hopT;
      float z = a[1] + (c[1] - a[1]) * hopT;
      float yaw = (float)Math.atan2(c[0] - a[0], c[1] - a[1]);
      float y = f > 0.7F ? (float)Math.sin((f - 0.7F) / 0.3F * Math.PI) * 4.0F : 0;
      float throat = f < 0.7F ? (float)Math.abs(Math.sin(t * 5.0F)) * 0.6F : 0;
      int g = 0x4CAF50;
      int d = 0x2E7D32;
      b.push();
      b.m.translate(x, y, z).rotateY(yaw);
      float stretch = f > 0.7F ? 1.5F : 0;
      b.box(-3.5F, 0, -2.5F - stretch, -1.5F, 1, 0, d);
      b.box(1.5F, 0, -2.5F - stretch, 3.5F, 1, 0, d);
      b.box(-2.5F, 0, 2, -1.5F, 1, 3.5F, d);
      b.box(1.5F, 0, 2, 2.5F, 1, 3.5F, d);
      b.box(-3, 0.5F, -2.5F, 3, 3.5F, 3, g);
      b.box(-2, 0.5F - throat, 1.5F, 2, 1.5F, 3.3F + throat * 0.5F, 0xC8E6A0);
      b.box(-3, 3.5F, 1, -1, 5, 3, g);
      b.box(1, 3.5F, 1, 3, 5, 3, g);
      boolean blink = (t % 4.1F) < 0.12F;
      b.box(-2.6F, blink ? 4 : 3.8F, 3, -1.4F, 4.8F, 3.1F, 0x1A1A1A);
      b.box(1.4F, blink ? 4 : 3.8F, 3, 2.6F, 4.8F, 3.1F, 0x1A1A1A);
      b.box(-2, 2.2F, 3, 2, 2.5F, 3.05F, 0x1B4D1E);
      b.pop();
   }

   private static float[] spot(int n) {
      int h = n * 0x9E3779B1;
      h ^= h >>> 15;
      h *= 0x85EBCA6B;
      h ^= h >>> 13;
      return new float[]{((h & 0xFF) / 255.0F - 0.5F) * 7.0F, (((h >>> 8) & 0xFF) / 255.0F - 0.5F) * 7.0F};
   }

   private static void leg(B b, float x, float z, float swing, int c, float tuck) {
      b.push();
      b.m.translate(x, 2.5F, z).rotateX(swing + tuck * 1.2F);
      b.box(-0.6F, -2.5F + tuck * 1.0F, -0.6F, 0.6F, 0.2F, 0.6F, c);
      b.pop();
   }

   private static float smooth(float x, float a, float b) {
      float k = Math.max(0, Math.min(1, (x - a) / (b - a)));
      return k * k * (3 - 2 * k);
   }

   /** Distance walked by fraction c of a 14 s cycle with rests (0.75 of the cycle walking). Piecewise-linear approximation. */
   private static float integral(float c) {
      if (c < 0.585F) {
         return c;
      }
      if (c < 0.915F) {
         return 0.585F;
      }
      return 0.585F + (c - 0.915F);
   }

   // ---------------- voxel builder ----------------

   static final class B {
      private final Pose pose;
      private final VertexConsumer vc;
      private final int light;
      private int curLight;
      final Matrix4f m = new Matrix4f().translate(0, -0.5F - P * 0.6F, 0).scale(P, -P, P);
      private final ArrayDeque<Matrix4f> stack = new ArrayDeque<>();
      private final Vector3f[] c = new Vector3f[8];
      private final Vector3f n = new Vector3f();

      B(Pose pose, VertexConsumer vc, int light) {
         this.pose = pose;
         this.vc = vc;
         this.light = light;
         this.curLight = light;
         for (int i = 0; i < 8; i++) {
            this.c[i] = new Vector3f();
         }
      }

      void push() {
         this.stack.push(new Matrix4f(this.m));
      }

      void pop() {
         this.m.set(this.stack.pop());
      }

      void glow(boolean on) {
         this.curLight = on ? 0xF000F0 : this.light;
      }

      void box(float x0, float y0, float z0, float x1, float y1, float z1, int rgb) {
         for (int i = 0; i < 8; i++) {
            this.m.transformPosition((i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1, this.c[i]);
         }
         // corner index bits: 1=x1, 2=y1, 4=z1
         face(2, 3, 7, 6, 0, 1, 0, rgb, 1.0F);
         face(0, 4, 5, 1, 0, -1, 0, rgb, 0.55F);
         face(1, 5, 7, 3, 1, 0, 0, rgb, 0.8F);
         face(0, 2, 6, 4, -1, 0, 0, rgb, 0.8F);
         face(4, 6, 7, 5, 0, 0, 1, rgb, 0.7F);
         face(0, 1, 3, 2, 0, 0, -1, rgb, 0.7F);
      }

      private void face(int a, int b, int cc, int d, float nx, float ny, float nz, int rgb, float shade) {
         this.m.transformDirection(nx, ny, nz, this.n).normalize();
         int r = (int)(((rgb >> 16) & 255) * shade);
         int g = (int)(((rgb >> 8) & 255) * shade);
         int bl = (int)((rgb & 255) * shade);
         int col = 0xFF000000 | r << 16 | g << 8 | bl;
         Vector3f A = this.c[a], Bv = this.c[b], C = this.c[cc];
         float ux = Bv.x - A.x, uy = Bv.y - A.y, uz = Bv.z - A.z;
         float wx = C.x - A.x, wy = C.y - A.y, wz = C.z - A.z;
         float dot = (uy * wz - uz * wy) * this.n.x + (uz * wx - ux * wz) * this.n.y + (ux * wy - uy * wx) * this.n.z;
         if (dot >= 0) {
            v(A, col);
            v(Bv, col);
            v(C, col);
            v(this.c[d], col);
         } else {
            v(this.c[d], col);
            v(C, col);
            v(Bv, col);
            v(A, col);
         }
      }

      private void v(Vector3f p, int col) {
         this.vc.addVertex(this.pose, p.x, p.y, p.z)
            .setColor(col)
            .setUv(0.5F, 0.5F)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(this.curLight)
            .setNormal(this.pose, this.n.x, this.n.y, this.n.z);
      }
   }
}
