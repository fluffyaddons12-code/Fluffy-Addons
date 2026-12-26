package com.fluffyaddons.features.tweaks;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;

/** No Block Break Particles: no bits fly off a block while you mine it or when it breaks. */
public final class NoBreakParticles extends Feature {
   public static final NoBreakParticles INSTANCE = new NoBreakParticles();

   private NoBreakParticles() {
      super("nobreakparticles", "No Block Break Particles", "No bits fly off blocks while you mine them or when they break", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "▒";
   }

   @Override
   public int iconColor() {
      return 0xFFC8A070;
   }

   @Override
   public void init() {
   }
}
