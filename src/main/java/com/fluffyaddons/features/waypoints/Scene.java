package com.fluffyaddons.features.waypoints;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** What there is to draw this frame: every waypoint that shows, with its box, colour and strength. */
final class Scene {
   enum State {
      DONE, NOW, LATER
   }

   /** One waypoint to draw. */
   static final class Mark {
      Route route;
      int index;
      Point point;
      Look look;
      State state;
      int rgb;
      float alpha;
      AABB box;
      /** Only drawn where you can see it. */
      boolean behind;
      private Boolean inSight;

      Vec3 middle() {
         return this.box.getCenter();
      }

      /** For ones that hide behind walls: whether any part of the box can be seen from the camera. */
      boolean seen(Minecraft mc, Vec3 camera) {
         if (!this.behind) {
            return true;
         }
         if (this.inSight == null) {
            this.inSight = sees(mc, camera, this.box, this.point);
         }
         return this.inSight;
      }
   }

   /** What a route draws. */
   static final class Part {
      Route route;
      Look look;
      final List<Mark> marks = new ArrayList<>();
      /** Strength of the beams and the tracer, only while they fade. */
      Map<Point, Float> beams;
      Map<Point, Float> tracers;

      Mark mark(Point p) {
         for (Mark m : this.marks) {
            if (m.point == p) {
               return m;
            }
         }
         return null;
      }
   }

   private static final class Fades {
      final Fader marks = new Fader();
      final Fader beams = new Fader();
      final Fader tracers = new Fader();
      long used;
   }

   private final Library library;
   private final Prefs prefs;
   private final Map<Route, Fades> fades = new IdentityHashMap<>();
   final List<Part> parts = new ArrayList<>();
   /** The waypoint a dialog is about to add, while it is open. */
   Route preview;

   Scene(Library library, Prefs prefs) {
      this.library = library;
      this.prefs = prefs;
   }

   static State state(Route r, int i) {
      return r.all || r.walk.showAll ? State.NOW : place(r, i);
   }

   private static State place(Route r, int i) {
      int now = r.walk.index();
      int open = r.walk.openIndex();
      if (r.get(i).sub()) {
         int main = r.main(i);
         return i == now || main == now || main == open ? State.NOW : main < now ? State.DONE : State.LATER;
      }
      return i == now || i == open ? State.NOW : i < now ? State.DONE : State.LATER;
   }

   static float strength(Look look, Route r, State state) {
      if (state == State.NOW) {
         return (float)look.currentWaypointOpacity;
      }
      if (look.dimSequenceContextWaypoints && !r.all) {
         return (float)(state == State.DONE ? look.sequencePreviousOpacity : look.sequenceContextOpacity);
      }
      return (float)(state == State.DONE ? look.completedWaypointOpacity : look.upcomingWaypointOpacity);
   }

   int color(Route r, int i, Look look) {
      if (look.colorSequenceWaypointsByRole && !r.all) {
         return switch (place(r, i)) {
            case DONE -> look.sequencePreviousWaypointColor;
            case NOW -> look.sequenceCurrentWaypointColor;
            case LATER -> look.sequenceNextWaypointColor;
         } & 0xFFFFFF;
      }
      return this.prefs.color(r, r.get(i));
   }

   /** Colours for things drawn from here, with the strength worked in. */
   static int argb(int rgb, double alpha) {
      return (int)Math.round(Math.clamp(alpha, 0, 1) * 255) << 24 | rgb & 0xFFFFFF;
   }

   static boolean inRange(Look look, Point p, Vec3 camera) {
      if (look.routeMinRenderDistance <= 0 && look.routeMaxRenderDistance <= 0) {
         return true;
      }
      double d = p.distanceSq(camera.x, camera.y, camera.z);
      return d >= look.routeMinRenderDistance * look.routeMinRenderDistance
         && (look.routeMaxRenderDistance <= 0 || d <= look.routeMaxRenderDistance * look.routeMaxRenderDistance);
   }

   static boolean tooClose(Look look, Point p, Vec3 feet) {
      return look.hideWaypointsNearPlayer && p.distanceSq(feet.x, feet.y, feet.z) <= look.hideWaypointsNearRadius * look.hideWaypointsNearRadius;
   }

   /** A finished point with "hide when reached" stays away. */
   static boolean gone(Route r, int i) {
      return r.get(i).has(Point.NO_BEAM) && i < r.walk.index();
   }

   void update(Minecraft mc, Vec3 camera) {
      this.parts.clear();
      long time = System.currentTimeMillis();
      Vec3 feet = mc.player == null ? camera : mc.player.position();
      for (Route r : this.library.active()) {
         Part part = new Part();
         part.route = r;
         part.look = this.prefs.look(r);
         this.collect(mc, part, camera, feet, time);
         this.parts.add(part);
      }
      if (this.preview != null) {
         Part part = new Part();
         part.route = this.preview;
         part.look = this.prefs.look(this.preview);
         this.collect(mc, part, camera, feet, time);
         this.parts.add(part);
      }
      if (this.fades.size() > this.parts.size()) {
         this.fades.values().removeIf(f -> time - f.used > 5000L);
      }
   }

