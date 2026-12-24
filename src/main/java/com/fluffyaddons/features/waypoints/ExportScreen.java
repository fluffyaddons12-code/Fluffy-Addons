package com.fluffyaddons.features.waypoints;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.Ui;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

/** Turns routes into a code to copy, for us or another mod. */
final class ExportScreen extends Menu {
   private static final int CHAT = 256;
   private static final int COMMAND = 230;
   private static Export.Target last = Export.Target.OWN;

   private final List<Route> routes;
   private final String from;
   private final Set<Route> chosen;
   private Export.Target target;
   private String code = "";
   private String problem = "";
   private List<String> lines = List.of();
   private long copied;
   private boolean discord;
   private final Scroll scroll = new Scroll();

   /** @param from the zone or folder they come from, or null */
   ExportScreen(Screen parent, List<Route> routes, String from) {
      super("Share", parent, 380, routes.size() > 1 ? 320 : 262);
      this.routes = routes.stream().map(Editing::saved).toList();
      this.from = from;
      this.chosen = new HashSet<>(this.routes);
      this.target = this.targets().contains(last) ? last : Export.Target.OWN;
   }

   @Override
   protected String heading() {
      return "Share " + (this.routes.size() == 1 ? Texts.styled(this.routes.getFirst().name).getString() : this.from != null ? Texts.styled(this.from).getString() : this.routes.size() + " routes");
   }

   private boolean rooms() {
      return !this.routes.isEmpty() && this.routes.stream().allMatch(Export::room);
   }

   private List<Export.Target> targets() {
      return java.util.Arrays.stream(Export.Target.values()).filter(t -> t.rooms() || !this.rooms()).toList();
   }

   private List<Route> picked() {
      return this.routes.stream().filter(this.chosen::contains).toList();
   }

   private void write() {
      this.code = "";
      this.problem = "";
      List<Route> now = this.picked();
      if (now.stream().allMatch(r -> r.size() == 0)) {
         this.problem = now.isEmpty() ? "Pick at least one route." : "These routes have no points yet.";
      } else {
         try {
            this.code = Export.write(now, this.target, Share.With.of(this.prefs.all), this.prefs, this.library);
         } catch (IllegalArgumentException e) {
            this.problem = e.getMessage();
         }
      }
      // Only what fits in the box is measured; a big code can be megabytes.
      String s = this.code.isEmpty() ? this.problem : this.code;
      s = s.substring(0, Math.min(s.length(), 2000));
      this.lines = this.code.isEmpty() ? Ui.wrap(this.font, s, this.right() - this.left() - 16, 8) : new ArrayList<>();
      for (int at = 0; !this.code.isEmpty() && at < s.length() && this.lines.size() < 24;) {
         int end = s.indexOf('\n', at);
         String part = s.substring(at, end < 0 ? s.length() : end);
         String line = Fonts.cut(this.font, part, this.right() - this.left() - 16);
         this.lines.add(line);
         at += line.length() < part.length() ? Math.max(1, line.length()) : part.length() + 1;
      }
   }

   @Override
   protected void init() {
      super.init();
      this.write();
   }

   private void copy(boolean discord) {
      if (this.code.isEmpty()) {
         return;
      }
      this.minecraft.keyboardHandler.setClipboard(discord ? "```\n" + this.code + "\n```" : this.code);
      this.discord = discord;
      this.copied = System.currentTimeMillis() + 1500;
   }

