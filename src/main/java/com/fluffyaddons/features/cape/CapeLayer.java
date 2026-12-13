package com.fluffyaddons.features.cape;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Quaternionf;
import org.slf4j.LoggerFactory;

/** Draws a 10x16 px cape on the body, swinging like the vanilla one, textured with the player's image/GIF. */
public final class CapeLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
   private static final float HALF_W = 5.0F / 16.0F * 1.02F;
   private static final float HEIGHT = 1.0F * 1.02F;
   private static final float THICK = 1.0F / 16.0F;
   private static final float DEG = (float)(Math.PI / 180.0);
   private static boolean failed;

   public CapeLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
      super(parent);
   }

   @Override
   public void submit(PoseStack pose, SubmitNodeCollector nodes, int light, AvatarRenderState s, float yRot, float xRot) {
      if (failed || s.isInvisible || !CapeFeature.INSTANCE.isEnabled() || WaveyCapesCompat.active()) {
         return;
      }
      final int capeLight = com.fluffyaddons.features.galaxyhand.GalaxyTag.cape(light);
      try {
         CapeFeature.View view = CapeFeature.INSTANCE.viewFor(s);
         if (view == null) {
            return;
         }
         CapeConfig c = CapeConfig.get();
         Identifier tex = view.img().frame(c.animate, c.speed);
         if (tex == null) {
            return;
         }
         float[] uv = view.uv();
         final float fu0 = uv[0], fu1 = uv[1], fv0 = uv[2], fv1 = uv[3];
         boolean armor = !s.chestEquipment.isEmpty();
         pose.pushPose();
         this.getParentModel().body.translateAndRotate(pose);
         pose.translate(0.0F, armor ? -0.053F : 0.0F, (armor ? 3.0F : 2.0F) / 16.0F + 0.002F);
         float tilt = 6.0F + s.capeLean / 2.0F + s.capeFlap;
         pose.mulPose(new Quaternionf().rotateX(tilt * DEG).rotateZ(s.capeLean2 / 2.0F * DEG).rotateY(-s.capeLean2 / 2.0F * DEG));
         nodes.submitCustomGeometry(pose, RenderTypes.entityCutout(tex), (p, vc) -> draw(p, vc, capeLight, fu0, fu1, fv0, fv1));
         pose.popPose();
      } catch (Throwable t) {
         failed = true;
         LoggerFactory.getLogger("fluffyaddons").error("Cape disabled after error", t);
      }
   }

   /** Box from z=0 (against the back) to z=THICK (outside). Model space: -X is the player's right, +Y is down. */
   private static void draw(Pose p, VertexConsumer vc, int light, float u0, float u1, float v0, float v1) {
      float w = HALF_W;
      float h = HEIGHT;
      float t = THICK;
      // Outside, seen from behind: image reads normally.
      quad(vc, p, light, -w, 0, t, u1, v0, w, 0, t, u0, v0, w, h, t, u0, v1, -w, h, t, u1, v1, 0, 0, 1);
      // Inside, against the back.
      quad(vc, p, light, -w, 0, 0, u0, v0, -w, h, 0, u0, v1, w, h, 0, u1, v1, w, 0, 0, u1, v0, 0, 0, -1);
      float eu = u0 + 0.001F;
      float ev = v1 - 0.001F;
      // Sides and edges reuse a thin strip of the image's border.
      quad(vc, p, light, w, 0, 0, eu, v0, w, h, 0, eu, v1, w, h, t, eu, v1, w, 0, t, eu, v0, 1, 0, 0);
      quad(vc, p, light, -w, 0, 0, eu, v0, -w, 0, t, eu, v0, -w, h, t, eu, v1, -w, h, 0, eu, v1, -1, 0, 0);
      quad(vc, p, light, -w, h, t, u0, ev, w, h, t, u1, ev, w, h, 0, u1, ev, -w, h, 0, u0, ev, 0, 1, 0);
      quad(vc, p, light, -w, 0, 0, u0, v0, w, 0, 0, u1, v0, w, 0, t, u1, v0, -w, 0, t, u0, v0, 0, -1, 0);
   }

   private static void quad(VertexConsumer vc, Pose p, int light,
      float x0, float y0, float z0, float a0, float b0,
      float x1, float y1, float z1, float a1, float b1,
      float x2, float y2, float z2, float a2, float b2,
      float x3, float y3, float z3, float a3, float b3,
      float nx, float ny, float nz) {
      v(vc, p, x0, y0, z0, a0, b0, light, nx, ny, nz);
      v(vc, p, x1, y1, z1, a1, b1, light, nx, ny, nz);
      v(vc, p, x2, y2, z2, a2, b2, light, nx, ny, nz);
      v(vc, p, x3, y3, z3, a3, b3, light, nx, ny, nz);
   }

   private static void v(VertexConsumer vc, Pose p, float x, float y, float z, float u, float v, int light, float nx, float ny, float nz) {
      vc.addVertex(p, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
   }
}
