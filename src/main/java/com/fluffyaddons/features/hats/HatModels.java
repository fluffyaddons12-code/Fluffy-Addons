package com.fluffyaddons.features.hats;

import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.Map;

/**
 * The hats and pets, in 1/32-block pixels (twice Minecraft's skin resolution), y up from the top of the head, face
 * is -z. The head is 16 wide and its outer skin layer reaches 9 from the middle, so hats that are pulled on start
 * around y -4 with a half size of 9.6. Each hat's still part is built once; only what moves is rebuilt per frame.
 */
final class HatModels {
   static final String[] NAMES = {
      "Top Hat", "Fedora", "Beret", "Crown", "Cowboy Hat", "Wizard Hat", "Baseball Cap", "Beanie", "Party Hat", "Chef Hat",
      "Viking Helmet", "Pirate Hat", "Santa Hat", "Halo", "Propeller Cap", "Witch Hat", "Bucket Hat", "Flower Crown",
      "Cat", "Fox", "Dog", "Bunny", "Frog", "Penguin", "Kippy Hat"
   };
   /** First and last pet in {@link #NAMES}. */
   static final int FIRST_PET = 18;
   static final int LAST_PET = 23;
   private static final Mesh[] STILL = new Mesh[NAMES.length];
   /** Moving parts, rebuilt every frame; only the render thread draws. */
   private static final Mesh LIVE = new Mesh();
   /** Pets are the biggest moving models, so each player's is only rebuilt this often (in seconds). */
   private static final float PET_STEP = 1.0F / 40.0F;
   private static final int MAX_PETS = 48;
   private static final Map<Integer, BuiltPet> PETS = new HashMap<>();

   /** A pet as last built for one player. */
   private static final class BuiltPet {
      final Mesh mesh = new Mesh();
      float time = Float.NaN;
   }

   private HatModels() {
   }

   static boolean isPet(int i) {
      return i >= FIRST_PET && i <= LAST_PET;
   }

   static void draw(int i, int player, float t, Pose pose, VertexConsumer vc, int light) {
      if (isPet(i)) {
         if (PETS.size() > MAX_PETS) {
            PETS.clear();
         }
         BuiltPet p = PETS.computeIfAbsent(player * 32 + i, k -> new BuiltPet());
         if (!(Math.abs(t - p.time) < PET_STEP)) {
            p.time = t;
            moving(i, t, p.mesh.reset());
         }
         p.mesh.emit(pose, vc, light);
         return;
      }
      Mesh still = STILL[i];
      if (still == null) {
         still = new Mesh();
         still(i, still);
         STILL[i] = still.trim();
      }
      still.emit(pose, vc, light);
      if (moves(i)) {
         LIVE.reset();
         moving(i, t, LIVE);
         LIVE.emit(pose, vc, light);
      }
   }

   private static boolean moves(int i) {
      return i == 5 || i == 8 || i == 12 || i == 13 || i == 14;
   }

   private static void still(int i, Mesh b) {
      switch (i) {
         case 0 -> topHat(b);
         case 1 -> fedora(b);
         case 2 -> beret(b);
         case 3 -> crown(b);
         case 4 -> cowboy(b);
         case 5 -> wizard(b);
         case 6 -> cap(b);
         case 7 -> beanie(b);
         case 8 -> party(b);
         case 9 -> chef(b);
         case 10 -> viking(b);
         case 11 -> pirate(b);
         case 12 -> santa(b);
         case 14 -> propeller(b);
         case 15 -> witch(b);
         case 16 -> bucket(b);
         case 17 -> flowers(b);
         case 24 -> kippy(b);
         default -> {
         }
      }
   }

   private static void moving(int i, float t, Mesh b) {
      switch (i) {
         case 5 -> wizardStars(b, t);
         case 8 -> partyPom(b, t);
         case 12 -> santaTail(b, t);
         case 13 -> halo(b, t);
         case 14 -> blades(b, t);
         case 18 -> PetModels.lying(b, t, PetModels.Pet.CAT);
         case 19 -> PetModels.lying(b, t, PetModels.Pet.FOX);
         case 20 -> PetModels.lying(b, t, PetModels.Pet.DOG);
         case 21 -> PetModels.lying(b, t, PetModels.Pet.BUNNY);
         case 22 -> PetModels.frog(b, t);
         case 23 -> PetModels.penguin(b, t);
         default -> {
         }
      }
   }

   private static float[] r(float... v) {
      return v;
   }

   // ---------------- still parts ----------------

   private static void topHat(Mesh b) {
      int c = 0x2B2933;
      b.mat(Mesh.FELT);
      b.brim(-2.5F, 9, 3, 13.5F, 5, 1, 2.0F, -0.4F, -0.4F, c);
      b.crown(c, r(-2, 9.4F, 3), r(5, 8.9F, 3), r(13, 9.3F, 3), r(17, 10.2F, 3.4F), r(17.8F, 9.6F, 3.2F));
      b.mat(Mesh.CLOTH);
      b.crown(0xB3263A, r(-1.4F, 9.75F, 3.1F), r(2.6F, 9.5F, 3.1F));
      b.crown(0xD9485A, r(-1.5F, 9.9F, 3.1F), r(-1.0F, 9.9F, 3.1F));
      b.mat(Mesh.METAL);
      frame(b, 0, 0.6F, -10.0F, 2.2F, 1.8F, 0.6F, 0xF0C24A);
      // A playing card and a small feather tucked in the band.
      b.mat(Mesh.PLAIN);
      b.push();
      b.m.translate(10.1F, 1.5F, -1).rotateX(0.25F);
      b.box(-0.2F, -1.5F, -1.6F, 0.2F, 4.5F, 1.8F, 0xF6F2EA);
      b.box(0.2F, 0.9F, -0.5F, 0.3F, 2.3F, 0.7F, 0xC8283C);
      b.pop();
   }

