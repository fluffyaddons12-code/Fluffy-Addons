package com.fluffyaddons.features.diana;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The spade's dripping lava trail, a cubic Bezier: P0 is the first particle, P1 = P0 + 4 * look + 3 up, P2 = P3 + 3 up
 * and P3 is the top centre of the burrow. Particle i sits at t = i / n, where n is the curve's length in steps. The
 * burrow is the only unknown, so two particles are enough to name its block.
 *
 * <p>Trail geometry measured by SkyBlock Overhaul (Apache-2.0), see THIRD_PARTY_NOTICES. Plain maths, no game classes.
 */
public final class SpadeCurve {
   /** Largest distance a particle may be off the curve: the server rounds positions to floats. */
   static final double MAX_ERROR = 0.0001;
   private static final double STEP = 1.8875;
   private static final int PIECES = 19;
   private static final double N_STEP = 0.02;
   private static final double N_MAX = 260.0;
   private static final double SLACK = 0.1;
   private static final int SIDE = 3;
   private static final int UP = 2;

   private final double[] p0;
   private final double[] p1;
   /** Length pieces: each is (x, y, z) + end * P3. */
   private final double[][] piece = new double[PIECES][4];
   private final double endSum;

   SpadeCurve(double[] first, double[] look) {
      this.p0 = first;
      this.p1 = new double[]{first[0] + look[0] * 4.0, first[1] + look[1] * 4.0 + 3.0, first[2] + look[2] * 4.0};
      double[] last = new double[4];
      double[] now = new double[4];
      double sum = 0.0;
      for (int i = 0; i <= PIECES; i++) {
         this.weigh(i * 0.05, now);
         if (i > 0) {
            for (int k = 0; k < 4; k++) this.piece[i - 1][k] = now[k] - last[k];
            sum += this.piece[i - 1][3];
         }
         System.arraycopy(now, 0, last, 0, 4);
      }
      this.endSum = sum;
   }

   /** The curve at t as (x, y, z) + w * P3. */
   private void weigh(double t, double[] out) {
      double u = 1.0 - t;
      double a = u * u * u;
      double b = 3.0 * u * u * t;
      double c = 3.0 * u * t * t;
      out[0] = a * this.p0[0] + b * this.p1[0];
      out[1] = a * this.p0[1] + b * this.p1[1] + 3.0 * c;
      out[2] = a * this.p0[2] + b * this.p1[2];
      out[3] = c + t * t * t;
   }

   /** How many particles the curve ending at (x, y, z) has. */
   double steps(double x, double y, double z) {
      double length = 0.0;
      for (double[] p : this.piece) {
         double dx = p[0] + p[3] * x;
         double dy = p[1] + p[3] * y;
         double dz = p[2] + p[3] * z;
         length += Math.sqrt(dx * dx + dy * dy + dz * dz);
      }
      return length / STEP;
   }

   /** The largest distance of a particle from the curve to the burrow on this block. */
   double error(List<double[]> points, int bx, int by, int bz) {
      double x = bx + 0.5;
      double y = by + 1.0;
      double z = bz + 0.5;
      double n = this.steps(x, y, z);
      if (n < points.size() - 1) return Double.MAX_VALUE;
      double worst = 0.0;
      double[] w = new double[4];
      for (int i = 1; i < points.size(); i++) {
         this.weigh(i / n, w);
         double[] p = points.get(i);
         double dx = w[0] + w[3] * x - p[0];
         double dy = w[1] + w[3] * y - p[1];
         double dz = w[2] + w[3] * z - p[2];
         worst = Math.max(worst, dx * dx + dy * dy + dz * dz);
      }
      return Math.sqrt(worst);
   }

   boolean fits(List<double[]> points, int[] block) {
      return this.error(points, block[0], block[1], block[2]) <= MAX_ERROR;
   }

   /** The block whose curve goes through the particles, or null. Blocks a burrow can't be on only win when nothing else fits. */
   int[] solve(List<double[]> points, Predicate<int[]> canHold) {
      int[] best = null;
      int[] any = null;
      double bestError = MAX_ERROR;
      double anyError = MAX_ERROR;
      for (double[] end : this.ends(points)) {
         int cx = (int)Math.floor(end[0]);
         int cy = (int)Math.round(end[1] - 1.0);
         int cz = (int)Math.floor(end[2]);
         for (int dx = -SIDE; dx <= SIDE; dx++) {
            for (int dz = -SIDE; dz <= SIDE; dz++) {
               for (int dy = -UP; dy <= UP; dy++) {
                  double e = this.error(points, cx + dx, cy + dy, cz + dz);
                  if (e > anyError && e > bestError) continue;
                  int[] block = {cx + dx, cy + dy, cz + dz};
                  if (e <= anyError) {
                     anyError = e;
                     any = block;
                  }
                  if (e <= bestError && canHold.test(block)) {
                     bestError = e;
                     best = block;
                  }
               }
            }
         }
      }
      return best != null ? best : any;
   }

