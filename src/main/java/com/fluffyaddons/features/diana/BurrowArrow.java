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

   private List<int[]> search(double[] d, double[] range, Predicate<int[]> canHold, double maxError) {
      double[] o = {this.start[0], this.start[1] - 1.5, this.start[2]};
      // How far the line runs before it leaves the island.
      double exit = Double.MAX_VALUE;
      for (int k = 0; k < 3; k++) {
         if (d[k] > 1e-12) exit = Math.min(exit, (MAX[k] + 1 - o[k]) / d[k]);
         else if (d[k] < -1e-12) exit = Math.min(exit, (MIN[k] - o[k]) / d[k]);
      }
      exit = Math.min(exit, range[1] + 2.0);
      if (exit <= 0.0) return List.of();
      // Walk block centres along the axis that changes least but still moves a whole block: the fewest steps to check.
      int axis = -1;
      for (int k = 0; k < 3; k++) {
         double move = Math.abs(d[k] * exit);
         if (move > 0.9 && (axis < 0 || move < Math.abs(d[axis] * exit))) axis = k;
      }
      if (axis < 0) return List.of();
      int steps = (int)Math.abs(d[axis] * exit) + 1;
      List<int[]> found = new ArrayList<>();
      List<Double> scores = new ArrayList<>();
      double best = Double.MAX_VALUE;
      for (int i = 1; i <= steps; i++) {
         double t = i / Math.abs(d[axis]);
         int[] b = {(int)Math.floor(o[0] + d[0] * t), (int)Math.floor(o[1] + d[1] * t), (int)Math.floor(o[2] + d[2] * t)};
         // The walked axis lands exactly on a centre; floating point must not push it into the block next to it.
         b[axis] = (int)Math.floor(o[axis] + Math.signum(d[axis]) * i);
         double cx = b[0] + 0.5 - o[0];
         double cy = b[1] + 0.5 - o[1];
         double cz = b[2] + 0.5 - o[2];
         double dist = Math.sqrt(cx * cx + cy * cy + cz * cz);
         if (dist < range[0] || dist >= range[1]) continue;
         double along = cx * d[0] + cy * d[1] + cz * d[2];
         double rx = cx - d[0] * along;
         double ry = cy - d[1] * along;
         double rz = cz - d[2] * along;
         double off = Math.sqrt(rx * rx + ry * ry + rz * rz);
         if (off > dist * maxError || !inHub(b) || !canHold.test(b)) continue;
         double score = off / dist;
         found.add(b);
         scores.add(score);
         best = Math.min(best, score);
      }
      // Blocks further along the same line can fit equally well; keep those and drop the clearly worse ones.
      List<int[]> out = new ArrayList<>();
      for (int i = 0; i < found.size(); i++) if (scores.get(i) - best <= 2e-12) out.add(found.get(i));
      return out;
   }
}
