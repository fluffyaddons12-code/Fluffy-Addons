package com.fluffyaddons.features.middleclick;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;

/** Middle Click GUIs: every left/right click on a menu slot is sent as a middle click. */
public final class MiddleClick extends Feature {
   public static final MiddleClick INSTANCE = new MiddleClick();

   private MiddleClick() {
      super("middleclick", "Middle Click GUIs", "Turns every left or right click in menus into a middle click (your own inventory is left alone)", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "◉";
   }

   @Override
   public void init() {
   }

   @Override
   public int iconColor() {
      return 0xFF55FFFF;
   }
}
