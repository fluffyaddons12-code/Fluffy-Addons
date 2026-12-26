package com.fluffyaddons.features.mogslayers;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.WindowScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Every rank with the aura it takes, yours marked. Opened from the Aura module's settings. */
final class RanksScreen extends WindowScreen {
   private static final int ROW = 21;
   private final String[] from = new String[Aura.FROM.length];
   private final Scroll scroll = new Scroll();
   private boolean opened;

   RanksScreen(Screen parent) {
      super("Aura Ranks", parent, 260, 300);
      for (int i = 0; i < this.from.length; i++) this.from[i] = "at " + Aura.number(Aura.FROM[i]) + " aura";
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      boolean on = Aura.on();
      long own = on ? Aura.own() : 0;
      int mine = on ? Aura.rank(own) : -1;
      int x = this.left(), w = this.right() - x, y = this.top();
      int foot = this.bottom() - 21, h = foot - 7 - y;
      if (!this.opened) {
         this.opened = true;
         this.scroll.show(Math.max(0, mine) * ROW + ROW * 3, 1);
      }
      int top = this.beginScroll(g, this.scroll, x, y, w, h);
      for (int i = 0; i < this.from.length; i++) {
         int ry = top + i * ROW;
         if (ry + ROW < y || ry > y + h) continue;
         if (i == mine) Draw.roundFill(g, x, ry, w, ROW - 2, Math.min(Theme.radius(), 6), Theme.raised());
         int color = 0xFF000000 | Aura.COLORS[i];
         PixelIcons.CAT.centered(g, x + 5, ry, 16, ROW - 2, color);
         String right = i == mine ? "Your rank" : this.from[i];
         int rw = Fonts.width(this.font, right);
         this.fit(g, Aura.TITLES[i], x + 28, ry + 6, w - 42 - rw, color);
         this.text(g, right, x + w - 8 - rw, ry + 6, i == mine ? FluffyScreen.TEXT : FluffyScreen.TEXT_DIM);
      }
      this.endScroll(g, this.scroll, this.from.length * ROW - 2);
      if (on) {
         Theme.bar(g, x, foot + 1, w, 4, Aura.toNext(own), Theme.accent());
         this.fit(g, Aura.progress(own), x, foot + 11, w, FluffyScreen.TEXT_DIM);
      } else {
         this.fit(g, "Aura is off", x, foot + 11, w, FluffyScreen.TEXT_DIM);
      }
   }
}
