package com.fluffyaddons.features.customweather;

import com.fluffyaddons.FluffyAddons;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

/** Draws the falling particles, the splashes, the snow and puddles on the ground, the cloud layer and lightning. */
final class WeatherRenderer {
   private static final RenderType RAIN = type("rain"), FLAKE = type("flake"), PETAL = type("petal"), LEAF = type("leaf"), ASH = type("ash"),
      RING = type("ring"), SNOW = type("snowcover"), WATER = type("white"), CLOUD = type("cloud");
   private static final int FULL_BRIGHT = 0xF000F0;

   private static RenderType type(String name) {
      return RenderTypes.entityTranslucent(FluffyAddons.id("textures/weather/" + name + ".png"));
   }

   // ---- ground cache ----
   private static final Long2ObjectOpenHashMap<Ground> CACHE = new Long2ObjectOpenHashMap<>();
   private static final List<Ground> NEAR = new ArrayList<>();
   private static ClientLevel world;
   /** 0 to 1: how far the snow or the puddles have built up. */
   private static float cover;
   private static int coverType = -1;

   // ---- falling particles ----
   private static final int MAX = 4200;
   private static final double[] px = new double[MAX], py = new double[MAX], pz = new double[MAX];
   private static final float[] floor = new float[MAX], seed = new float[MAX];
   private static final int[] column = new int[MAX * 2], light = new int[MAX];
   private static int count, live;
   private static long lastFrame;
   private static double time;

   // ---- splashes and ripples ----
   private static final int RINGS = 96;
   private static final double[] rx = new double[RINGS], ry = new double[RINGS], rz = new double[RINGS];
   private static final float[] age = new float[RINGS], life = new float[RINGS], grow = new float[RINGS];
   private static final int[] rlight = new int[RINGS];
   private static int ringAt;

   // ---- lightning ----
   private static int flashIn = 200;
   private static long boltAt;
   private static final float[] bolt = new float[27];

   static void clear() {
      CACHE.clear();
      NEAR.clear();
      world = null;
      cover = 0f;
      count = 0;
      lastFrame = 0L;
      boltAt = 0L;
      java.util.Arrays.fill(life, 0f);
   }

   private static long key(int cx, int cz) {
      return (long) cx << 32 ^ cz & 0xFFFFFFFFL;
   }

   static void tick(Minecraft mc) {
      ClientLevel level = mc.level;
      if (level != world) {
         clear();
         world = level;
      }
      int t = CustomWeather.type;
      if (t != coverType) {
         coverType = t;
         cover = 0f;
      }
      cover = CustomWeather.buildUp ? Math.min(1f, cover + (t == CustomWeather.BLIZZARD || t == CustomWeather.STORM ? 1f / 600 : 1f / 1200)) : 1f;
      ground(mc, level);
      if (CustomWeather.sounds) sounds(mc, level);
      if (t == CustomWeather.STORM && CustomWeather.lightning && --flashIn <= 0) strike(mc, level);
      if (CustomWeather.ripples && CustomWeather.puddles && CustomWeather.wet()) ripple();
   }

   private static boolean wantsGround() {
      return CustomWeather.snowing() && CustomWeather.snowGround || CustomWeather.wet() && CustomWeather.puddles;
   }

