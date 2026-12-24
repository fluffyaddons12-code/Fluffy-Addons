package com.fluffyaddons.core.ui;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The pieces every window of the mod is put together from: the title bar, choice bars, side navigation, icon buttons
 * and scroll bars. Inside a window nothing has a border; tones set things apart, and the accent marks only what is on,
 * selected or the main button.
 */
public final class Ui {
   /** Height of a window's title bar. */
   public static final int HEAD = 36;
   /** Space between a window's edge and what's in it. */
   public static final int PAD = 12;
   /** Size of a window title (see {@link Fonts#title}). */
   public static final float H1 = 1.25F;
   /** Size of a heading inside a window. */
   public static final float H2 = 1.0F;
   /** Square buttons in a title bar. */
   public static final int ICON = 18;
   public static final int OK = 0xFF7FE6A6;
   public static final int WARN = 0xFFFFD479;
   public static final int BAD = 0xFFFF8FA3;
   public static final int GOLD = 0xFFFFC45A;

   private Ui() {
   }

   public static boolean in(double mx, double my, int x, int y, int w, int h) {
      return mx >= x && mx < x + w && my >= y && my < y + h;
   }

   /**
    * A window's title bar: the cat (or a back button), the title and a small line beside it.
    * Returns the x where the title part ends.
    */
   public static int head(GuiGraphicsExtractor g, Font f, int x, int y, String title, String sub, boolean back, int mx, int my) {
      int tx = x + PAD;
      if (back) {
         iconButton(g, tx, y + 9, ICON, PixelIcons.BACK, overBack(x, y, mx, my), true);
         tx += ICON + 8;
      } else {
         PixelIcons.CAT.draw(g, tx, y + 13, Theme.accent());
         tx += 20;
      }
      Fonts.title(g, f, title, tx, y + 13, H1, FluffyScreen.TEXT);
      tx += Fonts.titleWidth(f, title, H1);
      if (sub != null && !sub.isEmpty()) {
         Fonts.text(g, f, sub, tx + 8, y + 15, FluffyScreen.TEXT_DIM, false);
         tx += 8 + Fonts.width(f, sub);
      }
      return tx;
   }

   public static boolean overBack(int x, int y, double mx, double my) {
      return in(mx, my, x + PAD, y + 9, ICON, ICON);
   }

   /** Square button with an icon; filled ones have a quiet tone even without the mouse. */
   public static void iconButton(GuiGraphicsExtractor g, int x, int y, int size, PixelIcons icon, boolean hover, boolean filled) {
      if (filled || hover) {
         Draw.roundFill(g, x, y, size, size, Math.min(Theme.radius(), 5), hover ? Theme.raised() : Theme.cardHover());
      }
      icon.centered(g, x, y, size, size, hover ? FluffyScreen.TEXT : filled ? 0xFFD8D1E8 : FluffyScreen.TEXT_DIM);
   }

   /** A button with its text in the middle and an optional icon before it. */
   public static void button(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, String text, PixelIcons icon, boolean hover, boolean primary) {
      Theme.button(g, x, y, w, h, hover ? 1.0F : 0.0F, primary);
      int col = primary ? Theme.onAccent() : FluffyScreen.TEXT;
      int iw = icon == null ? 0 : icon.w + 5;
      String s = FluffyScreen.fit(f, text, w - 8 - iw);
      int tx = x + (w - Fonts.width(f, s) - iw) / 2;
      if (icon != null) {
         icon.centered(g, tx, y, icon.w, h, col);
      }
      Fonts.text(g, f, s, tx + iw, y + (h - 7) / 2, col, false);
   }

   /** Text box: a sunken field, with an accent outline while it's typed in. */
   public static void search(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focused) {
      FluffyScreen.field(g, x, y, w, h, focused);
      PixelIcons.SEARCH.centered(g, x + 6, y, 9, h, focused ? FluffyScreen.ACCENT : FluffyScreen.TEXT_DIM);
   }

   // ---- choice bar: a few options side by side, the picked one raised

   private static final int SEG_PAD = 7;

   public static int segWidth(Font f, String[] options) {
      int w = 2;
      for (String o : options) {
         w += Fonts.width(f, Draw.title(o)) + 2 * SEG_PAD;
      }
      return w;
   }

