package com.fluffyaddons.features.profileviewer;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.Ui;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** The profile viewer's building blocks: text in the menu's calm colors, cards, bars, stat tiles and "name ... value" lines. */
final class PvDraw {
   /** Space between two cards. */
   static final int GAP = 6;
   /** Space between a card's edge and what's in it. */
   static final int PAD = 8;
   /** Height of a card's title line; its content starts below. */
   static final int HEAD = 25;
   static final int LINE = 13;
   private static final int GOLD = Ui.GOLD;

   private record Text(Component text, int width) {
   }

   /** Finished lines by what they say, so nothing is measured or split twice. */
   private static final Map<String, Text> TEXTS = new HashMap<>();
   private static int textsFont = -1;

   GuiGraphicsExtractor g;
   Font font;
   int mx, my;
   /** Where the page being drawn ends, so it can't be scrolled out of sight. */
   int bottom;
   /** The part of the page in view. */
   int top, foot;

   void begin(GuiGraphicsExtractor g, Font font, int mx, int my, int top, int foot) {
      this.g = g;
      this.font = font;
      this.mx = mx;
      this.my = my;
      this.top = top;
      this.foot = foot;
      this.bottom = 0;
      if (textsFont != Fonts.active() || TEXTS.size() > 4096) {
         textsFont = Fonts.active();
         TEXTS.clear();
      }
   }

   /** Minecraft's color codes in softer shades that belong to the menu. */
   static int color(char code) {
      return switch (code) {
         case '0', '8' -> FluffyScreen.TEXT_MUTED;
         case '7' -> FluffyScreen.TEXT_DIM;
         case '1', '9' -> 0xFF8098F5;
         case '2' -> 0xFF5FBF78;
         case 'a' -> 0xFF86DD98;
         case '3' -> 0xFF5DB9C9;
         case 'b' -> 0xFF86D8EA;
         case '4' -> 0xFFD96565;
         case 'c' -> 0xFFF28585;
         case '5' -> 0xFFBE8AF2;
         case 'd' -> 0xFFEBA0E6;
         case '6' -> GOLD;
         case 'e' -> 0xFFF3DE93;
         default -> FluffyScreen.TEXT;
      };
   }

   private Text parse(String s) {
      Text t = TEXTS.get(s);
      if (t != null) {
         return t;
      }
      MutableComponent out = Component.empty();
      Style style = Style.EMPTY.withColor(FluffyScreen.TEXT & 0xFFFFFF);
      int from = 0;
      for (int i = 0; i <= s.length(); i++) {
         boolean code = i + 1 < s.length() && s.charAt(i) == '§';
         if (i < s.length() && !code) {
            continue;
         }
         if (i > from) {
            out.append(Component.empty().append(Fonts.of(s.substring(from, i))).withStyle(style));
         }
         if (code) {
            char c = Character.toLowerCase(s.charAt(++i));
            ChatFormatting f = ChatFormatting.getByCode(c);
            style = f != null && "klmno".indexOf(c) >= 0 ? style.applyFormat(f) : Style.EMPTY.withColor(color(c) & 0xFFFFFF);
            from = i + 1;
         }
      }
      t = new Text(out, this.font.width(out));
      TEXTS.put(s, t);
      return t;
   }

   int width(String s) {
      return this.parse(s).width();
   }

   boolean over(int x, int y, int w, int h) {
      return this.mx >= x && this.mx < x + w && this.my >= y && this.my < y + h;
   }

   /** Over this part of the page, and not on a bit that is scrolled out of view. */
   boolean overPage(int x, int y, int w, int h) {
      return this.my >= this.top && this.my < this.foot && this.over(x, y, w, h);
   }

   boolean hidden(int y, int h) {
      return y > this.foot || y + h < this.top;
   }

   void text(String s, int x, int y) {
      if (!this.hidden(y, 9)) {
         this.g.text(this.font, this.parse(s).text(), x, y, 0xFFFFFFFF, false);
      }
   }

   /** Text that ends with "..." when it's longer than maxW; the mouse then shows all of it. */
   void fit(String s, int x, int y, int maxW) {
      if (this.hidden(y, 9) || maxW <= 0) {
         return;
      }
      if (this.width(s) <= maxW) {
         this.text(s, x, y);
         return;
      }
      String key = maxW + "\n" + s;
      Text t = TEXTS.get(key);
      if (t == null) {
         int n = s.length();
         do {
            n--;
            if (n > 0 && s.charAt(n - 1) == '§') {
               n--;
            }
            t = this.parse(s.substring(0, Math.max(0, n)).stripTrailing() + "...");
         } while (n > 0 && t.width() > maxW);
         TEXTS.put(key, t);
      }
      this.g.text(this.font, t.text(), x, y, 0xFFFFFFFF, false);
      if (this.overPage(x, y - 2, maxW, 12)) {
         this.tip(s);
      }
   }

   void right(String s, int xEnd, int y) {
      this.text(s, xEnd - this.width(s), y);
   }

   void centered(String s, int x, int y, int w) {
      this.fit(s, x + Math.max(0, (w - this.width(s)) / 2), y, w);
   }

   private static final float BIG = 1.9F;