   /** Keeps the chunks around the player: builds a few missing ones a tick, then refreshes the stalest one. */
   private static void ground(Minecraft mc, ClientLevel level) {
      NEAR.clear();
      if (!wantsGround()) {
         CACHE.clear();
         return;
      }
      int pcx = mc.player.getBlockX() >> 4, pcz = mc.player.getBlockZ() >> 4;
      int r = (int) Math.ceil(CustomWeather.groundRange / 16f);
      int budget = CustomWeather.quality == 0 ? 1 : CustomWeather.quality == 1 ? 2 : 4;
      long now = level.getGameTime();
      Ground stale = null;
      // Rings outwards, so what is closest appears first.
      for (int ring = 0; ring <= r; ring++) {
         for (int dx = -ring; dx <= ring; dx++) {
            for (int dz = -ring; dz <= ring; dz++) {
               if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
               int cx = pcx + dx, cz = pcz + dz;
               Ground g = CACHE.get(key(cx, cz));
               if (g == null) {
                  if (budget > 0 && Ground.loaded(level, cx, cz)) {
                     budget--;
                     g = new Ground(cx, cz);
                     g.build(level, now);
                     CACHE.put(key(cx, cz), g);
                  }
               } else if (!Ground.loaded(level, cx, cz)) {
                  CACHE.remove(key(cx, cz));
                  g = null;
               } else if (now - g.builtAt > 30 && (stale == null || g.builtAt < stale.builtAt)) {
                  stale = g;
               }
               if (g != null) NEAR.add(g);
            }
         }
      }
      // Blocks placed or broken show up within a few seconds.
      if (stale != null && (now & (CustomWeather.quality == 0 ? 3 : 1)) == 0) stale.build(level, now);
      if (CACHE.size() > (2 * r + 3) * (2 * r + 3)) {
         CACHE.values().removeIf(g -> Math.abs(g.cx - pcx) > r + 1 || Math.abs(g.cz - pcz) > r + 1);
      }
   }

   private static void sounds(Minecraft mc, ClientLevel level) {
      if (!CustomWeather.wet() && CustomWeather.type != CustomWeather.BLIZZARD) return;
      ThreadLocalRandom r = ThreadLocalRandom.current();
      if (level.getGameTime() % 4 != 0) return;
      int x = mc.player.getBlockX() + r.nextInt(-8, 9), z = mc.player.getBlockZ() + r.nextInt(-8, 9);
      int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
      // Under a roof the rain is heard from above, muffled.
      boolean roofed = level.getHeight(Heightmap.Types.MOTION_BLOCKING, mc.player.getBlockX(), mc.player.getBlockZ()) > mc.player.getEyeY();
      float volume = CustomWeather.soundVolume * (roofed ? 0.45f : 1f);
      if (CustomWeather.type == CustomWeather.BLIZZARD) {
         if (level.getGameTime() % 40 == 0) level.playLocalSound(x, y + 1, z, SoundEvents.ELYTRA_FLYING, SoundSource.WEATHER, volume * 0.12f, 0.6f, false);
         return;
      }
      level.playLocalSound(x, y, z, roofed ? SoundEvents.WEATHER_RAIN_ABOVE : SoundEvents.WEATHER_RAIN, SoundSource.WEATHER, volume * 0.35f, roofed ? 0.6f : 1f, false);
   }

   private static void strike(Minecraft mc, ClientLevel level) {
      ThreadLocalRandom r = ThreadLocalRandom.current();
      flashIn = r.nextInt(100, 400);
      double a = r.nextDouble(Math.PI * 2), d = r.nextDouble(24, 56);
      double x = mc.player.getX() + Math.cos(a) * d, z = mc.player.getZ() + Math.sin(a) * d;
      double y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
      for (int i = 0; i < 9; i++) {
         bolt[i * 3] = (float) (i == 0 ? x : bolt[i * 3 - 3] + r.nextDouble(-2.5, 2.5));
         bolt[i * 3 + 1] = (float) (y + i * 7);
         bolt[i * 3 + 2] = (float) (i == 0 ? z : bolt[i * 3 - 1] + r.nextDouble(-2.5, 2.5));
      }
      boltAt = System.currentTimeMillis();
      level.setSkyFlashTime(2);
      level.playLocalSound(x, y, z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 4f * CustomWeather.soundVolume, 0.8f + r.nextFloat() * 0.3f, false);
   }

   private static void ring(double x, double y, double z, float seconds, float size, int l) {
      ringAt = (ringAt + 1) % RINGS;
      rx[ringAt] = x;
      ry[ringAt] = y;
      rz[ringAt] = z;
      age[ringAt] = 0f;
      life[ringAt] = seconds;
      grow[ringAt] = size;
      rlight[ringAt] = l;
   }

