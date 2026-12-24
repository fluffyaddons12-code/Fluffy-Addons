package com.fluffyaddons.features.galaxyhand;

public final class GalaxyPreview {
   static final double[][][] PAL = new double[][][]{
      {{0.26, 0.36, 0.92}, {0.7, 0.26, 0.82}, {0.96, 0.52, 0.96}, {0.1, 0.08, 0.38}, {0.95, 0.42, 0.9}, {1.0, 0.88, 0.99}, {1.0, 0.85, 1.0}},
      {{0.02, 0.018, 0.075}, {0.075, 0.045, 0.2}, {0.24, 0.13, 0.52}, {0.0, 0.0, 0.02}, {0.3, 0.5, 1.0}, {0.72, 0.84, 1.0}, {0.55, 0.65, 1.0}},
      {{0.02, 0.1, 0.18}, {0.05, 0.35, 0.35}, {0.3, 1.0, 0.6}, {0.01, 0.04, 0.1}, {0.3, 1.0, 0.7}, {0.8, 1.0, 0.9}, {0.7, 1.0, 0.85}},
      {{0.25, 0.02, 0.02}, {0.8, 0.25, 0.05}, {1.0, 0.7, 0.2}, {0.08, 0.0, 0.0}, {1.0, 0.45, 0.1}, {1.0, 0.9, 0.7}, {1.0, 0.8, 0.55}},
      {{0.0, 0.1, 0.3}, {0.0, 0.55, 0.75}, {0.4, 0.95, 1.0}, {0.0, 0.03, 0.12}, {0.2, 0.85, 1.0}, {0.8, 0.97, 1.0}, {0.75, 0.95, 1.0}},
      {{0.9, 0.9, 0.92}, {1.0, 1.0, 1.0}, {0.8, 0.8, 0.84}, {0.97, 0.97, 0.98}, {0.35, 0.35, 0.4}, {0.05, 0.05, 0.06}, {0.7, 0.7, 0.74}},
      {{0.85, 0.45, 0.65}, {1.0, 0.75, 0.85}, {1.0, 0.95, 0.98}, {0.55, 0.2, 0.4}, {1.0, 0.55, 0.75}, {1.0, 0.95, 0.97}, {1.0, 1.0, 1.0}},
      {{0.26, 0.36, 0.92}, {0.7, 0.26, 0.82}, {0.96, 0.52, 0.96}, {0.1, 0.08, 0.38}, {1.0, 1.0, 1.0}, {1.0, 1.0, 1.0}, {1.0, 1.0, 1.0}},
      {{0.0, 0.0, 0.0}, {0.02, 0.02, 0.03}, {0.05, 0.05, 0.06}, {0.0, 0.0, 0.0}, {0.9, 0.9, 1.0}, {1.0, 1.0, 1.0}, {0.6, 0.6, 0.65}},
      {{0.35, 0.05, 0.3}, {1.0, 0.55, 0.2}, {1.0, 0.35, 0.45}, {0.15, 0.02, 0.15}, {1.0, 0.5, 0.3}, {1.0, 0.9, 0.8}, {1.0, 0.8, 0.7}},
      {{0.0, 0.12, 0.05}, {0.1, 0.6, 0.3}, {0.6, 1.0, 0.5}, {0.0, 0.05, 0.02}, {0.3, 1.0, 0.5}, {0.85, 1.0, 0.9}, {0.75, 1.0, 0.8}},
      {{0.1, 0.05, 0.2}, {0.55, 0.35, 0.05}, {1.0, 0.85, 0.35}, {0.05, 0.02, 0.1}, {1.0, 0.8, 0.3}, {1.0, 0.95, 0.75}, {1.0, 0.9, 0.6}},
      {{0.08, 0.0, 0.0}, {0.45, 0.0, 0.05}, {0.9, 0.1, 0.15}, {0.0, 0.0, 0.0}, {1.0, 0.15, 0.2}, {1.0, 0.7, 0.7}, {0.9, 0.4, 0.4}},
      {{0.55, 0.75, 1.0}, {1.0, 0.6, 0.85}, {1.0, 0.95, 1.0}, {0.4, 0.5, 0.85}, {0.6, 0.85, 1.0}, {1.0, 1.0, 1.0}, {1.0, 1.0, 1.0}},
      {{0.05, 0.1, 0.0}, {0.35, 0.65, 0.0}, {0.8, 1.0, 0.1}, {0.02, 0.05, 0.0}, {0.6, 1.0, 0.0}, {0.9, 1.0, 0.7}, {0.8, 1.0, 0.5}},
      {{0.55, 0.7, 0.85}, {0.85, 0.95, 1.0}, {1.0, 1.0, 1.0}, {0.3, 0.45, 0.65}, {0.7, 0.9, 1.0}, {1.0, 1.0, 1.0}, {1.0, 1.0, 1.0}},
      {{0.15, 0.1, 0.35}, {0.55, 0.45, 0.85}, {0.85, 0.75, 1.0}, {0.06, 0.04, 0.18}, {0.75, 0.6, 1.0}, {0.95, 0.9, 1.0}, {0.9, 0.85, 1.0}},
      {{0.239, 0.000, 0.078}, {0.769, 0.039, 0.235}, {1.000, 0.302, 0.475}, {0.071, 0.000, 0.039}, {1.000, 0.184, 0.388}, {1.000, 0.816, 0.863}, {1.000, 0.651, 0.741}},
      {{0.478, 0.149, 0.000}, {1.000, 0.478, 0.000}, {1.000, 0.753, 0.302}, {0.180, 0.051, 0.000}, {1.000, 0.580, 0.149}, {1.000, 0.902, 0.769}, {1.000, 0.824, 0.604}},
      {{0.541, 0.353, 0.000}, {1.000, 0.824, 0.122}, {1.000, 0.949, 0.478}, {0.227, 0.141, 0.000}, {1.000, 0.875, 0.200}, {1.000, 0.984, 0.878}, {1.000, 0.949, 0.659}},
      {{0.043, 0.290, 0.235}, {0.310, 0.878, 0.690}, {0.761, 1.000, 0.941}, {0.012, 0.129, 0.106}, {0.427, 1.000, 0.800}, {0.914, 1.000, 0.973}, {0.784, 1.000, 0.933}},
      {{0.004, 0.165, 0.227}, {0.000, 0.655, 0.627}, {0.361, 0.949, 0.839}, {0.000, 0.067, 0.110}, {0.122, 0.878, 0.784}, {0.827, 1.000, 0.973}, {0.659, 0.961, 0.918}},
      {{0.012, 0.063, 0.290}, {0.090, 0.275, 0.847}, {0.310, 0.545, 1.000}, {0.004, 0.020, 0.133}, {0.184, 0.420, 1.000}, {0.816, 0.871, 0.996}, {0.663, 0.761, 1.000}},
      {{0.145, 0.027, 0.275}, {0.478, 0.169, 0.820}, {0.780, 0.545, 1.000}, {0.055, 0.008, 0.125}, {0.659, 0.302, 1.000}, {0.925, 0.863, 1.000}, {0.847, 0.722, 1.000}},
      {{0.290, 0.000, 0.208}, {1.000, 0.122, 0.561}, {1.000, 0.541, 0.816}, {0.110, 0.000, 0.086}, {1.000, 0.247, 0.682}, {1.000, 0.878, 0.949}, {1.000, 0.749, 0.894}},
      {{0.690, 0.325, 0.247}, {1.000, 0.690, 0.541}, {1.000, 0.878, 0.761}, {0.416, 0.173, 0.165}, {1.000, 0.616, 0.478}, {1.000, 0.957, 0.918}, {1.000, 0.902, 0.839}},
      {{0.071, 0.000, 0.420}, {1.000, 0.180, 0.769}, {0.000, 0.898, 1.000}, {0.035, 0.000, 0.188}, {0.000, 0.941, 1.000}, {0.902, 0.992, 1.000}, {1.000, 0.608, 0.918}},
      {{0.169, 0.071, 0.024}, {0.710, 0.396, 0.165}, {0.941, 0.690, 0.478}, {0.071, 0.027, 0.000}, {0.878, 0.541, 0.271}, {1.000, 0.910, 0.824}, {0.957, 0.792, 0.635}},
      {{0.078, 0.078, 0.086}, {0.467, 0.467, 0.490}, {0.847, 0.847, 0.871}, {0.012, 0.012, 0.016}, {0.769, 0.769, 0.800}, {1.000, 1.000, 1.000}, {0.863, 0.863, 0.886}},
      {{0.102, 0.039, 0.227}, {1.000, 0.353, 0.122}, {1.000, 0.902, 0.420}, {0.027, 0.008, 0.078}, {1.000, 0.690, 0.180}, {1.000, 0.969, 0.839}, {1.000, 0.851, 0.627}}
   };
   static final double PERIOD = 12.0;
   static final double[][][] ARM = new double[][][]{
      {{20.0, 76.0}, {70.0, 54.0}, {92.0, 38.0}, {42.0, 60.0}},
      {{20.0, 76.0}, {70.0, 54.0}, {110.0, 182.0}, {60.0, 204.0}},
      {{70.0, 54.0}, {92.0, 38.0}, {132.0, 166.0}, {110.0, 182.0}}
   };
   static final double[] ARM_SHADE = new double[]{1.0, 0.82, 0.58};
   /** Front view of a player (5 px per model pixel): x0, y0, x1, y1, shade. Head, torso, arms, legs. */
   static final double[][] BODY = new double[][]{
      {50.0, 10.0, 90.0, 50.0, 1.0},
      {50.0, 50.0, 90.0, 110.0, 0.82},
      {30.0, 50.0, 50.0, 110.0, 0.7},
      {90.0, 50.0, 110.0, 110.0, 0.7},
      {50.0, 110.0, 70.0, 170.0, 0.62},
      {70.0, 110.0, 90.0, 170.0, 0.58}
   };
   public static final int HAND_W = 140;
   public static final int HAND_H = 180;

