package com.fluffyaddons.features.hats;

/**
 * Pets resting on top of the head, looking over the forehead: they breathe, blink, doze off, twitch their ears and
 * swing their tail. Same units as {@link HatModels}; inside a pet, +z is where it looks.
 */
final class PetModels {
   private PetModels() {
   }

   enum Pet {
      // fur, darker fur, light fur, ears, paws, tail tip, iris
      CAT(0xF0A24C, 0xC8742C, 0xFFF4E2, 0xF0A24C, 0xFFF4E2, 0xFFF4E2, 0x7CCB4A),
      FOX(0xE9702E, 0xC2521C, 0xFFF6EC, 0x3A2620, 0x3A2620, 0xFFF6EC, 0xF0A92C),
      DOG(0xC98F56, 0x9A6536, 0xF8E6CC, 0x7A4C28, 0xF8E6CC, 0xF8E6CC, 0x6B4424),
      BUNNY(0xF6F1EC, 0xDCD0C8, 0xFFFFFF, 0xF6F1EC, 0xFFFFFF, 0xFFFFFF, 0xC04A66);

      final int fur;
      final int dark;
      final int light;
      final int ear;
      final int paw;
      final int tip;
      final int iris;

      Pet(int fur, int dark, int light, int ear, int paw, int tip, int iris) {
         this.fur = fur;
         this.dark = dark;
         this.light = light;
         this.ear = ear;
         this.paw = paw;
         this.tip = tip;
         this.iris = iris;
      }
   }

   private static final int INK = 0x2A1F26;
   private static final int PINK = 0xF59AAE;
   private static final int BLUSH = 0xFFB3B8;

   private static float sin(float v) {
      return (float)Math.sin(v);
   }

   static void lying(Mesh b, float t, Pet p) {
      boolean cat = p == Pet.CAT;
      boolean fox = p == Pet.FOX;
      boolean dog = p == Pet.DOG;
      boolean bunny = p == Pet.BUNNY;
      float phase = t + p.ordinal() * 2.3F;
      float breath = sin(t * 1.6F) * 0.22F;
      b.push();
      b.m.rotateY((float)Math.PI).translate(0, 0, -1.2F).scale(1.42F);
      b.mat(Mesh.FUR, 2);

      // Body, haunches and chest.
      b.soft(-3.7F, 0, -6, 3.7F, 4.3F + breath, 2.6F, 1.5F, p.fur);
      b.soft(-2.9F, 0.1F, 0.6F, 2.9F, 3.9F + breath * 0.5F, 4.4F, 1.2F, p.light);
      for (int s = -1; s <= 1; s += 2) {
         b.soft(s < 0 ? -5 : 2.4F, 0, -6.4F, s < 0 ? -2.4F : 5, 3.5F + breath * 0.5F, -1.8F, 1.1F, p.fur);
         b.soft(s * 4 - 0.95F, 0, -3.2F, s * 4 + 0.95F, 1.4F, 0, 0.5F, p.paw);
         // Front paws stretched forward, with toes.
         float x = s * 2.3F;
         b.soft(x - 1.15F, 0, 2.6F, x + 1.15F, 1.8F, 7.6F, 0.6F, p.paw);
         for (int k = -1; k <= 1; k += 2) {
            b.box(x + k * 0.4F - 0.12F, 0.1F, 7.3F, x + k * 0.4F + 0.12F, 1.0F, 7.68F, shade(p.paw, 0.72F));
         }
      }
      if (cat) {
         for (int k = 0; k < 3; k++) {
            float z = -4.6F + k * 2.1F;
            b.box(-2.1F, 4.1F + breath, z, 2.1F, 4.42F + breath, z + 0.85F, p.dark);
            b.box(-3.82F, 1.7F, z, -3.5F, 3.0F, z + 0.85F, p.dark);
            b.box(3.5F, 1.7F, z, 3.82F, 3.0F, z + 0.85F, p.dark);
         }
      }
      if (dog) {
         b.soft(-3.9F, 1.6F, -4.4F, 0.4F, 4.5F + breath, -0.6F, 1.2F, p.dark);
      }
      tail(b, t, p);
      if (cat || dog) {
         // Collar with a tag.
         b.mat(Mesh.CLOTH, 2);
         b.soft(-3.05F, 0.9F, 2.8F, 3.05F, 2.2F, 4.7F, 0.4F, cat ? 0x845EF7 : 0xE0434F);
         b.mat(Mesh.METAL);
         b.soft(-0.6F, -0.1F, 4.5F, 0.6F, 1.1F, 5.2F, 0.3F, 0xF6CB4E);
         b.mat(Mesh.FUR, 2);
      }

      // Head on the paws; shakes briefly now and then, slowly looks about, sinks while dozing.
      float sp = phase % 7.3F;
      float shake = sp < 0.6F ? sin(sp * 40.0F) * 0.3F * (1 - sp / 0.6F) : 0;
      float doze = smooth((phase % 13.0F - 7.5F) / 0.8F) * (1 - smooth((phase % 13.0F - 12.2F) / 0.6F));
      b.push();
      b.m.translate(0, 2.0F - doze * 0.6F + (sp < 0.6F ? 0.6F : 0) + breath * 0.4F, 3.9F).rotateZ(shake + doze * 0.06F).rotateY(sin(t * 0.45F) * 0.22F * (1 - doze)).rotateX(doze * 0.10F);
      head(b, t, phase, doze, shake, p);
      b.pop();
      b.pop();
   }