   /** A few drops a tick land in the puddles near the player. */
   private static void ripple() {
      if (NEAR.isEmpty() || cover < 0.3f) return;
      ThreadLocalRandom r = ThreadLocalRandom.current();
      int tries = CustomWeather.quality == 0 ? 2 : CustomWeather.quality == 1 ? 5 : 10;
      for (int n = 0; n < tries; n++) {
         Ground g = NEAR.get(r.nextInt(Math.min(NEAR.size(), 9)));
         int i = r.nextInt(256);
         if (Float.isNaN(g.top[i])) continue;
         double x = (g.cx << 4) + (i & 15) + r.nextDouble(0.2, 0.8), z = (g.cz << 4) + (i >> 4) + r.nextDouble(0.2, 0.8);
         if (puddle(x, z) > 0.6f) ring(x, g.top[i] + 0.025, z, 0.7f, 0.28f, g.light[i]);
      }
   }

   // ---- drawing ----

   static void draw(LevelRenderContext ctx) {
      if (!CustomWeather.on) return;
      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc.level;
      if (level == null || level != world) return;
      Vec3 cam = ctx.levelState().cameraRenderState.pos;
      long now = System.nanoTime();
      float dt = lastFrame == 0L || mc.isPaused() ? 0f : Math.min(0.1f, (now - lastFrame) / 1.0e9f);
      lastFrame = now;
      time += dt;
      Vector3fc look = mc.gameRenderer.mainCamera().forwardVector();
      PoseStack poses = ctx.poseStack();

      if (!NEAR.isEmpty()) {
         if (CustomWeather.snowing() && CustomWeather.snowGround) submit(ctx, poses, SNOW, (p, v) -> snow(p, v, cam, look));
         else if (CustomWeather.wet() && CustomWeather.puddles) submit(ctx, poses, WATER, (p, v) -> water(p, v, cam, look));
      }
      RenderType falling = falling(CustomWeather.type);
      if (falling != null) {
         move(level, cam, dt);
         if (live > 0) submit(ctx, poses, falling, (p, v) -> particles(p, v, cam, look));
      }
      rings(ctx, poses, cam, dt);
      if (CustomWeather.clouds && CustomWeather.cloudAmount > 0f && CustomWeather.type != CustomWeather.CLEAR && CustomWeather.type < CustomWeather.FOG) {
         submit(ctx, poses, CLOUD, (p, v) -> cloudLayer(p, v, cam));
      }
      if (boltAt != 0L && System.currentTimeMillis() - boltAt < 220L) submit(ctx, poses, WATER, (p, v) -> bolt(p, v, cam));
   }

   private interface Shape {
      void emit(PoseStack.Pose pose, VertexConsumer v);
   }

   private static void submit(LevelRenderContext ctx, PoseStack poses, RenderType type, Shape shape) {
      ctx.submitNodeCollector().submitCustomGeometry(poses, type, shape::emit);
   }

   private static void vertex(PoseStack.Pose p, VertexConsumer v, float x, float y, float z, int argb, float u, float w, int l) {
      v.addVertex(p, x, y, z).setColor(argb).setUv(u, w).setOverlay(OverlayTexture.NO_OVERLAY).setLight(l).setNormal(p, 0f, 1f, 0f);
   }

   private static int alpha(int rgb, float a) {
      return (int) (Math.max(0f, Math.min(1f, a)) * 255f) << 24 | rgb & 0xFFFFFF;
   }

   private static RenderType falling(int type) {
      return switch (type) {
         case CustomWeather.RAIN, CustomWeather.STORM -> RAIN;
         case CustomWeather.SNOW, CustomWeather.BLIZZARD -> FLAKE;
         case CustomWeather.PETALS -> PETAL;
         case CustomWeather.LEAVES -> LEAF;
         case CustomWeather.ASH -> ASH;
         default -> null;
      };
   }

   private static float radius() {
      return CustomWeather.quality == 0 ? 10f : CustomWeather.quality == 1 ? 14f : 18f;
   }

   private static float fallSpeed() {
      float base = switch (CustomWeather.type) {
         case CustomWeather.RAIN -> 14f;
         case CustomWeather.STORM -> 19f;
         case CustomWeather.SNOW -> 1.6f;
         case CustomWeather.BLIZZARD -> 4f;
         case CustomWeather.PETALS -> 1.1f;
         case CustomWeather.LEAVES -> 1.4f;
         default -> 0.7f;
      };
      return base * CustomWeather.speed;
   }

