package com.fluffyaddons.features.waypoints;

import com.fluffyaddons.FluffyAddons;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.util.Arrays;
import java.util.Optional;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

/**
 * Coloured boxes and lines collected into one go. Lines are turned into flat strips that face the camera, so they can
 * have any width and soft edges without a shader of their own.
 */
final class Mesh {
   private static final double NEAR = 0.05;
   /** An edge of a box is never wider than this part of a block, so a box far away keeps its shape. */
   private static final double EDGE_SHARE = 0.1;
   private static final int FLOATS = 12;

   private static final RenderType SEEN = type("seen", false);
   private static final RenderType THROUGH = type("through", true);

   private static RenderType type(String name, boolean through) {
      RenderPipeline.Builder b = RenderPipeline.builder(new RenderPipeline.Snippet[]{RenderPipelines.DEBUG_FILLED_SNIPPET})
         .withLocation(FluffyAddons.id("waypoints/" + name))
         .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
         .withPrimitiveTopology(PrimitiveTopology.QUADS)
         .withCull(false);
      if (through) {
         b = b.withDepthStencilState(Optional.empty());
      } else {
         b = b.withDepthStencilState(new com.mojang.renderpearl.api.pipeline.DepthStencilState(
            com.mojang.renderpearl.api.pipeline.DepthStencilState.DEFAULT.depthTest(), false));
      }
      return RenderType.create("fluffy_waypoints_" + name, RenderSetup.builder(b.build()).createRenderSetup());
   }

   private final boolean through;
   /** Four corners a quad. */
   private float[] at = new float[FLOATS * 64];
   private int[] colors = new int[4 * 64];
   private int quads;

   private Vec3 cam = Vec3.ZERO;
   private float fx;
   private float fy;
   private float fz;
   /** How many blocks one pixel is, one block in front of the camera. */
   private double pixel;
   private boolean soft;

   Mesh(boolean through) {
      this.through = through;
   }

   void begin(LevelRenderContext ctx, boolean soft) {
      Minecraft mc = Minecraft.getInstance();
      var view = ctx.levelState().cameraRenderState;
      Vector3fc f = mc.gameRenderer.mainCamera().forwardVector();
      this.cam = view.pos;
      this.fx = f.x();
      this.fy = f.y();
      this.fz = f.z();
      this.pixel = 2 / (Math.abs(view.projectionMatrix.m11()) * Math.max(1, mc.getWindow().getHeight()));
      this.soft = soft;
      this.quads = 0;
   }