   private static void head(Mesh b, float t, float phase, float doze, float shake, Pet p) {
      boolean cat = p == Pet.CAT;
      boolean fox = p == Pet.FOX;
      boolean dog = p == Pet.DOG;
      boolean bunny = p == Pet.BUNNY;
      b.mat(Mesh.FUR, 2);
      b.soft(-4, 0, -2.2F, 4, 6.2F, 3.6F, 1.5F, p.fur);
      // Cheeks and muzzle.
      float sl = fox ? 2.4F : dog ? 1.9F : 0.8F;
      if (fox) {
         for (int s = -1; s <= 1; s += 2) {
            b.soft(s < 0 ? -4.7F : 1.4F, 0, 0.4F, s < 0 ? -1.4F : 4.7F, 2.5F, 3.8F, 0.8F, p.light);
         }
         b.taper(0, 3, 0.2F, 1.8F, 1, 0, 3, 2.6F, 1.5F, 1, p.light);
      }
      if (dog) {
         b.soft(-4.1F, 2.1F, 1.2F, -0.3F, 5.6F, 3.75F, 0.9F, p.dark);
      }
      b.soft(-1.9F, 0.1F, 2.8F, 1.9F, 2.4F, 3.7F + sl, 0.6F, p.light);
      if (cat || bunny) {
         b.soft(-2.6F, 0.1F, 2.6F, 2.6F, 2.0F, 4.1F, 0.6F, p.light);
      }
      if (cat) {
         for (int k = -1; k <= 1; k++) {
            b.box(k * 1.3F - 0.35F, 4.7F - Math.abs(k) * 0.3F, 2.6F, k * 1.3F + 0.35F, 6.25F - Math.abs(k) * 0.1F, 3.72F, p.dark);
         }
         for (int s = -1; s <= 1; s += 2) {
            b.box(s < 0 ? -4.1F : 3.7F, 2.0F, 0.6F, s < 0 ? -3.7F : 4.1F, 2.6F, 2.4F, p.dark);
            b.box(s < 0 ? -4.1F : 3.7F, 3.4F, 0.2F, s < 0 ? -3.7F : 4.1F, 4.0F, 2.0F, p.dark);
         }
      }
      // Nose, mouth, tongue.
      b.mat(Mesh.PLAIN);
      float nz = 3.7F + sl;
      b.soft(-0.75F, 1.6F, nz - 0.4F, 0.75F, 2.6F, nz + 0.35F, 0.25F, cat || bunny ? PINK : INK);
      b.box(-0.12F, 0.8F, nz - 0.1F, 0.12F, 1.6F, nz + 0.06F, 0x8A5A58);
      b.box(-0.9F, 0.65F, nz - 0.1F, 0.9F, 0.9F, nz + 0.05F, 0x8A5A58);
      if (dog && doze < 0.5F && t % 6.0F < 3.5F) {
         b.soft(-0.65F, -0.9F + 0.12F * sin(t * 9), nz - 1.0F, 0.65F, 0.8F, nz + 0.25F, 0.25F, 0xF07F8E);
      }
      if (bunny) {
         b.box(-0.6F, 0.05F, nz - 0.2F, -0.05F, 0.7F, nz + 0.08F, 0xFFFFFF);
         b.box(0.05F, 0.05F, nz - 0.2F, 0.6F, 0.7F, nz + 0.08F, 0xFFFFFF);
      }
      if (cat || bunny) {
         for (int s = -1; s <= 1; s += 2) {
            for (int k = 0; k < 2; k++) {
               b.push();
               b.m.translate(s * 2.3F, 1.0F + k * 0.6F, 3.8F).rotateZ(s * (k * 0.22F - 0.1F)).rotateY(s * 0.35F);
               b.box(s < 0 ? -2.6F : 0, -0.07F, -0.07F, s < 0 ? 0 : 2.6F, 0.07F, 0.07F, 0xFFFFFF);
               b.pop();
            }
         }
      }
      eyes(b, 2.25F, 2.75F, 3.6F, phase, doze, p.iris);
      // Ears.
      b.mat(Mesh.FUR, 2);
      for (int s = -1; s <= 1; s += 2) {
         float tw = (t + (s < 0 ? 0 : 2.1F)) % 5.3F;
         float twitch = tw < 0.3F ? sin(tw * 30.0F) * 0.35F : 0;
         b.push();
         if (bunny) {
            // One ear up, one folded over.
            b.m.translate(s * 1.7F, 5.6F, 0.2F).rotateZ(-s * (0.18F + twitch * 0.5F)).rotateX(-0.25F - doze * 0.7F);
            b.taper(0, 0, 0, 1.0F, 0.6F, 0, 0, 3.6F, 1.35F, 0.6F, p.ear);
            b.taper(0, 0.62F, 0.6F, 0.55F, 0.08F, 0, 0.62F, 3.6F, 0.85F, 0.08F, PINK);
            b.m.translate(0, 3.6F, 0).rotateX(s < 0 ? 1.7F : -0.15F);
            b.taper(0, 0, -0.2F, 1.35F, 0.6F, 0, 0, 3.4F, 0.6F, 0.4F, p.ear);
            b.taper(0, 0.6F, 0, 0.85F, 0.08F, 0, 0.42F, 2.7F, 0.35F, 0.08F, PINK);
         } else if (dog) {
            b.m.translate(s * 3.5F, 5.7F, 0.4F).rotateZ(s * (0.32F + twitch * 0.4F + shake * 0.8F));
            b.soft(s < 0 ? -1.5F : -0.2F, -0.9F, -1.6F, s < 0 ? 0.2F : 1.5F, 0.6F, 1.6F, 0.5F, p.ear);
            b.soft(s < 0 ? -1.6F : 0.1F, -4.6F, -1.8F, s < 0 ? -0.1F : 1.6F, -0.3F, 1.8F, 0.6F, p.ear);
         } else {
            float h = fox ? 4.0F : 3.3F;
            b.m.translate(s * 2.35F, 5.6F, 0.6F).rotateZ(-s * (0.16F + twitch) + shake * 0.4F).rotateX(-0.08F - doze * 0.2F);
            b.taper(0, 0, 0, 1.6F, 0.8F, s * 0.3F, 0, h * 0.6F, 0.85F, 0.55F, p.fur);
            b.taper(s * 0.3F, 0, h * 0.6F, 0.85F, 0.55F, s * 0.5F, 0, h, 0.1F, 0.1F, fox ? p.ear : p.fur);
            b.taper(0, 0.75F, 0.2F, 1.0F, 0.12F, s * 0.3F, 0.6F, h * 0.72F, 0.15F, 0.05F, fox ? p.light : PINK);
         }
         b.pop();
      }
   }