   private GalaxyPreview() {
   }

   public static int glowArgb(int style) {
      double[] c = PAL[style][4];
      return 0xFF000000 | (int)(c[0] * 255.0) << 16 | (int)(c[1] * 255.0) << 8 | (int)(c[2] * 255.0);
   }

   static double fract(double x) {
      return x - Math.floor(x);
   }

   static double hash(double px, double py) {
      px = fract(px * 123.34);
      py = fract(py * 456.21);
      double d = px * (px + 45.32) + py * (py + 45.32);
      px += d;
      py += d;
      return fract(px * py);
   }

   static double noise(double px, double py, double per) {
      double ix = Math.floor(px);
      double iy = Math.floor(py);
      double fx = px - ix;
      double fy = py - iy;
      fx = fx * fx * (3.0 - 2.0 * fx);
      fy = fy * fy * (3.0 - 2.0 * fy);
      double x0 = ix;
      double x1 = ix + 1.0;
      if (per > 0.0) {
         x0 = mod(ix, per);
         x1 = mod(x1, per);
      }

      double a = hash(x0, iy);
      double b = hash(x1, iy);
      double c = hash(x0, iy + 1.0);
      double d = hash(x1, iy + 1.0);
      return (a + (b - a) * fx) * (1.0 - fy) + (c + (d - c) * fx) * fy;
   }