   /** Draws the bar, stretched to w. */
   public static void seg(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, String[] options, int selected, double mx, double my) {
      Draw.roundFill(g, x, y, w, h, Math.min(Theme.radius(), 5), Theme.sunken());
      int hover = segAt(f, x, y, w, h, options, mx, my);
      int extra = w - segWidth(f, options);
      int cx = x + 1;
      for (int i = 0; i < options.length; i++) {
         String s = Draw.title(options[i]);
         int tw = Fonts.width(f, s);
         int cw = extra < 0 ? tight(w, i, options.length) : tw + 2 * SEG_PAD + share(extra, i, options.length);
         if (tw > cw - 4) {
            s = FluffyScreen.fit(f, s, cw - 4);
            tw = Fonts.width(f, s);
         }
         if (i == selected) {
            Draw.roundFill(g, cx, y + 1, cw, h - 2, Math.min(Theme.radius(), 4), Theme.raised());
         }
         Fonts.text(g, f, s, cx + (cw - tw) / 2, y + (h - 7) / 2, i == selected || i == hover ? FluffyScreen.TEXT : FluffyScreen.TEXT_DIM, false);
         cx += cw;
      }
   }

   /** A choice's width when they don't all fit at their own: the same for each. */
   private static int tight(int w, int i, int n) {
      return (w - 2) * (i + 1) / n - (w - 2) * i / n;
   }

   private static int share(int extra, int i, int n) {
      return extra * (i + 1) / n - extra * i / n;
   }

   /** Option under the mouse, or -1. */
   public static int segAt(Font f, int x, int y, int w, int h, String[] options, double mx, double my) {
      if (!in(mx, my, x, y, w, h)) {
         return -1;
      }
      int extra = w - segWidth(f, options);
      int cx = x + 1;
      for (int i = 0; i < options.length; i++) {
         cx += extra < 0 ? tight(w, i, options.length) : Fonts.width(f, Draw.title(options[i])) + 2 * SEG_PAD + share(extra, i, options.length);
         if (mx < cx) {
            return i;
         }
      }
      return options.length - 1;
   }

   /** One entry of a side navigation or list. */
   public static void nav(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, String text, boolean selected, float hover) {
      if (selected) {
         Draw.roundFill(g, x, y, w, h, Math.min(Theme.radius(), 5), Theme.cardHover());
      } else if (hover > 0.01F) {
         Draw.roundFill(g, x, y, w, h, Math.min(Theme.radius(), 5), FluffyScreen.alpha(0x14E4DCFF, hover));
      }
      Fonts.text(g, f, FluffyScreen.fit(f, text, w - 12), x + 7, y + (h - 7) / 2, selected || hover > 0.5F ? FluffyScreen.TEXT : FluffyScreen.TEXT_DIM, false);
   }

   /** Small label on a tinted background. Returns its width. */
   public static int chip(GuiGraphicsExtractor g, Font f, int x, int y, String text, int color) {
      int w = Fonts.width(f, text) + 9;
      Draw.roundFill(g, x, y, w, 13, Math.min(Theme.radius(), 4), Theme.fade(color, 0.16F));
      Fonts.text(g, f, text, x + 5, y + 3, color, false);
      return w;
   }

   /** Thin scroll bar at the right of a list that shows h of content pixels; nothing when it all fits. */
   public static void scrollbar(GuiGraphicsExtractor g, int x, int y, int h, int content, double scroll) {
      if (content <= h || h <= 0) {
         return;
      }
      int th = Math.max(14, h * h / content);
      int ty = y + (int)Math.round((h - th) * Math.max(0.0, Math.min(1.0, scroll / (content - h))));
      Draw.roundFill(g, x, ty, 2, th, 1, Theme.raised());
   }

   /** Word-wraps text to a width, ending with "..." when it needs more than max lines. */
   public static List<String> wrap(Font f, String text, int width, int max) {
      List<String> out = new ArrayList<>();
      StringBuilder line = new StringBuilder();
      String[] words = text.split(" ");
      for (String word : words) {
         word = FluffyScreen.fit(f, word, width);
         String next = line.isEmpty() ? word : line + " " + word;
         if (line.isEmpty() || Fonts.width(f, next) <= width) {
            line.setLength(0);
            line.append(next);
            continue;
         }
         if (out.size() == max - 1) {
            String cut = line + " " + word;
            while (!cut.isEmpty() && Fonts.width(f, cut + "...") > width) {
               cut = cut.substring(0, cut.length() - 1);
            }
            out.add(cut.trim() + "...");
            return out;
         }
         out.add(line.toString());
         line.setLength(0);
         line.append(word);
      }
      if (!line.isEmpty()) {
         out.add(line.toString());
      }
      return out;
   }
}