   /** How hard the wind pushes this kind of particle sideways, in blocks a second per wind step. */
   private static float drift() {
      return CustomWeather.type == CustomWeather.BLIZZARD ? 5f : CustomWeather.type == CustomWeather.STORM ? 2.5f : CustomWeather.wet() ? 1.2f : 0.7f;
   }

   private static int wanted() {
      int base = switch (CustomWeather.type) {
         case CustomWeather.RAIN -> 800;
         case CustomWeather.STORM, CustomWeather.BLIZZARD -> 1200;
         case CustomWeather.SNOW -> 500;
         case CustomWeather.ASH -> 350;
         default -> 240;
      };
      float q = CustomWeather.quality == 0 ? 0.45f : CustomWeather.quality == 1 ? 1f : 1.6f;
      return Math.min(MAX, (int) (base * q * CustomWeather.amount));
   }

   /** The height the particle stops at, and its light there. Only read again when it crosses into another block. */
   private static void floorAt(ClientLevel level, int i, int x, int z) {
      column[i * 2] = x;
      column[i * 2 + 1] = z;
      Ground g = CACHE.get(key(x >> 4, z >> 4));
      int c = (z & 15) << 4 | x & 15;
      int h = g != null ? g.height[c] : level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
      floor[i] = g != null && !Float.isNaN(g.top[c]) ? g.top[c] : h;
      light[i] = LightCoordsUtil.getLightCoords(level, new BlockPos(x, h, z));
   }

   private static void spawn(ClientLevel level, int i, Vec3 cam, boolean anyHeight) {
      ThreadLocalRandom r = ThreadLocalRandom.current();
      float rad = radius();
      px[i] = cam.x + r.nextDouble(-rad, rad);
      pz[i] = cam.z + r.nextDouble(-rad, rad);
      py[i] = anyHeight ? cam.y + r.nextDouble(-8, 14) : cam.y + r.nextDouble(8, 14);
      seed[i] = r.nextFloat();
      floorAt(level, i, (int) Math.floor(px[i]), (int) Math.floor(pz[i]));
      // Below the surface means indoors or underground there: nothing falls.
      if (py[i] < floor[i]) py[i] = Double.NaN;
   }

   private static void move(ClientLevel level, Vec3 cam, float dt) {
      int want = wanted();
      for (int i = count; i < want; i++) spawn(level, i, cam, true);
      count = want;
      float rad = radius(), fall = fallSpeed(), push = drift();
      float vx = CustomWeather.windX * push, vz = CustomWeather.windZ * push;
      ThreadLocalRandom r = ThreadLocalRandom.current();
      int alive = 0;
      for (int i = 0; i < count; i++) {
         if (Double.isNaN(py[i])) {
            // Try a new place now and then, so roofed spots don't cost a block read every frame.
            if (r.nextFloat() < dt * 2f) spawn(level, i, cam, false);
            continue;
         }
         float each = 0.8f + seed[i] * 0.4f;
         py[i] -= fall * each * dt;
         px[i] += vx * each * dt;
         pz[i] += vz * each * dt;
         // Wrap around the camera so the weather follows without gaps.
         if (px[i] - cam.x > rad) px[i] -= rad * 2;
         else if (cam.x - px[i] > rad) px[i] += rad * 2;
         if (pz[i] - cam.z > rad) pz[i] -= rad * 2;
         else if (cam.z - pz[i] > rad) pz[i] += rad * 2;
         int x = (int) Math.floor(px[i]), z = (int) Math.floor(pz[i]);
         if (x != column[i * 2] || z != column[i * 2 + 1]) {
            float before = floor[i];
            floorAt(level, i, x, z);
            // Blown into the side of something or under a roof: it stops there.
            if (py[i] < floor[i] && floor[i] > before + 1.1f) {
               py[i] = Double.NaN;
               continue;
            }
         }
         if (py[i] <= floor[i]) {
            if (CustomWeather.splashes && CustomWeather.wet() && i % (CustomWeather.quality == 0 ? 12 : 6) == 0 && Math.abs(floor[i] - cam.y) < 12) {
               ring(px[i], floor[i] + 0.03, pz[i], 0.25f, 0.14f, light[i]);
            }
            spawn(level, i, cam, false);
         } else if (py[i] < cam.y - 12 || py[i] > cam.y + 20) {
            spawn(level, i, cam, true);
         }
         if (!Double.isNaN(py[i])) alive++;
      }
      live = alive;
   }

