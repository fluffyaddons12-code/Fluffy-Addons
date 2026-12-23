package com.fluffyaddons.features.waypoints;

import com.fluffyaddons.FluffyAddons;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

/** Draws the boxes, the lines between them, beams and (when chosen) tracers in the world. */
final class World {
   private static final int EDIT_COLOR = 0xF24FB3C4;
   private static final double CLEAR = 0.25;
   private static final int MAX_DASHES = 512;

   private final Prefs prefs;
   private final Mesh through = new Mesh(true);
   private final Mesh seen = new Mesh(false);
   private final List<Beam> beams = new ArrayList<>();
   /** The box edit mode has under the crosshair. */
   AABB picked;

   private record Beam(double x, double z, double from, double to, int core, int glow, double radius, double glowRadius, float time, boolean behind) {
   }

   private static final class Beams {
      static final RenderType THROUGH = type("beam_through", CompareOp.ALWAYS_PASS);
      static final RenderType SEEN = type("beam_seen", DepthStencilState.DEFAULT.depthTest());

      private static RenderType type(String name, CompareOp depth) {
         RenderPipeline pipeline = RenderPipeline.builder(RenderPipelines.BEACON_BEAM_SNIPPET)
            .withLocation(FluffyAddons.id("waypoints/" + name))
            .withDepthStencilState(new DepthStencilState(depth, false))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .build();
         return RenderType.create("fluffy_waypoints_" + name,
            RenderSetup.builder(pipeline).withTexture("Sampler0", BeaconRenderer.BEAM_LOCATION).sortOnUpload().createRenderSetup());
      }
   }

   World(Prefs prefs) {
      this.prefs = prefs;
   }

   void draw(Minecraft mc, LevelRenderContext ctx, Scene scene, boolean tempFocus) {
      Look all = this.prefs.all;
      Vec3 cam = ctx.levelState().cameraRenderState.pos;
      this.through.begin(ctx, all.renderAntialiasing);
      this.seen.begin(ctx, all.renderAntialiasing);
      this.beams.clear();
      for (Scene.Part part : scene.parts) {
         this.lines(mc, part, cam);
         for (Scene.Mark m : part.marks) {
            if (!m.seen(mc, cam)) {
               continue;
            }
            Mesh mesh = m.behind ? this.seen : this.through;
            if (m.look.boxStyle.fill() || m.point.sub() && m.point.has(Point.FILLED)) {
               mesh.fill(m.box, Scene.argb(m.rgb, m.alpha * m.look.beaconOpacity));
            }
         }
         for (Scene.Mark m : part.marks) {
            if (m.seen(mc, cam)) {
               if (m.look.boxStyle.lines()) {
                  (m.behind ? this.seen : this.through).outline(m.box,
                     Scene.argb(m.look.matchWaypointOutlineToWaypointColor ? m.rgb : m.look.waypointOutlineColor, m.alpha * m.look.waypointOutlineOpacity),
                     m.look.waypointOutlineThickness);
               }
               this.beam(mc, part, m, cam, tempFocus);
            }
         }
         if (all.inWorldTracers) {
            this.tracer(mc, part, scene, cam, tempFocus);
         }
      }
      if (this.picked != null) {
         this.through.outline(this.picked.inflate(0.002), EDIT_COLOR, 4);
      }
      this.seen.draw(ctx);
      this.through.draw(ctx);
      this.drawBeams(ctx, cam);
   }

   // ----- lines between the points -----

   private void lines(Minecraft mc, Scene.Part part, Vec3 cam) {
      Route r = part.route;
      boolean room = r.source != null;
      boolean on = part.look.showRouteLines;
      if (room && this.prefs.all.showDungeonRouteLines != on) {
         on = this.prefs.layered(r, "showRouteLines") ? on : this.prefs.all.showDungeonRouteLines;
      }
      if (!on || r.temporary || part.look.routeLineOpacity <= 0) {
         return;
      }
      if (!room) {
         Scene.Mark before = null;
         for (Scene.Mark m : part.marks) {
            if (!m.point.sub() && !Scene.gone(r, m.index)) {
               if (before != null) {
                  this.connect(mc, before, m, m.look.routeLineColor, cam);
               }
               before = m;
            }
         }
         return;
      }
      int now = r.walk.index();
      if (now >= r.size()) {
         return;
      }
      List<Integer> path = path(r);
      if (path.size() >= 2) {
         for (int i = 1; i < path.size(); i++) {
            Scene.Mark a = this.mark(mc, r, path.get(i - 1));
            Scene.Mark b = this.mark(mc, r, path.get(i));
            this.connect(mc, a, b, this.prefs.color(r, b.point), cam);
         }
         return;
      }
      int from = before(r, now);
      if (from >= 0 && r.get(now).on() && !r.get(now).has(Point.PEARL_LANDING)) {
         this.connect(mc, this.mark(mc, r, from), this.mark(mc, r, now), part.look.routeLineColor, cam);
      }
   }