   static double mod(double x, double m) {
      return x - m * Math.floor(x / m);
   }

   static double fbm(double px, double py, double per, int octaves) {
      double v = 0.0;
      double a = 0.5;

      for (int i = 0; i < octaves; i++) {
         v += a * noise(px, py, per);
         px = px * 2.0 + 17.0;
         py = py * 2.0 + 9.2;
         per *= 2.0;
         a *= 0.5;
      }

      return v;
   }

   static double ss(double e0, double e1, double x) {
      double t = Math.max(0.0, Math.min(1.0, (x - e0) / (e1 - e0)));
      return t * t * (3.0 - 2.0 * t);
   }

   static double stars(double ux, double uy, double scale, double t, double size, double density, double tw, int drift, boolean flare) {
      double px = ux * scale;
      double py = uy * scale;
      double cbx = Math.floor(px);
      double cby = Math.floor(py);
      double best = 0.0;
      int reach = drift >= 9 ? 0 : 1;

      for (int i = -reach; i <= reach; i++) {
         for (int j = -reach; j <= reach; j++) {
            double cx = cbx + i;
            double cy = cby + j;
            double hx = mod(cx, 12.0 * scale);
            double h = hash(hx, cy);
            if (!(h < 1.0 - density)) {
               double r = fract(h * 13.7);
               double r2 = fract(h * 71.3);
               double posX = cx + 0.5 + (hash(hx + 3.1, cy + 3.1) - 0.5) * 0.6;
               double posY = cy + 0.5 + (hash(hx + 7.7, cy + 7.7) - 0.5) * 0.6;
               double fade = 1.0;
               if (drift < 9) {
                  double ang = drift == 8
                     ? r * Math.PI * 2.0 + 0.4 * Math.sin(t * (0.05 + r2 * 0.08) + r * 20.0)
                     : drift / 8.0 * Math.PI * 2.0 + (r - 0.5) * 0.35;
                  double speed = 0.1 + 0.2 * r2;
                  double life = fract(t * speed / 1.6 + r2 * 7.0 + r);
                  posX += Math.sin(ang) * (life - 0.5) * 1.6;
                  posY += Math.cos(ang) * (life - 0.5) * 1.6;
                  fade = Math.sin(life * Math.PI);
               }

               double d = Math.hypot(px - posX, py - posY);
               if (!(d > size * 6.0)) {
                  double s = 0.5 + 0.5 * Math.sin(t * (1.5 + r * 3.0) + r * 40.0);
                  double twinkle = 1.0 + (0.25 + 1.5 * s * s - 1.0) * tw;
                  double light = ss(size, 0.0, d) + ss(size * 5.0, 0.0, d) * 0.45;
                  if (flare && r > 0.75) {
                     double ax = Math.abs(px - posX);
                     double ay = Math.abs(py - posY);
                     light += (ss(size * 6.0, 0.0, ax) * ss(size * 0.7, 0.0, ay) + ss(size * 6.0, 0.0, ay) * ss(size * 0.7, 0.0, ax)) * 0.8;
                  }
                  best = Math.max(best, light * twinkle * fade);
               }
            }
         }
      }

      return best;
   }

