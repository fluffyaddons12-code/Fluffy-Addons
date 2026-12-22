package com.fluffyaddons.core.util;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.slf4j.LoggerFactory;

/**
 * Draws over a finished screen but below its tooltip, so an item's lore is never covered. Use this instead of Fabric's
 * ScreenEvents.afterExtract, which runs once the tooltip is already drawn. Fed by mixin/core/ScreenReplaceMixin.
 */
public final class ScreenLayer {
   public interface Layer {
      void draw(Screen screen, GuiGraphicsExtractor g, int mouseX, int mouseY);
   }

   public static final List<Layer> LAYERS = new ArrayList<>();

   private ScreenLayer() {
   }

   public static void draw(Screen screen, GuiGraphicsExtractor g, int mx, int my) {
      g.nextStratum(); // above the slots' items
      for (Layer l : LAYERS) {
         try {
            l.draw(screen, g, mx, my);
         } catch (Throwable t) {
            LoggerFactory.getLogger("fluffyaddons").error("Screen layer failed", t);
         }
      }
   }
}