   /** Plain sub points at the end of a step are the way to walk. */
   private static List<Integer> path(Route r) {
      List<Integer> path = new ArrayList<>();
      int main = r.walk.openIndex() >= 0 ? r.walk.openIndex() : r.walk.main();
      if (main < 0) {
         return path;
      }
      for (int i = r.blockEnd(main) - 1; i > main; i--) {
         Point p = r.get(i);
         if (p.on()) {
            if (p.has(Point.ACTIONS | Point.PEARL_LANDING)) {
               break;
            }
            path.addFirst(i);
         }
      }
      return path;
   }

   private static int before(Route r, int now) {
      for (int i = now - 1; i >= 0; i--) {
         Point p = r.get(i);
         if (p.on() && !p.has(Point.PEARL_LANDING) && (!p.sub() || p.has(Point.ACTIONS))) {
            return i;
         }
      }
      return -1;
   }

   private Scene.Mark mark(Minecraft mc, Route r, int i) {
      Scene.Mark m = new Scene.Mark();
      m.point = r.get(i);
      m.look = this.prefs.look(r, m.point);
      m.box = Scene.box(mc.level, m.point, 1);
      m.behind = m.point.has(Point.BEHIND_WALLS) || m.look.lineOfSightOnly;
      return m;
   }

   private void connect(Minecraft mc, Scene.Mark a, Scene.Mark b, int rgb, Vec3 cam) {
      Look look = b.look;
      if (!a.seen(mc, cam) || !b.seen(mc, cam)) {
         return;
      }
      Vec3 from = a.middle();
      Vec3 to = b.middle();
      if (look.useEtherwarpHeight && mc.player != null) {
         from = from.add(0, 0.5 + mc.player.getEyeHeight(Pose.CROUCHING), 0);
      }
      from = this.outOfTheWay(mc, from, to, cam);
      double length = from.distanceTo(to);
      if (length < 1.0E-6) {
         return;
      }
      Mesh mesh = a.behind || b.behind ? this.seen : this.through;
      int argb = Scene.argb(rgb, 0.85 * look.routeLineOpacity);
      double width = look.routeLineWidth > 0 ? look.routeLineWidth : look.waypointOutlineThickness;
      if (!look.routeLineDashed) {
         mesh.line(from.x, from.y, from.z, to.x, to.y, to.z, argb, width, false);
         return;
      }
      int dashes = (int)Math.clamp(Math.ceil(length), 1, MAX_DASHES);
      double every = Math.max(1, length / dashes);
      Vec3 one = to.subtract(from).scale(1 / length);
      for (int i = 0; i < dashes; i++) {
         Vec3 s = from.add(one.scale(i * every));
         Vec3 e = from.add(one.scale(Math.min(length, (i + 0.6) * every)));
         mesh.line(s.x, s.y, s.z, e.x, e.y, e.z, argb, width, false);
      }
   }

   /** A line that starts at your eyes would only be a dot: let it begin a bit ahead and lower. */
   private Vec3 outOfTheWay(Minecraft mc, Vec3 from, Vec3 to, Vec3 cam) {
      if (from.distanceToSqr(cam) >= CLEAR * CLEAR) {
         return from;
      }
      Vec3 way = to.subtract(from);
      double length = way.length();
      if (length <= CLEAR * 2) {
         return to;
      }
      way = way.scale(1 / length);
      // Where the line leaves a ball around the camera.
      Vec3 off = from.subtract(cam);
      double b = off.dot(way);
      double t = Math.max(0, -b + Math.sqrt(Math.max(0, b * b - off.lengthSqr() + CLEAR * CLEAR)));
      Vector3fc up = mc.gameRenderer.mainCamera().upVector();
      Vec3 down = new Vec3(-up.x(), -up.y(), -up.z());
      down = down.subtract(way.scale(down.dot(way)));
      if (down.lengthSqr() < 1.0E-6) {
         down = new Vec3(1, 0, 0).subtract(way.scale(way.x));
      }
      return from.add(way.scale(t)).add(down.normalize().scale(0.12));
   }

   // ----- beams -----