   static double meteor(double px, double py, double t) {
      double cx = Math.floor(px / 1.5);
      double cy = Math.floor(py);
      double kx = mod(cx, 8.0);
      double clock = t / 3.0 + hash(kx, cy);
      double life = fract(clock) / 0.3;
      double cycle = Math.floor(clock) * 0.37;
      if (life >= 1.0 || hash(kx + cycle, cy + cycle) < 0.55) {
         return 0.0;
      }
      double rx = px - cx * 1.5 - (0.15 + 0.894 * life * 0.9);
      double ry = py - cy - (0.85 - 0.447 * life * 0.9);
      double along = Math.max(0.0, Math.min(Math.min(0.45, life * 0.9), -(rx * 0.894 - ry * 0.447)));
      double d = Math.hypot(rx + 0.894 * along, ry - 0.447 * along);
      double tail = 1.0 - along / 0.45;
      return (ss(0.022, 0.0, d) * 1.4 * tail + ss(0.07, 0.0, d) * 0.25 * tail) * Math.sin(life * Math.PI);
   }

   /** The seven colours in use: low, high, accent, void, glow, line, vapour. */
   static double[][] palette(GalaxySettings s) {
      if (!s.customColors) {
         return PAL[Math.floorMod(s.style, PAL.length)];
      }
      double[] a = rgb(s.color1), b = rgb(s.color2), c = rgb(s.color3);
      return new double[][]{a, b, c, {a[0] * 0.3, a[1] * 0.3, a[2] * 0.3}, c, mix(c, WHITE, 0.7), mix(c, WHITE, 0.55)};
   }

   private static final double[] WHITE = {1.0, 1.0, 1.0};

   private static double[] rgb(int value) {
      int c = com.fluffyaddons.core.ui.Palette.rgb(value);
      return new double[]{(c >> 16 & 255) / 255.0, (c >> 8 & 255) / 255.0, (c & 255) / 255.0};
   }

   private static double[] mix(double[] a, double[] b, double k) {
      return new double[]{a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k};
   }

   private static double[] add(double[] a, double[] b, double k) {
      return new double[]{a[0] + b[0] * k, a[1] + b[1] * k, a[2] + b[2] * k};
   }

   private static double clamp01(double x) {
      return Math.max(0.0, Math.min(1.0, x));
   }

   private static double pow8(double x) {
      x *= x;
      x *= x;
      return x * x;
   }