   private static void particles(PoseStack.Pose p, VertexConsumer v, Vec3 cam, Vector3fc look) {
      int type = CustomWeather.type;
      boolean rain = CustomWeather.wet();
      float size = CustomWeather.size, fall = fallSpeed(), push = drift();
      int color = switch (type) {
         case CustomWeather.RAIN, CustomWeather.STORM -> CustomWeather.rainColor;
         case CustomWeather.SNOW, CustomWeather.BLIZZARD -> CustomWeather.snowColor;
         case CustomWeather.PETALS -> 0xFFC4DD;
         case CustomWeather.LEAVES -> 0xD99A3D;
         default -> 0x9A948F;
      };
      int argb = alpha(color, CustomWeather.opacity);
      int other = alpha(type == CustomWeather.LEAVES ? 0xC2552B : color, CustomWeather.opacity);
      for (int i = 0; i < count; i++) {
         if (Double.isNaN(py[i])) continue;
         float x = (float) (px[i] - cam.x), y = (float) (py[i] - cam.y), z = (float) (pz[i] - cam.z);
         // Skip what is behind the camera.
         if (x * look.x() + y * look.y() + z * look.z() < -1f) continue;
         float flat = (float) Math.sqrt(x * x + z * z);
         if (flat < 0.3f) continue;
         float sx = -z / flat, sz = x / flat;
         int c = seed[i] > 0.5f ? argb : other;
         int l = light[i];
         if (rain) {
            float w = 0.032f * size, len = 0.8f * size;
            // The streak leans with the wind.
            float lx = -CustomWeather.windX * push / fall * len, lz = -CustomWeather.windZ * push / fall * len;
            float bottom = Math.max(y, (float) (floor[i] - cam.y));
            vertex(p, v, x + lx - sx * w, bottom + len, z + lz - sz * w, c, 0f, 0f, l);
            vertex(p, v, x - sx * w, bottom, z - sz * w, c, 0f, 1f, l);
            vertex(p, v, x + sx * w, bottom, z + sz * w, c, 1f, 1f, l);
            vertex(p, v, x + lx + sx * w, bottom + len, z + lz + sz * w, c, 1f, 0f, l);
            continue;
         }
         float phase = seed[i] * 40f + (float) time * (type == CustomWeather.BLIZZARD ? 3f : 1.4f);
         float s = (type == CustomWeather.PETALS ? 0.085f : type == CustomWeather.LEAVES ? 0.13f : type == CustomWeather.ASH ? 0.035f : 0.055f) * size * (0.75f + seed[i] * 0.5f);
         x += (float) Math.sin(phase) * 0.18f;
         z += (float) Math.cos(phase * 0.7f) * 0.18f;
         // A square facing the camera; petals and leaves spin and flip on the way down.
         float cos = 1f, sin = 0f, squash = 1f;
         if (type == CustomWeather.PETALS || type == CustomWeather.LEAVES) {
            float turn = phase * 1.3f;
            cos = (float) Math.cos(turn);
            sin = (float) Math.sin(turn);
            squash = 0.35f + 0.65f * Math.abs((float) Math.sin(phase * 1.9f));
         }
         float ax = sx * cos * s, ay = sin * s, az = sz * cos * s;
         float bx = -sx * sin * s * squash, by = cos * s * squash, bz = -sz * sin * s * squash;
         vertex(p, v, x - ax + bx, y - ay + by, z - az + bz, c, 0f, 0f, l);
         vertex(p, v, x - ax - bx, y - ay - by, z - az - bz, c, 0f, 1f, l);
         vertex(p, v, x + ax - bx, y + ay - by, z + az - bz, c, 1f, 1f, l);
         vertex(p, v, x + ax + bx, y + ay + by, z + az + bz, c, 1f, 0f, l);
      }
   }

