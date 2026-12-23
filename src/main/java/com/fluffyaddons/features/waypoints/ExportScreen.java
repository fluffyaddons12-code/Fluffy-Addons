package com.fluffyaddons.features.waypoints;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Turns routes into a code to copy, for us or another mod. */
final class ExportScreen extends Menu {
   private static final int CHAT = 256;
   private static final int COMMAND = 230;
   private static final int LINE = 10;
   private static final int ROW = 16;
   private static Export.Target last = Export.Target.OWN;

   private final List<Route> routes;
   private final String from;
   private final Set<Route> chosen;
   private boolean listed;
   private Export.Target target;
   private String code = "";
   private String problem = "";
   private List<String> lines = List.of();
   private long copied;
   private Knob copy;
   private Knob format;
   private int margin;
   private int left;
   private int inner;
   private int formatY;
   private int routesY;
   private int listH;
   private int sizeY;
   private int codeH;
   private final Scroll scroll = new Scroll();

   /** @param from the zone or folder they come from, or null */
   ExportScreen(Screen parent, List<Route> routes, String from) {
      super("Export Waypoints", parent);
      this.routes = routes.stream().map(Editing::saved).toList();
      this.from = from;
      this.chosen = new HashSet<>(this.routes);
      this.target = this.targets().contains(last) ? last : Export.Target.OWN;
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
         this.problem = now.isEmpty() ? "No routes selected." : "Nothing to share: these routes have no waypoints.";
      } else {
         try {
            this.code = Export.write(now, this.target, Share.With.of(this.prefs.all), this.prefs, this.library);
         } catch (IllegalArgumentException e) {
            this.problem = e.getMessage();
         }
      }
      // Only what fits in the box is measured; a big code can be megabytes.
      List<String> out = new ArrayList<>();
      String s = this.code.isEmpty() ? this.problem : this.code;
      for (String part : s.substring(0, Math.min(s.length(), 4000)).split("\n")) {
         String rest = part;
         while (!rest.isEmpty() && out.size() < 64) {
            String line = this.font.plainSubstrByWidth(rest, this.inner - 16);
            if (line.isEmpty()) {
               break;
            }
            // Messages break between words, codes anywhere.
            int space = this.code.isEmpty() && line.length() < rest.length() ? line.lastIndexOf(' ') : -1;
            line = space > 0 ? line.substring(0, space + 1) : line;
            out.add(line);
            rest = rest.substring(line.length());
         }
      }
      this.lines = out;
   }

   @Override
   protected void init() {
      this.margin = this.height < 300 ? 8 : EDGE;
      int w = Math.clamp(this.width - 2 * this.margin, 260, 480);
      this.inner = w - EDGE * 2;
      List<Export.Target> targets = this.targets();
      int least = targets.stream().mapToInt(t -> this.font.width(t.label) + 16).max().orElse(60);
      int columns = Math.clamp((this.inner + GAP) / (least + GAP), 1, targets.size());
      // As few rows as fit, and those filled evenly.
      int rows = (targets.size() + columns - 1) / columns;
      columns = Math.min(columns, Math.max((targets.size() + rows - 1) / rows, Math.min(3, columns)));
      boolean many = this.routes.size() > 1;
      int top = this.margin + 36;
      int head = top + ROW + rows * 28 - 8 + 16;
      int foot = 16 + BUTTON + this.margin;
      int most = this.height - 2 * this.margin;
      int routesH = many ? ROW + 6 : 0;
      this.codeH = Math.clamp(most - head - routesH - ROW - foot, 2 * LINE + 16, 4 * LINE + 16);
      this.listH = many && this.listed ? Math.clamp(most - head - routesH - ROW - this.codeH - foot, ROW, Math.min(8, this.routes.size()) * ROW) + 4 : 0;
      this.dialog(w, head + routesH + this.listH + ROW + this.codeH + foot);
      this.left = this.px + EDGE;
      this.write();
      this.formatY = this.py + top;
      int cell = (this.inner - GAP * (columns - 1)) / columns;
      for (int i = 0; i < targets.size(); i++) {
         Export.Target t = targets.get(i);
         Knob k = this.add(new Knob(this.left + i % columns * (cell + GAP), this.formatY + ROW + i / columns * 28, cell, t.label, () -> {
            this.target = last = t;
            this.rebuildWidgets();
         }));
         if (t == this.target) {
            this.format = k.ink(accent());
         }
      }
      if (this.target != Export.Target.OWN || !this.rooms()) {
         int ow = this.font.width("Options") + 16;
         this.add(new Knob(this.left + this.inner - ow, this.formatY - 3, ow, 14, Component.literal("Options"), () -> this.go(new Details(this))).ink(accent()));
      }
      this.routesY = this.py + head;
      if (many) {
         String label = this.listed ? "Hide routes" : "Show routes";
         int bw = this.font.width(label) + 16;
         this.add(new Knob(this.left + this.inner - bw, this.routesY - 3, bw, 14, Component.literal(label), () -> {
            this.listed = !this.listed;
            this.rebuildWidgets();
         }));
         if (this.listed) {
            int all = this.font.width("Select all") + 16;
            this.add(new Knob(this.left + this.inner - bw - 4 - all, this.routesY - 3, all, 14, Component.literal("Select all"), () -> {
               this.chosen.addAll(this.routes);
               this.rebuildWidgets();
            }).on(this.chosen.size() < this.routes.size()));
         }
      }
      this.scroll.size(this.listH - 4, this.listH == 0 ? 0 : this.routes.size() * ROW);
      this.sizeY = this.routesY + routesH + this.listH;
      int third = (this.inner - GAP * 2) / 3;
      int y = this.py + this.ph - this.margin - BUTTON;
      boolean some = !this.code.isEmpty();
      this.add(new Knob(this.left, y, third, "Back", this::onClose));
      this.add(new Knob(this.left + third + GAP, y, third, "Copy for Discord", () -> this.copy("```\n" + this.code + "\n```")).on(some)
         .hint("Copies the code inside a code block, so Discord doesn't change it."));
      this.copy = this.add(new Knob(this.left + 2 * (third + GAP), y, this.inner - 2 * (third + GAP), "Copy", () -> this.copy(this.code)).on(some));
   }

   private void copy(String text) {
      this.minecraft.keyboardHandler.setClipboard(text);
      this.copied = System.currentTimeMillis() + 1500;
   }

   private String subtitle() {
      List<Route> now = this.routes;
      String points = Texts.count(now.stream().mapToInt(Route::size).sum(), "waypoint");
      return now.size() == 1 && this.from == null ? now.getFirst().name + " · " + points
         : (this.from == null ? "" : this.from + " · ") + Texts.count(now.size(), "route") + " · " + points;
   }

   @Override
   void over(GuiGraphicsExtractor g, int mx, int my) {
      g.fill(this.format.getX() + 2, this.format.getBottom() - 2, this.format.getRight() - 2, this.format.getBottom() - 1, accent());
   }

   @Override
   void paint(GuiGraphicsExtractor g, int mx, int my) {
      this.copy.label(System.currentTimeMillis() < this.copied ? "Copied!" : "Copy");
      int y = this.py + this.margin;
      g.text(this.font, this.title, this.left, y, TEXT, false);
      clip(g, this.font, Texts.styled(this.subtitle()), this.left, y + 10, this.inner, DIM);
      g.fill(this.left, y + 28, this.left + this.inner, y + 29, BORDER);
      g.text(this.font, "Format", this.left, this.formatY, DIM, false);
      if (this.routes.size() > 1) {
         int w = this.clip(g, "Routes", this.left, this.routesY, 60, DIM);
         List<Route> now = this.picked();
         this.clip(g, now.size() + " of " + this.routes.size() + " selected, " + Texts.count(now.stream().mapToInt(Route::size).sum(), "waypoint"),
            this.left + w + 8, this.routesY, this.inner - w - (this.listed ? 170 : 100), MUTED);
      }
      if (this.listH > 0) {
         this.list(g, mx, my);
      }
      int n = this.code.length();
      if (n > 0) {
         String count = n + (n == 1 ? " character" : " characters") + "  ·  ";
         g.text(this.font, count, this.left, this.sizeY, DIM, false);
         int color = n <= COMMAND ? GREEN : n <= CHAT ? YELLOW : ORANGE;
         this.clip(g, n <= COMMAND ? "Fits in chat and commands" : n <= CHAT ? "Fits in chat, too long for commands like /pc" : "Too long for chat",
            this.left + this.font.width(count), this.sizeY, this.inner - this.font.width(count), color);
      }
      int top = this.sizeY + ROW;
      g.fill(this.left, top, this.left + this.inner, top + this.codeH, 0xF0221D30);
      g.outline(this.left, top, this.inner, this.codeH, BORDER);
      int room = (this.codeH - 16) / LINE;
      boolean more = this.lines.size() > room;
      for (int i = 0; i < Math.min(this.lines.size(), more ? room - 1 : room); i++) {
         g.text(this.font, this.lines.get(i), this.left + 8, top + 8 + i * LINE, this.code.isEmpty() ? DIM : TEXT, false);
      }
      if (more) {
         int hidden = this.lines.size() - room + 1;
         if (this.code.length() > 4000) {
            hidden = (int)((long)this.lines.size() * this.code.length() / 4000) - room + 1;
         }
         g.text(this.font, "..." + hidden + (hidden == 1 ? " more line" : " more lines"), this.left + 8, top + 8 + (room - 1) * LINE, MUTED, false);
      }
   }

   private int listTop() {
      return this.routesY + ROW;
   }

   private int rowAt(double mx, double my) {
      int i = (int)Math.floor((my - this.listTop() + this.scroll.at) / ROW);
      return this.listH > 0 && in(mx, my, this.left, this.listTop(), this.inner, this.listH - 4) && i < this.routes.size() ? i : -1;
   }

   private void list(GuiGraphicsExtractor g, int mx, int my) {
      int top = this.listTop();
      int over = this.rowAt(mx, my);
      g.enableScissor(this.left, top, this.left + this.inner, top + this.listH - 4);
      for (int i = this.scroll.at / ROW; i < this.routes.size() && i * ROW - this.scroll.at < this.listH; i++) {
         Route r = this.routes.get(i);
         int y = top + i * ROW - this.scroll.at;
         g.fill(this.left, y, this.left + this.inner, y + ROW, i == over ? HOVER : i % 2 == 0 ? SUBTLE : 0);
         tick(g, this.left + 4, y + 3, this.chosen.contains(r));
         String n = Texts.count(r.size(), "waypoint");
         int right = this.left + this.inner - 10;
         clip(g, this.font, Texts.styled(r.name), this.left + 20, y + 4, this.inner - 44 - this.font.width(n), TEXT);
         g.text(this.font, n, right - this.font.width(n), y + 4, MUTED, false);
      }
      g.disableScissor();
      if (over >= 0) {
         g.requestCursor(CursorTypes.POINTING_HAND);
      }
      this.scroll.draw(g, this.left + this.inner, top, mx, my);
   }

   static void tick(GuiGraphicsExtractor g, int x, int y, boolean on) {
      g.fill(x, y, x + 10, y + 10, 0xF0221D30);
      g.outline(x, y, 10, 10, on ? accent() : BORDER_STRONG);
      if (on) {
         g.fill(x + 3, y + 3, x + 7, y + 7, accent());
      }
   }

   @Override
   boolean press(MouseButtonEvent e, boolean twice) {
      if (this.scroll.press(e.x(), e.y())) {
         return true;
      }
      int i = this.rowAt(e.x(), e.y());
      if (i < 0) {
         return false;
      }
      Route r = this.routes.get(i);
      if (!this.chosen.remove(r)) {
         this.chosen.add(r);
      }
      click();
      int at = this.scroll.at;
      this.rebuildWidgets();
      this.scroll.to(at);
      return true;
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      return this.scroll.drag(e.y()) || super.mouseDragged(e, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      this.scroll.release();
      return super.mouseReleased(e);
   }

   @Override
   boolean wheel(double mx, double my, double by) {
      this.scroll.wheel(by, ROW);
      return true;
   }

   @Override
   boolean key(KeyEvent e, boolean typing) {
      if (e.key() == InputConstants.KEY_C && e.hasControlDown() && !this.code.isEmpty()) {
         this.copy(this.code);
         return true;
      }
      return false;
   }

   /** What goes into the code. */
   private static final class Details extends Menu {
      private static final int HIGH = 24;

      private record Line(String name, String why, boolean can, BooleanSupplier on, Consumer<Boolean> set) {
      }

      private final ExportScreen of;
      private List<Line> rows = List.of();

      Details(ExportScreen of) {
         super("Export options", of);
         this.of = of;
      }

      @Override
      protected void init() {
         Export.Target t = this.of.target;
         Look l = this.prefs.all;
         boolean own = t == Export.Target.OWN;
         boolean subs = own && this.of.picked().stream().anyMatch(r -> r.points().stream().anyMatch(Point::sub));
         List<Line> out = new ArrayList<>();
         out.add(new Line("Waypoint names", t.label + " codes cannot carry waypoint names.", t.names, () -> l.exportIncludeNames, b -> l.exportIncludeNames = b));
         out.add(new Line("Waypoint colors", t.label + " codes cannot carry waypoint colors.", t.colors, () -> l.exportIncludeColors, b -> l.exportIncludeColors = b));
         out.add(new Line("Island", t.label + " codes always keep the island.", own, () -> !own || l.exportIncludeZone, b -> l.exportIncludeZone = b));
         out.add(new Line("Reach distance", t.label + " codes cannot carry reach distances.", t.radii, () -> l.exportIncludeRadii, b -> l.exportIncludeRadii = b));
         out.add(new Line("Waypoint appearances", subs ? "Always included, because these routes have subwaypoints." : t.label
            + " codes cannot carry hidden, through-wall, or subwaypoint settings.", t.flags && !subs, () -> subs || l.exportIncludeWaypointFlags, b -> l.exportIncludeWaypointFlags = b));
         out.add(new Line("Route settings", t.label + " codes keep the route name, but not the route settings.", t.meta, () -> l.exportIncludeGroupMeta, b -> l.exportIncludeGroupMeta = b));
         this.rows = out;
         this.dialog(Math.min(400, this.width - EDGE * 2), EDGE + 9 + 14 + out.size() * HIGH + 12 + BUTTON + EDGE);
         int y = this.py + EDGE + 23;
         for (Line r : out) {
            Knob k = this.add(new Knob(this.px + this.pw - EDGE - 4 - 16, y + 4, 16, 16, Component.literal(r.name), () -> {
               r.set.accept(!r.on.getAsBoolean());
               this.prefs.save();
            }).tick(() -> r.on.getAsBoolean() && (r.can || subs || r.name.equals("Island"))).on(r.can));
            if (!r.can) {
               k.setTooltip(Tooltip.create(Component.literal(r.why)));
            }
            y += HIGH;
         }
         this.add(new Knob(this.px + EDGE, y + 12, this.pw - EDGE * 2, "Done", this::onClose));
      }

      @Override
      void paint(GuiGraphicsExtractor g, int mx, int my) {
         int x = this.px + EDGE;
         int right = this.px + this.pw - EDGE;
         g.text(this.font, this.title, x, this.py + EDGE, TEXT, false);
         g.fill(x, this.py + EDGE + 13, right, this.py + EDGE + 14, accent());
         int y = this.py + EDGE + 23;
         for (int i = 0; i < this.rows.size(); i++) {
            if (i % 2 == 0) {
               g.fill(x, y, right, y + HIGH, SUBTLE);
            }
            g.text(this.font, this.rows.get(i).name, x + 6, y + 8, this.rows.get(i).can ? TEXT : MUTED, false);
            y += HIGH;
         }
      }
   }
}