   /** The other designs; same maths as g_lava() ... g_crystal() in the shader. */
   static double[] design(int design, double[][] P, double px, double py, double uvy, double t) {
      double[] lo = P[0], hi = P[1], acc = P[2], dark = P[3], glow = P[4], line = P[5];
      double[] col;
      switch (design) {
         case 1 -> {
            double w = noise(px * 3.0, py * 3.0 + t * 0.25, 36.0);
            double n = fbm(px * 1.5 + w * 0.9, py * 1.5 + w * 0.6 - t * 0.12, 18.0, 3);
            double ridge = clamp01(1.0 - Math.abs(n - 0.46) * 5.0);
            col = mix(mix(dark, lo, ss(0.25, 0.65, n)), hi, ss(0.35, 0.85, ridge));
            col = mix(col, new double[]{glow[0] * 1.25, glow[1] * 1.25, glow[2] * 1.25}, ss(0.75, 1.0, ridge));
         }
         case 2 -> {
            double w = noise(px * 2.0 + t * 0.2, py * 2.0 + t * 0.15, 24.0);
            double qx = px * 3.0 + w * 1.4, qy = py * 3.0 + w * 1.4;
            double a = noise(qx + t * 0.45, qy + t * 0.3, 36.0);
            double b = noise(qx - t * 0.35 + 5.2, qy - t * 0.4 + 5.2, 36.0);
            double c = pow8(1.0 - Math.abs(a - b));
            col = add(add(mix(lo, hi, clamp01(uvy * 0.5 + 0.35 + w * 0.4)), glow, c * 0.55), line, c * c * c * 0.45);
         }
         case 3 -> {
            col = mix(dark, lo, ss(0.25, 0.8, fbm(px * 1.5 + t * 0.1, py * 1.5, 18.0, 3)));
            double c0 = Math.floor(px / 0.6);
            for (int i = -1; i <= 1; i++) {
               double c = c0 + i;
               double k = mod(c, 20.0);
               double beat = Math.floor(t * 3.0 + hash(k, 2.0) * 3.0);
               double power = 0.25 + 0.75 * ss(0.2, 0.8, hash(k, beat));
               double x = (c + 0.5) * 0.6 + (noise(py * 3.0 + k * 7.0, beat, 0.0) - 0.5) * 0.55
                  + (noise(py * 11.0 + k * 3.0, beat, 0.0) - 0.5) * 0.16;
               double d = Math.abs(px - x);
               col = add(add(col, glow, ss(0.22, 0.0, d) * 0.6 * power), line, ss(0.022, 0.004, d) * power);
            }
         }
         case 4 -> {
            col = mix(dark, new double[]{lo[0] * 0.6, lo[1] * 0.6, lo[2] * 0.6}, clamp01(0.5 - uvy * 0.5));
            double streak = 0.55 + 0.45 * noise(px * 14.0 + t * 0.3, t * 0.2, 168.0);
            for (int i = 0; i < 3; i++) {
               double y0 = Math.sin(px * Math.PI * 0.5 + t * 0.4 + i * 2.1) * 0.18 + noise(px * 2.0 + i * 9.0, t * 0.15 + i, 24.0) * 0.45;
               double h = mod(py - y0 - i * 0.55 + 0.2, 1.65);
               double a = ss(0.0, 0.06, h) * Math.exp(-h * 2.3);
               col = add(col, mix(hi, i == 1 ? acc : glow, Math.exp(-h * 6.0)), a * streak * 1.5);
            }
            col = add(col, line, stars(px, py, 13.0, t, 0.05, 0.06, 0.6, 9, false) * 0.7);
         }
         case 5 -> {
            double w = noise(px * 3.0, py * 2.0 - t * 1.1, 36.0);
            double n = fbm(px * 3.0 + w * 0.8, py * 2.2 - t * 1.8, 36.0, 3);
            double heat = clamp01(n * 1.6 - (uvy + 0.75) * 0.40);
            col = mix(mix(dark, lo, ss(0.02, 0.3, heat)), hi, ss(0.25, 0.55, heat));
            col = mix(mix(col, glow, ss(0.5, 0.75, heat)), line, ss(0.8, 1.0, heat) * 0.65);
         }
         case 6 -> {
            double a = (px * 0.5 + py * 0.8 + noise(px * 2.0, py * 2.0 + t * 0.2, 24.0) * 0.45 + t * 0.12) * Math.PI * 2.0;
            col = mix(mix(lo, hi, 0.5 + 0.5 * Math.sin(a)), acc, 0.5 + 0.5 * Math.sin(a * 2.0 + 2.1));
            double glint = pow8(Math.max(Math.sin(a * 5.0), 0.0));
            double scan = 0.9 + 0.1 * Math.sin(py * 160.0 - t * 4.0);
            for (int i = 0; i < 3; i++) {
               col[i] = Math.max(0.0, (col[i] + 0.18 * Math.cos(a * 2.0 + i * 2.1)) * scan + line[i] * glint * 0.45);
            }
         }
         case 7 -> {
            double cx = Math.floor(px / 0.075), cy = Math.floor(py / 0.095);
            double lx = px / 0.075 - cx, ly = py / 0.095 - cy;
            double k = mod(cx, 160.0);
            double h = hash(k, 7.0);
            double v = fract(cy * 0.095 / 2.2 + t * (0.18 + 0.3 * h) + h * 13.0);
            double glyph = 0.0;
            if (lx > 0.12 && lx < 0.88 && ly > 0.08 && ly < 0.92) {
               double bx = Math.floor((lx - 0.12) / 0.76 * 3.0), by = Math.floor((ly - 0.08) / 0.84 * 5.0);
               double change = Math.floor(t * (0.6 + h) + hash(k, cy) * 5.0);
               glyph = hash(bx + k * 3.0 + change * 11.0, by + cy * 7.0) >= 0.48 ? 1.0 : 0.0;
            }
            double tail = (1.0 - v) * (1.0 - v);
            tail *= tail;
            col = add(new double[]{dark[0] * 0.6, dark[1] * 0.6, dark[2] * 0.6}, lo, tail * 0.25);
            col = add(add(col, mix(hi, glow, tail), glyph * (tail * 1.3 + 0.08)), line, glyph * ss(0.06, 0.0, v));
         }
         default -> {
            double qx = px * 4.0, qy = py * 4.0, cbx = Math.floor(qx), cby = Math.floor(qy);
            double f1 = 9.0, f2 = 9.0, id = 0.0;
            for (int j = -1; j <= 1; j++) {
               for (int i = -1; i <= 1; i++) {
                  double cx = cbx + i, cy = cby + j, hx = mod(cx, 48.0);
                  double h = hash(hx, cy);
                  double posX = cx + 0.5 + 0.35 * Math.sin(h * 40.0 + t * 0.35);
                  double posY = cy + 0.5 + 0.35 * Math.sin(hash(hx + 3.1, cy + 3.1) * 40.0 + t * 0.35);
                  double d = Math.hypot(qx - posX, qy - posY);
                  if (d < f1) {
                     f2 = f1;
                     f1 = d;
                     id = h;
                  } else if (d < f2) {
                     f2 = d;
                  }
               }
            }
            col = mix(mix(lo, hi, fract(id * 7.3)), acc, fract(id * 3.7) >= 0.72 ? 0.7 : 0.0);
            double k = 0.65 + 0.55 * clamp01(1.0 - f1);
            col = new double[]{col[0] * k, col[1] * k, col[2] * k};
            col = add(col, glow, pow8(Math.max(Math.sin(t * 1.3 + id * 43.0), 0.0)) * 0.45);
            col = mix(col, line, ss(0.07, 0.0, f2 - f1) * 0.75);
         }
      }
      return col;
   }