   /** Square buckle: four bars around an opening, on a face at z. */
   private static void frame(Mesh b, float x, float y, float z, float hw, float hh, float t, int c) {
      b.box(x - hw, y + hh - t, z - 0.4F, x + hw, y + hh, z + 0.3F, c);
      b.box(x - hw, y - hh, z - 0.4F, x + hw, y - hh + t, z + 0.3F, c);
      b.box(x - hw, y - hh, z - 0.4F, x - hw + t, y + hh, z + 0.3F, c);
      b.box(x + hw - t, y - hh, z - 0.4F, x + hw, y + hh, z + 0.3F, c);
   }

   /** Crown with a long dent pressed into its top and a pinched front (fedora, cowboy hat). */
   private static void dented(Mesh b, float y0, float y1, float h0, float h1, int c) {
      b.crown(c, r(y0, h0, 3), r(y1 - 2, h1 + 0.5F, 3), r(y1 - 1.2F, h1 - 0.5F, 3));
      for (int s = -1; s <= 1; s += 2) {
         b.soft(Math.min(s * 1.5F, s * h1), y1 - 3.2F, -h1 + 1, Math.max(s * 1.5F, s * h1), y1 + 0.8F, h1, 1.2F, c);
      }
      b.soft(-h1 + 2, y1 - 3.2F, h1 - 4, h1 - 2, y1 + 0.2F, h1 + 0.2F, 1.1F, c);
   }

   private static void fedora(Mesh b) {
      int c = 0x7A6552;
      b.mat(Mesh.FELT);
      b.brim(-2.5F, 9, 3, 14, 5, 0.9F, 1.2F, -1.6F, 2.2F, c);
      dented(b, -2, 9, 9.5F, 7.8F, c);
      b.mat(Mesh.CLOTH);
      b.crown(0x2C2430, r(-1.7F, 9.8F, 3.1F), r(1.8F, 9.45F, 3.1F));
      // Bow and feather on the side.
      b.soft(9.5F, -1.2F, -2.2F, 10.6F, 1.4F, 2.2F, 0.4F, 0x3B3040);
      b.box(10.4F, -1.4F, -0.5F, 10.9F, 1.6F, 0.5F, 0x211A26);
      feather(b, 10.4F, 0.5F, 1.2F, 0xC23A44, 0xF0B24A);
   }

   private static void feather(Mesh b, float x, float y, float z, int c, int tip) {
      b.push();
      b.mat(Mesh.FUR);
      b.m.translate(x, y, z).rotateX(0.5F).rotateZ(-0.12F);
      b.taper(0, 0, 0, 0.25F, 0.5F, 0, 0.3F, 4, 0.3F, 1.4F, c);
      b.taper(0, 0.3F, 4, 0.3F, 1.4F, 0, 0.9F, 7, 0.25F, 1.1F, c);
      b.taper(0, 0.9F, 7, 0.25F, 1.1F, 0, 1.8F, 10, 0.1F, 0.2F, tip);
      b.mat(Mesh.PLAIN);
      b.box(-0.35F, -0.6F, -0.15F, 0.35F, 6.5F, 0.15F, 0xF4EAD8);
      b.pop();
   }

   private static void beret(Mesh b) {
      int c = 0xB02A3C;
      b.mat(Mesh.LEATHER);
      b.crown(0x5E1522, r(-3.6F, 9.6F, 3), r(-1.6F, 9.6F, 3));
      b.mat(Mesh.FELT);
      b.push();
      b.m.rotateZ(0.13F);
      b.crown(c, r(-2, 9.4F, 3, 0.5F, 0), r(0.2F, 12.2F, 4.5F, 1.6F, 0.6F), r(2.6F, 12.4F, 4.8F, 1.9F, 0.7F),
         r(4.8F, 10.2F, 4.4F, 1.7F, 0.6F), r(6, 6.2F, 3, 1.3F, 0.4F), r(6.4F, 2.2F, 1, 1, 0.3F));
      b.taper(1, 0.3F, 6.2F, 0.6F, 0.6F, 1.8F, 0.3F, 8.4F, 0.35F, 0.35F, 0x7E1A2A);
      b.pop();
      b.mat(Mesh.METAL);
      b.soft(-7.4F, -3.4F, -10.1F, -5.2F, -1.6F, -9.4F, 0.5F, 0xF0C24A);
   }

   private static void crown(Mesh b) {
      int g = 0xF2BE3C;
      int light = 0xFFE08A;
      b.mat(Mesh.CLOTH);
      b.crown(0x8A2440, r(-2.6F, 9.0F, 2.6F), r(3.0F, 8.6F, 2.8F), r(6.2F, 6.4F, 2.6F), r(7.2F, 3, 1.4F));
      b.mat(Mesh.METAL);
      b.crown(g, r(-3.6F, 9.9F, 2.4F), r(0.6F, 9.9F, 2.4F));
      b.crown(light, r(-3.9F, 10.3F, 2.5F), r(-2.9F, 10.3F, 2.5F));
      b.crown(light, r(-0.2F, 10.2F, 2.5F), r(0.8F, 10.2F, 2.5F));
      int[] gems = {0xE0304E, 0x3E7BF0, 0x34C878, 0xB04AE8};
      for (int side = 0; side < 4; side++) {
         b.push();
         b.m.rotateY((float)(Math.PI / 2) * side);
         for (int k = -1; k <= 1; k++) {
            float x = k * 6.6F;
            float h = k == 0 ? 8.4F : 6.2F;
            b.mat(Mesh.METAL);
            b.taper(x, -9.4F, 0.7F, 2.3F, 0.5F, x, -9.9F, h - 1.6F, 0.7F, 0.45F, g);
            b.soft(x - 1, h - 2, -10.9F, x + 1, h, -8.9F, 0.55F, light);
            b.mat(Mesh.PLAIN);
            b.fade(0.35F);
            b.soft(x - 1.2F, -2.7F, -10.9F, x + 1.2F, -0.4F, -9.6F, 0.6F, gems[(side + k + 4) % 4]);
            b.fade(0.18F);
         }
         b.pop();
      }
   }

