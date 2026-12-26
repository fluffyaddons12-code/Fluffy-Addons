package com.fluffyaddons.features.mogslayers;

import com.fluffyaddons.core.License;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.util.Guard;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * A particle aura for each rank, around you and other Fluffy-Addons users. Made to stay cheap in a full lobby: a shape is
 * drawn a few points at a time every other tick, each point lives just long enough for the next pass, and only the
 * nearest few players get one (fewer still when FPS is low). The points stand still, so they never check for blocks.
 */
final class AuraParticles {
   private static final int STEP = 2;
   private static final int MOST = 6;
   private static final double RANGE_SQ = 20 * 20;
   private static final double CLEAR_SQ = 1.5 * 1.5;
   private static final int LOW_FPS = 40;
   private static final float TAU = Mth.TWO_PI;
   private static final int TEST_TICKS = 60;

   private static final ParticleOptions[] MAIN = new ParticleOptions[Aura.COLORS.length];
   private static final ParticleOptions[] FINE = new ParticleOptions[Aura.COLORS.length];
   private static final ParticleOptions[] RAINBOW = new ParticleOptions[12];
   private static final ParticleOptions WHITE = new DustParticleOptions(0xFFFFFF, 0.7F);
   private static final ParticleOptions GOLD = new DustParticleOptions(0xFFC83D, 0.8F);
   private static final ParticleOptions DARK_RED = new DustParticleOptions(0x8A0A0A, 1.0F);

   static {
      for (int i = 0; i < MAIN.length; i++) {
         MAIN[i] = new DustParticleOptions(Aura.COLORS[i], 1.0F);
         FINE[i] = new DustParticleOptions(Aura.COLORS[i], 0.65F);
      }
      for (int i = 0; i < RAINBOW.length; i++) RAINBOW[i] = new DustParticleOptions(Mth.hsvToRgb(i / (float) RAINBOW.length, 0.75F, 1F) & 0xFFFFFF, 0.9F);
   }

   private static final AbstractClientPlayer[] near = new AbstractClientPlayer[MOST];
   private static final int[] nearRank = new int[MOST];
   private static final double[] nearDist = new double[MOST];
   private static int tick;
   private static int testAt = -1;
   private static CameraType testCamera;

   // The player being drawn: feet, body direction, and how high points may go.
   private static ParticleEngine engine;
   private static double px, py, pz;
   private static float sin, cos, top;
   private static int life;
   // Your eyes in first person: no points right in front of them. Far away in third person.
   private static double ex, ey, ez;

   private AuraParticles() {
   }

   static void init() {
      Guard.endTick(AuraParticles::tick);
   }

   private static void tick(Minecraft mc) {
      if (mc.player == null || mc.level == null) {
         testAt = -1;
         return;
      }
      if (mc.isPaused()) return;
      if (testAt >= 0) test(mc);
      if (++tick % STEP != 0 || !Aura.on()) return;
      int step = tick / STEP;
      engine = mc.particleEngine;
      boolean firstPerson = mc.options.getCameraType().isFirstPerson();
      ex = mc.player.getX();
      ey = firstPerson ? mc.player.getEyeY() : 1.0E6;
      ez = mc.player.getZ();
      if (testAt >= 0) {
         draw(mc.player, testAt / TEST_TICKS, step, false);
      } else if (Opts.b(AuraModule.ID, "ownParticles", true)) {
         draw(mc.player, Aura.rank(Aura.own()), step, firstPerson);
      }
      Map<UUID, Aura.Other> others = Aura.others();
      if (!others.isEmpty() && Opts.b(AuraModule.ID, "othersParticles", true) && License.allowed()) {
         int n = nearest(mc.level, mc.player, others, mc.getFps() < LOW_FPS ? 2 : MOST);
         for (int i = 0; i < n; i++) {
            draw(near[i], nearRank[i], step, false);
            near[i] = null;
         }
      }
      engine = null;
   }