   static double vapor(double ux, double uy, double phase, double angle01) {
      double th = angle01 * Math.PI * 2.0;
      double dx = Math.sin(th);
      double dy = Math.cos(th);
      double px = ux * dx + uy * dy;
      double py = -ux * dy + uy * dx;
      double qx = px * 1.3;
      double qy = py * 1.3;
      double wx = fbm(qx * 0.7 - phase * 0.9, qy * 1.8, 0.0, 3);
      double wy = fbm(qx * 0.7 - phase * 0.7 + 4.0, qy * 1.8 + 2.3, 0.0, 3);
      double v = fbm(qx * 0.5 - phase * 0.8 + wx * 2.2, qy * 2.6 + wy * 2.2, 0.0, 5);
      double bands = 0.6 + 0.4 * Math.sin(qy * 9.0 + wy * 8.0 - phase * 2.0);
      return Math.max(0.0, Math.min(1.0, ss(0.45, 0.85, v) * bands));
   }

   static double[] hueRotate(double r, double g, double b, double a) {
      double y = 0.299 * r + 0.587 * g + 0.114 * b;
      double i = 0.596 * r - 0.274 * g - 0.322 * b;
      double q = 0.211 * r - 0.523 * g + 0.312 * b;
      double s = Math.sin(a);
      double c = Math.cos(a);
      double i2 = c * i - s * q;
      double q2 = s * i + c * q;
      return new double[]{Math.max(0.0, y + 0.956 * i2 + 0.621 * q2), Math.max(0.0, y - 0.272 * i2 - 0.647 * q2), Math.max(0.0, y - 1.106 * i2 + 1.703 * q2)};
   }

