package com.fluffyaddons.core.ui;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** The menu's Changelog tab: each release's changes, newest first, read from assets/fluffyaddons/changelog.txt. */
public class ChangelogScreen extends WindowScreen {
   private static List<String[]> entries;
   private static final int VERSION_W = 58;

   /** A line as it is drawn: its place, and whether it's a version, the bold start of a change, or plain text. */
   private record Line(int y, int kind, String text) {
   }

   private final Scroll scroll = new Scroll();
   private final List<Line> lines = new ArrayList<>();
   private int contentH;

   public ChangelogScreen(Screen parent) {
      super("Changelog", parent, 410, 340);
   }

   /** Full patch notes live in the Discord's changelog channel. */
   public static final String DISCORD = "https://discord.gg/R7Frw8vVgS";

   /**
    * Parsed once: {"h", version} for a release heading, {"-", text} for a summary line. A release shows its "* "
    * summary lines; releases written before summaries existed show their full "- " lines instead.
    */
   private static List<String[]> entries() {
      if (entries != null) {
         return entries;
      }
      List<String[]> out = new ArrayList<>();
      try (InputStream in = ChangelogScreen.class.getResourceAsStream("/assets/fluffyaddons/changelog.txt")) {
         if (in != null) {
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            List<String> summary = new ArrayList<>();
            List<String> full = new ArrayList<>();
            while ((line = r.readLine()) != null) {
               line = line.strip();
               if (line.startsWith("## ")) {
                  flush(out, summary, full);
                  out.add(new String[]{"h", line.substring(3).strip()});
               } else if (line.startsWith("* ")) {
                  summary.add(line.substring(2).strip());
               } else if (line.startsWith("- ")) {
                  full.add(line.substring(2).strip());
               }
            }
            flush(out, summary, full);
         }
      } catch (Exception ignored) {
      }
      entries = out;
      return out;
   }

   private static void flush(List<String[]> out, List<String> summary, List<String> full) {
      for (String t : summary.isEmpty() ? full : summary) {
         out.add(new String[]{"-", t});
      }
      summary.clear();
      full.clear();
   }

   @Override
   protected void init() {
      super.init();
      // Split into lines once; drawing then only touches the ones in view.
      this.lines.clear();
      int width = this.w - 2 * Ui.PAD - VERSION_W - 6;
      int ly = 4;
      for (String[] e : entries()) {
         if (e[0].equals("h")) {
            ly += this.lines.isEmpty() ? 0 : 12;
            this.lines.add(new Line(ly, 0, e[1]));
            continue;
         }
         String text = e[1];
         int colon = text.indexOf(": ");
         if (colon > 0 && colon < 30) {
            this.lines.add(new Line(ly, 1, text.substring(0, colon)));
            ly += 11;
            text = Character.toUpperCase(text.charAt(colon + 2)) + text.substring(colon + 3);
         }
         for (String part : Ui.wrap(this.font, text, width, 99)) {
            this.lines.add(new Line(ly, 2, part));
            ly += 11;
         }
         ly += 5;
      }
      this.contentH = ly;
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      String notes = this.w > 330 ? "Full notes on Discord" : "Discord";
      int bw = this.buttonW(notes, PixelIcons.DISCORD);
      this.button(g, this.headRight - bw, this.y + 9, bw, 19, notes, PixelIcons.DISCORD, false,
         () -> net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(this, java.net.URI.create(DISCORD)));
      if (this.lines.isEmpty()) {
         this.centerText(g, "No changelog found", this.x, this.y + this.h / 2, this.w, FluffyScreen.TEXT_DIM);
         return;
      }
      int vh = this.bottom() - this.top() + 4;
      int top = this.beginScroll(g, this.scroll, this.left(), this.top(), this.w - 2 * Ui.PAD, vh);
      int tx = this.left() + VERSION_W;
      boolean first = true;
      for (Line l : this.lines) {
         int ly = top + l.y;
         if (l.kind == 0) {
            if (ly > this.top() - 30 && ly < this.top() + vh) {
               Fonts.title(g, this.font, l.text, this.left(), ly - 1, 1.1F, first ? FluffyScreen.TEXT : FluffyScreen.TEXT_DIM);
               if (first) {
                  Ui.chip(g, this.font, this.left(), ly + 14, "Newest", FluffyScreen.ACCENT);
               }
            }
            first = false;
         } else if (ly > this.top() - 10 && ly < this.top() + vh) {
            Fonts.text(g, this.font, l.text, tx, ly, l.kind == 1 ? FluffyScreen.ACCENT : 0xFFD8D1E8, false);
         }
      }
      this.endScroll(g, this.scroll, this.contentH);
   }
}