   private void beam(Minecraft mc, Scene.Part part, Scene.Mark m, Vec3 cam, boolean tempFocus) {
      Look.Beam mode = m.look.beaconBeamMode == Look.Beam.OFF && tempFocus ? Look.Beam.CURRENT : m.look.beaconBeamMode;
      double alpha = m.alpha;
      if (mode == Look.Beam.OFF) {
         return;
      }
      if (mode == Look.Beam.CURRENT) {
         if (part.beams != null) {
            alpha = part.beams.getOrDefault(m.point, 0F);
         } else if (m.index != Scene.beam(part.route)) {
            return;
         }
      }
      alpha *= m.look.beaconOpacity;
      if (alpha <= 0 || mc.level == null) {
         return;
      }
      Point p = m.point;
      double from = m.look.beaconBeamExtendsBelowWaypoint ? mc.level.getMinY() : p.y();
      double to = Math.max(from + 1, Math.max(mc.level.getMaxY(), p.y() + BeaconRenderer.MAX_RENDER_Y));
      if (!m.look.useBeaconBeamTextures) {
         double half = 0.12 * m.look.beaconWidthScale;
         (m.behind ? this.seen : this.through).fill(new AABB(p.cx() - half, from, p.cz() - half, p.cx() + half, to, p.cz() + half),
            Scene.argb(m.rgb, alpha * 0.18));
         return;
      }
      double wide = m.look.beaconWidthScale;
      if (mc.player != null && !mc.player.isScoping()) {
         wide *= Math.max(1, Math.hypot(p.cx() - cam.x, p.cz() - cam.z) / 96);
      }
      double time = (mc.level.getGameTime() % 24000 + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)) * m.look.beaconMotionSpeed % 40;
      this.beams.add(new Beam(p.cx(), p.cz(), from, to, Scene.argb(m.rgb, alpha), Scene.argb(m.rgb, alpha * 32 / 255),
         BeaconRenderer.SOLID_BEAM_RADIUS * wide, BeaconRenderer.BEAM_GLOW_RADIUS * wide, (float)time, m.behind));
   }

   private void drawBeams(LevelRenderContext ctx, Vec3 cam) {
      for (int pass = 0; pass < 2; pass++) {
         boolean behind = pass == 0;
         List<Beam> now = this.beams.stream().filter(b -> b.behind == behind).toList();
         if (!now.isEmpty()) {
            ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), behind ? Beams.SEEN : Beams.THROUGH, (pose, buf) -> {
               for (Beam b : now) {
                  double turn = Math.toRadians(b.time * 2.25 - 45);
                  column(pose, buf, b, cam, b.core, b.radius, turn, 0.5 / b.radius);
                  column(pose, buf, b, cam, b.glow, b.glowRadius * Math.sqrt(2), Math.PI / 4, 1);
               }
            });
         }
      }
   }

   /** Four sides around the middle. */
   private static void column(PoseStack.Pose pose, VertexConsumer buf, Beam b, Vec3 cam, int argb, double radius, double turn, double stretch) {
      float top = -1 + Mth.frac(-b.time * 0.2F - Mth.floor(-b.time * 0.1F));
      float bottom = (float)((b.to - b.from) * stretch) + top;
      float y0 = (float)(b.from - cam.y);
      float y1 = (float)(b.to - cam.y);
      for (int side = 0; side < 4; side++) {
         double a = turn - side * Math.PI / 2;
         double c = a - Math.PI / 2;
         float x0 = (float)(b.x - cam.x + Math.cos(a) * radius);
         float z0 = (float)(b.z - cam.z + Math.sin(a) * radius);
         float x1 = (float)(b.x - cam.x + Math.cos(c) * radius);
         float z1 = (float)(b.z - cam.z + Math.sin(c) * radius);
         corner(pose, buf, x0, y1, z0, argb, 0, bottom);
         corner(pose, buf, x0, y0, z0, argb, 0, top);
         corner(pose, buf, x1, y0, z1, argb, 1, top);
         corner(pose, buf, x1, y1, z1, argb, 1, bottom);
      }
   }

   private static void corner(PoseStack.Pose pose, VertexConsumer buf, float x, float y, float z, int argb, float u, float v) {
      buf.addVertex(pose, x, y, z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(15728880).setNormal(pose, 0, 1, 0);
   }

   // ----- tracers in the world -----

   private void tracer(Minecraft mc, Scene.Part part, Scene scene, Vec3 cam, boolean tempFocus) {
      var camera = mc.gameRenderer.mainCamera();
      Vector3fc f = camera.forwardVector();
      Vec3 ahead = new Vec3(f.x(), f.y(), f.z());
      for (Tracers.Target t : Tracers.targets(mc, this.prefs, scene, part, cam, tempFocus)) {
         Vec3 to = Scene.box(mc.level, t.point(), 1).getCenter().subtract(cam);
         double depth = to.dot(ahead);
         Vec3 aside = to.subtract(ahead.scale(depth));
         if (depth > 0.05 && (depth > 1 || aside.length() < depth * 4)) {
            // Drawn nearer on the same line of sight, so nothing cuts it off.
            to = to.scale(depth > 1 ? Math.min(1, 32 / depth) : 1 / depth);
         } else {
            Vector3fc up = camera.upVector();
            aside = aside.lengthSqr() < 1.0E-8 ? new Vec3(-up.x(), -up.y(), -up.z()) : aside.normalize();
            to = ahead.add(aside.scale(8));
         }
         Vec3 start = cam.add(ahead);
         Vec3 end = cam.add(to);
         this.through.line(start.x, start.y, start.z, end.x, end.y, end.z, t.argb(), t.look().tracerThickness, false);
      }
   }
}
