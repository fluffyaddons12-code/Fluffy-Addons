package com.fluffyaddons.features.hidearmorbar;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;

/** Hides the vanilla armor bar, everywhere. The HUD mixin reads this; there is nothing else to run. */
public final class HideArmorBar extends Feature {
   public static final HideArmorBar INSTANCE = new HideArmorBar();

   private HideArmorBar() {
      super("hidearmorbar", "Hide Armor Bar", "Removes the armor icons above the hotbar", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "✖";
   }

   @Override
   public void init() {
   }
}
