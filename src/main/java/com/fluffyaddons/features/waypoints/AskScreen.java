package com.fluffyaddons.features.waypoints;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** "Are you sure?" */
final class AskScreen extends Menu {
   private final String text;
   private final String yes;
   private final Runnable run;
   private List<FormattedCharSequence> lines = List.of();

   AskScreen(Screen parent, String title, String text, String yes, Runnable run) {
      super(title, parent);
      this.text = text;
      this.yes = yes;
      this.run = run;
   }

   @Override
   protected void init() {
      this.dialog(300, 0);
      int w = this.pw - EDGE * 2;
      this.lines = this.font.split(Component.literal(this.text), w);
      this.dialog(300, EDGE * 2 + 10 + EDGE + this.lines.size() * 10 + EDGE + BUTTON);
      int y = this.py + this.ph - EDGE - BUTTON;
      int half = (w - GAP) / 2;
      this.setInitialFocus(this.add(new Knob(this.px + EDGE, y, half, "Cancel", this::onClose)));
      this.add(new Knob(this.px + EDGE + w - half, y, half, this.yes, () -> {
         this.onClose();
         this.run.run();
      }).icon(Icon.TRASH).ink(RED));
   }

   @Override
   void paint(GuiGraphicsExtractor g, int mx, int my) {
      g.fill(this.px, this.py, this.px + this.pw, this.py + 2, RED);
      this.clip(g, this.title.getString(), this.px + EDGE, this.py + EDGE, this.pw - EDGE * 2, TEXT);
      int y = this.py + EDGE + 10 + EDGE;
      for (FormattedCharSequence line : this.lines) {
         g.text(this.font, line, this.px + EDGE, y, DIM, false);
         y += 10;
      }
   }
}