   private static void rings(LevelRenderContext ctx, PoseStack poses, Vec3 cam, float dt) {
      boolean any = false;
      for (int i = 0; i < RINGS; i++) {
         if (life[i] <= 0f) continue;
         age[i] += dt;
         if (age[i] >= life[i]) life[i] = 0f;
         else any = true;
      }
      if (!any) return;
      submit(ctx, poses, RING, (p, v) -> {
         for (int i = 0; i < RINGS; i++) {
            if (life[i] <= 0f) continue;
            float t = age[i] / life[i];
            float s = grow[i] * (0.25f + 0.75f * t);
            float x = (float) (rx[i] - cam.x), y = (float) (ry[i] - cam.y), z = (float) (rz[i] - cam.z);
            int c = alpha(0xDDEAFF, (1f - t) * 0.75f);
            vertex(p, v, x - s, y, z - s, c, 0f, 0f, rlight[i]);
            vertex(p, v, x - s, y, z + s, c, 0f, 1f, rlight[i]);
            vertex(p, v, x + s, y, z + s, c, 1f, 1f, rlight[i]);
            vertex(p, v, x + s, y, z - s, c, 1f, 0f, rlight[i]);
         }
      });
   }

   // ---- ground ----

   private static float hash(int x, int z) {
      int h = x * 374761393 + z * 668265263;
      h = (h ^ h >>> 13) * 1274126177;
      return ((h ^ h >>> 16) & 0xFFFF) / 65535f;
   }

   /** Smooth value noise, the same at a shared corner from either block, so patches have soft round edges. */
   private static float noise(double x, double z, double scale) {
      x /= scale;
      z /= scale;
      int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
      float fx = (float) (x - ix), fz = (float) (z - iz);
      fx = fx * fx * (3 - 2 * fx);
      fz = fz * fz * (3 - 2 * fz);
      float a = hash(ix, iz), b = hash(ix + 1, iz), c = hash(ix, iz + 1), d = hash(ix + 1, iz + 1);
      return a + (b - a) * fx + (c - a + (a - b - c + d) * fx) * fz;
   }

   /** 0 where dry, 1 in the middle of a puddle. */
   private static float puddle(double x, double z) {
      float level = 0.82f - CustomWeather.puddleAmount * 0.5f * (0.35f + 0.65f * cover);
      return Math.max(0f, Math.min(1f, (noise(x, z, 3.0) * 0.75f + noise(x + 31, z + 17, 1.3) * 0.25f - level) * 6f));
   }

   private static float snowAt(int x, int z) {
      return Math.max(0f, Math.min(1f, (cover * 1.7f - noise(x, z, 2.3) * 0.7f) * 2.2f));
   }

   private static boolean seen(Ground g, Vec3 cam, Vector3fc look) {
      float x = (float) ((g.cx << 4) + 8 - cam.x), z = (float) ((g.cz << 4) + 8 - cam.z);
      float d = x * x + z * z;
      float far = CustomWeather.groundRange + 12f;
      // Chunks too far, or wholly behind the camera, are left out.
      return d <= far * far && (d < 400f || x * look.x() + z * look.z() > -12f || Math.abs(look.y()) > 0.8f);
   }

