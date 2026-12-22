package com.fluffyaddons.core.hud;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Something on screen that Edit GUI can move and scale. Register it with {@link HudLayout#register}. */
public interface Movable {
   String name();

   /** Top-left on screen (GUI-scaled pixels) for the given screen size. */
   int x(int screenW, int screenH);

   int y(int screenW, int screenH);

   float scale();

   /** Size before scaling. */
   int baseWidth();

   int baseHeight();

   /** Moves/scales so the element's top-left ends up at (x, y). */
   void set(int x, int y, float scale, int screenW, int screenH);

   /** Draws a sample of the element at (0,0) in its own unscaled coordinates. */
   void drawPreview(GuiGraphicsExtractor g);

   void reset();

   void save();

   /** A message that only shows for a moment: it may lie over other HUDs. */
   default boolean popup() {
      return false;
   }

   /** Hidden elements (module off, HUD toggled off) are left out of Edit GUI. */
   default boolean visible() {
      return true;
   }
}