   private static void cowboy(Mesh b) {
      int c = 0x9A6236;
      b.mat(Mesh.LEATHER);
      b.brim(-2.6F, 9, 3, 16.5F, 7, 1, 6.5F, -1.2F, -0.6F, c);
      dented(b, -2, 10, 9.6F, 7.4F, c);
      b.crown(0x4A2A18, r(-1.8F, 9.9F, 3.1F), r(0.9F, 9.6F, 3.1F));
      b.mat(Mesh.METAL);
      for (int k = -2; k <= 2; k++) {
         if (k != 0) {
            b.soft(k * 3.2F - 0.7F, -1.2F, -10.3F, k * 3.2F + 0.7F, 0.2F, -9.6F, 0.35F, 0xD9DEE8);
         }
      }
      star(b, 0, 0.1F, -10.2F, 2.4F, 0xF2C24A);
   }

   /** Five-pointed star lying on a face at z. */
   private static void star(Mesh b, float x, float y, float z, float s, int c) {
      for (int k = 0; k < 5; k++) {
         b.push();
         b.m.translate(x, y, z).rotateZ((float)(Math.PI * 2 / 5) * k);
         b.taper(0, 0, 0, s * 0.38F, 0.35F, 0, 0, s, 0.05F, 0.12F, c);
         b.pop();
      }
   }

   private static void wizard(Mesh b) {
      int c = 0x4A3AA8;
      b.mat(Mesh.CLOTH);
      b.brim(-2.6F, 9, 3, 16, 6, 1, -1.2F, -0.8F, -1.6F, c);
      b.crown(c, r(-2, 9.7F, 3), r(3, 8.4F, 3), r(8, 6.6F, 2.6F, 0, 0.4F), r(12, 5.2F, 2.2F, 0.3F, 1.2F), r(13, 5.4F, 2.2F, 0.4F, 1.5F),
         r(17, 3.6F, 1.5F, 0.8F, 3.4F), r(20, 2.3F, 1, 1.2F, 5.6F), r(21.6F, 1.2F, 0.5F, 1.4F, 8), r(21.2F, 0.3F, 0.1F, 1.5F, 10));
      b.crown(0xF0C24A, r(-1.8F, 10.0F, 3.1F), r(1.0F, 9.3F, 3.1F));
      b.crown(0x2E2278, r(-1.2F, 10.05F, 3.1F), r(0.4F, 9.6F, 3.1F));
      b.mat(Mesh.METAL);
      frame(b, 0, -0.4F, -10.2F, 2.2F, 2.0F, 0.7F, 0xFFDC7A);
   }

   private static void cap(Mesh b) {
      int c = 0x3462D8;
      b.mat(Mesh.CLOTH);
      b.crown(c, r(-4, 9.6F, 2.6F), r(1, 9.6F, 2.8F), r(4.2F, 8.2F, 3), r(5.8F, 5, 2.4F), r(6.2F, 2, 1));
      // White front panel and logo.
      b.taper(0, -9.2F, -3.6F, 6.2F, 0.7F, 0, -9.2F, 1, 6.2F, 0.7F, 0xF2F4FA);
      b.taper(0, -9.2F, 1, 6.2F, 0.7F, 0, -7.4F, 4.1F, 4.6F, 0.9F, 0xF2F4FA);
      b.mat(Mesh.FELT);
      paw(b, 0, -1.6F, -10.0F, c);
      // Bent visor in five slats.
      b.mat(Mesh.CLOTH);
      for (int k = -2; k <= 2; k++) {
         float y = -3.4F - k * k * 0.45F;
         float reach = k == 0 ? 17.4F : Math.abs(k) == 1 ? 17 : 15.6F;
         b.push();
         b.m.translate(k * 3.5F, y, 0).rotateZ(-k * 0.13F);
         b.box(-1.95F, 0, -reach, 1.95F, 1, -9, 0x274CB0);
         b.box(-1.95F, -0.05F, -reach - 0.35F, 1.95F, 0.6F, -reach, 0xF2F4FA);
         b.pop();
      }
      b.soft(-1, 5.8F, -1, 1, 7.2F, 1, 0.4F, 0xF2F4FA);
      // Strap and gap at the back.
      b.mat(Mesh.LEATHER);
      b.box(-4, -3.8F, 9.5F, 4, -2.4F, 10, 0x1E2C60);
   }

   private static void paw(Mesh b, float x, float y, float z, int c) {
      b.box(x - 1.3F, y - 1.4F, z - 0.25F, x + 1.3F, y + 0.4F, z + 0.4F, c);
      b.box(x - 0.8F, y + 0.4F, z - 0.25F, x + 0.8F, y + 0.8F, z + 0.4F, c);
      b.box(x - 2.4F, y + 0.4F, z - 0.25F, x - 1.4F, y + 1.6F, z + 0.4F, c);
      b.box(x - 1.0F, y + 1.3F, z - 0.25F, x - 0.1F, y + 2.6F, z + 0.4F, c);
      b.box(x + 0.1F, y + 1.3F, z - 0.25F, x + 1.0F, y + 2.6F, z + 0.4F, c);
      b.box(x + 1.4F, y + 0.4F, z - 0.25F, x + 2.4F, y + 1.6F, z + 0.4F, c);
   }

