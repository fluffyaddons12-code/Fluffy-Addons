package com.fluffyaddons.core.ui;

import net.minecraft.client.Minecraft;

/** Decides when item icons get twice the detail. Each item is still drawn only once, so it costs a little video memory, not time. */
public final class SharpItems {
   /** A screen whose items should be sharp. */
   public interface Wanted {
   }

   private static boolean active;

   private SharpItems() {
   }

   /** Asked once per frame, before the items are drawn. Very large GUI scales already have enough detail. */
   public static boolean on(int guiScale) {
      active = guiScale <= 4 && Minecraft.getInstance().gui.screen() instanceof Wanted;
      return active;
   }

   public static boolean active() {
      return active;
   }
}