   private void collect(Minecraft mc, Part part, Vec3 camera, Vec3 feet, long time) {
      Route r = part.route;
      Walk walk = r.walk;
      Look all = this.prefs.all;
      Map<Point, Float> shown = null;
      int fade = r.all || walk.only != null ? 0 : this.prefs.look(r, walk.point()).waypointSkipFadeMs;
      List<Integer> visible = new ArrayList<>();
      walk.visible(all.shown(), all.keepSubwaypointsVisibleUntilNextWaypoint, visible::add);
      if (fade > 0) {
         shown = this.fade(part, visible, fade, time);
         for (int i = 0; i < r.size(); i++) {
            if (shown.containsKey(r.get(i)) && !visible.contains(i)) {
               visible.add(i);
            }
         }
      }
      double far = r.all && !r.temporary ? 0 : -1;
      for (int i : visible) {
         Point p = r.get(i);
         if (p.has(Point.PEARL_LANDING) || shown == null && gone(r, i)
            || r.all && all.hideReachedStaticWaypointsUntilCycleComplete && !walk.showAll && walk.isDone(i)) {
            continue;
         }
         Look look = this.prefs.look(r, p);
         if (far == 0 && look.maxStaticWaypointRenderDistance > 0
            && p.distanceSq(camera.x, camera.y, camera.z) > look.maxStaticWaypointRenderDistance * look.maxStaticWaypointRenderDistance) {
            continue;
         }
         if (tooClose(look, p, feet) || !inRange(look, p, camera)) {
            continue;
         }
         Mark m = new Mark();
         m.route = r;
         m.index = i;
         m.point = p;
         m.look = look;
         m.state = state(r, i);
         m.alpha = shown == null ? strength(look, r, m.state) : shown.get(p);
         m.rgb = this.color(r, i, look);
         m.box = box(mc.level, p, look.waypointMarkerScale);
         m.behind = p.has(Point.BEHIND_WALLS) || look.lineOfSightOnly;
         part.marks.add(m);
      }
   }

   private Map<Point, Float> fade(Part part, List<Integer> visible, int ms, long time) {
      Route r = part.route;
      Fades f = this.fades.computeIfAbsent(r, k -> new Fades());
      f.used = time;
      Map<Point, Float> marks = new IdentityHashMap<>();
      Map<Point, Float> beams = new IdentityHashMap<>();
      Map<Point, Float> tracers = new IdentityHashMap<>();
      int beam = beam(r);
      for (int i : visible) {
         if (!gone(r, i)) {
            float a = strength(this.prefs.look(r, r.get(i)), r, state(r, i));
            marks.put(r.get(i), a);
            if (i == beam) {
               beams.put(r.get(i), a);
            }
         }
      }
      Point at = r.walk.point();
      if (r.walk.target() != null) {
         tracers.put(at, 1F);
      }
      part.beams = f.beams.step(beams, at, r.size(), ms, time);
      part.tracers = f.tracers.step(tracers, at, r.size(), ms, time);
      return f.marks.step(marks, at, r.size(), ms, time);
   }

   /** The point that gets the beam when only the current one has it. */
   static int beam(Route r) {
      return r.size() == 0 ? -1 : r.walk.finished() ? r.mainUpTo(r.size() - 1) : r.walk.main();
   }

   /** Points on a block that isn't a whole one take its shape. */
   static AABB box(ClientLevel level, Point p, double scale) {
      AABB box;
      if (p.tiny()) {
         double x = p.fineX / 16.0;
         double y = p.fineY / 16.0;
         double z = p.fineZ / 16.0;
         box = new AABB(x, y, z, x + 0.0625, y + 0.0625, z + 0.0625);
      } else {
         box = new AABB(p.x(), p.y(), p.z(), p.x() + 1, p.y() + 1, p.z() + 1);
         if (level != null && (p.sub() || p.has(Point.ON_CLICK | Point.ON_MINE))) {
            BlockPos at = new BlockPos(p.x(), p.y(), p.z());
            VoxelShape shape = level.getBlockState(at).getShape(level, at);
            if (!shape.isEmpty()) {
               box = shape.bounds().move(at);
            }
         }
      }
      if (scale == 1) {
         return box;
      }
      double half = (scale - 1) / 2;
      return box.inflate(box.getXsize() * half, box.getYsize() * half, box.getZsize() * half);
   }

   private static boolean sees(Minecraft mc, Vec3 camera, AABB box, Point p) {
      if (mc.level == null || mc.player == null) {
         return true;
      }
      for (int i = 0; i < 9; i++) {
         Vec3 to = i == 8 ? box.getCenter()
            : new Vec3((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY, (i & 4) == 0 ? box.minZ : box.maxZ);
         BlockHitResult hit = mc.level.clip(new ClipContext(camera, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
         if (hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(new BlockPos(p.x(), p.y(), p.z()))
            || hit.getLocation().distanceToSqr(to) < 1.0E-4) {
            return true;
         }
      }
      return false;
   }
}