   private static void beanie(Mesh b) {
      b.mat(Mesh.KNIT);
      b.crown(0x3E9C72, r(-1, 9.9F, 3), r(3, 9.7F, 3.2F), r(6, 8.2F, 3.4F), r(8.2F, 5.4F, 2.6F), r(9, 2.4F, 1.2F));
      b.crown(0xF2EBDD, r(1.2F, 9.98F, 3.05F), r(2.6F, 9.86F, 3.15F));
      // Folded cuff with ribs.
      b.crown(0x2C7756, r(-5, 10.2F, 3), r(-4.6F, 10.7F, 3.2F), r(-0.8F, 10.7F, 3.2F), r(-0.3F, 10.1F, 3));
      b.mat(Mesh.LEATHER);
      b.box(4.4F, -4, -11, 8, -1.8F, -10.5F, 0xB87A46);
      pom(b, 0, 11.4F, 0, 3.1F, 0xF6F0E4);
   }

   /** Fluffy ball: a soft cube wrapped in tufts. */
   private static void pom(Mesh b, float x, float y, float z, float s, int c) {
      b.mat(Mesh.FUR);
      b.push();
      b.m.translate(x, y, z);
      b.soft(-s, -s, -s, s, s, s, s * 0.55F, c);
      float o = s * 1.32F;
      for (int k = 0; k < 4; k++) {
         b.push();
         b.m.rotateY((float)(Math.PI / 2) * k + 0.4F);
         b.tuft(-s * 0.75F, -s * 0.2F, s * 0.8F, s * 0.75F, -s * 0.2F, s * 0.8F, s * 0.75F, s * 0.7F, o, -s * 0.75F, s * 0.7F, o, 12, c);
         b.tuft(-s * 0.75F, s * 0.2F, s * 0.8F, s * 0.75F, s * 0.2F, s * 0.8F, s * 0.75F, -s * 0.7F, o, -s * 0.75F, -s * 0.7F, o, 12, c);
         b.tuft(-s * 0.6F, s * 0.8F, s * 0.3F, s * 0.6F, s * 0.8F, s * 0.3F, s * 0.6F, o, s * 0.7F, -s * 0.6F, o, s * 0.7F, 10, c);
         b.pop();
      }
      b.pop();
   }

   private static void party(Mesh b) {
      b.mat(Mesh.PLAIN);
      b.push();
      b.m.rotateZ(0.12F).translate(0, -0.6F, 0);
      int[] stripes = {0xFF6FAE, 0xFFF1C9, 0x6CC6F5, 0xFFF1C9, 0xFF6FAE, 0xFFF1C9, 0x9C7BF0, 0xFFF1C9};
      for (int k = 0; k < 8; k++) {
         float y0 = -0.4F + k * 2.3F;
         float r0 = 8.4F * (1 - k / 8.6F);
         float r1 = 8.4F * (1 - (k + 1) / 8.6F);
         b.round(12, stripes[k], y0, r0, y0 + 2.3F, r1);
      }
      // Confetti dots and a frilled edge.
      int[] dots = {0x6CC6F5, 0xFF6FAE, 0xFFC93C, 0x9C7BF0};
      for (int k = 0; k < 12; k++) {
         float y = 1.6F + (k % 3) * 4.0F;
         float rad = 8.4F * (1 - y / 19.8F);
         b.push();
         b.m.rotateY(k * 1.31F).translate(0, y, -rad * 0.985F).rotateX(-0.42F);
         b.box(-0.6F, -0.6F, -0.4F, 0.6F, 0.6F, 0.3F, dots[k % 4]);
         b.pop();
      }
      for (int k = 0; k < 12; k++) {
         b.push();
         b.m.rotateY((float)Math.PI * 2 * k / 12);
         b.soft(-1.6F, -1.2F, 7.4F, 1.6F, 0.6F, 9.2F, 0.6F, k % 2 == 0 ? 0xFFC93C : 0xFFE9A6);
         b.pop();
      }
      b.pop();
   }

   private static void chef(Mesh b) {
      int w = 0xF7F5F0;
      b.mat(Mesh.CLOTH);
      b.crown(0xFFFFFF, r(-4, 9.7F, 2.8F), r(3.2F, 9.9F, 2.8F));
      b.crown(0xE4E0D8, r(2.6F, 10.05F, 2.8F), r(3.5F, 10.05F, 2.8F));
      b.crown(w, r(3.2F, 9.5F, 3), r(6, 10.4F, 4.6F), r(12, 10.6F, 5), r(15, 9, 4.6F), r(16.4F, 6, 3), r(16.8F, 3, 1.4F));
      // Puffs around the top.
      b.fade(0.10F);
      for (int k = 0; k < 8; k++) {
         b.push();
         b.m.rotateY((float)(Math.PI / 4) * k + 0.2F);
         b.soft(-4.7F, 4.2F + k % 2, 6.5F, 4.7F, 13.6F + k % 2, 13.0F, 2.4F, k % 2 == 0 ? 0xFFFFFF : w);
         b.pop();
      }
      b.fade(0.18F);
      // Pleats on the band.
      for (int side = 0; side < 4; side++) {
         b.push();
         b.m.rotateY((float)(Math.PI / 2) * side);
         for (int k = -3; k <= 3; k++) {
            b.box(k * 2 - 0.25F, -3.8F, -9.95F, k * 2 + 0.25F, 2.6F, -9.6F, 0xE9E5DD);
         }
         b.pop();
      }
   }

