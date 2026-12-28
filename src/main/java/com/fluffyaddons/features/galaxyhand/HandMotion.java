package com.fluffyaddons.features.galaxyhand;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.Item;

/**
 * What makes the effect feel alive: it trails softly behind the camera, flows faster while you move, sends a wave
 * across the hand when you swing or switch items, and a new design sweeps in with such a wave. Updated once a frame.
 */
final class HandMotion {
   /** Seconds a wave takes to cross the screen. */
   private static final double WAVE = 0.95;

   /** Seconds of animation, 0..600. */
   static double time;
   /** Camera direction the pattern shows, 0..1 each. */
   static double yaw;
   static double pitch;
   /** 0 = a wave just started, 1 = none. */
   static double wave = 1;
   /** Strength of that wave, 0..2. */
   static double strength;
   /** The look (theme + 32 * design) outside the wave. */
   static int before = -1;
   /** 0..1, jumps up with every wave and calms down; the outline burns brighter with it. */
   static double energy;
   /** Glow colors, gliding to the picked ones: glow, second, line. */
   static final double[][] COLORS = new double[3][];

   private static double eased;
   private static double easedPitch;
   private static double speed;
   private static double lastSwing;
   private static double sinceWave = 10;
   private static int look = -1;
   private static Item item;

   private HandMotion() {
   }

   static int look(GalaxySettings s) {
      return (s.customColors ? 31 : s.style) + 32 * s.design;
   }

   static void update(LocalPlayer player, GalaxySettings s, double dt) {
      double react = s.reaction;
      wave = Math.min(1, wave + dt / WAVE);
      energy *= Math.exp(-dt * 3.2);
      sinceWave += dt;

      int now = look(s);
      if (look != now) {
         before = look < 0 ? now : look;
         look = now;
         start(Math.max(0.6, react));
      } else if (wave >= 1) {
         before = now;
      }

      if (player == null) {
         lastSwing = 0;
      } else {
         double swing = player.getSwingAnimation(1.0F);
         boolean swung = swing > 0 && (lastSwing == 0 || swing < lastSwing - 0.2);
         lastSwing = swing;
         Item held = player.getMainHandItem().getItem();
         boolean switched = held != item;
         item = held;
         // Mining and fast clicking swing all the time: those waves are weaker, and one always gets to finish.
         if ((swung || switched) && react > 0 && before == look && sinceWave > 0.4) {
            start(react * Math.min(1, 0.25 + sinceWave * 0.5));
         }
         double moving = Math.min(1, player.getDeltaMovement().horizontalDistance() * 4);
         speed += (moving - speed) * (1 - Math.exp(-dt * 4));

         // The pattern follows the camera a moment later, so quick turns glide instead of jumping.
         double target = player.getYRot() / 360.0;
         if (Math.abs(target - eased) > 0.75) {
            eased = target;
         }
         double k = 1 - Math.exp(-dt * 11);
         eased += (target - eased) * k;
         easedPitch += ((player.getXRot() + 90.0) / 180.0 - easedPitch) * k;
         yaw = eased - Math.floor(eased);
         pitch = easedPitch;
      }
      time = (time + dt * s.vaporSpeed * (1 + react * (0.5 * speed + 1.6 * energy))) % 600.0;
      colors(s, dt);
   }

   private static void start(double power) {
      wave = 0;
      strength = Math.min(2, power);
      energy = Math.min(1.5, energy + power * 0.8);
      sinceWave = 0;
   }

   private static void colors(GalaxySettings s, double dt) {
      double[][] c = GalaxyColors.palette(s);
      double[] glow = c[GalaxyColors.GLOW];
      double[] second = c[GalaxyColors.ACCENT];
      double[] line = c[GalaxyColors.LINE];
      boolean theme = !s.customColors;
      if (theme && s.style == GalaxyColors.RAINBOW) {
         glow = GalaxyColors.hueRotate(0.95, 0.42, 0.9, time * 0.6);
         second = GalaxyColors.hueRotate(0.95, 0.42, 0.9, time * 0.6 + 1.6);
         line = GalaxyColors.mix(new double[]{1, 1, 1}, glow, 0.3);
      }
      double full = theme && s.style == GalaxyColors.VOID_THEME ? 0 : 1;
      line = GalaxyColors.mix(line, new double[]{full, full, full}, Math.clamp(s.outlineBrightness - 1.0, 0.0, 1.0));
      double k = 1 - Math.exp(-dt * 7);
      double[][] to = {glow, second, line};
      for (int i = 0; i < 3; i++) {
         COLORS[i] = COLORS[i] == null ? to[i].clone() : GalaxyColors.mix(COLORS[i], to[i], k);
      }
   }
}
