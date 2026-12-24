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
import org.joml.Vector3f;
import org.slf4j.LoggerFactory;

/**
 * Two cat ears on top of the head. Each ear is a cupped shell (domed fur behind, a rounded rim, a sunken lighter
 * inside with tufts at its root) that pivots at its base, driven by {@link CatMotion}. Head model space: the head
 * spans x -0.25..0.25, y -0.5..0 (+y is down, top is -0.5), z -0.25..0.25 (front is -z); +x is the player's left.
 */
public final class CatEarsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
   static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("fluffyaddons", "textures/entity/cat_fur.png");
   private static final float W = 0.128F;
   private static final float H = 0.205F;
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
         Integer preview = s.getData(CatSync.PREVIEW);
         int rgb = preview == null ? CatSync.earColor(s.id) : (preview & CatSync.EARS) != 0 ? Palette.rgb(CatConfig.get().earColor) : -1;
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
            // The base sits still on the head at its rest angle; only the upper part of the ear bends.
            pose.mulPose(new Quaternionf().rotateZ(o * 0.14F).rotateX(-0.08F).rotateY(o * -0.3F));
            pose.scale(size, size, size);
            final float fo = o;
            final float back = st.back + st.twitch[e] * 0.9F;
            final float lean = o * st.spread + st.side;
            final float twist = o * st.twitch[e] * 0.6F;
            nodes.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE), (p, vc) -> ear(vc, p, light, overlay, fo, outer, inner, back, lean, twist));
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

   private static final int ROWS = 7;

   /** Left (-o side) edge of the outline at height t (0 = base, 1 = tip), in units of W. */
   private static float leftX(float t) {
      return -1.0F + 1.22F * t;
   }

   /** Right (outer) edge: bulges out a little below the middle, then runs to the tip. */
   private static float rightX(float t) {
      return t < 0.48F ? 1.0F - 0.28F * (t / 0.48F) : 0.72F - 0.5F * ((t - 0.48F) / 0.52F);
   }

   /** Cross-section of the ear, once around: how far across (0 = inner edge, 1 = outer edge) and how far back. */
   private static final float[] ACROSS = {0.0F, 0.13F, 0.27F, 0.73F, 0.87F, 1.0F, 0.72F, 0.28F};
   private static final float[] DEEP = {0.0F, -0.020F, 0.008F, 0.008F, -0.020F, 0.0F, 0.044F, 0.044F};
   private static final int POINTS = ACROSS.length;
   // Scratch space for the ear being built; only the render thread draws.
   private static final Vector3f[] RING_A = points();
   private static final Vector3f[] RING_B = points();
   private static final Quaternionf BEND = new Quaternionf();
   private static final Vector3f E1 = new Vector3f();
   private static final Vector3f E2 = new Vector3f();

   private static Vector3f[] points() {
      Vector3f[] r = new Vector3f[POINTS];
      for (int i = 0; i < POINTS; i++) {
         r[i] = new Vector3f();
      }
      return r;
   }

   /**
    * One ring of the ear at height t, bent about the base by (back, lean, twist) times a weight that is 0 low down
    * and 1 at the tip, so the base stays put on the head and the tip does the moving.
    */
   private static void ring(Vector3f[] out, float t, float o, float back, float lean, float twist) {
      float w = t < 0.3F ? 0.0F : (float)Math.pow((t - 0.3F) / 0.7F, 1.3);
      BEND.identity().rotateZ(lean * w).rotateX(-back * w).rotateY(twist * w);
      float l = leftX(t);
      float r = rightX(t);
      float thin = 1.0F - 0.75F * t * t;
      for (int i = 0; i < POINTS; i++) {
         BEND.transform(out[i].set((l + (r - l) * ACROSS[i]) * W * o, -t * H, DEEP[i] * thin));
      }
   }

   private static void ear(VertexConsumer vc, Pose p, int light, int overlay, float o, int outer, int inner, float back, float lean, float twist) {
      ring(RING_A, 0.0F, o, back, lean, twist);
      for (int r = 0; r < ROWS; r++) {
         float t0 = r / (float)ROWS;
         float t1 = (r + 1) / (float)ROWS;
         ring(RING_B, t1, o, back, lean, twist);
         for (int i = 0; i < POINTS; i++) {
            int k = (i + 1) % POINTS;
            boolean in = i == 2;
            // Darker toward the root, and inside the cup.
            int c0 = shade(in ? inner : outer, (in ? 0.80F : 0.86F) + 0.14F * t0);
            int c1 = shade(in ? inner : outer, (in ? 0.80F : 0.86F) + 0.14F * t1);
            if (o > 0.0F) {
               face(vc, p, RING_A[i], RING_A[k], RING_B[k], RING_B[i], ACROSS[i], ACROSS[k], t0, t1, c0, c1, light, overlay);
            } else {
               face(vc, p, RING_A[k], RING_A[i], RING_B[i], RING_B[k], ACROSS[k], ACROSS[i], t0, t1, c0, c1, light, overlay);
            }
         }
         for (int i = 0; i < POINTS; i++) {
            RING_A[i].set(RING_B[i]);
         }
      }
      // Tufts growing out of the root, in front of the cup.
      int tuft = 0xFF000000 | mix(outer & 0xFFFFFF, 0xFFFFFF, 0.45F);
      for (int k = 0; k < 3; k++) {
         float x = (-0.62F + 0.48F * k) * W * o;
         float hw = 0.30F * W;
         float h = (k == 1 ? 0.50F : 0.38F) * H;
         float z = -0.012F - 0.004F * k;
         float u = k * 0.3F;
         v(vc, p, x + hw, 0.0F, z, u + 0.25F, 0.99F, tuft, light, overlay, 0.0F, 0.0F, -1.0F);
         v(vc, p, x + hw + 0.1F * W * o, -h, z - 0.012F, u + 0.25F, 0.76F, tuft, light, overlay, 0.0F, 0.0F, -1.0F);
         v(vc, p, x - hw + 0.1F * W * o, -h, z - 0.012F, u, 0.76F, tuft, light, overlay, 0.0F, 0.0F, -1.0F);
         v(vc, p, x - hw, 0.0F, z, u, 0.99F, tuft, light, overlay, 0.0F, 0.0F, -1.0F);
      }
   }

   private static void face(VertexConsumer vc, Pose p, Vector3f a, Vector3f b, Vector3f c, Vector3f d, float u0, float u1, float t0, float t1,
      int c0, int c1, int light, int overlay) {
      c.sub(a, E1);
      d.sub(b, E2);
      E1.cross(E2);
      if (E1.lengthSquared() < 1.0E-12F) {
         return;
      }
      E1.normalize();
      v(vc, p, a.x, a.y, a.z, u0, (1.0F - t0) * 0.7F, c0, light, overlay, E1.x, E1.y, E1.z);
      v(vc, p, b.x, b.y, b.z, u1, (1.0F - t0) * 0.7F, c0, light, overlay, E1.x, E1.y, E1.z);
      v(vc, p, c.x, c.y, c.z, u1, (1.0F - t1) * 0.7F, c1, light, overlay, E1.x, E1.y, E1.z);
      v(vc, p, d.x, d.y, d.z, u0, (1.0F - t1) * 0.7F, c1, light, overlay, E1.x, E1.y, E1.z);
   }

   static int shade(int argb, float f) {
      return 0xFF000000 | (int)((argb >> 16 & 255) * f) << 16 | (int)((argb >> 8 & 255) * f) << 8 | (int)((argb & 255) * f);
   }

   static void v(VertexConsumer vc, Pose p, float x, float y, float z, float u, float v, int color, int light, int overlay, float nx, float ny, float nz) {
      vc.addVertex(p, x, y, z).setColor(color).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
   }
}