   private static void viking(Mesh b) {
      int m = 0xA3ABB8;
      int gold = 0xD9A441;
      b.mat(Mesh.METAL);
      b.crown(m, r(-3.5F, 9.6F, 3), r(1, 9.5F, 3.2F), r(4.6F, 7.8F, 3.2F), r(7, 4.6F, 2.2F), r(7.8F, 1.6F, 0.8F));
      b.crown(gold, r(-4.6F, 10.1F, 3), r(-1.6F, 10.1F, 3));
      // Ridge over the top, both ways, with rivets.
      for (int k = 0; k < 2; k++) {
         b.push();
         b.m.rotateY((float)(Math.PI / 2) * k);
         b.crown(gold, r(-2, 1.2F, 0.2F, 0, -9.3F), r(1, 1.2F, 0.2F, 0, -9.0F), r(4.8F, 1.2F, 0.2F, 0, -7.2F), r(7.3F, 1.2F, 0.2F, 0, -4), r(8.3F, 1.2F, 0.2F));
         b.crown(gold, r(-2, 1.2F, 0.2F, 0, 9.3F), r(1, 1.2F, 0.2F, 0, 9.0F), r(4.8F, 1.2F, 0.2F, 0, 7.2F), r(7.3F, 1.2F, 0.2F, 0, 4), r(8.3F, 1.2F, 0.2F));
         b.pop();
      }
      for (int side = 0; side < 4; side++) {
         b.push();
         b.m.rotateY((float)(Math.PI / 2) * side);
         for (int k = -1; k <= 1; k++) {
            b.soft(k * 5 - 0.7F, -3.8F, -10.7F, k * 5 + 0.7F, -2.4F, -10, 0.35F, 0xF6DC96);
         }
         b.pop();
      }
      b.taper(0, -9.9F, -4.4F, 1.2F, 0.5F, 0, -10.1F, -9, 0.9F, 0.4F, gold);
      // Curved horns, dark at the tip.
      for (int s = -1; s <= 1; s += 2) {
         b.mat(Mesh.METAL);
         b.soft(s < 0 ? -11.4F : 9, -1.6F, -2.6F, s < 0 ? -9 : 11.4F, 3.6F, 2.6F, 0.8F, gold);
         b.mat(Mesh.LEATHER);
         b.push();
         b.m.translate(s * 11, 1, 0).rotateZ(-s * 1.25F);
         float[] w = {2.1F, 1.9F, 1.65F, 1.3F, 0.85F, 0.15F};
         for (int k = 0; k < 5; k++) {
            int c = k < 3 ? 0xF1E7CF : k == 3 ? 0xCDB68E : 0x7A6248;
            b.taper(0, 0, 0, w[k], w[k], 0, 0, 3.2F, w[k + 1], w[k + 1], c);
            b.m.translate(0, 3.0F, 0).rotateZ(s * 0.36F);
         }
         b.pop();
      }
   }

   private static void pirate(Mesh b) {
      int c = 0x2A2632;
      int trim = 0xE2B23E;
      b.mat(Mesh.FELT);
      b.crown(c, r(-3.4F, 9.6F, 3), r(3, 9.2F, 3.2F), r(6.6F, 7.4F, 3), r(8, 4, 2));
      // Turned-up brim: a tall front with a point in the middle, a lower back.
      for (int s = -1; s <= 1; s += 2) {
         flap(b, s * 14.5F, -1.2F, -3, 3.2F, 0, -11.2F, 11, c, trim);
         flap(b, s * 14.5F, -1.2F, 3, 3.2F, 0, 11.2F, 6, c, trim);
      }
      b.mat(Mesh.CLOTH);
      b.crown(0xA32638, r(-4.6F, 9.75F, 3), r(-2.6F, 9.75F, 3));
      // Skull and crossed bones.
      b.mat(Mesh.PLAIN);
      int w = 0xF3EFE4;
      b.push();
      b.m.translate(0, 3.8F, -12.3F);
      b.soft(-2.2F, -0.4F, -0.9F, 2.2F, 3.6F, 0.6F, 0.7F, w);
      b.box(-1.2F, -1.6F, -0.7F, 1.2F, 0, 0.5F, w);
      for (int s = -1; s <= 1; s += 2) {
         b.box(s * 1.05F - 0.65F, 0.8F, -1.0F, s * 1.05F + 0.65F, 2.1F, -0.6F, 0x1A1720);
         b.push();
         b.m.translate(0, -1.6F, 0.1F).rotateZ(s * 1.05F);
         b.box(-0.45F, -4, -0.3F, 0.45F, 4, 0.3F, w);
         b.box(-1, 3.4F, -0.35F, 1, 4.4F, 0.35F, w);
         b.box(-1, -4.4F, -0.35F, 1, -3.4F, 0.35F, w);
         b.pop();
      }
      b.box(-0.3F, 0.1F, -1.0F, 0.3F, 0.8F, -0.6F, 0x1A1720);
      b.pop();
      feather(b, 9.4F, 3, 4, 0xF0ECE2, 0xE5574F);
   }

   /** Half of an upturned brim, from the hat's side corner to the middle, with a gold edge. */
   private static void flap(Mesh b, float x0, float y0, float z0, float h0, float x1, float z1, float h1, int c, int trim) {
      int n = 4;
      for (int k = 0; k < n; k++) {
         float a = k / (float)n;
         float d = (k + 1) / (float)n;
         float ax = x0 + (x1 - x0) * a, dx = x0 + (x1 - x0) * d;
         // Hugs the crown: bulges out between the corner and the middle.
         float az = z0 + (z1 - z0) * (float)Math.sin(a * Math.PI / 2), dz = z0 + (z1 - z0) * (float)Math.sin(d * Math.PI / 2);
         float ah = h0 + (h1 - h0) * a * a, dh = h0 + (h1 - h0) * d * d;
         slab(b, ax, az, dx, dz, y0 - 1.8F * a, y0 - 1.8F * d, y0 + ah, y0 + dh, 0.6F, c);
         slab(b, ax, az, dx, dz, y0 + ah, y0 + dh, y0 + ah + 0.9F, y0 + dh + 0.9F, 0.85F, trim);
      }
   }

