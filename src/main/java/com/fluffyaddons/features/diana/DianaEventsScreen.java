package com.fluffyaddons.features.diana;

import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.WindowScreen;
import com.fluffyaddons.core.util.Skyblock;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** The numbers of this and earlier Diana events, one at a time: profit on the left, mobs on the right. */
final class DianaEventsScreen extends WindowScreen {
   private static final int ROW = 14;
   /** 0 is the running event. */
   private int index;
   private int shown = -1;
   private PanelHud.Panel profit;
   private PanelHud.Panel mobs;
   private final Scroll left = new Scroll();
   private final Scroll right = new Scroll();

   private DianaEventsScreen(Screen parent) {
      super("Diana Events", parent, 460, 300);
   }

   static void open(Screen parent) {
      Minecraft.getInstance().gui.setScreen(new DianaEventsScreen(parent));
   }

   private static int count() {
      return DianaStats.data().past.size() + 1;
   }

   /** Built once per event, not every frame. */
   private void build() {
      if (this.shown == this.index) return;
      this.shown = this.index;
      List<DianaStats.Past> past = DianaStats.data().past;
      DianaStats.Stats s = this.index == 0 ? DianaStats.data().stats[1] : past.get(this.index - 1).stats;
      this.profit = DianaProfit.build(s, null, 60, null);
      this.mobs = DianaMobs.build(s, null);
      this.left.top();
      this.right.top();
   }

   private void step(int d) {
      this.index = Math.max(0, Math.min(count() - 1, this.index + d));
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      this.build();
      long term = this.index == 0 ? DianaStats.data().term : DianaStats.data().past.get(this.index - 1).term;
      String title = term == 0L ? this.index == 0 ? "This event" : "Earlier event" : Skyblock.strip(DianaStats.termName(term)) + (this.index == 0 ? ", now" : "");
      int mid = Fonts.width(this.font, title);
      int hx = this.right();
      this.icon(g, hx - 19, this.y + 9, 19, PixelIcons.NEXT, "Newer event", this.index > 0, () -> this.step(-1));
      this.text(g, title, hx - 27 - mid, this.y + 15, FluffyScreen.TEXT);
      this.icon(g, hx - 54 - mid, this.y + 9, 19, PixelIcons.LEFT, "Earlier event", this.index < count() - 1, () -> this.step(1));
      int x = this.left(), y = this.top(), w = this.right() - x, h = this.bottom() - y;
      if (count() == 1) {
         h -= 14;
         this.fit(g, "Finished events are kept here from now on", x, this.bottom() - 7, w, FluffyScreen.TEXT_MUTED);
      }
      int half = (w - 10) * 11 / 20;
      this.panel(g, this.profit, this.left, "Profit", x, y, half, h);
      this.panel(g, this.mobs, this.right, "Mobs", x + half + 10, y, w - 10 - half, h);
   }

   private void panel(GuiGraphicsExtractor g, PanelHud.Panel p, Scroll scroll, String title, int x, int y, int w, int h) {
      this.card(g, x, y, w, h);
      this.label(g, title, x + 10, y + 9);
      int in = x + 10, iw = w - 20, sy = y + 23, sh = h - 29;
      int top = this.beginScroll(g, scroll, in, sy, iw, sh);
      int ry = top;
      for (Object[] r : p.rows) {
         if (ry + ROW > sy && ry < sy + sh) {
            int right = in + iw;
            if (r[2] != null) {
               String extra = (String)r[2];
               int ew = Fonts.width(this.font, extra);
               this.text(g, extra, right - ew, ry + 3, FluffyScreen.TEXT_DIM);
               right -= ew + 6;
            }
            if (r[1] != null) {
               String value = (String)r[1];
               int vw = Fonts.width(this.font, value);
               this.text(g, value, right - vw, ry + 3, (int)r[3]);
               right -= vw + 6;
            }
            this.fit(g, (String)r[0], in, ry + 3, right - in, r[1] == null ? (int)r[3] : FluffyScreen.TEXT_DIM);
         }
         ry += ROW;
      }
      this.endScroll(g, scroll, ry - top);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      // Over the title bar it goes through the events.
      if (my < this.top()) {
         this.step(sy < 0.0 ? 1 : -1);
         return true;
      }
      return super.mouseScrolled(mx, my, sx, sy);
   }
}