   /** Where the curve can end: solved for every step count (it is linear in the end point) and kept where the count agrees. */
   private List<double[]> ends(List<double[]> points) {
      List<double[]> out = new ArrayList<>();
      double[] last = null;
      double off = Double.MAX_VALUE;
      double before = Double.MAX_VALUE;
      int size = points.size();
      for (double n = Math.max(1.0, size - 1.0); n <= N_MAX; n += N_STEP) {
         double x = 0.0;
         double y = 0.0;
         double z = 0.0;
         double weight = 0.0;
         for (int i = 1; i < size; i++) {
            double t = i / n;
            double u = 1.0 - t;
            double a = u * u * u;
            double b = 3.0 * u * u * t;
            double c = 3.0 * u * t * t;
            double w = c + t * t * t;
            double[] p = points.get(i);
            x += w * (p[0] - a * this.p0[0] - b * this.p1[0]);
            y += w * (p[1] - a * this.p0[1] - b * this.p1[1] - 3.0 * c);
            z += w * (p[2] - a * this.p0[2] - b * this.p1[2]);
            weight += w * w;
         }
         x /= weight;
         y /= weight;
         z /= weight;
         // The straight line is a quick bound: only near-misses need the real length.
         double dx = x - this.p0[0];
         double dy = y - this.p0[1];
         double dz = z - this.p0[2];
         double straight = Math.sqrt(dx * dx + dy * dy + dz * dz) * this.endSum / STEP;
         double now = Math.abs(straight - n) > 8.0 ? Double.MAX_VALUE : Math.abs(this.steps(x, y, z) - n);
         if (last != null && off < SLACK && off <= before && off <= now) out.add(last);
         before = off;
         off = now;
         last = new double[]{x, y, z};
      }
      if (last != null && off < SLACK && off <= before) out.add(last);
      return out;
   }

   /**
    * Fallback for a full trail when no block fits exactly (the look wasn't known): fits a cubic to the particles and runs
    * it on to the end of the curve. Returns the end point.
    */
   public static double[] extrapolate(List<double[]> points) {
      int n = points.size();
      if (n < 4) return null;
      double[][] m = new double[4][7];
      for (int i = 0; i < n; i++) {
         double[] pow = {1.0, i, (double)i * i, (double)i * i * i};
         for (int r = 0; r < 4; r++) {
            for (int c = 0; c < 4; c++) m[r][c] += pow[r] * pow[c];
            for (int k = 0; k < 3; k++) m[r][4 + k] += pow[r] * points.get(i)[k];
         }
      }
      for (int col = 0; col < 4; col++) {
         int pivot = col;
         for (int r = col + 1; r < 4; r++) if (Math.abs(m[r][col]) > Math.abs(m[pivot][col])) pivot = r;
         double[] swap = m[col];
         m[col] = m[pivot];
         m[pivot] = swap;
         if (Math.abs(m[col][col]) < 1e-12) return null;
         for (int r = 0; r < 4; r++) {
            if (r == col) continue;
            double f = m[r][col] / m[col][col];
            for (int c = col; c < 7; c++) m[r][c] -= f * m[col][c];
         }
      }
      double[][] co = new double[3][4];
      for (int k = 0; k < 3; k++) for (int r = 0; r < 4; r++) co[k][r] = m[r][4 + k] / m[r][r];
      double dx = co[0][1];
      double dy = co[1][1];
      double dz = co[2][1];
      double speed = Math.sqrt(dx * dx + dy * dy + dz * dz);
      if (speed < 1e-9) return null;
      double pitch = pitch(-Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
      double t = 3.0 * Math.sqrt(24.0 * Math.sin(pitch - Math.PI) + 25.0) / speed;
      double[] out = new double[3];
      for (int k = 0; k < 3; k++) out[k] = co[k][0] + t * (co[k][1] + t * (co[k][2] + t * co[k][3]));
      return out;
   }

   /** The look pitch whose first control point (4 * look + 3 up) leaves at this angle. */
   private static double pitch(double angle) {
      double lo = -Math.PI / 2.0;
      double hi = Math.PI / 2.0;
      for (int i = 0; i < 60; i++) {
         double mid = (lo + hi) / 2.0;
         if (Math.atan2(Math.sin(mid) - 0.75, Math.cos(mid)) < angle) lo = mid;
         else hi = mid;
      }
      return (lo + hi) / 2.0;
   }
}
