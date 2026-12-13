package com.fluffyaddons.core.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Small 2D drawing helpers for GUI overlays. */
public final class Gui2D {
   private Gui2D() {
   }

   public static void border(GuiGraphicsExtractor g, int x, int y, int w, int h, int argb) {
      g.fill(x, y, x + w, y + 1, argb);
      g.fill(x, y + h - 1, x + w, y + h, argb);
      g.fill(x, y + 1, x + 1, y + h - 1, argb);
      g.fill(x + w - 1, y + 1, x + w, y + h - 1, argb);
   }

   public static void line(GuiGraphicsExtractor g, float x1, float y1, float x2, float y2, int argb) {
      float dx = x2 - x1;
      float dy = y2 - y1;
      int len = Math.round((float)Math.sqrt(dx * dx + dy * dy));
      if (len <= 0) {
         return;
      }
      g.pose().pushMatrix();
      g.pose().translate(x1, y1);
      g.pose().rotate((float)Math.atan2(dy, dx));
      g.fill(0, 0, len, 1, argb);
      g.pose().popMatrix();
   }
}