   void draw(LevelRenderContext ctx) {
      if (this.quads == 0) {
         return;
      }
      ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), this.through ? THROUGH : SEEN, (pose, buf) -> {
         for (int i = 0, c = 0; c < this.quads * 4; i += 3, c++) {
            buf.addVertex(pose, this.at[i], this.at[i + 1], this.at[i + 2]).setColor(this.colors[c]);
         }
      });
   }

   private void corner(double x, double y, double z, int argb, int corner) {
      int i = this.quads * FLOATS + corner * 3;
      this.at[i] = (float)x;
      this.at[i + 1] = (float)y;
      this.at[i + 2] = (float)z;
      this.colors[this.quads * 4 + corner] = argb;
      if (corner == 3 && ++this.quads * 4 == this.colors.length) {
         this.at = Arrays.copyOf(this.at, this.at.length * 2);
         this.colors = Arrays.copyOf(this.colors, this.colors.length * 2);
      }
   }

   void fill(AABB b, int argb) {
      if (argb >>> 24 == 0) {
         return;
      }
      double[] x = {b.minX - this.cam.x, b.maxX - this.cam.x};
      double[] y = {b.minY - this.cam.y, b.maxY - this.cam.y};
      double[] z = {b.minZ - this.cam.z, b.maxZ - this.cam.z};
      for (int side = 0; side < 2; side++) {
         for (int c = 0; c < 4; c++) {
            this.corner(x[side], y[c >> 1], z[(c + 1 >> 1) & 1], argb, c);
         }
         for (int c = 0; c < 4; c++) {
            this.corner(x[c >> 1], y[side], z[(c + 1 >> 1) & 1], argb, c);
         }
         for (int c = 0; c < 4; c++) {
            this.corner(x[c >> 1], y[(c + 1 >> 1) & 1], z[side], argb, c);
         }
      }
   }

   void outline(AABB b, int argb, double width) {
      double[] x = {b.minX, b.maxX};
      double[] y = {b.minY, b.maxY};
      double[] z = {b.minZ, b.maxZ};
      for (int c = 0; c < 4; c++) {
         int i = c & 1;
         int k = c >> 1;
         this.line(x[0], y[i], z[k], x[1], y[i], z[k], argb, width, true);
         this.line(x[i], y[0], z[k], x[i], y[1], z[k], argb, width, true);
         this.line(x[i], y[k], z[0], x[i], y[k], z[1], argb, width, true);
      }
   }

   /** @param width in pixels; @param edge an edge of a box */
   void line(double x0, double y0, double z0, double x1, double y1, double z1, int argb, double width, boolean edge) {
      if (argb >>> 24 == 0 || !(width > 0)) {
         return;
      }
      x0 -= this.cam.x;
      y0 -= this.cam.y;
      z0 -= this.cam.z;
      x1 -= this.cam.x;
      y1 -= this.cam.y;
      z1 -= this.cam.z;
      double d0 = x0 * this.fx + y0 * this.fy + z0 * this.fz;
      double d1 = x1 * this.fx + y1 * this.fy + z1 * this.fz;
      if (d0 < NEAR && d1 < NEAR) {
         return;
      }
      // The part behind the camera is cut off.
      if (d0 < NEAR) {
         double t = (NEAR - d0) / (d1 - d0);
         x0 += (x1 - x0) * t;
         y0 += (y1 - y0) * t;
         z0 += (z1 - z0) * t;
         d0 = NEAR;
      } else if (d1 < NEAR) {
         double t = (NEAR - d1) / (d0 - d1);
         x1 += (x0 - x1) * t;
         y1 += (y0 - y1) * t;
         z1 += (z0 - z1) * t;
         d1 = NEAR;
      }
      // Which way it runs on the screen: both ends at the same depth, then the difference. It lies flat in the view.
      double sx = x1 / d1 - x0 / d0;
      double sy = y1 / d1 - y0 / d0;
      double sz = z1 / d1 - z0 / d0;
      double len = Math.sqrt(sx * sx + sy * sy + sz * sz);
      if (len < 1.0E-7) {
         return;
      }
      sx /= len;
      sy /= len;
      sz /= len;
      double px = this.fy * sz - this.fz * sy;
      double py = this.fz * sx - this.fx * sz;
      double pz = this.fx * sy - this.fy * sx;
      double p0 = this.pixel * d0;
      double p1 = this.pixel * d1;
      double w0 = edge ? Math.min(width, EDGE_SHARE / p0) : width;
      double w1 = edge ? Math.min(width, EDGE_SHARE / p1) : width;
      if (!this.soft && edge) {
         // Without soft edges a line thinner than a pixel would get holes.
         int faded = (int)((argb >>> 24) * Math.min(1, Math.max(w0, w1)));
         argb = argb & 0xFFFFFF | faded << 24;
         w0 = Math.max(1, w0);
         w1 = Math.max(1, w1);
      }
      double h0 = w0 / 2;
      double h1 = w1 / 2;
      if (edge) {
         // A bit longer, so the edges meet in the corners.
         double e0 = h0 * 0.8 * p0;
         double e1 = h1 * 0.8 * p1;
         x0 -= sx * e0;
         y0 -= sy * e0;
         z0 -= sz * e0;
         x1 += sx * e1;
         y1 += sy * e1;
         z1 += sz * e1;
      }
      if (!this.soft) {
         this.strip(x0, y0, z0, x1, y1, z1, px, py, pz, -h0 * p0, h0 * p0, -h1 * p1, h1 * p1, argb, argb);
         return;
      }
      double in0 = Math.max(0, h0 - 0.5);
      double in1 = Math.max(0, h1 - 0.5);
      int core = w0 >= 1 && w1 >= 1 ? argb : argb & 0xFFFFFF | (int)((argb >>> 24) * Math.min(1, Math.max(w0, w1))) << 24;
      int none = argb & 0xFFFFFF;
      double o0 = (h0 + 0.5) * p0;
      double o1 = (h1 + 0.5) * p1;
      in0 *= p0;
      in1 *= p1;
      this.strip(x0, y0, z0, x1, y1, z1, px, py, pz, -o0, -in0, -o1, -in1, none, core);
      this.strip(x0, y0, z0, x1, y1, z1, px, py, pz, -in0, in0, -in1, in1, core, core);
      this.strip(x0, y0, z0, x1, y1, z1, px, py, pz, in0, o0, in1, o1, core, none);
   }

   private void strip(double x0, double y0, double z0, double x1, double y1, double z1, double px, double py, double pz,
      double a0, double b0, double a1, double b1, int from, int to) {
      this.corner(x0 + px * a0, y0 + py * a0, z0 + pz * a0, from, 0);
      this.corner(x1 + px * a1, y1 + py * a1, z1 + pz * a1, from, 1);
      this.corner(x1 + px * b1, y1 + py * b1, z1 + pz * b1, to, 2);
      this.corner(x0 + px * b0, y0 + py * b0, z0 + pz * b0, to, 3);
   }
}