   private static void snow(PoseStack.Pose p, VertexConsumer v, Vec3 cam, Vector3fc look) {
      float range = CustomWeather.groundRange, depth = CustomWeather.snowDepth / 16f * cover + 0.012f;
      int rgb = CustomWeather.snowColor;
      for (Ground g : NEAR) {
         if (!seen(g, cam, look)) continue;
         int bx = g.cx << 4, bz = g.cz << 4;
         for (int i = 0; i < 256; i++) {
            float top = g.top[i];
            if (Float.isNaN(top) || top > cam.y + 0.5) continue;
            int wx = bx + (i & 15), wz = bz + (i >> 4);
            float x = (float) (wx - cam.x), z = (float) (wz - cam.z);
            float d = (x + 0.5f) * (x + 0.5f) + (z + 0.5f) * (z + 0.5f);
            if (d > range * range) continue;
            // Fades out over the last few blocks instead of ending in a hard edge.
            float fade = Math.min(1f, (range - (float) Math.sqrt(d)) / 4f);
            float a = snowAt(wx, wz) * fade, b = snowAt(wx, wz + 1) * fade, c = snowAt(wx + 1, wz + 1) * fade, e = snowAt(wx + 1, wz) * fade;
            if (a + b + c + e <= 0.05f) continue;
            float y = (float) (top - cam.y) + depth;
            int l = g.light[i];
            vertex(p, v, x, y, z, alpha(rgb, a), 0f, 0f, l);
            vertex(p, v, x, y, z + 1, alpha(rgb, b), 0f, 1f, l);
            vertex(p, v, x + 1, y, z + 1, alpha(rgb, c), 1f, 1f, l);
            vertex(p, v, x + 1, y, z, alpha(rgb, e), 1f, 0f, l);
            if (CustomWeather.quality == 0 || depth < 0.03f || d > 256f) continue;
            // The visible side of the layer, only where the ground next to it is lower.
            int side = alpha(rgb & 0xFEFEFE, 1f);
            float low = y - depth;
            int cx = i & 15, cz = i >> 4;
            if (x > 0 && cx > 0 && !(g.top[i - 1] >= top) && a > 0.5f && b > 0.5f) side(p, v, x, z, x, z + 1, low, y, side, l);
            if (x + 1 < 0 && cx < 15 && !(g.top[i + 1] >= top) && c > 0.5f && e > 0.5f) side(p, v, x + 1, z + 1, x + 1, z, low, y, side, l);
            if (z > 0 && cz > 0 && !(g.top[i - 16] >= top) && a > 0.5f && e > 0.5f) side(p, v, x + 1, z, x, z, low, y, side, l);
            if (z + 1 < 0 && cz < 15 && !(g.top[i + 16] >= top) && b > 0.5f && c > 0.5f) side(p, v, x, z + 1, x + 1, z + 1, low, y, side, l);
         }
      }
   }

   private static void side(PoseStack.Pose p, VertexConsumer v, float x0, float z0, float x1, float z1, float low, float high, int color, int l) {
      vertex(p, v, x0, high, z0, color, 0f, 0f, l);
      vertex(p, v, x0, low, z0, color, 0f, 0.125f, l);
      vertex(p, v, x1, low, z1, color, 1f, 0.125f, l);
      vertex(p, v, x1, high, z1, color, 1f, 0f, l);
   }

   private static void water(PoseStack.Pose p, VertexConsumer v, Vec3 cam, Vector3fc look) {
      float range = CustomWeather.groundRange;
      int rgb = CustomWeather.puddleColor;
      // Half blocks on higher quality give rounder shores.
      int cut = CustomWeather.quality == 0 ? 1 : 2;
      float step = 1f / cut;
      for (Ground g : NEAR) {
         if (!seen(g, cam, look)) continue;
         int bx = g.cx << 4, bz = g.cz << 4;
         for (int i = 0; i < 256; i++) {
            float top = g.top[i];
            if (Float.isNaN(top) || top > cam.y) continue;
            int wx = bx + (i & 15), wz = bz + (i >> 4);
            float x = (float) (wx - cam.x), z = (float) (wz - cam.z);
            float d = (x + 0.5f) * (x + 0.5f) + (z + 0.5f) * (z + 0.5f);
            if (d > range * range) continue;
            float fade = Math.min(1f, (range - (float) Math.sqrt(d)) / 4f) * 0.75f * Math.min(1f, cover * 3f);
            float y = (float) (top - cam.y) + 0.014f;
            int l = g.light[i];
            for (int q = 0; q < cut * cut; q++) {
               float ox = (q % cut) * step, oz = (q / cut) * step;
               float a = puddle(wx + ox, wz + oz), b = puddle(wx + ox, wz + oz + step), c = puddle(wx + ox + step, wz + oz + step), e = puddle(wx + ox + step, wz + oz);
               if (a + b + c + e <= 0.05f) continue;
               vertex(p, v, x + ox, y, z + oz, alpha(rgb, a * fade), 0f, 0f, l);
               vertex(p, v, x + ox, y, z + oz + step, alpha(rgb, b * fade), 0f, 1f, l);
               vertex(p, v, x + ox + step, y, z + oz + step, alpha(rgb, c * fade), 1f, 1f, l);
               vertex(p, v, x + ox + step, y, z + oz, alpha(rgb, e * fade), 1f, 0f, l);
            }
         }
      }
   }

