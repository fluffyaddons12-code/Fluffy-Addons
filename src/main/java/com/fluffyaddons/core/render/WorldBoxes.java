package com.fluffyaddons.core.render;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.fluffyaddons.FluffyAddons;
import java.util.Optional;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Filled and outlined boxes in the world, with or without depth testing. */
public final class WorldBoxes {
   private static RenderPipeline lines(String name, boolean xray) {
      RenderPipeline.Builder b = RenderPipeline.builder(new Snippet[]{RenderPipelines.LINES_SNIPPET})
         .withLocation(FluffyAddons.id("boxes/" + name))
         .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH)
         .withPrimitiveTopology(PrimitiveTopology.LINES)
         .withCull(false);
      //#if MC >= 26.3
      //$$ // On 26.3 the lines snippet has no colour target (vanilla adds one per pipeline). Without it the pipeline has
      //$$ // 0 colour targets and drawing it crashes: "Render pass color attachment count must match pipeline color target state count".
      //$$ b = b.withColorTargetState(com.mojang.renderpearl.api.pipeline.ColorTargetState.DEFAULT);
      //#endif
      if (xray) {
         b = b.withDepthStencilState(Optional.empty());
      }
      return b.build();
   }

   private static RenderPipeline filled(String name, boolean xray) {
      RenderPipeline.Builder b = RenderPipeline.builder(new Snippet[]{RenderPipelines.DEBUG_FILLED_SNIPPET})
         .withLocation(FluffyAddons.id("boxes/" + name))
         .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
         .withPrimitiveTopology(PrimitiveTopology.TRIANGLE_STRIP)
         .withCull(false);
      if (xray) {
         b = b.withDepthStencilState(Optional.empty());
      }
      return b.build();
   }

   private static final RenderType LINES = RenderType.create("fluffy_lines", RenderSetup.builder(lines("lines", false)).setLayeringTransform(LayeringTransform.NO_LAYERING).createRenderSetup());
   private static final RenderType LINES_XRAY = RenderType.create("fluffy_lines_xray", RenderSetup.builder(lines("lines_xray", true)).setLayeringTransform(LayeringTransform.NO_LAYERING).createRenderSetup());
   private static final RenderType FILLED = RenderType.create("fluffy_filled", RenderSetup.builder(filled("filled", false)).createRenderSetup());
   private static final RenderType FILLED_XRAY = RenderType.create("fluffy_filled_xray", RenderSetup.builder(filled("filled_xray", true)).createRenderSetup());
   //#if MC >= 26.3
   //$$ /** See-through coloured quads (position + colour), used by Player ESP on 26.3 where textBackgroundSeeThrough is gone. */
   //$$ public static final RenderType QUADS_XRAY = RenderType.create("fluffy_quads_xray", RenderSetup.builder(RenderPipeline.builder(new Snippet[]{RenderPipelines.DEBUG_FILLED_SNIPPET})
   //$$    .withLocation(FluffyAddons.id("boxes/quads_xray"))
   //$$    .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
   //$$    .withPrimitiveTopology(PrimitiveTopology.QUADS)
   //$$    .withCull(false)
   //$$    .withDepthStencilState(Optional.empty())
   //$$    .build()).createRenderSetup());
   //#endif

   private WorldBoxes() {
   }

   /** @param argb colour with alpha; @param throughWalls draw even when blocked */
   public static void filled(LevelRenderContext ctx, AABB box, int argb, boolean throughWalls) {
      Vec3 cam = ctx.levelState().cameraRenderState.pos;
      PoseStack pose = ctx.poseStack();
      float r = (argb >> 16 & 0xFF) / 255.0F;
      float g = (argb >> 8 & 0xFF) / 255.0F;
      float b = (argb & 0xFF) / 255.0F;
      float a = (argb >>> 24) / 255.0F;
      float x0 = (float)(box.minX - cam.x);
      float y0 = (float)(box.minY - cam.y);
      float z0 = (float)(box.minZ - cam.z);
      float x1 = (float)(box.maxX - cam.x);
      float y1 = (float)(box.maxY - cam.y);
      float z1 = (float)(box.maxZ - cam.z);
      ctx.submitNodeCollector().submitCustomGeometry(pose, throughWalls ? FILLED_XRAY : FILLED, (p, buf) -> strip(p, buf, x0, y0, z0, x1, y1, z1, r, g, b, a));
   }

   /** Many boxes of one colour in one go. Much cheaper than one {@link #filled} each. */
   public static void filled(LevelRenderContext ctx, java.util.List<AABB> boxes, int argb, boolean throughWalls) {
      Vec3 cam = ctx.levelState().cameraRenderState.pos;
      float r = (argb >> 16 & 0xFF) / 255.0F;
      float g = (argb >> 8 & 0xFF) / 255.0F;
      float b = (argb & 0xFF) / 255.0F;
      float a = (argb >>> 24) / 255.0F;
      ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), throughWalls ? FILLED_XRAY : FILLED, (p, buf) -> {
         for (AABB box : boxes) {
            strip(p, buf, (float)(box.minX - cam.x), (float)(box.minY - cam.y), (float)(box.minZ - cam.z),
               (float)(box.maxX - cam.x), (float)(box.maxY - cam.y), (float)(box.maxZ - cam.z), r, g, b, a);
         }
      });
   }

   /** The 12 edges of every box, for {@link #lines}. */
   public static double[] edges(java.util.List<AABB> boxes) {
      double[] out = new double[boxes.size() * 72];
      int n = 0;
      for (AABB b : boxes) {
         double[] x = {b.minX, b.maxX}, y = {b.minY, b.maxY}, z = {b.minZ, b.maxZ};
         for (int i = 0; i < 2; i++) {
            for (int k = 0; k < 2; k++) {
               double[] at = {x[0], y[i], z[k], x[1], y[i], z[k], x[i], y[0], z[k], x[i], y[1], z[k], x[i], y[k], z[0], x[i], y[k], z[1]};
               System.arraycopy(at, 0, out, n, 18);
               n += 18;
            }
         }
      }
      return out;
   }

   public static void outline(LevelRenderContext ctx, AABB box, int argb, float width, boolean throughWalls) {
      Vec3 cam = ctx.levelState().cameraRenderState.pos;
      PoseStack pose = ctx.poseStack();
      float r = (argb >> 16 & 0xFF) / 255.0F;
      float g = (argb >> 8 & 0xFF) / 255.0F;
      float b = (argb & 0xFF) / 255.0F;
      float a = (argb >>> 24) / 255.0F;
      float x0 = (float)(box.minX - cam.x);
      float y0 = (float)(box.minY - cam.y);
      float z0 = (float)(box.minZ - cam.z);
      float x1 = (float)(box.maxX - cam.x);
      float y1 = (float)(box.maxY - cam.y);
      float z1 = (float)(box.maxZ - cam.z);
      float[][] e = {
         {x0, y0, z0, x1, y0, z0}, {x0, y0, z1, x1, y0, z1}, {x0, y1, z0, x1, y1, z0}, {x0, y1, z1, x1, y1, z1},
         {x0, y0, z0, x0, y1, z0}, {x1, y0, z0, x1, y1, z0}, {x0, y0, z1, x0, y1, z1}, {x1, y0, z1, x1, y1, z1},
         {x0, y0, z0, x0, y0, z1}, {x1, y0, z0, x1, y0, z1}, {x0, y1, z0, x0, y1, z1}, {x1, y1, z0, x1, y1, z1}
      };
      ctx.submitNodeCollector().submitCustomGeometry(pose, throughWalls ? LINES_XRAY : LINES, (p, buf) -> {
         for (float[] l : e) {
            float nx = l[3] - l[0];
            float ny = l[4] - l[1];
            float nz = l[5] - l[2];
            float len = (float)Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (len > 0.0F) {
               nx /= len;
               ny /= len;
               nz /= len;
            }
            buf.addVertex(p, l[0], l[1], l[2]).setColor(r, g, b, a).setNormal(p, nx, ny, nz).setLineWidth(width);
            buf.addVertex(p, l[3], l[4], l[5]).setColor(r, g, b, a).setNormal(p, nx, ny, nz).setLineWidth(width);
         }
      });
   }

   /** A single line between two world positions (tracers). */
   public static void line(LevelRenderContext ctx, Vec3 from, Vec3 to, int argb, float width, boolean throughWalls) {
      Vec3 cam = ctx.levelState().cameraRenderState.pos;
      float r = (argb >> 16 & 0xFF) / 255.0F;
      float g = (argb >> 8 & 0xFF) / 255.0F;
      float b = (argb & 0xFF) / 255.0F;
      float a = (argb >>> 24) / 255.0F;
      float x0 = (float)(from.x - cam.x);
      float y0 = (float)(from.y - cam.y);
      float z0 = (float)(from.z - cam.z);
      float x1 = (float)(to.x - cam.x);
      float y1 = (float)(to.y - cam.y);
      float z1 = (float)(to.z - cam.z);
      float nx = x1 - x0;
      float ny = y1 - y0;
      float nz = z1 - z0;
      float len = (float)Math.sqrt(nx * nx + ny * ny + nz * nz);
      if (len > 0.0F) {
         nx /= len;
         ny /= len;
         nz /= len;
      }
      float fx = nx;
      float fy = ny;
      float fz = nz;
      ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), throughWalls ? LINES_XRAY : LINES, (p, buf) -> {
         buf.addVertex(p, x0, y0, z0).setColor(r, g, b, a).setNormal(p, fx, fy, fz).setLineWidth(width);
         buf.addVertex(p, x1, y1, z1).setColor(r, g, b, a).setNormal(p, fx, fy, fz).setLineWidth(width);
      });
   }

   /** Many lines in one go (x0, y0, z0, x1, y1, z1 for each, in world positions). Much cheaper than one {@link #line} each. */
   public static void lines(LevelRenderContext ctx, double[] at, int argb, float width, boolean throughWalls) {
      Vec3 cam = ctx.levelState().cameraRenderState.pos;
      ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), throughWalls ? LINES_XRAY : LINES, (p, buf) -> {
         for (int i = 0; i + 5 < at.length; i += 6) {
            float x0 = (float)(at[i] - cam.x);
            float y0 = (float)(at[i + 1] - cam.y);
            float z0 = (float)(at[i + 2] - cam.z);
            float x1 = (float)(at[i + 3] - cam.x);
            float y1 = (float)(at[i + 4] - cam.y);
            float z1 = (float)(at[i + 5] - cam.z);
            float nx = x1 - x0;
            float ny = y1 - y0;
            float nz = z1 - z0;
            float len = (float)Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (len > 0.0F) {
               nx /= len;
               ny /= len;
               nz /= len;
            }
            buf.addVertex(p, x0, y0, z0).setColor(argb).setNormal(p, nx, ny, nz).setLineWidth(width);
            buf.addVertex(p, x1, y1, z1).setColor(argb).setNormal(p, nx, ny, nz).setLineWidth(width);
         }
      });
   }

   private static void strip(Pose p, VertexConsumer b, float x0, float y0, float z0, float x1, float y1, float z1, float r, float g, float bl, float a) {
      float[][] v = {
         {x0, y0, z0}, {x0, y0, z0}, {x0, y0, z0}, {x0, y0, z1}, {x0, y1, z0}, {x0, y1, z1}, {x0, y1, z1}, {x0, y0, z1},
         {x1, y1, z1}, {x1, y0, z1}, {x1, y0, z1}, {x1, y0, z0}, {x1, y1, z1}, {x1, y1, z0}, {x1, y1, z0}, {x1, y0, z0},
         {x0, y1, z0}, {x0, y0, z0}, {x0, y0, z0}, {x1, y0, z0}, {x0, y0, z1}, {x1, y0, z1}, {x1, y0, z1}, {x0, y1, z0},
         {x0, y1, z0}, {x0, y1, z1}, {x1, y1, z0}, {x1, y1, z1}, {x1, y1, z1}, {x1, y1, z1}
      };
      for (float[] q : v) {
         b.addVertex(p, q[0], q[1], q[2]).setColor(r, g, bl, a);
      }
   }

   /** A billboard text label at a world position (scale 1 = nametag size). */
   public static void text(LevelRenderContext ctx, Vec3 at, String text, float scale, boolean throughWalls) {
      text(ctx, at, text, 0xFFFFFF, scale, throughWalls);
   }

   /** Labels stay the same for many frames; the same component also keeps its laid out text. Render thread only. */
   private static final java.util.Map<String, net.minecraft.network.chat.Component> LABELS = new java.util.HashMap<>();

   /** Same, in an RGB colour. */
   public static void text(LevelRenderContext ctx, Vec3 at, String text, int rgb, float scale, boolean throughWalls) {
      net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
      var cam = ctx.levelState().cameraRenderState;
      PoseStack pose = ctx.poseStack();
      if (LABELS.size() > 512) LABELS.clear();
      net.minecraft.network.chat.Component comp = LABELS.computeIfAbsent(text, net.minecraft.network.chat.Component::literal);
      float s = 0.025F * scale;
      pose.pushPose();
      pose.translate((float)(at.x - cam.pos.x), (float)(at.y - cam.pos.y), (float)(at.z - cam.pos.z));
      pose.mulPose(cam.orientation);
      pose.scale(s, -s, s);
      ctx.submitNodeCollector().submitText(pose, -mc.font.width(comp) / 2.0F, 0.0F, comp.getVisualOrderText(), true,
         throughWalls ? net.minecraft.client.gui.Font.DisplayMode.SEE_THROUGH : net.minecraft.client.gui.Font.DisplayMode.NORMAL, 15728880, 0xFF000000 | rgb, 0, 0);
      pose.popPose();
   }
}
