package com.fluffyaddons.features.waypoints;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.Ui;
import com.fluffyaddons.core.ui.WindowScreen;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.locale.Language;

/** What all the waypoint menus share: the right-click list, the line at the bottom that goes away, and the keys. */
abstract class Menu extends WindowScreen {
   static final int TEXT = FluffyScreen.TEXT;
   static final int DIM = FluffyScreen.TEXT_DIM;
   static final int LIGHT = FluffyScreen.ACCENT;
   static final long SHORT = 2500;

   final Waypoints feature = Waypoints.INSTANCE;
   final Library library = this.feature.library;
   final Prefs prefs = this.feature.prefs;

   private String said = "";
   private int saidColor;
   private long saidUntil;
   private String offer = "";
   private Runnable offered;

   Menu(String title, Screen parent, int w, int h) {
      super(title, parent, w, h);
   }

   void go(Screen to) {
      this.minecraft.gui.setScreen(to);
   }

   // ----- drawing -----

   /** The window follows the "Menu opacity" setting too. */
   @Override
   protected void drawFrame(GuiGraphicsExtractor g) {
      double opacity = this.prefs.all.menuOpacity;
      if (opacity >= 1) {
         super.drawFrame(g);
         return;
      }
      Draw.roundFill(g, this.x, this.y, this.w, this.h, Theme.radius() + 2, Theme.fade(Theme.bg(), (float)opacity));
      this.drawHead(g);
   }

   /** A name with its color codes; returns how wide it is. */
   static int styled(GuiGraphicsExtractor g, Font font, String name, int x, int y, int w, int color) {
      if (w <= 0) {
         return 0;
      }
      if (name.indexOf('&') < 0 && name.indexOf('§') < 0 && name.indexOf('<') < 0) {
         String shown = FluffyScreen.fit(font, name, w);
         Fonts.text(g, font, shown, x, y, color, false);
         return Fonts.width(font, shown);
      }
      var line = Language.getInstance().getVisualOrder(font.substrByWidth(Texts.styled(name), w));
      g.text(font, line, x, y, color, false);
      return font.width(line);
   }

   /** A square button with one of the waypoint icons. */
   void small(GuiGraphicsExtractor g, int x, int y, int size, Icon icon, String tip, boolean active, boolean on, Runnable run) {
      boolean over = active && this.over(x, y, size, size);
      Draw.roundFill(g, x, y, size, size, Math.min(Theme.radius(), size / 3), on ? Theme.accent() : over ? Theme.raised() : Theme.cardHover());
      icon.draw(g, x, y, size, size, on ? Theme.onAccent() : !active ? Theme.fade(DIM, 0.45F) : over ? TEXT : DIM);
      if (this.over(x, y, size, size)) {
         this.tip(tip);
      }
      if (active) {
         this.hit(x, y, size, size, run);
      }
   }

   void button(GuiGraphicsExtractor g, int x, int y, int w, String text, PixelIcons icon, boolean primary, boolean active, Runnable run) {
      if (active) {
         this.button(g, x, y, w, 19, text, icon, primary, run);
         return;
      }
      Draw.roundFill(g, x, y, w, 19, Math.min(Theme.radius(), 9), Theme.card());
      this.centerText(g, text, x, y + 6, w, Theme.fade(DIM, 0.6F));
   }

   // ----- a line that goes away by itself -----

   void say(String text, int color, long ms) {
      this.said = text;
      this.saidColor = color;
      this.saidUntil = System.currentTimeMillis() + ms;
      this.offered = null;
   }

   /** The same with a button beside it. */
   void say(String text, String button, Runnable run) {
      this.say(text, TEXT, 10000);
      this.offer = button;
      this.offered = run;
   }

   /** Call last in {@link #draw}, so it lies over the rest. */
   void drawSaid(GuiGraphicsExtractor g) {
      if (this.said.isEmpty() || System.currentTimeMillis() > this.saidUntil) {
         return;
      }
      int bw = this.offered == null ? 0 : Fonts.width(this.font, this.offer) + 16;
      String text = FluffyScreen.fit(this.font, this.said, this.w - 40 - bw);
      int bar = Fonts.width(this.font, text) + 20 + (bw > 0 ? bw + 4 : 0);
      int bx = this.x + (this.w - bar) / 2;
      int by = this.y + this.h - 30;
      g.nextStratum();
      this.block(bx, by, bar, 21);
      Theme.popup(g, bx, by, bar, 21);
      Fonts.text(g, this.font, text, bx + 10, by + 7, this.saidColor, false);
      if (bw > 0) {
         this.button(g, bx + bar - bw - 3, by + 3, bw, 15, this.offer, null, true, () -> {
            Runnable run = this.offered;
            this.saidUntil = 0;
            run.run();
         });
      }
   }