   /** Fills {@link #near} with the closest players that have aura, nearest first. */
   private static int nearest(ClientLevel level, AbstractClientPlayer me, Map<UUID, Aura.Other> others, int most) {
      int n = 0;
      for (AbstractClientPlayer p : level.players()) {
         if (p == me) continue;
         double d = p.distanceToSqr(me);
         if (d > RANGE_SQ || n == most && d >= nearDist[n - 1]) continue;
         Aura.Other o = others.get(p.getUUID());
         if (o == null) continue;
         int i = n < most ? n++ : n - 1;
         for (; i > 0 && nearDist[i - 1] > d; i--) {
            near[i] = near[i - 1];
            nearRank[i] = nearRank[i - 1];
            nearDist[i] = nearDist[i - 1];
         }
         near[i] = p;
         nearRank[i] = o.rank();
         nearDist[i] = d;
      }
      return n;
   }

   /** Shows every rank's aura on you, one after the other, seen from behind. Only you see it. */
   static void startTest() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || !Aura.on()) return;
      if (testAt < 0) testCamera = mc.options.getCameraType();
      testAt = 0;
      mc.gui.setScreen(null);
      mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
   }

   private static void test(Minecraft mc) {
      if (++testAt >= TEST_TICKS * MAIN.length || !Aura.on()) {
         testAt = -1;
         mc.options.setCameraType(testCamera);
         return;
      }
      if (testAt % TEST_TICKS == 1) {
         int rank = testAt / TEST_TICKS;
         mc.player.sendOverlayMessage(Component.literal(Aura.TITLES[rank]).withColor(Aura.COLORS[rank]));
      }
   }

   private static void draw(AbstractClientPlayer p, int rank, int t, boolean firstPerson) {
      if (p.isInvisible() || p.isSpectator() || !p.isAlive() || p.isSleeping()) return;
      px = p.getX();
      py = p.getY();
      pz = p.getZ();
      float yaw = p.yBodyRot * Mth.DEG_TO_RAD;
      sin = Mth.sin(yaw);
      cos = Mth.cos(yaw);
      // In first person nothing may float in front of your eyes.
      top = firstPerson ? 0.9F : 10F;
      double dx = px - p.xo, dz = pz - p.zo;
      // Moving: shorter lives, so shapes don't smear into a long trail.
      life = dx * dx + dz * dz > 0.01 ? 4 : 9;
      shape(rank, t);
   }

   private static void shape(int rank, int t) {
      ParticleOptions main = MAIN[rank], fine = FINE[rank];
      float a = t * 0.2F;
      switch (rank) {
         // NPC: a speck of dust now and then.
         case 0 -> {
            if (t % 5 == 0) at(Mth.cos(t * 2.4F) * 0.5F, 0.1F, Mth.sin(t * 2.4F) * 0.5F, fine);
         }
         // Bot: a square scan line going up and down.
         case 1 -> {
            float y = 0.1F + 1.7F * triangle(t / 24F);
            for (int i = 0; i < 8; i++) square(i / 8F, 0.55F, y, fine);
         }
         // Normie: one orb circling the waist.
         case 2 -> orb(a, 0.75F, 0.9F, main, fine);
         // Side Character: two orbs, one high and one low.
         case 3 -> {
            orb(a, 0.7F, 0.5F, main, fine);
            orb(-a, 0.7F, 1.3F, main, fine);
         }
         // Sigma: a ring at the feet and one spiral climbing out of it.
         case 4 -> {
            ring(t, 16, 0.7F, 0.08F, fine);
            spiral(t, 0F, 0.6F, main);
         }
         // Aura Farmer: a circle of crops growing around the feet.
         case 5 -> {
            int plant = t % 8;
            float grow = 0.25F + 0.35F * triangle(t / 40F);
            float x = Mth.cos(plant * TAU / 8) * 0.8F, z = Mth.sin(plant * TAU / 8) * 0.8F;
            for (int i = 0; i < 3; i++) at(x, 0.05F + grow * i, z, i == 2 ? main : fine, 16);
            if (t % 4 == 0) at(x, 0.2F + grow * 2, z, ParticleTypes.HAPPY_VILLAGER, 14);
         }
         // Chad: a double helix.
         case 6 -> {
            spiral(t, 0F, 0.65F, main);
            spiral(t, Mth.PI, 0.65F, main);
         }
         // Main Character: a spotlight, with stardust falling through it.
         case 7 -> {
            ring(t, 20, 0.9F, 0.06F, main);
            float s = t * 2.4F, r = 0.75F * Mth.frac(t * 0.618F);
            moving(Mth.cos(s) * r, 2.5F, Mth.sin(s) * r, -0.11F, ParticleTypes.END_ROD, 20);
            float side = t * 0.7F, h = Mth.frac(t * 0.37F);
            at(Mth.cos(side) * (0.9F - 0.6F * h), h * 2.7F, Mth.sin(side) * (0.9F - 0.6F * h), fine);
         }
         // Gigachad: standing in fire.
         case 8 -> {
            for (int i = 0; i < 2; i++) {
               float s = (t * 2 + i) * 2.4F;
               moving(Mth.cos(s) * 0.6F, 0.05F, Mth.sin(s) * 0.6F, 0.06F, ParticleTypes.FLAME, 14);
            }
            ring(t, 16, 0.75F, 0.06F, main);
         }
         // Terachad: two golden hoops tilting against each other.
         case 9 -> {
            hoop(t, 20, 0.95F, 0.5F, a * 0.3F, main);
            hoop(t, 20, 0.95F, -0.5F, a * 0.3F, main);
         }
         // Mogger: a tornado.
         case 10 -> {
            for (int i = 0; i < 8; i++) {
               float h = Mth.frac(t * 0.045F + i / 8F);
               float s = a * 1.2F + h * 9F;
               at(Mth.cos(s) * (0.35F + h * 0.75F), h * 2.1F, Mth.sin(s) * (0.35F + h * 0.75F), i % 2 == 0 ? main : fine, 10);
            }
         }
         // Mog Lord: red blades circling, points up.
         case 11 -> {
            for (int i = 0; i < 4; i++) {
               float s = a * 0.35F + i * TAU / 4, h = t % 3 * 0.22F;
               float x = Mth.cos(s) * 0.95F, z = Mth.sin(s) * 0.95F;
               at(x, 0.65F + h, z, main, 9);
               at(x, 0.65F + h + 0.66F, z, main, 9);
            }
         }
         // Mog King: a golden crown with jewels, and a cape.
         case 12 -> {
            crown(t);
            cape(t, main);
         }
         // Moggod: a halo, with petals falling from it.
         case 13 -> {
            ring(t, 16, 0.42F, 2.2F, main);
            ring(t, 16, 0.42F, 2.2F, WHITE, 8);
            ring(t, 20, 0.8F, 0.06F, fine);
            if (t % 3 == 0) moving(Mth.cos(t * 2.4F) * 0.8F, 2.3F, Mth.sin(t * 2.4F) * 0.8F, -0.06F, ParticleTypes.CHERRY_LEAVES, 34);
         }
         // Mogfather: three amber orbs in slow curls of smoke.
         case 14 -> {
            for (int i = 0; i < 3; i++) orb(a * 0.6F + i * TAU / 3, 0.85F, 1F + 0.35F * Mth.sin(a * 0.5F + i * 2F), main, GOLD);
            ring(t, 16, 0.8F, 0.06F, fine);
            moving(Mth.cos(a) * 0.55F, 0.1F, Mth.sin(a) * 0.55F, 0.09F, ParticleTypes.WHITE_SMOKE, 20);
         }
         // Final Boss: a star on the ground with burning points, and horns.
         case 15 -> {
            star(t, 1.15F, main);
            ring(t, 24, 1.2F, 0.06F, DARK_RED);
            if (t % 2 == 0) {
               float s = t / 2 % 5 * TAU / 5;
               moving(Mth.sin(s) * 1.15F, 0.1F, Mth.cos(s) * 1.15F, 0.05F, ParticleTypes.FLAME, 14);
            }
            horn(t, 1F, main);
            horn(t, -1F, main);
         }
         // Mog Titan: four pillars of energy with sparks jumping off.
         case 16 -> {
            float h = Mth.frac(t * 0.08F);
            for (int i = 0; i < 4; i++) {
               float x = (i & 1) == 0 ? 0.8F : -0.8F, z = (i & 2) == 0 ? 0.8F : -0.8F;
               at(x, h * 2.4F, z, main, 13);
               at(x, Mth.frac(h + 0.5F) * 2.4F, z, fine, 13);
            }
            ParticleOptions spark = ParticleTypes.ELECTRIC_SPARK;
            at(Mth.cos(t * 2.4F) * 0.85F, Mth.frac(t * 0.618F) * 2.2F, Mth.sin(t * 2.4F) * 0.85F, spark, 6);
            for (int i = 0; i < 2; i++) square((t * 2 + i) % 16 / 16F, 0.8F, 0.06F, fine);
         }
         // Universal Mogger: planets on three tilted orbits.
         case 17 -> {
            for (int i = 0; i < 3; i++) {
               float turn = i * TAU / 3;
               hoop(t, 24, 1.1F, 0.9F, turn, fine);
               tilted(a * 1.2F + i * 2F, 1.1F, 0.9F, turn, WHITE, life);
            }
            if (t % 3 == 0) at(Mth.cos(t * 2.4F) * 1.1F, 0.3F + Mth.frac(t * 0.618F) * 2F, Mth.sin(t * 2.4F) * 1.1F, ParticleTypes.END_ROD, 12);
         }
         // Aura Incarnate: golden wings, beating slowly.
         case 18 -> {
            wings(t, main, WHITE);
            ring(t, 16, 0.42F, 2.2F, GOLD);
         }
         // Infinite Aura: rainbow wings under a rainbow infinity sign.
         default -> {
            wings(t, null, null);
            for (int i = 0; i < 3; i++) {
               float s = (t * 3 + i) % 24 / 24F;
               float u = s * TAU, d = 1F + Mth.sin(u) * Mth.sin(u);
               local(0.75F * Mth.cos(u) / d, 2.55F + 0.75F * Mth.sin(u) * Mth.cos(u) / d, 0F, RAINBOW[(int) (s * 12F)], Math.max(life, 17));
            }
            ring(t, 24, 0.9F, 0.06F, RAINBOW[t % 12]);
         }
      }
   }

   /** 0 to 1 and back as t goes from 0 to 1. */
   private static float triangle(float t) {
      return 1F - Math.abs(Mth.frac(t) * 2F - 1F);
   }

   private static void orb(float angle, float r, float y, ParticleOptions head, ParticleOptions tail) {
      at(Mth.cos(angle) * r, y, Mth.sin(angle) * r, head);
      at(Mth.cos(angle - 0.1F) * r, y, Mth.sin(angle - 0.1F) * r, tail);
   }

   private static void ring(int t, int points, float r, float y, ParticleOptions o) {
      ring(t, points, r, y, o, 0);
   }

   /** Four points of a flat ring each time, spread out, so the whole ring stays up. */
   private static void ring(int t, int points, float r, float y, ParticleOptions o, int offset) {
      for (int i = 0; i < 4; i++) {
         float s = (t + offset + i * points / 4) % points * TAU / points;
         at(Mth.cos(s) * r, y, Mth.sin(s) * r, o, Math.max(life, points / 2));
      }
   }

   private static void spiral(int t, float turn, float r, ParticleOptions o) {
      for (int i = 0; i < 2; i++) {
         float h = Mth.frac(t * 0.035F + i * 0.5F), s = h * TAU * 1.5F + turn + t * 0.05F;
         at(Mth.cos(s) * r, h * 2.1F, Mth.sin(s) * r, o, 14);
      }
   }

   /** A point on the outline of a square, part = 0-1 around it. */
   private static void square(float part, float r, float y, ParticleOptions o) {
      float s = part * 4F, k = Mth.frac(s) * 2F - 1F;
      switch ((int) s & 3) {
         case 0 -> at(k * r, y, -r, o);
         case 1 -> at(r, y, k * r, o);
         case 2 -> at(-k * r, y, r, o);
         default -> at(-r, y, -k * r, o);
      }
   }

   private static void hoop(int t, int points, float r, float tilt, float turn, ParticleOptions o) {
      for (int i = 0; i < 2; i++) tilted((t + i * points / 2) % points * TAU / points, r, tilt, turn, o, points);
   }

   /** A point of a ring around the body, tilted and then turned. */
   private static void tilted(float s, float r, float tilt, float turn, ParticleOptions o, int life) {
      float x = Mth.cos(s) * r, z = Mth.sin(s) * r;
      float y = z * Mth.sin(tilt);
      z *= Mth.cos(tilt);
      at(x * Mth.cos(turn) - z * Mth.sin(turn), 1F + y, x * Mth.sin(turn) + z * Mth.cos(turn), o, life);
   }

   private static void star(int t, float r, ParticleOptions o) {
      for (int i = 0; i < 3; i++) {
         float s = (t * 3 + i) % 40 / 8F;
         int from = (int) s;
         float k = s - from, a = from * 2 * TAU / 5, b = (from + 1) * 2 * TAU / 5;
         at(Mth.lerp(k, Mth.sin(a), Mth.sin(b)) * r, 0.07F, Mth.lerp(k, Mth.cos(a), Mth.cos(b)) * r, o, 27);
      }
   }

   private static void crown(int t) {
      for (int i = 0; i < 2; i++) {
         int n = (t + i * 8) % 16;
         float s = n * TAU / 16, x = Mth.sin(s) * 0.34F, z = Mth.cos(s) * 0.34F;
         local(x, 2.05F, z, GOLD, 17);
         if (n % 4 == 0) {
            local(x, 2.17F, z, GOLD, 17);
            local(x, 2.31F, z, MAIN[12], 17);
         }
      }
   }

   private static void cape(int t, ParticleOptions o) {
      for (int i = 0; i < 3; i++) {
         int n = (t * 3 + i) % 30, row = n / 5;
         float h = row / 5F;
         local((n % 5 - 2) * (0.11F + 0.05F * h), 1.4F - h * 1.25F, -0.3F - h * 0.35F - 0.06F * Mth.sin(t * 0.25F + row), o, 21);
      }
   }

   private static void horn(int t, float side, ParticleOptions o) {
      float h = t % 6 / 5F;
      local(side * (0.22F + 0.28F * Mth.sin(h * 2.2F)), 1.85F + h * 0.65F, 0F, o, 13);
   }

   /** Three feathers on each side, longest on top. With no colours given they are rainbow. */
   private static void wings(int t, ParticleOptions inner, ParticleOptions tip) {
      float beat = 0.35F + 0.2F * Mth.sin(t * 0.15F);
      for (int i = 0; i < 2; i++) {
         int n = (t * 2 + i) % 21, feather = n / 7;
         float k = (n % 7 + 1) / 7F, len = 1.45F - feather * 0.35F;
         float out = k * len, y = 1.25F + (0.75F - feather * 0.55F) * k * len + 0.35F * Mth.sin(k * Mth.PI) * (1F - feather * 0.3F);
         float back = -0.28F - out * beat;
         ParticleOptions o = inner == null ? RAINBOW[(n % 7 + feather * 2) % 12] : k > 0.8F ? tip : inner;
         local(0.1F + out, y, back, o, 21);
         local(-0.1F - out, y, back, o, 21);
      }
   }

   /** A point turned with the body: x to the side, z forwards. */
   private static void local(float x, float y, float z, ParticleOptions o, int life) {
      at(x * cos - z * sin, y, x * sin + z * cos, o, life);
   }

   private static void at(float x, float y, float z, ParticleOptions o) {
      at(x, y, z, o, life);
   }

   /** A still point, y above the feet. */
   private static void at(float x, float y, float z, ParticleOptions o, int ticks) {
      moving(x, y, z, 0F, o, ticks);
   }

   /** The same, drifting up or down by up blocks a tick. */
   private static void moving(float x, float y, float z, float up, ParticleOptions o, int ticks) {
      if (y > top) return;
      double fx = px + x - ex, fy = py + y - ey, fz = pz + z - ez;
      if (fx * fx + fy * fy + fz * fz < CLEAR_SQ && top > 1F) return;
      Particle p = engine.createParticle(o, px + x, py + y, pz + z, 0, 0, 0);
      if (p == null) return;
      p.setParticleSpeed(0, up, 0);
      p.setLifetime(life < 9 ? Math.min(ticks, 5) : ticks);
   }
}
