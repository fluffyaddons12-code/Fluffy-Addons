package com.fluffyaddons.features.hats;

import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Small model builder for the hats and pets. Shapes are added in 1/32-block pixels (y up from the top of the head,
 * face is -z), textured from hats.png and tinted. A finished mesh is a plain float array, so the still part of a hat
 * is built once and only copied into the frame afterwards.
 */
final class Mesh {
   /** Tiles of hats.png (4 per row). */
   static final int PLAIN = 0, FELT = 1, KNIT = 2, STRAW = 3, METAL = 4, LEATHER = 5, FUR = 6, CLOTH = 7, RADIAL = 8, FRINGE = 9;
   private static final float P = 1.0F / 32.0F;
   /** x y z u v nx ny nz per vertex. */
   private static final int STRIDE = 8;

   private float[] data = new float[4096];
   private int[] colors = new int[512];
   private boolean[] glows = new boolean[512];
   private int count;

   final Matrix4f m = new Matrix4f();
   private final Matrix4f[] stack = new Matrix4f[12];
   private int depth;
   private int tile;
   private float detail = 1.0F;
   private boolean glow;
   /** round() and tuft() place the texture themselves: vertices keep their corner number until then. */
   private boolean ownUv;
   /** How much darker the bottom of a shape is than its top. */
   private float fade = 0.18F;
   // The shape being added: its height range (for the fade) and centre (to know which way is out), local space.
   private float lo;
   private float hi;
   private float mx;
   private float my;
   private float mz;
   private final Vector3f[] c = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
   private final Vector3f n = new Vector3f();
   private final Vector3f e = new Vector3f();
   private final Vector3f center = new Vector3f();
   private final float[] ringA = new float[48];
   private final float[] ringB = new float[48];

   Mesh() {
      for (int i = 0; i < this.stack.length; i++) {
         this.stack[i] = new Matrix4f();
      }
      this.reset();
   }

   Mesh reset() {
      this.count = 0;
      this.depth = 0;
      this.m.identity().translate(0, -0.5F - P * 0.3F, 0).scale(P, -P, P);
      this.mat(PLAIN);
      this.glow = false;
      this.fade = 0.18F;
      return this;
   }

   /** Drops the spare room once a mesh won't change any more. */
   Mesh trim() {
      this.data = Arrays.copyOf(this.data, this.count * STRIDE);
      this.colors = Arrays.copyOf(this.colors, this.count);
      this.glows = Arrays.copyOf(this.glows, this.count);
      return this;
   }

   void push() {
      this.stack[this.depth++].set(this.m);
   }

   void pop() {
      this.m.set(this.stack[--this.depth]);
   }

   Mesh mat(int tile) {
      return this.mat(tile, 1.0F);
   }

   /** detail = texture pixels per model pixel. */
   Mesh mat(int tile, float detail) {
      this.tile = tile;
      this.detail = detail;
      return this;
   }

   void glow(boolean on) {
      this.glow = on;
   }

   void fade(float f) {
      this.fade = f;
   }

   void emit(Pose pose, VertexConsumer vc, int light) {
      float[] d = this.data;
      for (int i = 0, k = 0; i < this.count; i++, k += STRIDE) {
         vc.addVertex(pose, d[k], d[k + 1], d[k + 2])
            .setColor(this.colors[i])
            .setUv(d[k + 3], d[k + 4])
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(this.glows[i] ? 0xF000F0 : light)
            .setNormal(pose, d[k + 5], d[k + 6], d[k + 7]);
      }
   }

   // ---------------- shapes ----------------

   private void shape(float x0, float y0, float z0, float x1, float y1, float z1) {
      this.lo = Math.min(y0, y1);
      this.hi = Math.max(y0, y1);
      this.mx = (x0 + x1) / 2;
      this.my = (y0 + y1) / 2;
      this.mz = (z0 + z1) / 2;
   }