   /** Upright piece between two ground points with its own height at each end. */
   private static void slab(Mesh b, float ax, float az, float dx, float dz, float ay0, float dy0, float ay1, float dy1, float t, int c) {
      float len = (float)Math.hypot(dx - ax, dz - az);
      b.push();
      b.m.translate(ax, 0, az).rotateY((float)Math.atan2(-(dz - az), dx - ax));
      b.wedge(0, len, ay0, ay1, dy0, dy1, t, c);
      b.pop();
   }

   private static void santa(Mesh b) {
      int c = 0xCC2A38;
      b.mat(Mesh.FELT);
      b.crown(c, r(-3, 9.6F, 3), r(3, 9.2F, 3), r(6.8F, 7.6F, 2.8F, 0.6F, 0.6F), r(9.4F, 5.6F, 2.2F, 2, 1.4F), r(10.6F, 3.6F, 1.6F, 3.8F, 2.2F));
      b.mat(Mesh.FUR);
      b.fade(0.10F);
      b.crown(0xFAF7F2, r(-5.2F, 9.9F, 3), r(-4.4F, 11, 3.4F), r(-1.8F, 11, 3.4F), r(-0.9F, 10, 3));
      for (int side = 0; side < 4; side++) {
         b.push();
         b.m.rotateY((float)(Math.PI / 2) * side);
         b.tuft(-7.6F, -2.2F, -10.9F, 7.6F, -2.2F, -10.9F, 7.8F, -0.2F, -11.3F, -7.8F, -0.2F, -11.3F, 30, 0xFFFFFF);
         b.tuft(-7.6F, -3.8F, -10.9F, 7.6F, -3.8F, -10.9F, 7.8F, -5.8F, -11.3F, -7.8F, -5.8F, -11.3F, 30, 0xFFFFFF);
         b.pop();
      }
   }

   private static void propeller(Mesh b) {
      int[] cs = {0xE84A4A, 0xF4C430, 0x3F86E8, 0x3FB565};
      b.mat(Mesh.CLOTH);
      b.crown(0xF4F1EA, r(-4, 9.55F, 2.6F), r(-2.6F, 9.55F, 2.6F));
      for (int k = 0; k < 4; k++) {
         b.push();
         b.m.rotateY((float)(Math.PI / 2) * k);
         b.quarter(cs[k], new float[][]{r(-3, 9.6F, 2.6F), r(1, 9.6F, 2.8F), r(4.2F, 8.2F, 3), r(5.8F, 5, 2.4F), r(6.3F, 0.4F, 0.1F)});
         b.pop();
      }
      b.box(-6.4F, -3.9F, -14, 6.4F, -3.0F, -9.4F, 0xE84A4A);
      b.box(-6.4F, -3.95F, -14.4F, 6.4F, -3.2F, -14, 0xF4F1EA);
      b.mat(Mesh.METAL);
      b.soft(-1.4F, 5.6F, -1.4F, 1.4F, 7, 1.4F, 0.4F, 0xF4C430);
      b.box(-0.45F, 7, -0.45F, 0.45F, 9.6F, 0.45F, 0xB8BEC9);
   }

   private static void witch(Mesh b) {
      int c = 0x3A2A4E;
      b.mat(Mesh.FELT);
      b.brim(-2.6F, 9, 3, 17, 7, 1, -2.2F, -0.6F, 1.0F, c);
      b.crown(c, r(-2, 9.7F, 3), r(2.5F, 8.6F, 3), r(7, 6.8F, 2.6F, -0.3F), r(10.6F, 5.6F, 2.2F, -0.8F), r(11.4F, 6, 2.3F, -0.6F),
         r(15, 4.2F, 1.7F, 0.6F), r(18, 2.8F, 1.1F, 2.8F), r(19.6F, 1.8F, 0.7F, 5.2F), r(19.2F, 0.9F, 0.3F, 7.6F), r(17.8F, 0.2F, 0.05F, 9.2F));
      b.mat(Mesh.CLOTH);
      b.crown(0x8C46C8, r(-1.7F, 10.0F, 3.1F), r(1.8F, 9.05F, 3.05F));
      b.mat(Mesh.METAL);
      frame(b, 0, 0, -10.1F, 2.4F, 2.2F, 0.7F, 0xF0C24A);
      // Stitched patch.
      b.mat(Mesh.CLOTH);
      b.push();
      b.m.translate(3.6F, 4.6F, -8.05F).rotateX(-0.36F).rotateZ(0.2F);
      b.box(-1.7F, -1.7F, -0.3F, 1.7F, 1.7F, 0.3F, 0x6FA85A);
      b.mat(Mesh.PLAIN);
      for (int k = -1; k <= 1; k++) {
         b.box(k * 1.1F - 0.2F, 1.3F, -0.5F, k * 1.1F + 0.2F, 2.2F, 0, 0xE8E0C8);
         b.box(k * 1.1F - 0.2F, -2.2F, -0.5F, k * 1.1F + 0.2F, -1.3F, 0, 0xE8E0C8);
      }
      b.pop();
   }

