package com.fluffyaddons.features.dojo;

import com.fluffyaddons.core.render.WorldBoxes;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Tenacity: stay away from fireballs. Each one is an invisible armor stand with flames around it, which waits where it
 * appeared and then flies straight on. Its first move gives the whole line away.
 */
final class Tenacity extends DojoTest {
   /** The arena's floor, and how high over it a fireball still hits you. */
   private static final int FLOOR = 98;
   private static final double REACH = 3.5;
   private final Map<Integer, Fireball> fireballs = new HashMap<>();

   private static final class Fireball {
      final ArmorStand stand;
      final Vec3 waitsAt;
      /** The flames aren't exactly at the stand. */
      Vec3 flames = Vec3.ZERO;
      Line line;

      Fireball(ArmorStand stand) {
         this.stand = stand;
         this.waitsAt = stand.position();
      }

      void update() {
         if (this.line != null || this.stand.position().equals(this.waitsAt)) return;
         Vec3 from = this.waitsAt.add(this.flames);
         Vec3 far = from.add(this.stand.position().subtract(this.waitsAt).scale(100.0));
         this.line = new Line(from, this.stand.level().clip(new ClipContext(from, far, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, this.stand)).getLocation());
      }
   }

   /** The way of one fireball, and the floor under it that isn't safe. */
   private static final class Line {
      final Vec3 from;
      final Vec3 to;
      final Vec3 direction;
      final double length;
      final Set<BlockPos> floor = new HashSet<>();

      Line(Vec3 from, Vec3 to) {
         this.from = from;
         this.to = to;
         this.length = from.distanceTo(to);
         this.direction = to.subtract(from).normalize();
         if (this.length <= 0.1) return;
         // Every half block, half a block wide to both sides.
         Vec3 aside = new Vec3(-this.direction.z, 0.0, this.direction.x).normalize().scale(0.5);
         for (double way = 0.0; way + 0.5 <= this.length; way += 0.5) {
            Vec3 at = from.add(this.direction.scale(way));
            if (at.y > FLOOR + REACH) continue;
            for (int side = -1; side <= 1; side++) this.floor.add(BlockPos.containing(at.x + side * aside.x, FLOOR, at.z + side * aside.z));
         }
      }

      /** How far along the line a point is. */
      double along(Vec3 point) {
         return point.subtract(this.from).dot(this.direction);
      }
   }

   @Override
   void tick(LocalPlayer me) {
      this.fireballs.values().removeIf(f -> f.stand.isRemoved());
      for (ArmorStand s : me.level().getEntitiesOfClass(ArmorStand.class, arena(25.0), s -> s.isAlive() && !s.isCustomNameVisible())) {
         this.fireballs.computeIfAbsent(s.getId(), id -> new Fireball(s));
      }
      for (Fireball f : this.fireballs.values()) {
         f.update();
         if (f.line == null) continue;
         // What it has flown over is safe again.
         double flown = Math.min(f.line.along(f.stand.position()), f.line.length) - 1.5;
         f.line.floor.removeIf(b -> f.line.along(Vec3.atCenterOf(b)) < flown);
      }
   }

   /** Flames belong to the closest fireball, and only matter until it has started. */
   @Override
   void onFlame(Vec3 at) {
      Fireball closest = null;
      double least = 50.0 * 50.0;
      for (Fireball f : this.fireballs.values()) {
         double away = f.stand.position().distanceToSqr(at);
         if (away >= least) continue;
         least = away;
         closest = f;
      }
      if (closest != null && closest.line == null) closest.flames = at.subtract(closest.stand.position());
   }

   @Override
   void draw(LevelRenderContext ctx, Vec3 eye, float partialTick) {
      if (!this.config.tenacityPaths) return;
      for (Fireball f : this.fireballs.values()) {
         if (f.line == null) continue;
         WorldBoxes.line(ctx, f.line.from, f.line.to, RED, 2.0F, true);
         WorldBoxes.outline(ctx, AABB.ofSize(f.line.to, 3.0, 0.1, 3.0), RED, 2.0F, true);
         for (BlockPos unsafe : f.line.floor) WorldBoxes.filled(ctx, new AABB(unsafe), 0x44FF5555, false);
      }
   }

   @Override
   String state() {
      return "fireballs=" + this.fireballs.size();
   }
}