   void box(float x0, float y0, float z0, float x1, float y1, float z1, int rgb) {
      this.shape(x0, y0, z0, x1, y1, z1);
      quad(x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, rgb);
      quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, rgb);
      quad(x0, y0, z0, x0, y1, z0, x0, y1, z1, x0, y0, z1, rgb);
      quad(x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, rgb);
      quad(x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, rgb);
      quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, rgb);
   }

   /** A box with every edge cut off by b. */
   void soft(float x0, float y0, float z0, float x1, float y1, float z1, float b, int rgb) {
      this.shape(x0, y0, z0, x1, y1, z1);
      float[] x = {x0, x1};
      float[] y = {y0, y1};
      float[] z = {z0, z1};
      for (int s = 0; s < 2; s++) {
         float d = s == 0 ? b : -b;
         quad(x0 + b, y[s], z0 + b, x1 - b, y[s], z0 + b, x1 - b, y[s], z1 - b, x0 + b, y[s], z1 - b, rgb);
         quad(x[s], y0 + b, z0 + b, x[s], y1 - b, z0 + b, x[s], y1 - b, z1 - b, x[s], y0 + b, z1 - b, rgb);
         quad(x0 + b, y0 + b, z[s], x1 - b, y0 + b, z[s], x1 - b, y1 - b, z[s], x0 + b, y1 - b, z[s], rgb);
         for (int r = 0; r < 2; r++) {
            float f = r == 0 ? b : -b;
            quad(x0 + b, y[s], z[r] + f, x1 - b, y[s], z[r] + f, x1 - b, y[s] + d, z[r], x0 + b, y[s] + d, z[r], rgb);
            quad(x[r] + f, y[s], z0 + b, x[r] + f, y[s], z1 - b, x[r], y[s] + d, z1 - b, x[r], y[s] + d, z0 + b, rgb);
            quad(x[s] + d, y0 + b, z[r], x[s] + d, y1 - b, z[r], x[s], y1 - b, z[r] + f, x[s], y0 + b, z[r] + f, rgb);
            for (int q = 0; q < 2; q++) {
               float h = q == 0 ? b : -b;
               quad(x[q] + h, y[s], z[r] + f, x[q], y[s] + d, z[r] + f, x[q] + h, y[s] + d, z[r], x[q] + h, y[s] + d, z[r], rgb);
            }
         }
      }
   }

   /** Four-sided spike or block between two rectangles (centre and half sizes) at y0 and y1. */
   void taper(float cx0, float cz0, float y0, float hx0, float hz0, float cx1, float cz1, float y1, float hx1, float hz1, int rgb) {
      this.shape(Math.min(cx0, cx1), y0, Math.min(cz0, cz1), Math.max(cx0, cx1), y1, Math.max(cz0, cz1));
      float a = cx0 - hx0, b = cx0 + hx0, c0 = cz0 - hz0, d = cz0 + hz0;
      float a1 = cx1 - hx1, b1 = cx1 + hx1, c1 = cz1 - hz1, d1 = cz1 + hz1;
      quad(a, y0, c0, b, y0, c0, b1, y1, c1, a1, y1, c1, rgb);
      quad(a, y0, d, b, y0, d, b1, y1, d1, a1, y1, d1, rgb);
      quad(a, y0, c0, a, y0, d, a1, y1, d1, a1, y1, c1, rgb);
      quad(b, y0, c0, b, y0, d, b1, y1, d1, b1, y1, c1, rgb);
      quad(a1, y1, c1, b1, y1, c1, b1, y1, d1, a1, y1, d1, rgb);
      quad(a, y0, c0, b, y0, c0, b, y0, d, a, y0, d, rgb);
   }

   /** Fills out with a square of half size h whose corners are cut by cut, centred on (cx, cz): 8 points x, z. */
   private static void ring(float[] out, float cx, float cz, float h, float cut) {
      float i = h - Math.min(cut, h);
      float[] px = {-i, i, h, h, i, -i, -h, -h};
      float[] pz = {-h, -h, -i, i, h, h, i, -i};
      for (int k = 0; k < 8; k++) {
         out[k * 2] = cx + px[k];
         out[k * 2 + 1] = cz + pz[k];
      }
   }

   /**
    * Rounded-square crown: rings of {y, half size, corner cut, centre x, centre z} joined from bottom to top,
    * closed at the top.
    */
   void crown(int rgb, float[]... rings) {
      float[] first = rings[0];
      float[] last = rings[rings.length - 1];
      for (int r = 0; r + 1 < rings.length; r++) {
         float[] a = rings[r];
         float[] b = rings[r + 1];
         ring(this.ringA, at(a, 3), at(a, 4), a[1], a[2]);
         ring(this.ringB, at(b, 3), at(b, 4), b[1], b[2]);
         float cx = (at(a, 3) + at(b, 3)) / 2;
         float cz = (at(a, 4) + at(b, 4)) / 2;
         this.shape(cx, a[0], cz, cx, b[0], cz);
         // A wider ring above a narrower one still faces out: aim from below or above the middle.
         this.my += (b[1] - a[1]) * 2.0F;
         this.lo = first[0];
         this.hi = last[0];
         for (int k = 0; k < 8; k++) {
            int k1 = (k + 1) % 8;
            quad(this.ringA[k * 2], a[0], this.ringA[k * 2 + 1], this.ringA[k1 * 2], a[0], this.ringA[k1 * 2 + 1],
               this.ringB[k1 * 2], b[0], this.ringB[k1 * 2 + 1], this.ringB[k * 2], b[0], this.ringB[k * 2 + 1], rgb);
         }
      }
      ring(this.ringA, at(last, 3), at(last, 4), last[1], last[2]);
      this.my = last[0] - 1;
      this.cap(this.ringA, last[0], rgb);
   }

   /** One quarter of a crown (x and z above 0), for hats with a different colour in each quarter. */
   void quarter(int rgb, float[][] rings) {
      for (int r = 0; r + 1 < rings.length; r++) {
         float[] a = rings[r];
         float[] b = rings[r + 1];
         float ai = a[1] - a[2], bi = b[1] - b[2];
         this.shape(0, a[0], 0, 0, b[0], 0);
         this.my += (b[1] - a[1]) * 2.0F;
         this.lo = rings[0][0];
         this.hi = rings[rings.length - 1][0];
         quad(a[1], a[0], 0, a[1], a[0], ai, b[1], b[0], bi, b[1], b[0], 0, rgb);
         quad(a[1], a[0], ai, ai, a[0], a[1], bi, b[0], b[1], b[1], b[0], bi, rgb);
         quad(ai, a[0], a[1], 0, a[0], a[1], 0, b[0], b[1], bi, b[0], b[1], rgb);
      }
   }

   /** Upright slab from x0 to x1, t thick either side of z 0, with its own bottom and top at each end. */
   void wedge(float x0, float x1, float a0, float a1, float d0, float d1, float t, int rgb) {
      this.shape(x0, Math.min(a0, d0), 0, x1, Math.max(a1, d1), 0);
      quad(x0, a0, -t, x1, d0, -t, x1, d1, -t, x0, a1, -t, rgb);
      quad(x0, a0, t, x1, d0, t, x1, d1, t, x0, a1, t, rgb);
      quad(x0, a1, -t, x1, d1, -t, x1, d1, t, x0, a1, t, rgb);
      quad(x0, a0, -t, x0, a1, -t, x0, a1, t, x0, a0, t, rgb);
      quad(x1, d0, -t, x1, d1, -t, x1, d1, t, x1, d0, t, rgb);
   }

   private static float at(float[] a, int i) {
      return i < a.length ? a[i] : 0;
   }

   private void cap(float[] r, float y, int rgb) {
      quad(r[0], y, r[1], r[2], y, r[3], r[4], y, r[5], r[14], y, r[15], rgb);
      quad(r[14], y, r[15], r[4], y, r[5], r[6], y, r[7], r[12], y, r[13], rgb);
      quad(r[12], y, r[13], r[6], y, r[7], r[8], y, r[9], r[10], y, r[11], rgb);
   }

   /**
    * Flat ring around a crown, from half size h0 (cut c0) to h1 (cut c1), thick pixels tall. The outer edge rises by
    * side at the left and right, by front at the face and by back behind; it bends more toward the edge.
    */
   void brim(float y, float h0, float c0, float h1, float c1, float thick, float side, float front, float back, int rgb) {
      int steps = side == 0 && front == 0 && back == 0 ? 1 : 3;
      for (int s = 0; s < steps; s++) {
         float t0 = s / (float)steps;
         float t1 = (s + 1) / (float)steps;
         ring(this.ringA, 0, 0, h0 + (h1 - h0) * t0, c0 + (c1 - c0) * t0);
         ring(this.ringB, 0, 0, h0 + (h1 - h0) * t1, c0 + (c1 - c0) * t1);
         for (int k = 0; k < 8; k++) {
            int k1 = (k + 1) % 8;
            float ax = this.ringA[k * 2], az = this.ringA[k * 2 + 1], bx = this.ringA[k1 * 2], bz = this.ringA[k1 * 2 + 1];
            float dx = this.ringB[k * 2], dz = this.ringB[k * 2 + 1], ex = this.ringB[k1 * 2], ez = this.ringB[k1 * 2 + 1];
            float ay = y + lift(ax, az, h1, t0, side, front, back), by = y + lift(bx, bz, h1, t0, side, front, back);
            float dy = y + lift(dx, dz, h1, t1, side, front, back), ey = y + lift(ex, ez, h1, t1, side, front, back);
            this.shape(0, y, 0, 0, y + thick, 0);
            this.mx = (ax + ex) / 2;
            this.mz = (az + ez) / 2;
            this.my = (ay + by + dy + ey) / 4 + thick / 2;
            this.lo = y - 2;
            quad(ax, ay + thick, az, bx, by + thick, bz, ex, ey + thick, ez, dx, dy + thick, dz, rgb);
            quad(ax, ay, az, bx, by, bz, ex, ey, ez, dx, dy, dz, rgb);
            if (s == steps - 1) {
               quad(dx, dy, dz, ex, ey, ez, ex, ey + thick, ez, dx, dy + thick, dz, rgb);
            }
         }
      }
   }

   private static float lift(float x, float z, float h, float t, float side, float front, float back) {
      float sx = Math.abs(x) / h;
      float sz = Math.abs(z) / h;
      return t * (side * sx * sx + (z < 0 ? front : back) * sz * sz);
   }

   /** Round shape from {y, radius} pairs, bottom to top; the texture runs around it and down its slope. */
   void round(int sides, int rgb, float... yr) {
      float slope = 0;
      this.ownUv = true;
      this.shape(0, yr[0], 0, 0, yr[yr.length - 2], 0);
      for (int r = 0; r + 3 < yr.length; r += 2) {
         float y0 = yr[r], r0 = yr[r + 1], y1 = yr[r + 2], r1 = yr[r + 3];
         float len = (float)Math.hypot(y1 - y0, r1 - r0);
         this.my = (y0 + y1) / 2 - (r0 - r1) * 4;
         for (int k = 0; k < sides; k++) {
            double a0 = Math.PI * 2 * k / sides;
            double a1 = Math.PI * 2 * (k + 1) / sides;
            float s0 = (float)Math.sin(a0), c0 = (float)Math.cos(a0), s1 = (float)Math.sin(a1), c1 = (float)Math.cos(a1);
            int v = this.count;
            quad(s0 * r0, y0, c0 * r0, s1 * r0, y0, c1 * r0, s1 * r1, y1, c1 * r1, s0 * r1, y1, c0 * r1, rgb);
            for (int i = v; i < this.count; i++) {
               float d = this.data[i * STRIDE + 3];
               int corner = (int)d;
               boolean right = corner == 1 || corner == 2;
               boolean top = corner >= 2;
               this.uv(i, -32 + 64.0F * (right ? k + 1 : k) / sides, -32 + (slope + (top ? len : 0)) * this.detail);
            }
         }
         slope += len;
      }
      this.ownUv = false;
   }

   // ---------------- faces ----------------

   private void uv(int i, float u, float v) {
      u = Math.max(-31.9F, Math.min(31.9F, u));
      v = Math.max(-31.9F, Math.min(31.9F, v));
      this.data[i * STRIDE + 3] = (this.tile % 4 * 64 + 32 + u) / 256.0F;
      this.data[i * STRIDE + 4] = (this.tile / 4 * 64 + 32 + v) / 256.0F;
   }

   /** Two-sided strip of tufts from a-b (roots) to c-d (tips); w = width in fringe pixels. */
   void tuft(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, float w, int rgb) {
      int old = this.tile;
      this.tile = FRINGE;
      this.ownUv = true;
      this.shape(ax, ay - 1, az, bx, cy, bz);
      this.lo = ay - 4;
      // Tufts always grow around the local origin, so that is the inside.
      this.mx = this.my = this.mz = 0;
      int v = this.count;
      quad(ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, rgb);
      for (int i = v; i < this.count; i++) {
         int corner = (int)this.data[i * STRIDE + 3];
         this.uv(i, corner == 1 || corner == 2 ? w : 0, corner >= 2 ? -31.9F : -16.1F);
      }
      this.tile = old;
      this.ownUv = false;
   }

   private void quad(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, int rgb) {
      // Flat face normal in local space, for the texture direction and the baked shading.
      float ux = cx - ax, uy = cy - ay, uz = cz - az;
      float wx = dx - bx, wy = dy - by, wz = dz - bz;
      float nx = uy * wz - uz * wy, ny = uz * wx - ux * wz, nz = ux * wy - uy * wx;
      float len = (float)Math.sqrt(nx * nx + ny * ny + nz * nz);
      if (len < 1.0E-6F) {
         return;
      }
      if (nx * ((ax + cx) / 2 - this.mx) + ny * ((ay + cy) / 2 - this.my) + nz * ((az + cz) / 2 - this.mz) < 0) {
         len = -len;
      }
      nx /= len;
      ny /= len;
      nz /= len;
      this.m.transformPosition(ax, ay, az, this.c[0]);
      this.m.transformPosition(bx, by, bz, this.c[1]);
      this.m.transformPosition(cx, cy, cz, this.c[2]);
      this.m.transformPosition(dx, dy, dz, this.c[3]);
      this.m.transformDirection(nx, ny, nz, this.n).normalize();
      this.c[2].sub(this.c[0], this.e);
      this.c[3].sub(this.c[1], this.center);
      boolean keep = this.e.cross(this.center).dot(this.n) >= 0;
      float shade = this.glow ? 1.0F : 0.90F + 0.10F * ny;
      for (int k = 0; k < 4; k++) {
         int i = keep ? k : 3 - k;
         float x = i == 0 ? ax : i == 1 ? bx : i == 2 ? cx : dx;
         float y = i == 0 ? ay : i == 1 ? by : i == 2 ? cy : dy;
         float z = i == 0 ? az : i == 1 ? bz : i == 2 ? cz : dz;
         this.vertex(this.c[i], i, x, y, z, nx, ny, nz, shade, rgb);
      }
   }

   private void vertex(Vector3f p, int corner, float x, float y, float z, float nx, float ny, float nz, float shade, int rgb) {
      if ((this.count + 1) * STRIDE > this.data.length) {
         this.data = Arrays.copyOf(this.data, this.data.length * 2);
         this.colors = Arrays.copyOf(this.colors, this.colors.length * 2);
         this.glows = Arrays.copyOf(this.glows, this.glows.length * 2);
      }
      int i = this.count++;
      int k = i * STRIDE;
      this.data[k] = p.x;
      this.data[k + 1] = p.y;
      this.data[k + 2] = p.z;
      this.data[k + 5] = this.n.x;
      this.data[k + 6] = this.n.y;
      this.data[k + 7] = this.n.z;
      if (this.ownUv) {
         this.data[k + 3] = corner;
      } else {
         float ax = Math.abs(nx);
         float az = Math.abs(nz);
         float u = Math.abs(ny) > 0.8F || az >= ax ? x : z;
         float v = Math.abs(ny) > 0.8F ? z : -y;
         this.uv(i, u * this.detail, v * this.detail);
      }
      if (!this.glow && this.hi > this.lo) {
         float t = Math.max(0, Math.min(1, (this.hi - y) / (this.hi - this.lo)));
         shade *= 1.0F - this.fade * t;
      }
      this.colors[i] = 0xFF000000 | (int)((rgb >> 16 & 255) * shade) << 16 | (int)((rgb >> 8 & 255) * shade) << 8 | (int)((rgb & 255) * shade);
      this.glows[i] = this.glow;
   }
}
