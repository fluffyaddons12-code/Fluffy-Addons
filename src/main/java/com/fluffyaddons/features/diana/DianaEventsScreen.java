package com.fluffyaddons.features.diana;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyBaseScreen;
import com.fluffyaddons.core.ui.Fonts;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** The numbers of this and earlier Diana events, one at a time, in the look of the tracker HUDs. */
final class DianaEventsScreen extends FluffyBaseScreen {
   private final Screen parent;
   /** 0 is the running event. */
   private int index;
   private int shown = -1;
   private PanelHud.Panel profit;
   private PanelHud.Panel mobs;
   private int[] profitSize;
   private int[] mobsSize;

   private DianaEventsScreen(Screen parent) {
      super(Component.literal("Diana events"), parent);
      this.parent = parent;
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
      this.profit = DianaProfit.build(s, null, 14, null);
      this.mobs = DianaMobs.build(s, null);
      this.profitSize = DianaProfit.hud().still(null, this.profit);
      this.mobsSize = DianaMobs.hud().still(null, this.mobs);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
      super.extractRenderState(g, mx, my, delta);
      this.build();
      int total = this.profitSize[0] + 8 + this.mobsSize[0];
      int tall = Math.max(this.profitSize[1], this.mobsSize[1]);
      // Small windows get it smaller instead of cut off.
      float k = Math.min(1.0F, Math.min((this.width - 16.0F) / total, (this.height - 56.0F) / tall));
      int cx = this.width / 2;
      float top = Math.max(38.0F, (this.height - tall * k) / 2.0F);
      long term = this.index == 0 ? DianaStats.data().term : DianaStats.data().past.get(this.index - 1).term;
      String title = (this.index == 0 ? "§d§lThis event" : "§d§lEarlier event") + (term == 0L ? "" : "  §f" + DianaStats.termName(term));
      int ty = (int)top - 24;
      Fonts.text(g, this.font, title, cx - Fonts.width(this.font, title) / 2, ty, 0xFFFFFFFF, true);
      this.arrow(g, "◀", cx - 126, ty, this.index < count() - 1, mx, my);
      this.arrow(g, "▶", cx + 112, ty, this.index > 0, mx, my);
      g.pose().pushMatrix();
      g.pose().translate(cx - total * k / 2.0F, top);
      g.pose().scale(k, k);
      DianaProfit.hud().still(g, this.profit);
      g.pose().translate(this.profitSize[0] + 8, 0);
      DianaMobs.hud().still(g, this.mobs);
      g.pose().popMatrix();
      if (count() == 1) {
         String none = "§7Finished events are kept here from now on";
         Fonts.text(g, this.font, none, cx - Fonts.width(this.font, none) / 2, (int)(top + tall * k) + 8, 0xFFFFFFFF, true);
      }
   }

   private void arrow(GuiGraphicsExtractor g, String s, int x, int y, boolean on, int mx, int my) {
      boolean hover = on && over(x, y, mx, my);
      Draw.roundFill(g, x, y - 4, 14, 16, 3, hover ? 0x50FFFFFF : 0x24FFFFFF);
      Fonts.text(g, this.font, s, x + 7 - Fonts.width(this.font, s) / 2, y, on ? 0xFFFFFFFF : 0xFF5A5C68, true);
   }

   private static boolean over(int x, int y, double mx, double my) {
      return mx >= x && mx < x + 14 && my >= y - 4 && my < y + 12;
   }

   private void step(int d) {
      this.index = Math.max(0, Math.min(count() - 1, this.index + d));
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
      this.build();
      int tall = Math.max(this.profitSize[1], this.mobsSize[1]);
      int total = this.profitSize[0] + 8 + this.mobsSize[0];
      float k = Math.min(1.0F, Math.min((this.width - 16.0F) / total, (this.height - 56.0F) / tall));
      int ty = (int)Math.max(38.0F, (this.height - tall * k) / 2.0F) - 24;
      if (over(this.width / 2 - 126, ty, e.x(), e.y())) this.step(1);
      else if (over(this.width / 2 + 112, ty, e.x(), e.y())) this.step(-1);
      else return super.mouseClicked(e, twice);
      return true;
   }

   @Override
   public boolean mouseScrolled(double x, double y, double sx, double sy) {
      this.step(sy < 0.0 ? 1 : -1);
      return true;
   }

   @Override
   public void onClose() {
      Minecraft.getInstance().gui.setScreen(this.parent);
   }
}
