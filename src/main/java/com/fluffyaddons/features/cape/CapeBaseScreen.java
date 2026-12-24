package com.fluffyaddons.features.cape;

import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import java.util.function.Supplier;
import net.minecraft.client.gui.screens.Screen;

/** Shared bits of the cape screens. */
abstract class CapeBaseScreen extends FluffyScreen {
   protected CapeBaseScreen(String title, Screen parent) {
      super(title, parent);
   }

   /** Row that runs something when clicked. */
   protected class Action extends Row {
      private final Supplier<String> value;
      private final Runnable run;

      Action(String label, Supplier<String> value, Runnable run) {
         super(label);
         this.value = value;
         this.run = run;
      }

      @Override
      protected String value() {
         // Keep the value clear of the label on the left.
         String v = this.value.get();
         int room = this.w - 24 - Fonts.width(CapeBaseScreen.this.font, this.title());
         while (v.length() > 1 && Fonts.width(CapeBaseScreen.this.font, v) > room) {
            v = v.substring(0, v.length() - 2) + "…";
         }
         return v;
      }

      @Override
      protected void click(double mx, double my) {
         this.run.run();
      }
   }
}
