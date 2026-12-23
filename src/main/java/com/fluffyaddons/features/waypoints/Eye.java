package com.fluffyaddons.features.waypoints;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3fc;
import org.joml.Vector4f;

/** Where a place in the world is on the screen this frame. */
final class Eye {
   private final Matrix4f matrix = new Matrix4f();
   private final Vector4f spot = new Vector4f();
   private Camera camera;
   private Vec3 at = Vec3.ZERO;
   private int width;
   private int height;
   /** The last {@link #find}, in GUI pixels. */
   double x;
   double y;

   /** @param shake also follow the view bobbing, like the world does */
   boolean open(Minecraft mc, int width, int height, boolean shake) {
      this.camera = mc.gameRenderer.mainCamera();
      if (this.camera == null || !this.camera.isInitialized()) {
         return false;
      }
      var state = mc.gameRenderer.gameRenderState();
      var view = state.levelRenderState.cameraRenderState;
      PoseStack bob = new PoseStack();
      if (shake) {
         mc.gameRenderer.bobHurt(view, bob);
         if (state.optionsRenderState.bobView) {
            mc.gameRenderer.bobView(view, bob);
         }
      }
      this.matrix.set(view.projectionMatrix).mul(bob.last().pose()).mul(view.viewRotationMatrix);
      this.at = this.camera.position();
      this.width = width;
      this.height = height;
      return true;
   }

   float fov() {
      return this.camera.getFov();
   }

   double depth(double wx, double wy, double wz) {
      Vector3fc f = this.camera.forwardVector();
      return (wx - this.at.x) * f.x() + (wy - this.at.y) * f.y() + (wz - this.at.z) * f.z();
   }

   /** False when it is behind you. */
   boolean find(double wx, double wy, double wz) {
      if (this.depth(wx, wy, wz) <= 0) {
         return false;
      }
      this.matrix.transform(this.spot.set((float)(wx - this.at.x), (float)(wy - this.at.y), (float)(wz - this.at.z), 1));
      this.x = (this.spot.x / this.spot.w + 1) / 2 * this.width;
      this.y = (1 - this.spot.y / this.spot.w) / 2 * this.height;
      return Double.isFinite(this.x) && Double.isFinite(this.y);
   }

   boolean near(double margin) {
      return this.x >= -margin && this.x <= this.width + margin && this.y >= -margin && this.y <= this.height + margin;
   }

   boolean inside() {
      return this.near(0);
   }

   /** Finds it, or the spot at the edge of the screen in its direction. True when that was needed. */
   boolean findOrEdge(double wx, double wy, double wz) {
      double dx;
      double dy;
      if (this.find(wx, wy, wz)) {
         if (this.inside()) {
            return false;
         }
         dx = this.x - this.width / 2.0;
         dy = this.y - this.height / 2.0;
      } else {
         Vector3fc left = this.camera.leftVector();
         Vector3fc up = this.camera.upVector();
         double rx = wx - this.at.x;
         double ry = wy - this.at.y;
         double rz = wz - this.at.z;
         dx = -(rx * left.x() + ry * left.y() + rz * left.z());
         dy = -(rx * up.x() + ry * up.y() + rz * up.z());
         if (Math.abs(dx) + Math.abs(dy) < 1.0E-4) {
            dy = 1;
         }
      }
      double toSide = Math.abs(dx) < 1.0E-9 ? Double.MAX_VALUE : (this.width / 2.0) / Math.abs(dx);
      double toEnd = Math.abs(dy) < 1.0E-9 ? Double.MAX_VALUE : (this.height / 2.0) / Math.abs(dy);
      double far = Math.min(toSide, toEnd);
      this.x = this.width / 2.0 + dx * far;
      this.y = this.height / 2.0 + dy * far;
      return true;
   }
}
