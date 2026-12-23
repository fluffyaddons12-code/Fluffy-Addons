package com.fluffyaddons.features.waypoints;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;

/** Adds a temporary waypoint where you stand. */
final class TempScreen extends Menu {
   private static final String[] MODES = {"Timed", "Until reached", "Until leaving"};
   private int mode;
   private String seconds;
   private EditBox box;
   private Knob add;

   TempScreen(Screen parent) {
      super("Add Temporary Waypoint", parent);
      this.mode = Math.clamp(this.prefs.all.tempDefaultMode, 1, 3);
      this.seconds = String.valueOf(this.prefs.all.tempDefaultDurationSec);
   }

   @Override
   protected void init() {
      this.dialog(280, 168);
      int x = this.px + EDGE;
      this.add(new Knob(x, this.py + 32, this.pw - EDGE * 2, "Expires: " + MODES[this.mode - 1], () -> {
         this.mode = this.mode % 3 + 1;
         this.rebuildWidgets();
      }));
      this.box = this.field(x, this.py + 60, this.pw - EDGE * 2, this.seconds, "Duration (sec)", 5);
      this.box.setResponder(s -> {
         this.seconds = s;
         this.check();
      });
      this.box.visible = this.box.active = this.mode == 1;
      int right = this.px + this.pw - EDGE;
      int y = this.py + this.ph - BUTTON - EDGE;
      this.add(new Knob(right - 148, y, 70, "Cancel", this::onClose));
      this.add = this.add(new Knob(right - 70, y, 70, "Add", this::confirm));
      this.check();
   }

   private int seconds() {
      try {
         int n = Integer.parseInt(this.seconds.strip());
         return n >= 1 && n <= 86400 ? n : -1;
      } catch (NumberFormatException e) {
         return -1;
      }
   }

   private void check() {
      this.box.setTextColor(this.seconds() > 0 ? TEXT : RED);
      this.add.active = this.mode != 1 || this.seconds() > 0;
   }

   private void confirm() {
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
   void paint(GuiGraphicsExtractor g, int mx, int my) {
      g.text(this.font, this.title, this.px + EDGE, this.py + EDGE, TEXT, false);
      if (this.mode != 1) {
         g.text(this.font, "No duration needed for " + MODES[this.mode - 1], this.px + EDGE, this.py + 66, DIM, false);
      }
   }
}
