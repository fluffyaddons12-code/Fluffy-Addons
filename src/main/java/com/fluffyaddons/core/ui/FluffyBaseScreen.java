package com.fluffyaddons.core.ui;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Base for every Fluffy Addons screen: keeps the shared animated background running while one is open. */
public abstract class FluffyBaseScreen extends Screen {
   private final Screen opener;
   private boolean bgAcquired;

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
      // The galaxy renders on a CPU thread; only run it when the Galaxy background is chosen.
      if (!this.bgAcquired && Theme.get().background == Theme.GALAXY) {
         this.bgAcquired = true;
         AnimatedBackground.acquire();
      }
   }

   @Override
   public void removed() {
      if (this.bgAcquired) {
         this.bgAcquired = false;
         AnimatedBackground.release();
      }
      super.removed();
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }
}
