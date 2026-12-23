package com.fluffyaddons.features.diana;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The dust arrow drawn over a burrow you just dug: 20 shaft points 0.1 apart starting 2 blocks above the burrow, plus a
 * small head. It points at the next burrow's centre from 1.5 blocks below its own start; its colour gives the distance range.
 *
 * <p>Arrow geometry measured by SkyBlock Overhaul (Apache-2.0), see THIRD_PARTY_NOTICES. Plain maths, no game classes.
 */
final class BurrowArrow {
   /** Where burrows can be on the Hub island: min exclusive, max inclusive. */
   static final int[] MIN = {-282, 70, -207};
   static final int[] MAX = {204, 101, 193};
   private static final int SHAFT = 20;
   private static final double SPACING = 0.1;
   private static final double TOLERANCE = 0.005;
   private static final double HEAD = 0.08;
   /** How far a burrow's centre may be off the arrow's line, per block of distance. */
   private static final double MAX_LINE_ERROR = 0.00001;

   final int[] block;
   private final double[] start;
   private final List<double[]> points = new ArrayList<>();

   BurrowArrow(int[] block) {
      this.block = block;
      this.start = new double[]{block[0] + 0.5, block[1] + 2.0, block[2] + 0.5};
   }

   static boolean inHub(int[] b) {
      for (int i = 0; i < 3; i++) if (b[i] <= MIN[i] || b[i] > MAX[i]) return false;
      return true;
   }

   /** The distance range an arrow colour stands for, or null if the dust isn't an arrow's. */
   static double[] range(float r, float g, float b) {
      if (b != 0.0F) return null;
      if (r == 0.0F && g == 128.0F) return new double[]{0.0, 118.0};
      if (r == 255.0F && g == 255.0F) return new double[]{112.0, 283.0};
      if (r == 255.0F && g == 0.0F) return new double[]{281.0, 601.0};
      return null;
   }

   private static double dist(double[] a, double[] b) {
      double x = a[0] - b[0];
      double y = a[1] - b[1];
      double z = a[2] - b[2];
      return Math.sqrt(x * x + y * y + z * z);
   }

   /** Adds a dust particle. Returns the arrow's direction once it is complete, else null. */
   double[] add(double x, double y, double z) {
      double[] p = {x, y, z};
      if (dist(p, this.start) > SPACING * (SHAFT - 1) + TOLERANCE) return null;
      for (double[] o : this.points) if (o[0] == x && o[1] == y && o[2] == z) return null;
      this.points.add(p);
      if (this.points.size() < SHAFT) return null;
      for (double[] tip : this.points) {
         if (Math.abs(dist(tip, this.start) - SPACING * (SHAFT - 1)) > TOLERANCE) continue;
         double[] dir = this.direction(tip);
         if (dir != null) return dir;
      }
      return null;
   }

   /** Checks every shaft point for this tip, then averages them into a steadier direction. */
   private double[] direction(double[] tip) {
      double len = dist(tip, this.start);
      double[] d = {(tip[0] - this.start[0]) / len, (tip[1] - this.start[1]) / len, (tip[2] - this.start[2]) / len};
      double[] fit = new double[3];
      for (int i = 0; i < SHAFT; i++) {
         double[] want = {this.start[0] + d[0] * SPACING * i, this.start[1] + d[1] * SPACING * i, this.start[2] + d[2] * SPACING * i};
         double[] near = null;
         double best = TOLERANCE;
         for (double[] p : this.points) {
            double q = dist(p, want);
            if (q <= best) {
               best = q;
               near = p;
            }
         }
         if (near == null) return null;
         for (int k = 0; k < 3; k++) fit[k] += (near[k] - this.start[k]) * i;
      }
      double[] neck = {this.start[0] + d[0] * SPACING * (SHAFT - 2), this.start[1] + d[1] * SPACING * (SHAFT - 2), this.start[2] + d[2] * SPACING * (SHAFT - 2)};
      int head = 0;
      for (double[] p : this.points) if (Math.abs(dist(p, neck) - HEAD) <= TOLERANCE) head++;
      if (head < 2) return null;
      double n = Math.sqrt(fit[0] * fit[0] + fit[1] * fit[1] + fit[2] * fit[2]);
      return new double[]{fit[0] / n, fit[1] / n, fit[2] / n, d[0], d[1], d[2]};
   }

   /** The blocks the arrow can point at, best first. {@code dir} holds the averaged direction and the tip's own one. */
   List<int[]> targets(double[] dir, double[] range, Predicate<int[]> canHold) {
      List<int[]> out = this.search(new double[]{dir[3], dir[4], dir[5]}, range, canHold, MAX_LINE_ERROR);
      if (out.isEmpty()) out = this.search(new double[]{dir[0], dir[1], dir[2]}, range, canHold, MAX_LINE_ERROR);
      if (out.isEmpty()) out = this.search(new double[]{dir[0], dir[1], dir[2]}, range, canHold, MAX_LINE_ERROR * 20.0);
      return out;
   }

   /**
    * Follows the line block layer by block layer along its main direction and keeps the block whose centre it goes through.
    * Further along, another block can fit just as well; all of those are given back, nearest first.
    */
   private List<int[]> search(double[] d, double[] range, Predicate<int[]> canHold, double maxError) {
      int main = 0;
      for (int k = 1; k < 3; k++) if (Math.abs(d[k]) > Math.abs(d[main])) main = k;
      int side = (main + 1) % 3;
      int other = (main + 2) % 3;
      double slopeS = d[side] / Math.abs(d[main]);
      double slopeO = d[other] / Math.abs(d[main]);
      int way = d[main] < 0.0 ? -1 : 1;
      int here = way < 0 ? this.block[main] - MIN[main] : MAX[main] - this.block[main];
      List<int[]> out = new ArrayList<>();
      double best = maxError;
      for (int i = 1; i <= here; i++) {
         // The line starts in the middle of a block, so whole steps of it are how far centres are apart.
         long ds = Math.round(slopeS * i);
         long dt = Math.round(slopeO * i);
         double far = Math.sqrt((double)i * i + ds * ds + dt * dt);
         if (far >= range[1]) break;
         if (far < range[0]) continue;
         double miss = miss(d, main, side, other, i * way, ds, dt) / far;
         if (miss > best + 2e-12) continue;
         int[] b = new int[3];
         b[main] = this.block[main] + i * way;
         b[side] = this.block[side] + (int)ds;
         b[other] = this.block[other] + (int)dt;
         if (!inHub(b) || !canHold.test(b)) continue;
         if (miss < best - 2e-12) out.clear();
         best = Math.min(best, miss);
         out.add(b);
      }
      return out;
   }

   /** How far a point is from the line through zero along {@code d} (cross product of the two). */
   private static double miss(double[] d, int a, int b, int c, double pa, double pb, double pc) {
      double x = pb * d[c] - pc * d[b];
      double y = pc * d[a] - pa * d[c];
      double z = pa * d[b] - pb * d[a];
      return Math.sqrt(x * x + y * y + z * z);
   }
}
