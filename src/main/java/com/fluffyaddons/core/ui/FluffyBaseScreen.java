package com.fluffyaddons.core.ui;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Base for every Fluffy-Addons screen. */
public abstract class FluffyBaseScreen extends Screen {
   private final Screen opener;

   protected FluffyBaseScreen(Component title, Screen opener) {
      super(title);
      this.opener = opener;
   }

   @Override
   public void added() {
      super.added();
      // New random look when the menu is opened fresh, not when moving between Fluffy screens.
      if (!(this.opener instanceof FluffyBaseScreen)) {
         AnimatedBackground.reroll();
      }
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }
}