   // ---- sky ----

   private static void cloudLayer(PoseStack.Pose p, VertexConsumer v, Vec3 cam) {
      int n = 6;
      float tile = 24f;
      double scrollX = time * CustomWeather.windX * 1.5, scrollZ = time * CustomWeather.windZ * 1.5;
      // Tiles are fixed to the drifting cloud field, not to the player.
      double fx = cam.x - scrollX, fz = cam.z - scrollZ;
      double ox = Math.floor(fx / tile) * tile + scrollX - cam.x, oz = Math.floor(fz / tile) * tile + scrollZ - cam.z;
      float y = 34f;
      float half = n / 2 * tile;
      int rgb = CustomWeather.type == CustomWeather.STORM ? 0x4A4E5C : CustomWeather.type == CustomWeather.RAIN ? 0x7C8392 : CustomWeather.type == CustomWeather.CLOUDY ? 0xD4D8E0 : 0xC2C8D4;
      float strength = CustomWeather.cloudAmount * 0.85f;
      for (int i = -n / 2; i <= n / 2; i++) {
         for (int k = -n / 2; k <= n / 2; k++) {
            float x0 = (float) ox + i * tile, z0 = (float) oz + k * tile, x1 = x0 + tile, z1 = z0 + tile;
            int a = alpha(rgb, strength * edge(x0, z0, half)), b = alpha(rgb, strength * edge(x0, z1, half));
            int c = alpha(rgb, strength * edge(x1, z1, half)), d = alpha(rgb, strength * edge(x1, z0, half));
            vertex(p, v, x0, y, z0, a, 0f, 0f, FULL_BRIGHT);
            vertex(p, v, x0, y, z1, b, 0f, 1f, FULL_BRIGHT);
            vertex(p, v, x1, y, z1, c, 1f, 1f, FULL_BRIGHT);
            vertex(p, v, x1, y, z0, d, 1f, 0f, FULL_BRIGHT);
         }
      }
   }

   private static float edge(float x, float z, float half) {
      return Math.max(0f, 1f - (float) Math.sqrt(x * x + z * z) / half);
   }

   private static void bolt(PoseStack.Pose p, VertexConsumer v, Vec3 cam) {
      for (int i = 0; i < 8; i++) {
         float x0 = (float) (bolt[i * 3] - cam.x), y0 = (float) (bolt[i * 3 + 1] - cam.y), z0 = (float) (bolt[i * 3 + 2] - cam.z);
         float x1 = (float) (bolt[i * 3 + 3] - cam.x), y1 = (float) (bolt[i * 3 + 4] - cam.y), z1 = (float) (bolt[i * 3 + 5] - cam.z);
         float flat = Math.max(0.001f, (float) Math.sqrt(x0 * x0 + z0 * z0));
         float sx = -z0 / flat * 0.25f, sz = x0 / flat * 0.25f;
         int c = 0xF0E8E4FF;
         vertex(p, v, x0 - sx, y0, z0 - sz, c, 0f, 0f, FULL_BRIGHT);
         vertex(p, v, x0 + sx, y0, z0 + sz, c, 1f, 0f, FULL_BRIGHT);
         vertex(p, v, x1 + sx, y1, z1 + sz, c, 1f, 1f, FULL_BRIGHT);
         vertex(p, v, x1 - sx, y1, z1 - sz, c, 0f, 1f, FULL_BRIGHT);
      }
   }
}