   /** Big eyes with a coloured lower half and two highlights; a closed eye is a curved line. */
   private static void eyes(Mesh b, float ex, float y, float z, float phase, float doze, int iris) {
      b.mat(Mesh.PLAIN);
      boolean shut = doze > 0.5F || phase % 3.9F < 0.14F;
      for (int s = -1; s <= 1; s += 2) {
         float x = s * ex;
         if (shut) {
            b.box(x - 0.85F, y + 0.3F, z - 0.2F, x + 0.85F, y + 0.6F, z + 0.12F, INK);
            b.box(x - 1.1F, y + 0.55F, z - 0.2F, x - 0.8F, y + 0.85F, z + 0.12F, INK);
            b.box(x + 0.8F, y + 0.55F, z - 0.2F, x + 1.1F, y + 0.85F, z + 0.12F, INK);
         } else {
            b.box(x - 0.95F, y, z - 0.2F, x + 0.95F, y + 1.9F, z + 0.1F, INK);
            b.box(x - 0.7F, y + 0.15F, z, x + 0.7F, y + 0.85F, z + 0.16F, iris);
            b.box(x + s * 0.3F - 0.3F, y + 1.05F, z, x + s * 0.3F + 0.3F, y + 1.65F, z + 0.2F, 0xFFFFFF);
            b.box(x - s * 0.4F - 0.15F, y + 0.35F, z, x - s * 0.4F + 0.15F, y + 0.65F, z + 0.2F, 0xFFFFFF);
         }
         b.box(x + s * 0.65F - 0.6F, y - 0.75F, z - 0.2F, x + s * 0.65F + 0.6F, y - 0.3F, z + 0.06F, BLUSH);
      }
   }

