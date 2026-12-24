package com.fluffyaddons.features.waypoints;

import com.fluffyaddons.core.ui.Ui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;

/** Adds a temporary point where you stand. */
final class TempScreen extends Menu {
   private static final String[] MODES = {"For a time", "Until I arrive", "Until I leave"};
   private int mode;
   private String seconds;
   private EditBox box;

   TempScreen(Screen parent) {
      super("Temporary point", parent, 236, 138);
      this.mode = Math.clamp(this.prefs.all.tempDefaultMode, 1, 3);
      this.seconds = String.valueOf(this.prefs.all.tempDefaultDurationSec);
   }

   @Override
   protected void init() {
      super.init();
      this.box = this.box("Seconds", this.seconds, 5, s -> this.seconds = s);
   }

   private int seconds() {
      try {
         int n = Integer.parseInt(this.seconds.strip());
         return n >= 1 && n <= 86400 ? n : -1;
      } catch (NumberFormatException e) {
         return -1;
      }
   }

   private void confirm() {
      if (this.mode == 1 && this.seconds() < 0) {
         return;
      }
      if (this.minecraft.player != null) {
         Look l = this.prefs.all;
         l.tempDefaultMode = this.mode;
         if (this.mode == 1) {
            l.tempDefaultDurationSec = this.seconds();
         }
         this.prefs.save();
         BlockPos at = Waypoints.under(this.minecraft);
         this.feature.addTemporary(at.getX(), at.getY(), at.getZ(), "", "");
      }
      this.onClose();
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      int x = this.left();
      int w = this.right() - x;
      int y = this.top();
      this.text(g, "Keep it", x, y, DIM);
      this.seg(g, x, y + 11, w, 19, MODES, this.mode - 1, i -> this.mode = i + 1);
      y += 37;
      boolean fine = this.mode != 1 || this.seconds() > 0;
      if (this.mode == 1) {
         this.field(g, this.box, x, y, 70, 18);
         this.fit(g, fine ? "seconds" : "Between 1 and 86400 seconds", x + 77, y + 6, w - 77, fine ? DIM : Ui.BAD);
      } else {
         this.fit(g, this.mode == 2 ? "It goes away when you get there." : "It goes away when you change islands.", x, y + 6, w, DIM);
      }
      int half = (w - 6) / 2;
      int by = this.bottom() - 19;
      this.button(g, x, by, half, 19, "Cancel", null, false, this::onClose);
      this.button(g, x + w - half, by, half, "Add", null, true, fine, this::confirm);
   }

   @Override
   boolean key(KeyEvent e, boolean typing) {
      if (enter(e)) {
         this.confirm();
         return true;
      }
      return false;
   }
}
