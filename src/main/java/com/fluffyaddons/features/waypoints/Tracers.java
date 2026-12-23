package com.fluffyaddons.features.waypoints;

import com.fluffyaddons.FluffyAddons;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2f;

/** The line from the crosshair to the waypoint you go to. */
final class Tracers {
   record Target(Point point, Look look, int argb) {
   }

   private Tracers() {
   }

   static List<Target> targets(Minecraft mc, Prefs prefs, Scene scene, Scene.Part part, Vec3 cam, boolean tempFocus) {
      Route r = part.route;
      Vec3 feet = mc.player == null ? cam : mc.player.position();
      boolean focus = tempFocus && r.temporary && r.walk.only != null;
      List<Target> out = new ArrayList<>(1);
      if (part.tracers != null) {
         for (Map.Entry<Point, Float> e : part.tracers.entrySet()) {
            int i = r.indexOf(e.getKey());
            if (i >= 0 && e.getKey().on() && (i == r.walk.index() || !Scene.gone(r, i))) {
               add(out, prefs, scene, part, i, e.getValue(), feet, cam, false);
            }
         }
         return out;
      }
      int target;
      if (focus) {
         target = r.indexOf(r.walk.only);
      } else if (r.all && !r.temporary && r.source == null) {
         target = nearest(prefs, part, feet, cam);
      } else {
         target = r.walk.target() == null ? -1 : r.walk.index();
      }
      if (target >= 0) {
         add(out, prefs, scene, part, target, 1, feet, cam, focus);
      }
      return out;
   }

   private static boolean on(Prefs prefs, Route r, Look look) {
      return r.temporary || !r.steps() ? look.showTracer : prefs.all.showDungeonTracers;
   }

   private static void add(List<Target> out, Prefs prefs, Scene scene, Scene.Part part, int i, float fade, Vec3 feet, Vec3 cam, boolean focus) {
      Route r = part.route;
      Point p = r.get(i);
      Look look = prefs.look(r, p);
      if (!focus && (!on(prefs, r, look) || r.all && look.hideTracerOnStaticRoutes) || !Scene.inRange(look, p, cam) || Scene.tooClose(look, p, feet)) {
         return;
      }
      double alpha = (focus ? Math.max(0.5, look.tracerOpacity) : look.tracerOpacity) * fade;
      if (alpha > 0) {
         out.add(new Target(p, look, Scene.argb(look.matchTracerToWaypointColor ? scene.color(r, i, look) : look.tracerColor, alpha)));
      }
   }

   /** All at once: the closest one that may have a tracer. */
   private static int nearest(Prefs prefs, Scene.Part part, Vec3 feet, Vec3 cam) {
      int best = -1;
      double closest = Double.MAX_VALUE;
      for (Scene.Mark m : part.marks) {
         double d = m.point.distanceSq(feet.x, feet.y, feet.z);
         if (d < closest && !m.look.hideTracerOnStaticRoutes && on(prefs, part.route, m.look)) {
            best = m.index;
            closest = d;
         }
      }
      return best;
   }

   static void draw(Minecraft mc, GuiGraphicsExtractor g, Eye eye, Prefs prefs, Scene scene, boolean tempFocus) {
      double cx = g.guiWidth() / 2.0;
      double cy = g.guiHeight() / 2.0;
      Vec3 cam = mc.gameRenderer.mainCamera().position();
      for (Scene.Part part : scene.parts) {
         for (Target t : targets(mc, prefs, scene, part, cam, tempFocus)) {
            Vec3 to = Scene.box(mc.level, t.point, 1).getCenter();
            boolean outside = eye.findOrEdge(to.x, to.y, to.z);
            double dx = eye.x - cx;
            double dy = eye.y - cy;
            double length = Math.hypot(dx, dy);
            if (length < 1.0E-4) {
               continue;
            }
            dx /= length;
            dy /= length;
            double gap = Math.max(0, t.look.tracerCenterGap);
            boolean soft = prefs.all.renderAntialiasing;
            if (length > gap) {
               line(mc, g, cx + dx * gap, cy + dy * gap, eye.x, eye.y, t.argb, t.look.tracerThickness, soft);
            }
            if (outside && t.look.tracerEdgeArrow) {
               double size = Math.min(7, length / 2);
               double x = eye.x - dx * size;
               double y = eye.y - dy * size;
               for (int side = -1; side <= 1; side += 2) {
                  line(mc, g, x, y, x - dx * size + side * dy * size / 2, y - dy * size - side * dx * size / 2, t.argb, t.look.tracerThickness, soft);
               }
            }
         }
      }
   }

   /** @param width in real pixels */
   static void line(Minecraft mc, GuiGraphicsExtractor g, double x0, double y0, double x1, double y1, int argb, double width, boolean soft) {
      double length = Math.hypot(x1 - x0, y1 - y0);
      if (length < 1.0E-5 || argb >>> 24 == 0) {
         return;
      }
      double px = 1.0 / mc.getWindow().getGuiScale();
      double half = Math.max(1, width) / 2 * px;
      double nx = -(y1 - y0) / length;
      double ny = (x1 - x0) / length;
      int fade = argb & 0xFFFFFF;
      double in = soft ? Math.max(0, half - px / 2) : half;
      double out = half + px / 2;
      Matrix3x2f pose = new Matrix3x2f(g.pose());
      double reach = out + 1;
      int left = (int)Math.floor(Math.min(x0, x1) - reach);
      int top = (int)Math.floor(Math.min(y0, y1) - reach);
      ScreenRectangle bounds = new ScreenRectangle(left, top, (int)Math.ceil(Math.max(x0, x1) + reach) - left,
         (int)Math.ceil(Math.max(y0, y1) + reach) - top).transformMaxBounds(pose);
      g.guiRenderState.addGuiElement(new Strip(pose, bounds, (float)x0, (float)y0, (float)x1, (float)y1, (float)nx, (float)ny, (float)in,
         soft ? (float)out : 0, argb, fade));
   }

   /** A line with soft sides as plain coloured quads. */
   private record Strip(Matrix3x2f pose, ScreenRectangle bounds, float x0, float y0, float x1, float y1, float nx, float ny, float in, float out,
      int color, int none) implements GuiElementRenderState {
      @Override
      public void buildVertices(VertexConsumer buf) {
         this.band(buf, -this.in, this.in, this.color, this.color);
         if (this.out > 0) {
            this.band(buf, -this.out, -this.in, this.none, this.color);
            this.band(buf, this.in, this.out, this.color, this.none);
         }
      }

      private void band(VertexConsumer buf, float a, float b, int from, int to) {
         buf.addVertexWith2DPose(this.pose, this.x0 + this.nx * a, this.y0 + this.ny * a).setColor(from);
         buf.addVertexWith2DPose(this.pose, this.x0 + this.nx * b, this.y0 + this.ny * b).setColor(to);
         buf.addVertexWith2DPose(this.pose, this.x1 + this.nx * b, this.y1 + this.ny * b).setColor(to);
         buf.addVertexWith2DPose(this.pose, this.x1 + this.nx * a, this.y1 + this.ny * a).setColor(from);
      }

      @Override
      public RenderPipeline pipeline() {
         return LINE;
      }

      @Override
      public TextureSetup textureSetup() {
         return TextureSetup.noTexture();
      }

      @Override
      public ScreenRectangle scissorArea() {
         return null;
      }
   }

   private static final RenderPipeline LINE = RenderPipeline.builder(RenderPipelines.GUI_SNIPPET)
      .withLocation(FluffyAddons.id("waypoints/screen_line")).withCull(false).build();
}