   private static void tail(Mesh b, float t, Pet p) {
      b.push();
      b.m.translate(0, 2.2F, -5.6F);
      switch (p) {
         case BUNNY -> {
            b.soft(-1.8F, -1.3F, -2.4F, 1.8F, 2.1F, 0.8F, 1.0F, 0xFFFFFF);
            fluff(b, 1.5F, -2.0F, 0xFFFFFF);
         }
         case DOG -> {
            // Curled up and wagging.
            b.m.rotateY(sin(t * 7.0F) * 0.5F).rotateX(0.7F);
            b.soft(-0.95F, -0.9F, -3, 0.95F, 0.9F, 0.4F, 0.4F, p.fur);
            b.m.translate(0, 0, -2.6F).rotateX(0.8F);
            b.soft(-0.9F, -0.85F, -2.6F, 0.9F, 0.85F, 0.3F, 0.4F, p.fur);
            b.m.translate(0, 0, -2.2F).rotateX(0.7F);
            b.soft(-0.7F, -0.7F, -1.8F, 0.7F, 0.7F, 0.3F, 0.35F, p.tip);
         }
         default -> {
            boolean fox = p == Pet.FOX;
            float[] w = fox ? new float[]{1.1F, 1.7F, 2.2F, 1.9F, 1.0F} : new float[]{0.95F, 0.95F, 0.9F, 0.9F, 0.75F};
            b.m.rotateY(sin(t * 1.4F) * 0.45F).rotateX(0.25F);
            for (int k = 0; k < 5; k++) {
               boolean tip = k >= 4 || fox && k == 3;
               int c = tip ? p.tip : !fox && k % 2 == 1 ? p.dark : p.fur;
               b.soft(-w[k], -w[k], -2.7F, w[k], w[k], 0.5F, w[k] * 0.45F, c);
               if (fox && k > 0) {
                  fluff(b, w[k] * 0.9F, -2.3F, c);
               }
               // Drops over the back of the head, then curls out again.
               float down = k == 0 ? -0.75F : k == 1 ? -0.7F : k == 2 ? 0.15F : 0.55F;
               b.m.translate(0, 0, -2.4F).rotateX(down + sin(t * 1.4F - 0.7F * k) * 0.10F).rotateY(sin(t * 1.4F - 0.8F * (k + 1)) * 0.28F);
            }
         }
      }
      b.pop();
   }

   /** Tufts standing off the four sides of a tail piece, pointing back. */
   private static void fluff(Mesh b, float w, float z, int c) {
      for (int k = 0; k < 4; k++) {
         b.push();
         b.m.rotateZ((float)(Math.PI / 2) * k);
         b.tuft(-w, w * 0.9F, z + 2, w, w * 0.9F, z + 2, w, w * 1.5F, z - 0.4F, -w, w * 1.5F, z - 0.4F, 16, c);
         b.pop();
      }
   }

