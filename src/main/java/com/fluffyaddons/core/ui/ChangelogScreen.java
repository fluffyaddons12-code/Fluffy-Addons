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
public class ChangelogScreen extends FluffyScreen {
   private static List<String[]> entries;
   /** Versions expanded this session; the newest starts open. */
   private static final java.util.Set<String> OPEN = new java.util.HashSet<>();
   private static boolean seeded;

   public ChangelogScreen(Screen parent) {
      super("Changelog", parent);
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
   protected void buildRows() {
      this.rows.add(new Action("Full patch notes on Discord", () -> {
         if (this.minecraft != null) {
            net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(this, java.net.URI.create(DISCORD));
         }
      }) {
         @Override
         protected String value() {
            return "Open  ›";
         }
      });
      List<String[]> es = entries();
      if (es.isEmpty()) {
         this.rows.add(new Note("No changelog found.", false));
         return;
      }
      int width = PANEL_W - 2 * PAD - 22;
      if (!seeded) {
         seeded = true;
         OPEN.add(es.getFirst()[1]);
      }
      String version = null;
      for (int i = 0; i < es.size(); i++) {
         String[] e = es.get(i);
         if (e[0].equals("h")) {
            version = e[1];
            int n = 0;
            for (int j = i + 1; j < es.size() && !es.get(j)[0].equals("h"); j++) {
               n++;
            }
            this.rows.add(new Version(version, n));
            continue;
         }
         if (version == null || !OPEN.contains(version)) {
            continue;
         }
         boolean first = true;
         for (String part : this.wrap(e[1], width)) {
            this.rows.add(new Note(part, first));
            first = false;
         }
      }
   }

   private List<String> wrap(String text, int width) {
      List<String> out = new ArrayList<>();
      StringBuilder line = new StringBuilder();
      for (String word : text.split(" ")) {
         String next = line.isEmpty() ? word : line + " " + word;
         if (line.isEmpty() || Fonts.width(this.font, next) <= width) {
            line.setLength(0);
            line.append(next);
         } else {
            out.add(line.toString());
            line.setLength(0);
            line.append(word);
         }
      }
      if (!line.isEmpty()) {
         out.add(line.toString());
      }
      return out;
   }

   /** A release heading you click to show or hide its changes. */
   private class Version extends Row {
      private final String version;
      private final int count;

      Version(String version, int count) {
         super("V" + version);
         this.version = version;
         this.count = count;
      }

      @Override
      protected String value() {
         return "";
      }

      @Override
      protected void click(double mx, double my) {
         if (!OPEN.remove(this.version)) {
            OPEN.add(this.version);
         }
         ChangelogScreen.this.rebuild();
      }

      @Override
      protected int pitch() {
         return this.h + 4;
      }

      @Override
      protected boolean grouped() {
         return false;
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         boolean open = OPEN.contains(this.version);
         Draw.roundFill(g, this.x, this.y, this.w, this.h, Theme.radius(), Theme.mix(0x0EE4DCFF, 0x20E4DCFF, this.hoverAnim));
         int ty = this.textY();
         (open ? PixelIcons.DOWN : PixelIcons.RIGHT).centered(g, this.x + 5, this.y, 9, this.h, open ? ACCENT : TEXT_MUTED);
         Fonts.text(g, ChangelogScreen.this.font, this.label, this.x + 18, ty, open ? ACCENT : TEXT, false);
         String n = this.count + (this.count == 1 ? " change" : " changes");
         Fonts.text(g, ChangelogScreen.this.font, n, this.x + this.w - 8 - Fonts.width(ChangelogScreen.this.font, n), ty, TEXT_MUTED, false);
      }
   }

   /** One line of a change: a bullet on its first line, plain text, no background. */
   private class Note extends Row {
      private final boolean bullet;

      Note(String text, boolean bullet) {
         super(text);
         this.bullet = bullet;
         this.h = 12;
      }

      @Override
      protected int pitch() {
         return this.h;
      }

      @Override
      protected boolean grouped() {
         return false;
      }

      @Override
      protected String value() {
         return "";
      }

      @Override
      protected void tickHover(boolean hover) {
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         int ty = this.y + 2;
         if (this.bullet) {
            g.fill(this.x + 9, ty + 3, this.x + 11, ty + 5, Theme.accent());
         }
         Fonts.text(g, ChangelogScreen.this.font, this.label, this.x + 18, ty, this.bullet ? TEXT : TEXT_DIM, false);
      }
   }
}
