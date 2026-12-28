package com.fluffyaddons.features.galaxyhand;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.Item;

/**
 * What makes the effect feel alive: it turns with the camera, flows faster while you move, sends a wave
 * across the hand when you swing or switch items, and a new design sweeps in with such a wave. Updated once a frame.
 */
final class HandMotion {
   /** Seconds a wave takes to cross the screen. */
   private static final double WAVE = 0.95;

   static final HandMotion HAND = new HandMotion();
   /** Only runs while held items have a look of their own. */
   static final HandMotion ITEM = new HandMotion();

   /** Seconds of animation, 0..600. */
   double time;
   /** Camera direction the pattern shows, 0..1 each. */
   static double yaw;
   static double pitch;
   /** 0 = a wave just started, 1 = none. */
   double wave = 1;
   /** Strength of that wave, 0..2. */
   double strength;
   /** The look (theme + 32 * design) outside the wave. */
   int before = -1;
   /** That look's own settings, see {@link GalaxySettings#packedOptions}. */
   int beforeOptions;
   /** 0..1, jumps up with every wave and calms down; the outline burns brighter with it. */
   double energy;
   /** Glow colors, gliding to the picked ones: glow, second, line. */
   final double[][] colors = new double[3][];

   private double speed;
   private double lastSwing;
   private double sinceWave = 10;
   private int look = -1;
   private Item item;

   private int options;

   private HandMotion() {
   }

   static int look(GalaxySettings s) {
      return (s.customColors ? 31 : s.style) + 32 * s.design;
   }

   /** Exactly the camera of this frame: any smoothing here shows as lag when turning. */
   static void look(LocalPlayer player) {
      double turn = player.getYRot() / 360.0;
      yaw = turn - Math.floor(turn);
      pitch = (player.getXRot() + 90.0) / 180.0;
   }

   void update(LocalPlayer player, GalaxySettings s, double dt) {
      double react = s.reaction;
      wave = Math.min(1, wave + dt / WAVE);
      energy *= Math.exp(-dt * 3.2);
      sinceWave += dt;

      int now = look(s);
      if (look != now) {
         before = look < 0 ? now : look;
         beforeOptions = options;
         look = now;
         start(Math.max(0.6, react));
      } else if (wave >= 1) {
         before = now;
         beforeOptions = s.packedOptions();
      }
      options = s.packedOptions();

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
      }
      time = (time + dt * s.vaporSpeed * (1 + react * (0.5 * speed + 1.6 * energy))) % 600.0;
      ease(s, dt);
   }

   private void start(double power) {
      wave = 0;
      strength = Math.min(2, power);
      energy = Math.min(1.5, energy + power * 0.8);
      sinceWave = 0;
   }

   private void ease(GalaxySettings s, double dt) {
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
         colors[i] = colors[i] == null ? to[i].clone() : GalaxyColors.mix(colors[i], to[i], k);
      }
   }
}