   static void penguin(Mesh b, float t) {
      int navy = 0x34405A;
      int white = 0xFBFAF6;
      int beak = 0xF7A531;
      float phase = t + 3.1F;
      float breath = sin(t * 1.6F) * 0.2F;
      float doze = smooth((phase % 15.0F - 9.5F) / 0.8F) * (1 - smooth((phase % 15.0F - 14.2F) / 0.6F));
      float sp = phase % 6.4F;
      float flap = sp < 1.0F ? Math.abs(sin(sp * 12.0F)) * 0.9F * (1 - sp) : 0;
      b.push();
      // Sits upright with its feet out in front.
      b.m.rotateY((float)Math.PI + sin(t * 0.4F) * 0.12F).translate(0, 0, -0.4F).rotateZ(sin(t * 1.1F) * 0.035F).scale(1.35F);
      b.mat(Mesh.FUR, 2);
      b.soft(-4.4F, 0, -3.6F, 4.4F, 7.4F + breath, 3.6F, 1.9F, navy);
      b.soft(-3.4F, 0.3F, 1.4F, 3.4F, 6.6F + breath, 4.1F, 1.2F, white);
      b.taper(0, -3.2F, 1.8F, 1.6F, 0.8F, 0, -5.4F, 0.3F, 0.9F, 0.5F, navy);
      b.mat(Mesh.LEATHER);
      for (int s = -1; s <= 1; s += 2) {
         b.soft(s * 2 - 1.4F, 0, 2.6F, s * 2 + 1.4F, 1.2F, 6.2F, 0.45F, beak);
         b.box(s * 2 - 0.55F, 0.5F, 6.0F, s * 2 - 0.3F, 1.0F, 6.3F, 0xC97A18);
         b.box(s * 2 + 0.3F, 0.5F, 6.0F, s * 2 + 0.55F, 1.0F, 6.3F, 0xC97A18);
      }
      b.mat(Mesh.FUR, 2);
      for (int s = -1; s <= 1; s += 2) {
         b.push();
         b.m.translate(s * 4.1F, 6.2F, 0).rotateZ(s * (0.22F + flap + breath * 0.2F));
         b.soft(s < 0 ? -1.1F : -0.2F, -4.8F, -1.6F, s < 0 ? 0.2F : 1.1F, 0.4F, 1.6F, 0.5F, navy);
         b.pop();
      }
      // Scarf.
      b.mat(Mesh.KNIT, 2);
      b.soft(-4.2F, 6.4F + breath, -3.6F, 4.2F, 8.0F + breath, 4.0F, 0.7F, 0xE0434F);
      b.push();
      b.m.translate(2.2F, 6.9F + breath, 3.9F).rotateZ(0.12F).rotateX(sin(t * 1.7F) * 0.08F);
      b.box(-0.9F, -3.6F, -0.3F, 0.9F, 0.4F, 0.4F, 0xE0434F);
      b.box(-0.9F, -3.0F, -0.35F, 0.9F, -2.3F, 0.45F, 0xFFF1E0);
      b.pop();
      b.push();
      b.m.translate(0, 7.6F + breath - doze * 0.3F, 0).rotateY(sin(t * 0.6F) * 0.3F * (1 - doze)).rotateX(doze * 0.22F);
      b.mat(Mesh.FUR, 2);
      b.soft(-4, 0, -3.4F, 4, 6.4F, 3.4F, 1.7F, navy);
      for (int s = -1; s <= 1; s += 2) {
         b.soft(s < 0 ? -3.4F : 0, 0.5F, 1.6F, s < 0 ? 0 : 3.4F, 4.9F, 3.75F, 0.9F, white);
      }
      b.tuft(-1, 6.2F, 0, 1, 6.2F, 0, 1.2F, 8, -1, -1.2F, 8, -1, 8, navy);
      eyes(b, 1.9F, 2.0F, 3.75F, phase, doze, 0x4A6FA8);
      b.mat(Mesh.LEATHER);
      b.taper(0, 3.6F, 1.0F, 1.0F, 0.9F, 0, 3.7F, 2.3F, 0.8F, 0.6F, beak);
      b.taper(0, 4.4F, 1.2F, 0.7F, 0.9F, 0, 4.3F, 2.0F, 0.55F, 0.7F, beak);
      b.pop();
      b.pop();
   }

