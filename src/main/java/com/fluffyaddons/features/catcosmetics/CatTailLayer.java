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
import org.slf4j.LoggerFactory;

/**
 * A fluffy cat tail from the lower back: an 8-sided tube through the {@link CatMotion} segment chain, slim at the
 * root and full toward the end, with a collar of fur tufts standing off every segment. Body model space: the body
 * spans y 0..0.75 (+y is down), z -0.125..0.125 (back is +z); +x is the player's left.
 */
public final class CatTailLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
   private static final int SIDES = 8;
   private static final int N = CatMotion.SEG;
   private static final float LENGTH = 0.85F;
   private static final float RADIUS = 0.058F;
   private static boolean failed;

   public CatTailLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
      super(parent);
   }

   @Override
   public void submit(PoseStack pose, SubmitNodeCollector nodes, int light, AvatarRenderState s, float yRot, float xRot) {
      if (failed || s.isInvisible) {
         return;
      }
      try {
         Integer preview = s.getData(CatSync.PREVIEW);
         int rgb = preview == null ? CatSync.tailColor(s.id) : (preview & CatSync.TAIL) != 0 ? Palette.rgb(CatConfig.get().tailColor) : -1;
         if (rgb < 0) {
            return;
         }
         CatConfig c = CatConfig.get();
         boolean self = CatSync.self(s.id);
         float len = (self ? Math.max(0.5F, Math.min(1.5F, c.tailLength)) : 1.0F) * LENGTH / N;
         float radius = (self ? Math.max(0.5F, Math.min(1.5F, c.tailThickness)) : 1.0F) * RADIUS;
         int base = rgb;
         int tip = self && c.tailTip ? Palette.rgb(c.tailTipColor) : rgb;
         int overlay = LivingEntityRenderer.getOverlayCoords(s, 0.0F);
         CatMotion.State st = CatMotion.get(s);

         // Joint positions along the chain.
         float[] px = new float[N + 1];
         float[] py = new float[N + 1];
         float[] pz = new float[N + 1];
         boolean armor = !s.chestEquipment.isEmpty() || !s.legsEquipment.isEmpty();
         px[0] = 0.0F;
         py[0] = 0.66F;
         pz[0] = armor ? 0.17F : 0.11F;
         for (int i = 0; i < N; i++) {
            float yaw = st.tYaw[i];
            float pitch = st.tPitch[i];
            float cp = (float)Math.cos(pitch);
            px[i + 1] = px[i] + (float)Math.sin(yaw) * cp * len;
            py[i + 1] = py[i] - (float)Math.sin(pitch) * len;
            pz[i + 1] = pz[i] + (float)Math.cos(yaw) * cp * len;
         }
         pose.pushPose();
         this.getParentModel().body.translateAndRotate(pose);
         nodes.submitCustomGeometry(pose, RenderTypes.entityCutout(CatEarsLayer.TEXTURE),
            (p, vc) -> draw(vc, p, light, overlay, px, py, pz, radius, base, tip));
         pose.popPose();
      } catch (Throwable t) {
         failed = true;
         LoggerFactory.getLogger("fluffyaddons").error("Cat Tail disabled after error", t);
      }
   }

   /** Radius at a point t (0 = base, 1 = tip): slim, then full, then closes to a round point. */
   private static float radiusAt(float t, float r) {
      float full = (float)Math.sin(Math.PI * Math.min(1.0F, 0.12F + 0.72F * t));
      float close = t > 0.85F ? (float)Math.sqrt(Math.max(0.0F, 1.0F - (t - 0.85F) / 0.15F)) : 1.0F;
      return r * (0.55F + 0.70F * full) * close;
   }

   private static void draw(VertexConsumer vc, Pose p, int light, int overlay, float[] px, float[] py, float[] pz, float r, int base, int tip) {
      // Ring frames carried along the chain (parallel transport) so the tube never twists or flips.
      float[] rx = new float[(N + 1) * SIDES];
      float[] ry = new float[(N + 1) * SIDES];
      float[] rz = new float[(N + 1) * SIDES];
      float[] nx = new float[(N + 1) * SIDES];
      float[] ny = new float[(N + 1) * SIDES];
      float[] nz = new float[(N + 1) * SIDES];
      int[] col = new int[N + 1];
      float bx = 1.0F;
      float by = 0.0F;
      float bz = 0.0F;
      for (int i = 0; i <= N; i++) {
         int a = Math.max(0, i - 1);
         int b = Math.min(N, i + 1);
         float tx = px[b] - px[a];
         float ty = py[b] - py[a];
         float tz = pz[b] - pz[a];
         float tl = (float)Math.sqrt(tx * tx + ty * ty + tz * tz);
         if (tl < 1.0E-6F) {
            tx = 0.0F;
            ty = 0.0F;
            tz = 1.0F;
         } else {
            tx /= tl;
            ty /= tl;
            tz /= tl;
         }
         float dot = bx * tx + by * ty + bz * tz;
         bx -= dot * tx;
         by -= dot * ty;
         bz -= dot * tz;
         float bl = (float)Math.sqrt(bx * bx + by * by + bz * bz);
         if (bl < 1.0E-4F) {
            bx = 0.0F;
            by = 1.0F;
            bz = 0.0F;
            dot = by * ty;
            by -= dot * ty;
            bx -= dot * tx;
            bz -= dot * tz;
            bl = (float)Math.sqrt(bx * bx + by * by + bz * bz);
         }
         bx /= bl;
         by /= bl;
         bz /= bl;
         float cx = ty * bz - tz * by;
         float cy = tz * bx - tx * bz;
         float cz = tx * by - ty * bx;
         float t = i / (float)N;
         float rad = radiusAt(t, r);
         float tipMix = Math.max(0.0F, Math.min(1.0F, (t - 0.68F) / 0.14F));
         col[i] = CatEarsLayer.shade(CatEarsLayer.mix(base, tip, tipMix), 0.84F + 0.16F * t);
         for (int k = 0; k < SIDES; k++) {
            double ang = Math.PI * 2.0 * k / SIDES;
            float cs = (float)Math.cos(ang);
            float sn = (float)Math.sin(ang);
            int idx = i * SIDES + k;
            nx[idx] = bx * cs + cx * sn;
            ny[idx] = by * cs + cy * sn;
            nz[idx] = bz * cs + cz * sn;
            rx[idx] = px[i] + nx[idx] * rad;
            ry[idx] = py[i] + ny[idx] * rad;
            rz[idx] = pz[i] + nz[idx] * rad;
         }
      }
      for (int i = 0; i < N; i++) {
         float v0 = 0.72F * i / N;
         float v1 = 0.72F * (i + 1) / N;
         for (int k = 0; k < SIDES; k++) {
            int k1 = (k + 1) % SIDES;
            float u0 = k / (float)SIDES;
            float u1 = (k + 1) / (float)SIDES;
            vert(vc, p, i * SIDES + k1, u1, v0, col[i], rx, ry, rz, nx, ny, nz, light, overlay);
            vert(vc, p, (i + 1) * SIDES + k1, u1, v1, col[i + 1], rx, ry, rz, nx, ny, nz, light, overlay);
            vert(vc, p, (i + 1) * SIDES + k, u0, v1, col[i + 1], rx, ry, rz, nx, ny, nz, light, overlay);
            vert(vc, p, i * SIDES + k, u0, v0, col[i], rx, ry, rz, nx, ny, nz, light, overlay);
         }
      }
      // Fur: from each ring to a little outside the next one, so the tufts lie back along the tail.
      for (int i = 1; i < N; i++) {
         float out = r * (i == N - 1 ? 0.55F : 0.34F) * Math.min(1.0F, 0.35F + i / (float)N);
         int root = col[i];
         for (int k = 0; k < SIDES; k++) {
            int a = i * SIDES + k;
            int b = i * SIDES + (k + 1) % SIDES;
            float u0 = ((k * 3 + i * 5) % 7) / 8.0F;
            tuft(vc, p, b, u0 + 0.125F, 0.995F, 0, 0.0F, root, rx, ry, rz, nx, ny, nz, light, overlay);
            tuft(vc, p, b, u0 + 0.125F, 0.755F, SIDES, out, col[i + 1], rx, ry, rz, nx, ny, nz, light, overlay);
            tuft(vc, p, a, u0, 0.755F, SIDES, out, col[i + 1], rx, ry, rz, nx, ny, nz, light, overlay);
            tuft(vc, p, a, u0, 0.995F, 0, 0.0F, root, rx, ry, rz, nx, ny, nz, light, overlay);
         }
      }
   }

   /** Corner of a tuft: the ring point idx, or the one a ring further on (next) pushed out along the root's normal. */
   private static void tuft(VertexConsumer vc, Pose p, int idx, float u, float v, int next, float out, int color, float[] rx, float[] ry, float[] rz,
      float[] nx, float[] ny, float[] nz, int light, int overlay) {
      int at = idx + next;
      CatEarsLayer.v(vc, p, rx[at] + nx[idx] * out, ry[at] + ny[idx] * out, rz[at] + nz[idx] * out, u, v, color, light, overlay, nx[idx], ny[idx], nz[idx]);
   }

   private static void vert(VertexConsumer vc, Pose p, int idx, float u, float v, int color, float[] rx, float[] ry, float[] rz,
      float[] nx, float[] ny, float[] nz, int light, int overlay) {
      CatEarsLayer.v(vc, p, rx[idx], ry[idx], rz[idx], u, v, color, light, overlay, nx[idx], ny[idx], nz[idx]);
   }
}