   /** The color a text starts with. */
   private static int colorOf(String s) {
      return s.length() > 1 && s.charAt(0) == '§' ? color(Character.toLowerCase(s.charAt(1))) : FluffyScreen.TEXT;
   }

   private static String plain(String s) {
      return s.indexOf('§') < 0 ? s : s.replaceAll("§.", "");
   }

   /** A line in the title font, in one color. */
   void title(String s, int x, int y, float size) {
      if (!this.hidden(y, 16)) {
         Fonts.title(this.g, this.font, plain(s), x, y, size, colorOf(s));
      }
   }

   /** A large figure; returns its width. */
   int big(String s, int x, int y) {
      this.title(s, x, y, BIG);
      return this.bigWidth(s);
   }

   int bigWidth(String s) {
      return Fonts.titleWidth(this.font, plain(s), BIG);
   }

   void tip(String... lines) {
      List<FormattedCharSequence> l = new java.util.ArrayList<>();
      for (String s : lines) {
         l.add(this.parse(s).text().getVisualOrderText());
      }
      this.g.setTooltipForNextFrame(this.font, l, this.mx, this.my);
   }

   static int radius(int max) {
      return Math.min(Theme.radius(), max);
   }

   void card(int x, int y, int w, int h) {
      this.card(x, y, w, h, false);
   }

   void card(int x, int y, int w, int h, boolean lit) {
      this.bottom = Math.max(this.bottom, y + h);
      if (this.hidden(y, h)) {
         return;
      }
      int r = radius(6);
      Draw.roundFill(this.g, x, y, w, h, r, lit ? Theme.cardHover() : Theme.card());
   }

   /** A card with its name on the left. Anything after " §" in the title goes to the right edge. */
   void box(String title, int x, int y, int w, int h) {
      this.card(x, y, w, h);
      int cut = title.indexOf(" §");
      String name = cut > 0 ? title.substring(0, cut) : title, note = cut > 0 ? title.substring(cut + 1) : "";
      int nw = note.isEmpty() ? 0 : this.width(note) + 6;
      int tw = Fonts.titleWidth(this.font, plain(name), 1.15F);
      if (nw > 0 && tw + nw <= w - 2 * PAD) {
         this.right(note, x + w - PAD, y + 9);
      }
      if (tw <= w - 2 * PAD) {
         this.title(name, x + PAD, y + 8, 1.15F);
      } else {
         this.fit(name, x + PAD, y + 8, w - 2 * PAD);
      }
   }

   /** What something is on the left, how much on the right. The value keeps its room; a long name is cut. */
   void row(String left, String right, int x, int y, int w) {
      int rw = Math.min(this.width(right), w * 2 / 3);
      this.fit(left, x, y, w - rw - 6);
      this.fit(right, x + w - rw, y, rw);
   }

   /** A thin progress bar in the accent color; a full one is gold. */
   void bar(int x, int y, int w, double frac) {
      if (w <= 0 || this.hidden(y, 3)) {
         return;
      }
      Draw.roundFill(this.g, x, y, w, 3, 1, Theme.groove());
      int fw = (int) (w * Math.max(0, Math.min(1, frac)));
      if (fw > 0) {
         Draw.roundFill(this.g, x, y, Math.max(2, fw), 3, 1, frac >= 1 ? GOLD : Theme.accent());
      }
   }

   static final int TILE_H = 53;

   /** One main figure: what it is, the number in large, a side note, and a bar when bar is 0 or more. */
   void tile(PvPanels.Tile t, int x, int y, int w, boolean lit) {
      this.card(x, y, w, TILE_H, lit);
      int in = w - 2 * PAD;
      this.fit("§7" + t.label(), x + PAD, y + 8, in);
      if (this.bigWidth(t.value()) <= in) {
         this.big(t.value(), x + PAD, y + 20);
      } else {
         this.fit(t.value(), x + PAD, y + 23, in);
      }
      int nw = t.note().isEmpty() ? 0 : Math.min(this.width(t.note()), in);
      if (t.bar() >= 0) {
         int bw = in - (nw > 0 ? nw + 6 : 0);
         if (bw >= 20) {
            this.bar(x + PAD, y + 41, bw, t.bar());
         }
         this.fit("§8" + t.note(), x + w - PAD - nw, y + 39, nw);
      } else {
         this.fit("§8" + t.note(), x + PAD, y + 39, in);
      }
   }

   /** Tiles side by side, as many in a line as fit; returns the height used, with the gap below. */
   int tiles(List<PvPanels.Tile> list, int x, int y, int w) {
      int cols = Math.max(1, Math.min(list.size(), (w + GAP) / 106));
      if (cols == 3 && list.size() == 4) {
         cols = 2;
      }
      int cw = (w - (cols - 1) * GAP) / cols;
      for (int i = 0; i < list.size(); i++) {
         this.tile(list.get(i), x + i % cols * (cw + GAP), y + i / cols * (TILE_H + GAP), cw, false);
      }
      return (list.size() + cols - 1) / cols * (TILE_H + GAP);
   }

   /** A quiet line in the middle of the page when there's nothing to list. */
   void nothing(String s, int x, int y, int w, int h) {
      this.centered("§8" + s, x, y + Math.max(8, h / 2 - 4), w);
   }
}