   public static double[] color(double ux, double uy, GalaxySettings s, double t, double phase, double vaporAngle, double yaw01, double pitch01) {
      int st = s.customColors ? -1 : Math.floorMod(s.style, PAL.length);
      double[][] P = palette(s);
      double lookX = 0.0;
      double lookY = 0.0;
      if (s.backgroundMode == 0) {
         lookX = yaw01 * 12.0;
         lookY = (0.5 - pitch01) * 6.0;
      }

      double sx = ux / s.patternSize;
      double sy = uy / s.patternSize;
      double px = sx + lookX;
      double py = sy + lookY;
      if (s.design != 0) {
         double[] d = design(s.design, P, px, py, uy, phase);
         if (st == 7) {
            d = hueRotate(d[0], d[1], d[2], t * 0.6 + ux * 0.8 + yaw01 * Math.PI * 2.0);
         }
         return new double[]{d[0] * s.brightness, d[1] * s.brightness, d[2] * s.brightness};
      }
      double gy = Math.max(0.0, Math.min(1.0, (uy + ux * 0.35) * 0.9 + 0.55));
      double k = ss(0.0, 1.0, gy);
      double r = P[0][0] + (P[1][0] - P[0][0]) * k;
      double g = P[0][1] + (P[1][1] - P[0][1]) * k;
      double b = P[0][2] + (P[1][2] - P[0][2]) * k;
      double per = 18.0;
      double qx = px * 1.5;
      double qy = py * 1.5;
      double wx = fbm(qx + t * 0.04, qy + t * 0.025, per, 3);
      double wy = fbm(qx - t * 0.035 + 5.2, qy + t * 0.05 + 5.2, per, 3);
      double neb = fbm(qx + wx * 1.8 + t * 0.015, qy + wy * 1.8 - t * 0.01, per, 5);
      double m = ss(0.5, 0.85, neb) * 0.55;
      r += (P[2][0] - r) * m;
      g += (P[2][1] - g) * m;
      b += (P[2][2] - b) * m;
      m = ss(0.5, 0.15, neb) * 0.6;
      r += (P[3][0] - r) * m;
      g += (P[3][1] - g) * m;
      b += (P[3][2] - b) * m;
      if (s.effects) {
         double dust = 1.0 - ss(0.045, 0.0, Math.abs(neb - 0.43)) * 0.3;
         r *= dust;
         g *= dust;
         b *= dust;
         m = ss(0.045, 0.0, Math.abs(neb - 0.57)) * 0.32;
         r += (P[4][0] - r) * m;
         g += (P[4][1] - g) * m;
         b += (P[4][2] - b) * m;
      }
      double dens = s.starDensity;
      double tw = s.twinkle ? s.twinkleBrightness : 0.0;
      int dr = s.starDrift;
      double sr = stars(px, py, 7.0, t, 0.045, dens, tw, dr, s.effects) * 1.1
         + stars(px, py + 3.7, 13.0, t, 0.05, dens, tw, dr, false)
         + stars(px, py + 9.1, 24.0, t, 0.06, dens, tw, dr, false) * 0.6;
      if (s.effects) {
         sr += meteor(px, py, t);
      }
      if (st == 5) {
         double k2 = Math.min(1.0, sr);
         r *= 1.0 - k2;
         g *= 1.0 - k2;
         b *= 1.0 - k2;
      } else {
         r += (0.7 + 0.3 * P[5][0]) * sr;
         g += (0.7 + 0.3 * P[5][1]) * sr;
         b += (0.7 + 0.3 * P[5][2]) * sr;
      }

      double vap;
      if (vaporAngle > 0.99) {
         vap = 0.0;

         for (int i = 0; i < 3; i++) {
            double ang = fract(0.13 + i * 0.37 + 0.06 * Math.sin(t * (0.05 + i * 0.021) + i * 2.1));
            vap = Math.max(vap, vapor(sx + i * 7.3, sy + i * 3.1, phase * (0.8 + i * 0.2), ang) * (1.0 - i * 0.15));
         }
      } else {
         vap = vapor(sx, sy, phase, vaporAngle);
      }

      m = vap * s.vaporOpacity;
      r += (P[6][0] - r) * m;
      g += (P[6][1] - g) * m;
      b += (P[6][2] - b) * m;
      if (st == 7) {
         double[] c = hueRotate(r, g, b, t * 0.6 + ux * 0.8 + yaw01 * Math.PI * 2.0);
         r = c[0];
         g = c[1];
         b = c[2];
      }

      return new double[]{r * s.brightness, g * s.brightness, b * s.brightness};
   }

   static int abgr(double r, double g, double b, int alpha) {
      int R = (int)Math.max(0.0, Math.min(255.0, r * 255.0));
      int G = (int)Math.max(0.0, Math.min(255.0, g * 255.0));
      int B = (int)Math.max(0.0, Math.min(255.0, b * 255.0));
      return alpha << 24 | B << 16 | G << 8 | R;
   }

   public static void renderBackground(int[] out, int w, int h, GalaxySettings s, double t, double phase, double vaporAngle, double yaw01, double pitch01) {
      double aspect = (double)w / h;

      for (int y = 0; y < h; y++) {
         double uy = 1.0 - (y + 0.5) / h * 2.0;

         for (int x = 0; x < w; x++) {
            double ux = ((x + 0.5) / w * 2.0 - 1.0) * aspect;
            double[] c = color(ux, uy, s, t, phase, vaporAngle, yaw01, pitch01);
            out[y * w + x] = abgr(c[0], c[1], c[2], 255);
         }
      }
   }