   private static void bucket(Mesh b) {
      int c = 0xDCC79C;
      b.mat(Mesh.CLOTH);
      b.crown(c, r(-3, 9.7F, 3), r(5, 8.5F, 3), r(5.9F, 7.7F, 2.8F));
      // Sloped brim with stitched rings.
      b.brim(-3.4F, 9.3F, 3, 13.6F, 4.6F, 0.8F, -3.6F, -3.0F, -3.0F, c);
      b.crown(0xB39A6A, r(-2.6F, 9.95F, 3.05F), r(-1.8F, 9.85F, 3.05F));
      b.crown(0xB39A6A, r(4.3F, 8.85F, 3.05F), r(4.9F, 8.75F, 3.05F));
      b.mat(Mesh.METAL);
      for (int s = -1; s <= 1; s += 2) {
         for (int k = -1; k <= 1; k += 2) {
            b.box(s < 0 ? -9.6F : 9, 1.6F, k * 2 - 0.5F, s < 0 ? -9 : 9.6F, 2.6F, k * 2 + 0.5F, 0x8A7A5A);
         }
      }
      // Small daisy on the front.
      b.push();
      b.m.translate(4.2F, 0.6F, -9.3F).rotateX((float)(-Math.PI / 2) + 0.15F);
      flower(b, 0.85F, 0xFFFFFF, 0xF6C32E);
      b.pop();
   }

   private static void flowers(Mesh b) {
      // Braided vine.
      b.mat(Mesh.STRAW);
      b.crown(0x5C8A3A, r(-2.6F, 9.7F, 3), r(-1.0F, 10.2F, 3.2F), r(0.4F, 9.8F, 3));
      int[] cs = {0xFF8FB8, 0xFFFFFF, 0xB58CF2, 0xFFD15C, 0xFF7A6B};
      for (int k = 0; k < 16; k++) {
         double a = Math.PI * 2 * k / 16;
         float x = (float)Math.sin(a);
         float z = (float)-Math.cos(a);
         float rad = 9.9F / Math.max(Math.abs(x), Math.max(Math.abs(z), (Math.abs(x) + Math.abs(z)) * 0.6F));
         b.push();
         b.m.translate(x * rad, -0.7F + (k % 2) * 0.7F, z * rad).rotateY((float)-a);
         if (k % 2 == 0) {
            b.push();
            b.m.rotateX(-1.05F);
            flower(b, k % 4 == 0 ? 1.45F : 1.1F, cs[k / 2 % 5], k / 2 % 5 == 3 ? 0xE8803A : 0xF6C32E);
            b.pop();
         } else {
            b.mat(Mesh.FUR);
            leaf(b, -1.0F, 0.5F);
            leaf(b, 1.0F, -0.4F);
            b.mat(Mesh.PLAIN);
            b.soft(-0.7F, 0.2F, -1.5F, 0.7F, 1.6F, -0.1F, 0.35F, cs[(k / 2 + 2) % 5]);
         }
         b.pop();
      }
   }

   private static void leaf(Mesh b, float side, float tilt) {
      b.push();
      b.m.rotateZ(-side).rotateX(-0.5F + tilt * 0.3F);
      b.taper(0, 0, 0, 0.4F, 0.2F, 0, 0, 1.6F, 1.0F, 0.25F, 0x5FA046);
      b.taper(0, 0, 1.6F, 1.0F, 0.25F, 0, -0.2F, 3.6F, 0.1F, 0.1F, 0x7DBE5C);
      b.pop();
   }

   /** Six petals around a raised middle, facing up. */
   private static void flower(Mesh b, float s, int petal, int mid) {
      b.mat(Mesh.PLAIN);
      b.fade(0.3F);
      for (int k = 0; k < 6; k++) {
         b.push();
         b.m.rotateY((float)(Math.PI / 3) * k).translate(0, 0, s * 0.6F).rotateX(-0.35F);
         b.box(-0.75F * s, 0, 0, 0.75F * s, 0.45F * s, 1.45F * s, petal);
         b.box(-0.45F * s, 0.02F, 1.45F * s, 0.45F * s, 0.42F * s, 1.75F * s, petal);
         b.pop();
      }
      b.fade(0.18F);
      b.box(-0.75F * s, 0.1F, -0.75F * s, 0.75F * s, 0.8F * s, 0.75F * s, mid);
      b.box(-0.45F * s, 0.8F * s, -0.45F * s, 0.45F * s, 1.0F * s, 0.45F * s, mid);
   }

   /** Wide straw cone with a bound rim, a ribbon and a chin cord. */
   private static void kippy(Mesh b) {
      b.fade(0.12F);
      b.mat(Mesh.RADIAL, 1.4F);
      b.round(24, 0xEBCB86, -4.2F, 21, 0.6F, 15.4F, 5.4F, 9.6F, 9.6F, 4, 12, 0);
      b.mat(Mesh.STRAW);
      b.round(24, 0xC79B55, -5.2F, 21.1F, -4.7F, 21.7F, -3.9F, 21.5F, -3.8F, 20.6F);
      b.mat(Mesh.CLOTH);
      b.round(24, 0xB8323F, 2.2F, 13.9F, 4.4F, 11.25F);
      b.mat(Mesh.STRAW);
      b.round(24, 0xD9B068, 0.2F, 16.1F, 0.9F, 15.3F);
      b.round(24, 0xD9B068, 8.4F, 5.8F, 9.1F, 4.9F);
      b.soft(-0.8F, 11.2F, -0.8F, 0.8F, 12.9F, 0.8F, 0.35F, 0xC79B55);
      // Cord down both cheeks to a bead under the chin.
      b.mat(Mesh.CLOTH);
      for (int s = -1; s <= 1; s += 2) {
         b.taper(s * 9.6F, -1, -17, 0.3F, 0.35F, s * 9.8F, 0, -1, 0.3F, 0.35F, 0x9C2733);
         b.taper(0, -5.2F, -20, 0.3F, 0.35F, s * 9.6F, -1, -16.6F, 0.3F, 0.35F, 0x9C2733);
      }
      b.mat(Mesh.PLAIN);
      b.soft(-0.9F, -21, -6.2F, 0.9F, -19.2F, -4.4F, 0.4F, 0xF0C24A);
   }

