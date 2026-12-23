package com.fluffyaddons.features.waypoints;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** How far a list is scrolled, with its bar. */
final class Scroll {
   private static final int LEAST_THUMB = 12;
   private static final int GRAB = 8;

   int at;
   private int view;
   private int content;
   private int barX;
   private int barY;
   private boolean dragging;
   private int grabbed;

   void size(int view, int content) {
      this.view = Math.max(0, view);
      this.content = content;
      this.to(this.at);
   }

   void to(int at) {
      this.at = Math.clamp(at, 0, Math.max(0, this.content - this.view));
   }

   void wheel(double by, int step) {
      this.to((int)Math.round(this.at - by * step));
   }

   void show(int top, int bottom) {
      if (top < this.at) {
         this.to(top);
      } else if (bottom > this.at + this.view) {
         this.to(bottom - this.view);
      }
   }

   boolean needed() {
      return this.content > this.view && this.view > 0;
   }

   private int thumb() {
      return Math.clamp((long)this.view * this.view / Math.max(1, this.content), Math.min(LEAST_THUMB, this.view), this.view);
   }

   private int thumbY() {
      return this.barY + (int)((long)(this.view - this.thumb()) * this.at / Math.max(1, this.content - this.view));
   }

   /** @param right the right edge of the bar */
   void draw(GuiGraphicsExtractor g, int right, int top, int mx, int my) {
      this.barX = right - 3;
      this.barY = top;
      if (this.needed()) {
         g.fill(right - 3, top, right, top + this.view, Menu.BORDER);
         g.fill(right - 3, this.thumbY(), right, this.thumbY() + this.thumb(), this.dragging || this.over(mx, my) ? Menu.DIM : Menu.MUTED);
      }
   }

   private boolean over(double mx, double my) {
      return this.needed() && mx >= this.barX + 3 - GRAB && mx < this.barX + 5 && my >= this.barY && my < this.barY + this.view;
   }

   boolean press(double mx, double my) {
      if (!this.over(mx, my)) {
         return false;
      }
      int y = this.thumbY();
      this.grabbed = my >= y && my < y + this.thumb() ? (int)my - y : this.thumb() / 2;
      this.dragging = true;
      this.drag(my);
      return true;
   }

   boolean drag(double my) {
      if (this.dragging) {
         this.to((int)Math.round((my - this.grabbed - this.barY) * (this.content - this.view) / Math.max(1, this.view - this.thumb())));
      }
      return this.dragging;
   }

   boolean release() {
      boolean was = this.dragging;
      this.dragging = false;
      return was;
   }
}
