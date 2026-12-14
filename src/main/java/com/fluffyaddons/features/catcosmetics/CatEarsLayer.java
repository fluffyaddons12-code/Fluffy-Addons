package com.fluffyaddons.features.catcosmetics;

import com.fluffyaddons.core.ui.Palette;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.joml.Quaternionf;
import org.slf4j.LoggerFactory;

/**
 * Two cat ears on top of the head. Each ear is a thin rounded wedge (fur outside, a lighter inner patch facing
 * forward) that pivots at its base, driven by {@link CatMotion}. Head model space: the head spans x -0.25..0.25,
 * y -0.5..0 (+y is down, top is -0.5), z -0.25..0.25 (front is -z); +x is the player's left.
 */
public final class CatEarsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
   static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("fluffyaddons", "textures/entity/cat_fur.png");
   private static final float W = 0.105F;
   private static final float H = 0.2F;
   private static final float D = 0.018F;
   private static boolean failed;

   public CatEarsLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
      super(parent);
   }

   @Override
   public void submit(PoseStack pose, SubmitNodeCollector nodes, int light, AvatarRenderState s, float yRot, float xRot) {
      if (failed || s.isInvisible) {
         return;
      }
      try {
         int rgb = CatSync.earColor(s.id);
         if (rgb < 0) {
            return;
         }
         CatConfig c = CatConfig.get();
         boolean self = CatSync.self(s.id);
         float size = self ? Math.max(0.5F, Math.min(1.5F, c.earSize)) : 1.0F;
         int outer = 0xFF000000 | rgb;
         int inner = 0xFF000000 | (self ? Palette.rgb(c.earInnerColor) : mix(rgb, 0xFFAFCB, 0.7F));
         int overlay = LivingEntityRenderer.getOverlayCoords(s, 0.0F);
         CatMotion.State st = CatMotion.get(s);
         boolean helmet = !s.headEquipment.isEmpty();
         float top = helmet ? -0.565F : -0.5F;
         float x = helmet ? 0.18F : 0.165F;
         pose.pushPose();
         this.getParentModel().head.translateAndRotate(pose);
         for (int e = 0; e < 2; e++) {
            float o = e == 0 ? 1.0F : -1.0F;
            pose.pushPose();
            pose.translate(o * x, top + 0.01F, 0.03F);
            float back = 0.08F + st.back + st.twitch[e] * 0.35F;
            float lean = o * (0.14F + st.spread) + st.side;
            pose.mulPose(new Quaternionf().rotateZ(lean).rotateX(-back).rotateY(o * (-0.3F + st.twitch[e] * 0.5F)));
            pose.scale(size, size, size);
            final float fo = o;
            nodes.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE), (p, vc) -> ear(vc, p, light, overlay, fo, outer, inner));
            pose.popPose();
         }
         pose.popPose();
      } catch (Throwable t) {
         failed = true;
         LoggerFactory.getLogger("fluffyaddons").error("Cat Ears disabled after error", t);
      }
   }

   static int mix(int a, int b, float t) {
      int r = Math.round((a >> 16 & 255) * (1.0F - t) + (b >> 16 & 255) * t);
      int g = Math.round((a >> 8 & 255) * (1.0F - t) + (b >> 8 & 255) * t);
      int bl = Math.round((a & 255) * (1.0F - t) + (b & 255) * t);
      return r << 16 | g << 8 | bl;
   }

   /** Ear outline (x, y) in units of W and H; o mirrors it so the tip leans outward. Convex, base first. */
   private static final float[][] SHAPE = {{-1.0F, 0.0F}, {1.0F, 0.0F}, {0.72F, -0.48F}, {0.22F, -1.0F}};
   private static final float[][] INNER = {{-0.6F, -0.06F}, {0.62F, -0.06F}, {0.45F, -0.42F}, {0.17F, -0.8F}};

   private static void ear(VertexConsumer vc, Pose p, int light, int overlay, float o, int outer, int inner) {
      float[] xs = new float[4];
      float[] ys = new float[4];
      for (int i = 0; i < 4; i++) {
         xs[i] = SHAPE[i][0] * W * o;
         ys[i] = SHAPE[i][1] * H;
      }
      // Front (faces forward, -z) and back.
      quad(vc, p, light, overlay, outer, xs, ys, -D, 0.0F, 0.0F, -1.0F);
      quad(vc, p, light, overlay, outer, xs, ys, D, 0.0F, 0.0F, 1.0F);
      // Edges around the outline (the base sits inside the head).
      for (int i = 1; i < 4; i++) {
         int j = (i + 1) % 4;
         float ex = xs[j] - xs[i];
         float ey = ys[j] - ys[i];
         float len = (float)Math.sqrt(ex * ex + ey * ey);
         float nx = -ey / len * o;
         float ny = ex / len * o;
         v(vc, p, xs[i], ys[i], -D, 0.0F, 0.0F, outer, light, overlay, nx, ny, 0.0F);
         v(vc, p, xs[j], ys[j], -D, 1.0F, 0.0F, outer, light, overlay, nx, ny, 0.0F);
         v(vc, p, xs[j], ys[j], D, 1.0F, 0.1F, outer, light, overlay, nx, ny, 0.0F);
         v(vc, p, xs[i], ys[i], D, 0.0F, 0.1F, outer, light, overlay, nx, ny, 0.0F);
      }
      // Inner patch, just in front of the front face.
      for (int i = 0; i < 4; i++) {
         xs[i] = INNER[i][0] * W * o;
         ys[i] = INNER[i][1] * H;
      }
      quad(vc, p, light, overlay, inner, xs, ys, -D - 0.003F, 0.0F, 0.0F, -1.0F);
   }

   private static void quad(VertexConsumer vc, Pose p, int light, int overlay, int color, float[] xs, float[] ys, float z, float nx, float ny, float nz) {
      for (int i = 0; i < 4; i++) {
         v(vc, p, xs[i], ys[i], z, xs[i] / (2.0F * W) + 0.5F, -ys[i] / H, color, light, overlay, nx, ny, nz);
      }
   }

   static void v(VertexConsumer vc, Pose p, float x, float y, float z, float u, float v, int color, int light, int overlay, float nx, float ny, float nz) {
      vc.addVertex(p, x, y, z).setColor(color).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
   }
}
