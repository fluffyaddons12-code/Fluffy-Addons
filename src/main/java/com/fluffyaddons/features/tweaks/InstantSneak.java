package com.fluffyaddons.features.tweaks;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;

/** Instant Sneak: no camera easing between standing, sneaking and swimming. Only what you see changes. */
public final class InstantSneak extends Feature {
   public static final InstantSneak INSTANCE = new InstantSneak();

   private InstantSneak() {
      super("instantsneak", "Instant Sneak", "Moves the camera down and up instantly when you sneak, without the smooth animation", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "⇩";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAA00;
   }

   @Override
   public void init() {
   }
}