   static void frog(Mesh b, float t) {
      int g = 0x6CBF4E;
      int d = 0x4A9A3A;
      int belly = 0xEAF2B8;
      float phase = t + 1.3F;
      float throat = Math.max(0, sin(t * 2.6F)) * (t % 9.0F < 5.0F ? 0.9F : 0.25F);
      float breath = sin(t * 1.6F) * 0.15F;
      float doze = smooth((phase % 14.0F - 9.0F) / 0.8F) * (1 - smooth((phase % 14.0F - 13.2F) / 0.6F));
      b.push();
      b.m.rotateY((float)Math.PI + sin(t * 0.35F) * 0.18F).scale(1.5F);
      b.mat(Mesh.PLAIN);
      b.soft(-4, 0.5F, -4, 4, 4.4F + breath, 3.4F, 1.5F, g);
      b.soft(-3.2F, 0.2F, -1, 3.2F, 2.6F, 3.8F, 0.9F, belly);
      for (int s = -1; s <= 1; s += 2) {
         // Folded back leg, foot, front leg.
         b.soft(s < 0 ? -5.4F : 2.8F, 0, -4.2F, s < 0 ? -2.8F : 5.4F, 3.0F, 0.2F, 1.0F, d);
         b.soft(s * 4.6F - 1, 0, -0.6F, s * 4.6F + 1, 0.8F, 1.8F, 0.35F, g);
         b.soft(s * 3 - 0.8F, 0, 2.2F, s * 3 + 0.8F, 2.4F, 4, 0.5F, g);
         for (int k = -1; k <= 1; k++) {
            b.soft(s * 3 + k * 0.8F - 0.4F, 0, 3.6F, s * 3 + k * 0.8F + 0.4F, 0.6F, 5.0F - Math.abs(k) * 0.3F, 0.2F, d);
         }
      }
      float[][] spots = {{-1.8F, -2.6F, 0.8F}, {1.4F, -1.6F, 0.6F}, {-0.4F, -0.6F, 0.45F}, {2.2F, -3, 0.4F}};
      for (float[] q : spots) {
         b.soft(q[0] - q[2], 4.0F + breath, q[1] - q[2], q[0] + q[2], 4.62F + breath, q[1] + q[2], 0.15F, d);
      }
      b.push();
      b.m.translate(0, 2.4F - doze * 0.3F + breath, 1.0F);
      b.soft(-4.3F, 0, -1.6F, 4.3F, 3.9F, 3.6F, 1.3F, g);
      b.soft(-3.4F, -0.8F - throat, 0.6F, 3.4F, 1.4F, 3.75F + throat * 0.5F, 0.8F, belly);
      b.box(-3.0F, 1.45F, 3.4F, 3.0F, 1.7F, 3.72F, 0x3A6E2C);
      b.box(-3.4F, 1.6F, 3.0F, -2.9F, 2.05F, 3.72F, 0x3A6E2C);
      b.box(2.9F, 1.6F, 3.0F, 3.4F, 2.05F, 3.72F, 0x3A6E2C);
      boolean shut = doze > 0.5F || phase % 4.1F < 0.15F;
      for (int s = -1; s <= 1; s += 2) {
         float x = s * 2.5F;
         b.soft(x - 1.6F, 2.8F, 0, x + 1.6F, 5.8F, 3.2F, 0.8F, g);
         if (shut) {
            b.box(x - 1, 3.9F, 3.0F, x + 1, 4.15F, 3.3F, 0x3A6E2C);
         } else {
            b.soft(x - 1.15F, 3.3F, 2.4F, x + 1.15F, 5.4F, 3.4F, 0.35F, 0xFFF6D8);
            b.box(x - 0.8F, 3.6F, 3.3F, x + 0.8F, 5.1F, 3.5F, INK);
            b.box(x + s * 0.2F - 0.3F, 4.4F, 3.3F, x + s * 0.2F + 0.3F, 4.95F, 3.58F, 0xFFFFFF);
         }
         b.box(x + s * 0.7F - 0.6F, 2.1F, 3.4F, x + s * 0.7F + 0.6F, 2.6F, 3.68F, 0xF7A8A0);
      }
      // Tiny crown, because every frog is a prince.
      b.mat(Mesh.METAL);
      b.push();
      b.m.translate(0, 3.8F, 0.6F).rotateZ(-0.08F);
      b.crown(0xF6CB4E, new float[]{0, 1.5F, 0.5F}, new float[]{0.9F, 1.6F, 0.5F});
      for (int k = 0; k < 4; k++) {
         b.push();
         b.m.rotateY((float)(Math.PI / 2) * k);
         b.taper(-0.9F, 1.3F, 0.9F, 0.55F, 0.2F, -0.9F, 1.4F, 2.1F, 0.1F, 0.1F, 0xF6CB4E);
         b.taper(0.9F, 1.3F, 0.9F, 0.55F, 0.2F, 0.9F, 1.4F, 2.1F, 0.1F, 0.1F, 0xF6CB4E);
         b.pop();
      }
      b.pop();
      b.pop();
      b.pop();
   }

   private static float smooth(float x) {
      float k = Math.max(0, Math.min(1, x));
      return k * k * (3 - 2 * k);
   }

   private static int shade(int c, float f) {
      return (int)((c >> 16 & 255) * f) << 16 | (int)((c >> 8 & 255) * f) << 8 | (int)((c & 255) * f);
   }
}
