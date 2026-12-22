package com.fluffyaddons.features.foraging;

import net.minecraft.world.entity.Entity;

/** Glow colours of the foraging and hunting modules, for the glow mixin. */
public final class ForestGlow {
   private ForestGlow() {
   }

   /** RGB glow colour, or -1. Called for every entity. */
   public static int glowColor(Entity e) {
      return Forest.glowColor(e);
   }
}
