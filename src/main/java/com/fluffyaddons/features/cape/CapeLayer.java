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

/**
 * Draws a 10x16 px cape on the body, textured with the player's image/GIF. It hangs from the shoulders like the
 * vanilla one but is cut into strips, so it bends, curls out when you run and ripples a little when you stand still.
 */
public final class CapeLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
   private static final float HALF_W = 5.0F / 16.0F * 1.02F;
   private static final float HEIGHT = 1.0F * 1.02F;
   private static final float THICK = 1.0F / 16.0F;
   private static final float DEG = (float)(Math.PI / 180.0);
   private static final int STRIPS = 10;
   private static final int LINING = 0xFFC4C0CC;
   private static final int HEM = 0xFFDAD6E0;
   // Bent centre line of the cape being drawn (y down, z out) and its direction; only the render thread draws.
   private static final float[] LINE_Y = new float[STRIPS + 1];
   private static final float[] LINE_Z = new float[STRIPS + 1];
   private static final float[] DIR_Y = new float[STRIPS + 1];
   private static final float[] DIR_Z = new float[STRIPS + 1];
   private static boolean failed;

   public CapeLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
      super(parent);
   }

   @Override
   public void submit(PoseStack pose, SubmitNodeCollector nodes, int light, AvatarRenderState s, float yRot, float xRot) {
      if (failed || s.isInvisible || s.getData(CapeFeature.PREVIEW) == null && (!CapeFeature.INSTANCE.isEnabled() || WaveyCapesCompat.active())) {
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
         final float time = s.ageInTicks / 20.0F + s.id % 31;
         final float tilt = 6.0F + s.capeLean / 2.0F + s.capeFlap;
         pose.mulPose(new Quaternionf().rotateX(tilt * 0.8F * DEG).rotateZ(s.capeLean2 / 2.0F * DEG).rotateY(-s.capeLean2 / 2.0F * DEG));
         nodes.submitCustomGeometry(pose, RenderTypes.entityCutout(tex), (p, vc) -> draw(p, vc, capeLight, fu0, fu1, fv0, fv1, tilt, time));
         pose.popPose();
      } catch (Throwable t) {
         failed = true;
         LoggerFactory.getLogger("fluffyaddons").error("Cape disabled after error", t);
      }
   }

   /** Bends the centre line: the lower a strip is, the more it curls out and the more it ripples. */
   private static void bend(float tilt, float time) {
      float curl = Math.min(34.0F, Math.max(0.0F, tilt - 6.0F) * 0.45F + 5.0F);
      float wind = Math.min(5.0F, Math.max(0.0F, tilt - 6.0F) * 0.10F);
      float y = 0.0F;
      float z = 0.0F;
      float step = HEIGHT / STRIPS;
      for (int i = 0; i <= STRIPS; i++) {
         float t = i / (float)STRIPS;
         float wave = ((float)Math.sin(time * 1.7F - t * 4.2F) * 2.2F + (float)Math.sin(time * 6.0F - t * 5.0F) * wind) * t;
         // Never inward: that would push it into the legs.
         float a = Math.max(-tilt * 0.5F, curl * t * t + wave - 1.5F * t) * DEG;
         DIR_Y[i] = (float)Math.cos(a);
         DIR_Z[i] = (float)Math.sin(a);
         LINE_Y[i] = y;
         LINE_Z[i] = z;
         y += DIR_Y[i] * step;
         z += DIR_Z[i] * step;
      }
   }

   /** Curved slab from the back (inside) to THICK (outside). Model space: -X is the player's right, +Y is down. */
   private static void draw(Pose p, VertexConsumer vc, int light, float u0, float u1, float v0, float v1, float tilt, float time) {
      bend(tilt, time);
      float w = HALF_W;
      float t = THICK;
      float eu = u0 + 0.001F;
      float eu1 = u1 - 0.001F;
      for (int i = 0; i < STRIPS; i++) {
         float a0 = v0 + (v1 - v0) * i / STRIPS;
         float a1 = v0 + (v1 - v0) * (i + 1) / STRIPS;
         float ny0 = -DIR_Z[i], nz0 = DIR_Y[i], ny1 = -DIR_Z[i + 1], nz1 = DIR_Y[i + 1];
         float iy0 = LINE_Y[i], iz0 = LINE_Z[i], iy1 = LINE_Y[i + 1], iz1 = LINE_Z[i + 1];
         float oy0 = iy0 + ny0 * t, oz0 = iz0 + nz0 * t, oy1 = iy1 + ny1 * t, oz1 = iz1 + nz1 * t;
         // Outside, seen from behind: image reads normally.
         v(vc, p, -w, oy0, oz0, u1, a0, -1, light, 0, ny0, nz0);
         v(vc, p, w, oy0, oz0, u0, a0, -1, light, 0, ny0, nz0);
         v(vc, p, w, oy1, oz1, u0, a1, -1, light, 0, ny1, nz1);
         v(vc, p, -w, oy1, oz1, u1, a1, -1, light, 0, ny1, nz1);
         // Lining, a shade darker.
         v(vc, p, -w, iy0, iz0, u0, a0, LINING, light, 0, -ny0, -nz0);
         v(vc, p, -w, iy1, iz1, u0, a1, LINING, light, 0, -ny1, -nz1);
         v(vc, p, w, iy1, iz1, u1, a1, LINING, light, 0, -ny1, -nz1);
         v(vc, p, w, iy0, iz0, u1, a0, LINING, light, 0, -ny0, -nz0);
         // Sides reuse a thin strip of the image's border.
         v(vc, p, w, iy0, iz0, eu, a0, HEM, light, 1, 0, 0);
         v(vc, p, w, iy1, iz1, eu, a1, HEM, light, 1, 0, 0);
         v(vc, p, w, oy1, oz1, eu, a1, HEM, light, 1, 0, 0);
         v(vc, p, w, oy0, oz0, eu, a0, HEM, light, 1, 0, 0);
         v(vc, p, -w, iy0, iz0, eu1, a0, HEM, light, -1, 0, 0);
         v(vc, p, -w, oy0, oz0, eu1, a0, HEM, light, -1, 0, 0);
         v(vc, p, -w, oy1, oz1, eu1, a1, HEM, light, -1, 0, 0);
         v(vc, p, -w, iy1, iz1, eu1, a1, HEM, light, -1, 0, 0);
      }
      int n = STRIPS;
      float ny = -DIR_Z[n], nz = DIR_Y[n];
      float by = LINE_Y[n], bz = LINE_Z[n], cy = by + ny * t, cz = bz + nz * t;
      float ev = v1 - 0.001F;
      v(vc, p, -w, cy, cz, u1, ev, HEM, light, 0, DIR_Y[n], DIR_Z[n]);
      v(vc, p, w, cy, cz, u0, ev, HEM, light, 0, DIR_Y[n], DIR_Z[n]);
      v(vc, p, w, by, bz, u0, ev, HEM, light, 0, DIR_Y[n], DIR_Z[n]);
      v(vc, p, -w, by, bz, u1, ev, HEM, light, 0, DIR_Y[n], DIR_Z[n]);
      float ty = -DIR_Z[0] * t, tz = DIR_Y[0] * t;
      v(vc, p, -w, 0, 0, u1, v0 + 0.001F, HEM, light, 0, -1, 0);
      v(vc, p, w, 0, 0, u0, v0 + 0.001F, HEM, light, 0, -1, 0);
      v(vc, p, w, ty, tz, u0, v0 + 0.001F, HEM, light, 0, -1, 0);
      v(vc, p, -w, ty, tz, u1, v0 + 0.001F, HEM, light, 0, -1, 0);
   }

   private static void v(VertexConsumer vc, Pose p, float x, float y, float z, float u, float v, int color, int light, float nx, float ny, float nz) {
      vc.addVertex(p, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
   }
}
