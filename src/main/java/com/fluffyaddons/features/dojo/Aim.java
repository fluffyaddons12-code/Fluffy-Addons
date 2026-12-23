package com.fluffyaddons.features.dojo;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Turns you towards something, a little every tick. */
final class Aim {
   private Aim() {
   }

   static void at(LocalPlayer me, Vec3 point, float mostDegrees) {
      Vec3 way = point.subtract(me.getEyePosition());
      turn(me, way, Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())), mostDegrees);
   }

   /** Aims a fully drawn arrow so that it comes down on the point. */
   static void arrow(LocalPlayer me, Vec3 point) {
      Vec3 way = point.subtract(me.getEyePosition());
      double far = way.horizontalDistance();
      double angle = 0.0;
      // Halving the step 30 times leaves nothing to improve. More angle always means higher up there, short of 80 degrees.
      for (double step = 40.0; step > 1.0E-7; step /= 2.0) angle += arrowHeight(angle, far) < way.y ? step : -step;
      turn(me, way, angle, 30.0F);
   }

   /** How high an arrow is after flying this far: 3 blocks a tick at first, then slowed by 1% and pulled down by 0.05. */
   private static double arrowHeight(double angle, double far) {
      double ahead = 3.0 * Math.cos(Math.toRadians(angle));
      double up = 3.0 * Math.sin(Math.toRadians(angle));
      double height = 0.0;
      double flown = 0.0;
      for (int tick = 0; flown < far && tick < 200; tick++) {
         flown += ahead;
         height += up;
         ahead *= 0.99;
         up = up * 0.99 - 0.05;
      }
      return height;
   }

   private static void turn(LocalPlayer me, Vec3 way, double up, float most) {
      float yaw = (float)Math.toDegrees(Math.atan2(-way.x, way.z));
      me.setYRot(me.getYRot() + Math.clamp(Mth.wrapDegrees(yaw - me.getYRot()), -most, most));
      me.setXRot(Math.clamp(me.getXRot() + Math.clamp((float)-up - me.getXRot(), -most, most), -90.0F, 90.0F));
   }
}