   /**
    * Hand (body = 0) or whole player (body = 1). Between the two, pixels switch over in a sparkly
    * top-to-bottom dissolve with a glowing front; the galaxy colour is still computed once per pixel.
    */
   public static void renderPreview(int[] out, GalaxySettings s, double t, double phase, double vaporAngle, double yaw01, double pitch01, double pxPerScreenPx, double body) {
      int st = s.customColors ? -1 : Math.floorMod(s.style, PAL.length);
      double ob = s.outlineBrightness;
      double[] line = palette(s)[5].clone();
      if (st == 7) {
         double[] c = hueRotate(0.95, 0.42, 0.9, t * 0.6 + yaw01 * Math.PI * 2.0);
         line = new double[]{0.7 + 0.3 * c[0], 0.7 + 0.3 * c[1], 0.7 + 0.3 * c[2]};
      }
      // Outline brightness above 100% pushes the line to full white (black on Void).
      double lift = Math.max(0.0, Math.min(1.0, ob - 1.0));
      double tgt = st == 5 ? 0.0 : 1.0;
      for (int i = 0; i < 3; i++) {
         line[i] += (tgt - line[i]) * lift;
      }

      boolean handOnly = body <= 0.0;
      boolean bodyOnly = body >= 1.0;
      // Dissolve front: sweeps a bit past both ends so the transition starts and ends cleanly.
      double front = body * 1.3 - 0.15;

      for (int y = 0; y < 180; y++) {
         for (int x = 0; x < 140; x++) {
            double fx = x + 0.5;
            double fy = y + 0.5;
            boolean useBody = bodyOnly;
            double spark = 0.0;
            if (!handOnly && !bodyOnly) {
               double key = fy / 180.0 + (hash(Math.floor(fx / 5.0), Math.floor(fy / 5.0)) - 0.5) * 0.3;
               useBody = key < front;
               spark = 1.0 - ss(0.0, 0.05, Math.abs(key - front));
            }

            double shadeK = 0.0;
            double edge = -1.0;
            if (useBody) {
               for (double[] r : BODY) {
                  if (fx >= r[0] && fx < r[2] && fy >= r[1] && fy < r[3]) {
                     edge = Math.min(Math.min(fx - r[0], r[2] - fx), Math.min(fy - r[1], r[3] - fy));
                     shadeK = r[4];
                     break;
                  }
               }
            } else {
               for (int f = 0; f < ARM.length; f++) {
                  double d = insideDistance(ARM[f], fx, fy);
                  if (d >= 0.0) {
                     edge = d;
                     shadeK = ARM_SHADE[f];
                     break;
                  }
               }
            }

            if (edge < 0.0) {
               out[y * 140 + x] = 0;
            } else {
               double ux = 0.35 + fx / 140.0 * 1.1;
               double uy = 0.15 - fy / 180.0 * 1.3;
               double[] c = color(ux, uy, s, t, phase, vaporAngle, yaw01, pitch01);
               double shade = 0.6 + 0.48 * shadeK;
               double r = c[0] * shade;
               double g = c[1] * shade;
               double b = c[2] * shade;
               boolean outline = useBody ? s.bodyOutline : s.outline;
               double ePx = outline ? edge / pxPerScreenPx : 10000.0;
               double ln = Math.max((1.0 - ss(1.25, 2.25, ePx)) * Math.min(ob, 1.0), spark);
               r += (line[0] - r) * ln;
               g += (line[1] - g) * ln;
               b += (line[2] - b) * ln;
               out[y * 140 + x] = abgr(r, g, b, 255);
            }
         }
      }
   }

   static double insideDistance(double[][] q, double px, double py) {
      double best = Double.MAX_VALUE;
      int sign = 0;

      for (int i = 0; i < 4; i++) {
         double[] a = q[i];
         double[] b = q[(i + 1) % 4];
         double ex = b[0] - a[0];
         double ey = b[1] - a[1];
         double cr = ex * (py - a[1]) - ey * (px - a[0]);
         int sg = cr >= 0.0 ? 1 : -1;
         if (sign == 0) {
            sign = sg;
         } else if (sg != sign && Math.abs(cr) > 1.0E-9) {
            return -1.0;
         }

         best = Math.min(best, Math.abs(cr) / Math.hypot(ex, ey));
      }

      return best;
   }
}