   // ---------------- moving parts ----------------

   private static void wizardStars(Mesh b, float t) {
      b.glow(true);
      float[][] at = {{-5.2F, 4.2F, -8.4F, 1.7F}, {4.2F, 7.4F, -7.0F, 1.3F}, {-1.6F, 11.4F, -4.6F, 1.1F}};
      for (int k = 0; k < at.length; k++) {
         float s = at[k][3] * (1 + 0.14F * (float)Math.sin(t * 2.6F + k * 2.1F));
         b.push();
         b.m.translate(at[k][0], at[k][1], at[k][2]).rotateX(-0.3F).rotateZ((float)Math.sin(t * 0.8F + k) * 0.25F);
         star(b, 0, 0, 0, s, 0xFFE27A);
         b.pop();
      }
      // Sparkles circling the tip.
      for (int k = 0; k < 3; k++) {
         float a = t * 1.1F + k * 2.094F;
         float y = 15 + 3 * (float)Math.sin(t * 0.9F + k * 1.7F);
         float s = 0.55F + 0.3F * (float)Math.sin(t * 5 + k * 2);
         float x = 7.5F * (float)Math.cos(a);
         float z = 3 + 7.5F * (float)Math.sin(a);
         b.box(x - s, y - 0.22F, z - 0.22F, x + s, y + 0.22F, z + 0.22F, 0xD9C8FF);
         b.box(x - 0.22F, y - s, z - 0.22F, x + 0.22F, y + s, z + 0.22F, 0xD9C8FF);
      }
      b.glow(false);
   }

   private static void partyPom(Mesh b, float t) {
      b.push();
      b.m.rotateZ(0.12F + (float)Math.sin(t * 2.2F) * 0.015F);
      pom(b, 0, 18.4F, 0, 2.1F, 0xFFC93C);
      b.pop();
   }

   private static void santaTail(Mesh b, float t) {
      int c = 0xCC2A38;
      float sw = (float)Math.sin(t * 1.8F);
      b.push();
      b.m.translate(3.8F, 10.0F, 2.2F).rotateZ(-1.05F).rotateX(sw * 0.06F);
      b.mat(Mesh.FELT);
      float[] w = {3.7F, 3.0F, 2.4F, 1.8F, 1.3F};
      for (int k = 0; k < 4; k++) {
         b.crown(c, r(-0.8F, w[k], w[k] * 0.45F), r(3.2F, w[k + 1], w[k + 1] * 0.45F));
         b.m.translate(0, 3.0F, 0).rotateZ(-0.42F).rotateX(sw * 0.05F * (k + 1));
      }
      pom(b, 0, 1.6F, 0, 2.3F, 0xFDFBF7);
      b.pop();
   }

   private static void halo(Mesh b, float t) {
      b.push();
      b.m.translate(0, 6.5F + (float)Math.sin(t * 1.8F) * 0.8F, 0).rotateX(0.10F * (float)Math.sin(t * 1.1F)).rotateZ(0.10F * (float)Math.cos(t * 1.1F)).rotateY(t * 0.5F);
      b.glow(true);
      // Ring of 16 pieces, brighter on its inner edge, with a light running round it.
      for (int k = 0; k < 16; k++) {
         float run = 0.5F + 0.5F * (float)Math.sin(t * 2.4F - k * (float)Math.PI / 4);
         int c = 0xFF0000 | (int)(208 + 38 * run) << 8 | (int)(96 + 110 * run);
         b.push();
         b.m.rotateY((float)Math.PI * 2 * k / 16);
         b.box(-1.85F, -0.6F, 7.6F, 1.85F, 0.6F, 9.2F, c);
         b.box(-1.55F, -0.25F, 7.2F, 1.55F, 0.25F, 7.7F, 0xFFF8DC);
         b.pop();
      }
      for (int k = 0; k < 4; k++) {
         float up = (t * 0.45F + k * 0.25F) % 1.0F;
         float s = 0.5F * (float)Math.sin(up * Math.PI);
         double a = k * 1.9 + Math.floor(t * 0.45F + k * 0.25F) * 2.3;
         float x = 8.4F * (float)Math.cos(a), z = 8.4F * (float)Math.sin(a), y = 1 + up * 5;
         b.box(x - s, y - s, z - s, x + s, y + s, z + s, 0xFFF0B0);
      }
      b.glow(false);
      b.pop();
   }

   private static void blades(Mesh b, float t) {
      b.push();
      b.m.translate(0, 9.2F, 0).rotateY(t * 7.0F);
      b.mat(Mesh.PLAIN);
      b.soft(-1, -0.6F, -1, 1, 1.2F, 1, 0.4F, 0xE84A4A);
      int[] cs = {0xF4C430, 0x3F86E8};
      for (int k = 0; k < 2; k++) {
         b.push();
         b.m.rotateY((float)Math.PI * k).rotateX(0.35F);
         b.soft(0.6F, -0.3F, -1.2F, 5.6F, 0.3F, 1.2F, 0.25F, cs[k]);
         b.soft(5, -0.35F, -1.7F, 9.6F, 0.35F, 1.7F, 0.3F, cs[k]);
         b.pop();
      }
      b.pop();
   }
}