   // ----- the right-click list -----

   record Line(String label, String hint, Icon icon, boolean active, boolean bad, Runnable run) {
   }

   static final class Items extends ArrayList<Line> {
      Items add(String label, String hint, Icon icon, Runnable run) {
         return this.add(label, hint, icon, true, run);
      }

      Items add(String label, String hint, Icon icon, boolean active, Runnable run) {
         this.add(new Line(label, hint, icon, active, false, run));
         return this;
      }

      Items danger(String label, String hint, Runnable run) {
         this.add(new Line(label, hint, Icon.TRASH, true, true, run));
         return this;
      }
   }

   private static final int LINE = 18;

   void openActions(List<Line> items, int x, int y) {
      boolean icons = items.stream().anyMatch(i -> i.icon != null);
      int wide = 0;
      for (Line i : items) {
         wide = Math.max(wide, Fonts.width(this.font, i.label) + (i.hint.isEmpty() ? 0 : Fonts.width(this.font, i.hint) + 14));
      }
      int rows = Math.min(items.size(), Math.max(3, (this.height - 16) / LINE));
      Popup p = new Popup() {
         private int first;
         private int at = -1;
         private int lastY = -1;

         @Override
         protected void draw(WindowScreen s, GuiGraphicsExtractor g, int mx, int my) {
            if (my != this.lastY) {
               this.lastY = my;
               int k = Math.floorDiv(my - this.y - 3, LINE);
               this.at = Ui.in(mx, my, this.x, this.y, this.w, this.h) && k >= 0 && k < rows ? this.first + k : -1;
            }
            Theme.popup(g, this.x, this.y, this.w, this.h);
            for (int k = 0; k < rows; k++) {
               int i = this.first + k;
               Line item = items.get(i);
               int iy = this.y + 3 + k * LINE;
               boolean over = i == this.at && item.active;
               if (over) {
                  Draw.roundFill(g, this.x + 3, iy, this.w - 6, LINE, Math.min(Theme.radius(), 5), Theme.raised());
               }
               int color = !item.active ? Theme.fade(DIM, 0.5F) : item.bad ? Ui.BAD : TEXT;
               if (item.icon != null) {
                  item.icon.draw(g, this.x + 6, iy + 1, over && !item.bad ? LIGHT : item.bad || !item.active ? color : DIM);
               }
               Menu.this.text(g, item.label, this.x + (icons ? 27 : 9), iy + 5, color);
               Menu.this.rightText(g, item.hint, this.x + this.w - 9, iy + 5, DIM);
            }
         }

         @Override
         protected void click(double mx, double my) {
            int k = Math.floorDiv((int)my - this.y - 3, LINE);
            if (k >= 0 && k < rows) {
               this.pick(this.first + k);
            }
         }

         private void pick(int i) {
            if (i >= 0 && i < items.size() && items.get(i).active) {
               Menu.this.closePopup();
               items.get(i).run.run();
            }
         }

         @Override
         protected void scroll(double by) {
            this.first = Math.clamp(this.first - (int)Math.signum(by) * 2, 0, items.size() - rows);
         }

         /** So the keys come here. */
         @Override
         protected boolean typing() {
            return true;
         }

         @Override
         protected void key(KeyEvent e) {
            switch (e.key()) {
               case InputConstants.KEY_UP -> this.step(-1);
               case InputConstants.KEY_DOWN, InputConstants.KEY_TAB -> this.step(1);
               case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER, InputConstants.KEY_SPACE -> this.pick(this.at);
               case InputConstants.KEY_ESCAPE -> Menu.this.closePopup();
               default -> {
               }
            }
         }

         private void step(int by) {
            int i = this.at < 0 && by < 0 ? 0 : this.at;
            for (int n = 0; n < items.size(); n++) {
               i = Math.floorMod(i + by, items.size());
               if (items.get(i).active) {
                  this.at = i;
                  this.first = Math.clamp(this.first, Math.max(0, i - rows + 1), i);
                  return;
               }
            }
         }
      };
      this.putPopup(p, x, y, Math.max(120, wide + (icons ? 37 : 19)), rows * LINE + 6);
   }

   // ----- keys -----

   /** Before the buttons and text boxes get the key. */
   boolean key(KeyEvent e, boolean typing) {
      return false;
   }

   static boolean enter(KeyEvent e) {
      return e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER;
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      return this.popupOpen() ? super.keyPressed(e) : this.key(e, Keys.typing(this)) || super.keyPressed(e) || this.feature.putAway(this, e);
   }
}
