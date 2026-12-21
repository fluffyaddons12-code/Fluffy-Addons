package com.fluffyaddons.core.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Tells the widget mixins whether the open screen is one of ours. */
public final class WidgetLook {
   private static Class<?> last;
   private static boolean ours;

   private WidgetLook() {
   }

   public static boolean ours() {
      Screen s = Minecraft.getInstance().gui.screen();
      if (s == null) return false;
      // One name check per screen type, then a plain compare per widget.
      if (s.getClass() != last) {
         last = s.getClass();
         ours = last.getName().startsWith("com.fluffyaddons.");
      }
      return ours;
   }
}