   private boolean subs() {
      return this.target == Export.Target.OWN && this.picked().stream().anyMatch(r -> r.points().stream().anyMatch(Point::sub));
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      int x = this.left();
      int w = this.right() - x;
      int y = this.top();
      List<Export.Target> targets = this.targets();
      int columns = Math.min(4, targets.size());
      int lines = (targets.size() + columns - 1) / columns;
      int by = this.bottom() - 19;
      int line = 20;
      int options = this.options(g, x, 0, w, line, false);
      int list = this.routes.size() > 1 ? 43 : 0;
      int space = by - 23 - options - y - 16 - lines * 25 - list;
      if (space < 42) {
         // A small screen: the rows move together so the code keeps its place.
         line = 17;
         space += options;
         options = this.options(g, x, 0, w, line, false);
         space -= options;
      }
      // A very small one shows how long the code is instead of the code.
      boolean tiny = space < 19;
      int step = tiny ? 22 : 25;
      if (tiny) {
         line = 15;
         options = this.options(g, x, 0, w, line, false);
      } else {
         this.text(g, "Made for", x, y, DIM);
         y += 12;
      }
      int cell = (w - 4 * (columns - 1)) / columns;
      for (int i = 0; i < targets.size(); i++) {
         Export.Target t = targets.get(i);
         int cx = x + i % columns * (cell + 4);
         int cy = y + i / columns * step;
         boolean on = t == this.target;
         boolean over = this.over(cx, cy, cell, 21);
         Draw.roundFill(g, cx, cy, cell, 21, Math.min(Theme.radius(), 7), on || over ? Theme.raised() : Theme.card());
         if (on) {
            Draw.roundOutline(g, cx, cy, cell, 21, Math.min(Theme.radius(), 7), Theme.accent());
         }
         this.centerText(g, t == Export.Target.NEBULA ? "Nebula, ColeWeight" : t.label, cx + 3, cy + 7, cell - 6, on ? TEXT : DIM);
         this.hit(cx, cy, cell, 21, () -> {
            this.target = last = t;
            this.write();
         });
      }
      y += lines * step + 4;

      int optionsY = by - 7 - options;
      if (this.routes.size() > 1) {
         int listH = tiny ? Math.min(this.routes.size() * 18, Math.max(18, optionsY - y - 30)) : Math.min(this.routes.size() * 18, Math.max(36, (optionsY - y - 70) / 18 * 18));
         this.list(g, x, y, w, listH);
         y += listH + 7;
      }
      int n = this.code.length();
      int boxH = Math.max(19, optionsY - (tiny ? 4 : 14) - y);
      Draw.roundFill(g, x, y, w, boxH, Math.min(Theme.radius(), 7), Theme.sunken());
      int room = Math.max(1, (boxH - 10) / 11);
      for (int i = 0; i < Math.min(tiny && n > 0 ? 0 : room, this.lines.size()); i++) {
         boolean cut = !this.code.isEmpty() && i == room - 1 && this.lines.size() > room;
         this.text(g, cut ? Fonts.cut(this.font, this.lines.get(i), w - 16 - Fonts.width(this.font, "...")) + "..." : this.lines.get(i), x + 8, y + 7 + i * 11, this.code.isEmpty() ? Ui.WARN : DIM);
      }
      if (n > 0) {
         String fits = n <= COMMAND ? "Fits in chat" : n <= CHAT ? "Fits in chat, too long for /pc" : "Too long for chat";
         this.fit(g, String.format(java.util.Locale.ROOT, "%,d characters. ", n) + fits, tiny ? x + 8 : x, tiny ? y + (boxH - 7) / 2 : optionsY - 11, tiny ? w - 16 : w, n <= COMMAND ? Ui.OK : n <= CHAT ? Ui.WARN : DIM);
      }
      this.options(g, x, optionsY, w, line, true);

      boolean just = System.currentTimeMillis() < this.copied;
      int half = (w - 6) / 2;
      this.button(g, x, by, half, just && this.discord ? "Copied" : "Copy for Discord", PixelIcons.DISCORD, false, n > 0, () -> this.copy(true));
      if (this.over(x, by, half, 19)) {
         this.tip("In a code block, so Discord doesn't change it");
      }
      this.button(g, x + w - half, by, half, just && !this.discord ? "Copied" : "Copy", PixelIcons.COPY, true, n > 0, () -> this.copy(false));
   }

   /** What goes into the code, in two columns; what this mod's codes can't hold isn't listed. Returns the height. */
   private int options(GuiGraphicsExtractor g, int x, int y, int w, int line, boolean draw) {
      Look l = this.prefs.all;
      Export.Target t = this.target;
      int n = 0;
      n = this.option(g, x, y, w, line, draw, n, t.names, "Point names", l.exportIncludeNames, b -> l.exportIncludeNames = b);
      n = this.option(g, x, y, w, line, draw, n, t.colors, "Colors", l.exportIncludeColors, b -> l.exportIncludeColors = b);
      n = this.option(g, x, y, w, line, draw, n, t == Export.Target.OWN, "Island", l.exportIncludeZone, b -> l.exportIncludeZone = b);
      n = this.option(g, x, y, w, line, draw, n, t.radii, "Reach", l.exportIncludeRadii, b -> l.exportIncludeRadii = b);
      n = this.option(g, x, y, w, line, draw, n, t.flags && !this.subs(), "How points look", l.exportIncludeWaypointFlags, b -> l.exportIncludeWaypointFlags = b);
      n = this.option(g, x, y, w, line, draw, n, t.meta, "Route settings", l.exportIncludeGroupMeta, b -> l.exportIncludeGroupMeta = b);
      return (n + 1) / 2 * line;
   }

   private int option(GuiGraphicsExtractor g, int x, int y, int w, int line, boolean draw, int n, boolean can, String name, boolean on, Consumer<Boolean> set) {
      if (!can) {
         return n;
      }
      if (draw) {
         int half = (w - 20) / 2;
         this.toggle(g, x + n % 2 * (half + 20), y + n / 2 * line, half, name, on, v -> {
            set.accept(v);
            this.prefs.save();
            this.write();
         });
      }
      return n + 1;
   }

   private void list(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      int top = this.beginScroll(g, this.scroll, x, y, w, h);
      for (int i = 0; i < this.routes.size(); i++) {
         int ry = top + i * 18;
         if (ry + 18 <= y || ry >= y + h) {
            continue;
         }
         Route r = this.routes.get(i);
         boolean on = this.chosen.contains(r);
         if (this.over(x, ry, w, 18)) {
            Draw.roundFill(g, x, ry, w, 17, Math.min(Theme.radius(), 6), Theme.card());
         }
         Draw.roundFill(g, x + 5, ry + 4, 10, 10, Math.min(Theme.radius(), 3), on ? Theme.accent() : Theme.raised());
         if (on) {
            PixelIcons.CHECK.centered(g, x + 5, ry + 4, 10, 10, Theme.onAccent());
         }
         String n = Texts.count(r.size(), "point");
         this.rightText(g, n, x + w - 7, ry + 6, DIM);
         styled(g, this.font, r.name, x + 22, ry + 6, w - 110, on ? TEXT : DIM);
         this.hit(x, ry, w, 18, () -> {
            if (!this.chosen.remove(r)) {
               this.chosen.add(r);
            }
            this.write();
         });
      }
      this.endScroll(g, this.scroll, this.routes.size() * 18);
   }

   @Override
   boolean key(KeyEvent e, boolean typing) {
      if (e.key() == InputConstants.KEY_C && e.hasControlDown() && !this.code.isEmpty()) {
         this.copy(false);
         return true;
      }
      return false;
   }
}
