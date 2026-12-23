package com.fluffyaddons.features.waypoints;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The list of actions a right click opens. */
final class Popup {
   private static final int ROW = 22;

   record Item(Component label, String hint, Icon icon, boolean active, int color, Runnable run) {
   }

   static final class Items extends ArrayList<Item> {
      Items add(String label, String hint, Icon icon, Runnable run) {
         return this.add(label, hint, icon, true, run);
      }

      Items add(String label, String hint, Icon icon, boolean active, Runnable run) {
         this.add(new Item(Component.literal(label), hint, icon, active, Menu.TEXT, run));
         return this;
      }

      Items danger(String label, String hint, Runnable run) {
         this.add(new Item(Component.literal(label), hint, Icon.TRASH, true, Menu.RED, run));
         return this;
      }
   }

   private List<Item> items = List.of();
   private final Scroll scroll = new Scroll();
   private int x;
   private int y;
   private int w;
   private int h;
   private int cursor = -1;
   private int lastX;
   private int lastY;

   boolean isOpen() {
      return !this.items.isEmpty();
   }

   void close() {
      this.items = List.of();
   }

   private static boolean icons(List<Item> items) {
      return items.stream().anyMatch(i -> i.icon != null);
   }

   static int width(Font font, List<Item> items) {
      int widest = 0;
      for (Item i : items) {
         widest = Math.max(widest, font.width(i.label) + (i.hint.isEmpty() ? 0 : font.width(i.hint) + 12));
      }
      return Math.clamp(widest + 16 + (icons(items) ? 20 : 0), 130, 250);
   }

   /** Kept inside the area given by the last four numbers. */
   void open(Font font, List<Item> items, int x, int y, int least, int left, int top, int right, int bottom) {
      this.items = List.copyOf(items);
      this.w = Math.max(least, width(font, items));
      this.h = Math.min(items.size() * ROW + 2, bottom - top);
      this.x = Math.max(left, Math.min(x, right - this.w));
      this.y = Math.max(top, Math.min(y, bottom - this.h));
      this.cursor = -1;
      this.scroll.at = 0;
      this.scroll.size(this.h - 2, items.size() * ROW);
      this.lastX = this.lastY = -1;
   }

   private int at(double mx, double my) {
      return mx < this.x || mx >= this.x + this.w || my < this.y + 1 || my >= this.y + this.h - 1 ? -1 : (int)(my - this.y - 1 + this.scroll.at) / ROW;
   }

   void draw(GuiGraphicsExtractor g, Font font, int mx, int my) {
      if (mx != this.lastX || my != this.lastY) {
         this.lastX = mx;
         this.lastY = my;
         this.cursor = this.at(mx, my);
      }
      Menu.box(g, this.x, this.y, this.w, this.h);
      g.enableScissor(this.x + 1, this.y + 1, this.x + this.w - 1, this.y + this.h - 1);
      int gap = icons(this.items) ? 20 : 0;
      for (int i = 0; i < this.items.size(); i++) {
         Item item = this.items.get(i);
         int top = this.y + 1 + i * ROW - this.scroll.at;
         boolean hot = i == this.cursor && item.active;
         if (hot) {
            g.fill(this.x + 1, top, this.x + this.w - 1, top + ROW, Menu.SELECTED);
            if (this.at(mx, my) == i) {
               g.requestCursor(CursorTypes.POINTING_HAND);
            }
         }
         int color = item.active ? item.color : Menu.MUTED;
         if (item.icon != null) {
            item.icon.draw(g, this.x + 5, top + 3, hot && item.color == Menu.TEXT ? Menu.accent() : color);
         }
         int hint = font.width(item.hint);
         Menu.clip(g, font, item.label, this.x + 8 + gap, top + 7, this.w - 16 - gap - (hint > 0 ? hint + 8 : 0), color);
         g.text(font, item.hint, this.x + this.w - 8 - hint, top + 7, Menu.MUTED, false);
      }
      g.disableScissor();
      this.scroll.draw(g, this.x + this.w - 1, this.y + 1, mx, my);
   }

   void click(double mx, double my) {
      if (this.scroll.press(mx, my)) {
         return;
      }
      int i = this.at(mx, my);
      if (i < 0) {
         this.close();
      } else {
         this.run(i);
      }
   }

   private void run(int i) {
      if (i >= 0 && i < this.items.size() && this.items.get(i).active) {
         Runnable run = this.items.get(i).run;
         this.close();
         Menu.click();
         run.run();
      }
   }

   void wheel(double by) {
      this.scroll.wheel(by, ROW);
   }

   boolean drag(double my) {
      return this.scroll.drag(my);
   }

   void release() {
      this.scroll.release();
   }

   void key(int key) {
      switch (key) {
         case InputConstants.KEY_UP -> this.step(-1, this.cursor < 0 ? this.items.size() : this.cursor);
         case InputConstants.KEY_DOWN, InputConstants.KEY_TAB -> this.step(1, this.cursor);
         case InputConstants.KEY_HOME -> this.step(1, -1);
         case InputConstants.KEY_END -> this.step(-1, this.items.size());
         case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER, InputConstants.KEY_SPACE -> this.run(this.cursor);
         case InputConstants.KEY_ESCAPE -> this.close();
         default -> {
         }
      }
   }

   private void step(int by, int from) {
      for (int n = 0, i = from; n < this.items.size(); n++) {
         i = Math.floorMod(i + by, this.items.size());
         if (this.items.get(i).active) {
            this.cursor = i;
            this.scroll.show(i * ROW, i * ROW + ROW);
            return;
         }
      }
   }
}
