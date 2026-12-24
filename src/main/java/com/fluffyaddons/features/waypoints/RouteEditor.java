package com.fluffyaddons.features.waypoints;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.QuadBatch;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.Ui;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;

/** The right half of the waypoint window: one route, its points, and what is set on them. */
abstract class RouteEditor extends Menu {
   private static final int ROW = 20;
   private static final int SIDE = 128;
   private static final int MAP = 68;
   private static final int SUB = 0xFF7FE6A6;
   private static final String[] COLORS = {"Gradient", "One color", "By hand"};
   private static final Route.Colors[] COLOR_MODES = {Route.Colors.AUTO, Route.Colors.STATIC, Route.Colors.MANUAL};

   /** The route shown, or null. */
   Route route;
   Point selected;
   /** The side shows the point instead of the route. */
   private boolean pointTab;
   /** Whether the keys belong to the points instead of the list of routes. */
   boolean keysHere;
   boolean peek;

   private final Map<Route, History> histories = new IdentityHashMap<>();
   private final Scroll points = new Scroll();
   private final Scroll side = new Scroll();
   private EditBox nameBox;
   private final EditBox[] at = new EditBox[3];
   private boolean filling;
   private boolean subsToo = true;
   private EditBox rename;
   private Point renaming;

   private Point pressed;
   private double pressY;
   private boolean dragging;
   private int dragAt;
   private int dropAt;
   /** Where the rows start on the screen, and the box they show in. */
   private int rowsY;
   private int listY;
   private int listH;

   /** The numbers in front of the rows, made again when the route changes. */
   private int textVersion = -1;
   private Route textRoute;
   private final List<String> labels = new ArrayList<>();
   /** The map as pairs of x and y. */
   private int[] map = {};
   private int mapVersion = -1;
   private Route mapRoute;
   private int mapW;

   RouteEditor(String title, Screen parent, int w, int h) {
      super(title, parent, w, h);
   }

   abstract void deleteRoute();

   private History history() {
      return this.histories.computeIfAbsent(this.route, History::new);
   }

   /** Shows a route, or nothing. */
   void edit(Route r) {
      Route now = r == null ? null : Editing.saved(r);
      if (now == this.route) {
         return;
      }
      this.finishRename(true);
      this.route = now;
      this.selected = null;
      this.pointTab = false;
      this.points.top();
      this.side.top();
      this.fill();
   }

   void select(int i) {
      this.finishRename(true);
      this.selected = this.route != null && i >= 0 && i < this.route.size() ? this.route.get(i) : null;
      this.keysHere = true;
      if (this.selected != null) {
         this.points.show(i * ROW, ROW);
      } else {
         this.pointTab = false;
      }
      this.fill();
   }

   private int index() {
      return this.selected == null || this.route == null ? -1 : this.route.indexOf(this.selected);
   }

   private boolean dungeon() {
      return this.route.dungeon || Zones.isCatacombs(this.route.zone());
   }

   private void change(String what, Runnable change) {
      this.history().before(what);
      change.run();
      this.changed();
   }

   private void changed() {
      this.route.changed();
      this.library.edited(this.route);
      this.library.changed();
      if (this.selected != null && this.index() < 0) {
         this.selected = null;
         this.pointTab = false;
      }
      this.fill();
   }

   // ----- text boxes -----

   @Override
   protected void init() {
      super.init();
      this.rename = null;
      this.renaming = null;
      this.nameBox = this.box("Route name", "", 64, s -> {
         if (!this.filling && this.route != null) {
            this.change("name", () -> this.route.name = Texts.clean(s));
         }
      });
      for (int i = 0; i < 3; i++) {
         int axis = i;
         this.at[i] = this.box("XYZ".substring(i, i + 1), "", 9, s -> this.typed(axis, s));
      }
      this.fill();
   }

   private void fill() {
      if (this.nameBox == null) {
         return;
      }
      this.filling = true;
      Point p = this.selected;
      int[] now = p == null ? null : new int[]{p.x(), p.y(), p.z()};
      for (int i = 0; i < 3; i++) {
         String s = now == null ? "" : String.valueOf(now[i]);
         // (While you type "-" or nothing the box is left alone.)
         if (!this.at[i].isFocused() || now == null || !s.equals(String.valueOf(number(this.at[i].getValue())))) {
            this.put(this.at[i], s);
         }
      }
      if (!this.nameBox.isFocused()) {
         this.put(this.nameBox, this.route == null ? "" : this.route.name);
      }
      this.filling = false;
   }

   private void put(EditBox b, String s) {
      if (!b.getValue().equals(s)) {
         b.setValue(s);
         b.moveCursorToStart(false);
      }
   }

   private static Integer number(String s) {
      try {
         return Integer.parseInt(s.strip().replace('−', '-'));
      } catch (NumberFormatException e) {
         return null;
      }
   }

   private void typed(int axis, String s) {
      if (this.filling || this.selected == null) {
         return;
      }
      Integer n = number(s);
      if (n != null) {
         this.place(axis, n);
      } else if (!s.isBlank() && !s.strip().equals("-")) {
         this.say("XYZ".charAt(axis) + " must be a whole number.", Ui.BAD, SHORT);
      }
   }

   private void place(int axis, int to) {
      Point p = this.selected;
      this.change("place" + axis, () -> p.block(axis == 0 ? to : p.x(), axis == 1 ? to : p.y(), axis == 2 ? to : p.z()));
   }

   // ----- what the buttons do -----

   private void travel(boolean again) {
      if (this.route == null) {
         return;
      }
      int i = this.index();
      this.finishRename(false);
      if (again ? this.history().redo() : this.history().undo()) {
         this.selected = i >= 0 && i < this.route.size() ? this.route.get(i) : null;
         this.changed();
      }
   }

   private boolean blocked() {
      if (Editing.canPlace(this.library, this.route)) {
         return false;
      }
      this.say("Go into this route's dungeon room to add or move points.", Ui.WARN, SHORT);
      return true;
   }

   private void moveHere() {
      if (this.selected == null || this.minecraft.player == null || this.blocked()) {
         return;
      }
      BlockPos here = Waypoints.under(this.minecraft);
      Point to = new Point(here.getX(), here.getY(), here.getZ());
      Editing.store(this.library, this.route, to);
      this.change("", () -> this.selected.fine(to.fineX, to.fineY, to.fineZ));
   }

   private void addHere(boolean sub) {
      if (this.minecraft.player == null || this.blocked()) {
         return;
      }
      BlockPos here = Waypoints.under(this.minecraft);
      Point p = new Point(here.getX(), here.getY(), here.getZ());
      p.color = p.picked = this.prefs.all.defaultWaypointColor;
      p.flags = Editing.newFlags(this.minecraft, this.route, null);
      Editing.store(this.library, this.route, p);
      int i = this.index();
      this.change("", () -> {
         if (sub && i >= 0) {
            p.set(Point.SUB, true);
            this.route.skipAhead = false;
            this.route.insert(i + 1, p);
         } else {
            this.route.add(p);
            this.route.walk.placed(this.route.size() - 1);
         }
      });
      this.select(this.route.indexOf(p));
   }

   private void addNamed() {
      if (this.minecraft.player != null && !this.blocked()) {
         this.go(new NameScreen(this, this.route, Waypoints.under(this.minecraft), null));
      }
   }

   /** Called by the box that asks for a name. */
   void addedNamed(Point p) {
      this.select(this.route.indexOf(p));
   }

   void beforeNamed() {
      this.history().before("");
   }

   private void remove() {
      int i = this.index();
      if (i >= 0) {
         this.change("", () -> this.route.remove(i));
         this.select(Math.min(i, this.route.size() - 1));
      }
   }

   private void flag(Point p, int flag) {
      this.change("", () -> p.set(flag, !p.has(flag)));
   }

   private void sub(Point p) {
      if (this.route.indexOf(p) <= 0) {
         this.say("The first point can't be a sub point.", Ui.WARN, SHORT);
         return;
      }
      this.change("", () -> {
         p.set(Point.SUB, !p.sub());
         if (p.sub()) {
            this.route.skipAhead = false;
         } else {
            p.set(Point.SUB_LOOK, false);
         }
      });
   }

   private List<Point> subs(Point p) {
      int i = this.route.indexOf(p);
      return p.sub() || i < 0 ? List.of() : List.copyOf(this.route.points().subList(i + 1, this.route.blockEnd(i)));
   }

   private void paint(Point p, int rgb) {
      this.change("color", () -> {
         List<Point> subs = this.subsToo ? this.subs(p) : List.of();
         this.route.pick(p, rgb);
         subs.forEach(s -> this.route.pick(s, rgb));
      });
   }

   private void turn(Point p) {
      this.change("", () -> this.route.toggle(this.route.indexOf(p)));
   }

   private void reposition(Point p) {
      if (this.minecraft.player != null && !this.blocked()) {
         this.feature.editing.move(this.route, p, true);
      }
   }

   private void aim(Point p) {
      this.route.walk.aim(this.route.indexOf(p));
      this.library.changed();
   }

   private void startRename(Point p) {
      this.finishRename(true);
      this.points.show(this.route.indexOf(p) * ROW, ROW);
      this.renaming = p;
      this.rename = this.box("Name", p.name, 256, s -> {
      });
      this.rename.moveCursorToEnd(false);
      this.setFocused(this.rename);
      this.rename.setFocused(true);
   }

   void finishRename(boolean keep) {
      if (this.rename == null) {
         return;
      }
      Point p = this.renaming;
      String now = Texts.clean(this.rename.getValue());
      this.removeWidget(this.rename);
      if (this.getFocused() == this.rename) {
         this.setFocused(null);
      }
      this.rename = null;
      this.renaming = null;
      if (keep && !now.equals(p.name) && this.route != null && this.route.indexOf(p) >= 0) {
         this.change("", () -> p.name = now);
      }
   }

   private void rowMenu(Point p, int x, int y) {
      int i = this.route.indexOf(p);
      this.select(i);
      int own = p.style == null ? 0 : p.style.size();
      Items items = new Items();
      items.add("Go on from here", "", Icon.TARGET, p.on() && !this.route.all, () -> this.aim(p));
      items.add("Rename", "double-click", Icon.PENCIL, () -> this.startRename(p));
      items.add(p.on() ? "Turn off" : "Turn on", "middle-click", p.on() ? Icon.EYE_OFF : Icon.EYE, () -> this.turn(p));
      items.add(p.sub() ? "Make it a main point" : "Make it a sub point", i == 0 ? "first point" : "Shift right-click", Icon.ROUTE, i > 0, () -> this.sub(p));
      items.add("Add a sub point here", "", Icon.PLUS, this.minecraft.player != null, () -> this.addHere(true));
      items.add("Move it in the world", "Shift click", Icon.MOVE, this.minecraft.player != null, () -> this.reposition(p));
      if (p.has(Point.OWN_COLOR)) {
         items.add("Back to the route's color", "", Icon.RESET, () -> this.change("", () -> this.route.unpick(p)));
      }
      items.add("Its own look", own > 0 ? own + " set" : "", Icon.BRUSH, () -> this.go(new SettingsScreen(this, Scope.point(this.route, p))));
      if (own > 0) {
         items.add("Copy look", "", Icon.SHARE, () -> this.say(Scope.point(this.route, p).copy(), TEXT, SHORT));
      }
      if (Scope.copied() != null) {
         items.add("Paste look (" + Scope.copied().size() + ")", "", Icon.DOWNLOAD, () -> {
            this.history().before("");
            this.say(Scope.point(this.route, p).paste(), TEXT, SHORT);
            this.changed();
         });
      }
      String id = this.library.reference(this.route);
      if (id != null) {
         String full = id + this.route.label(i);
         items.add("Copy point ID", full, Icon.SHARE, () -> {
            this.minecraft.keyboardHandler.setClipboard(full);
            this.say("Copied " + full, TEXT, SHORT);
         });
      }
      items.danger("Remove", "Delete", this::remove);
      this.openActions(items, x, y);
   }

   // ----- drawing -----

   /** The route in a card. */
   void drawEditor(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      if (this.rename != null && !this.rename.isFocused()) {
         this.finishRename(true);
      }
      this.card(g, x, y, w, h);
      this.hit(x, y, w, h, () -> {
         this.keysHere = true;
         this.finishRename(true);
      });
      int left = x + 10;
      int right = x + w - 10;
      int ty = y + 9;
      int bx = right - 18;
      Route r = this.route;
      this.small(g, bx, ty, 18, Icon.TRASH, "Delete this route", true, false, this::deleteRoute);
      int sw = this.buttonW("Share", PixelIcons.EXPORT);
      boolean tight = w < 330;
      if (tight) {
         bx -= 22;
         this.small(g, bx, ty, 18, Icon.EXPORT, "Share this route", true, false, () -> this.go(new ExportScreen(this, List.of(r), null)));
      } else {
         bx -= sw + 4;
         this.button(g, bx, ty, sw, 18, "Share", PixelIcons.EXPORT, false, () -> this.go(new ExportScreen(this, List.of(r), null)));
      }
      int own = r.style == null ? 0 : r.style.size();
      this.small(g, bx -= 22, ty, 18, Icon.BRUSH, own > 0 ? "Its own look (" + own + " set)" : "Its own look", true, false, () -> this.go(new SettingsScreen(this, Scope.route(r))));
      if (this.minecraft.level != null) {
         this.small(g, bx -= 22, ty, 18, Icon.EYE, "Hide the menu to see the route", true, false, () -> this.peek = true);
      }
      this.small(g, bx -= 22, ty, 18, Icon.REDO, "Do it again", this.history().canRedo(), false, () -> this.travel(true));
      this.small(g, bx -= 22, ty, 18, Icon.UNDO, "Undo", this.history().canUndo(), false, () -> this.travel(false));
      this.field(g, this.nameBox, left, ty, bx - 6 - left, 18);
      String id = this.prefs.all.showRouteIdsInMenus ? this.library.reference(r) : null;
      if (id != null && !this.nameBox.isFocused()) {
         this.rightText(g, id, bx - 13, ty + 6, DIM);
      }

      int side = Math.min(SIDE, w * 2 / 5);
      int top = ty + 25;
      int bottom = y + h - 9;
      int lw = right - side - 14 - left;
      this.drawPoints(g, left, top, lw, bottom - 24 - top);
      boolean can = this.minecraft.player != null;
      String add = lw - 22 >= this.buttonW("Add a point where I stand", PixelIcons.PLUS) ? "Add a point where I stand" : "Add a point";
      this.button(g, left, bottom - 19, lw - 23, add, PixelIcons.PLUS, false, can, () -> this.addHere(false));
      this.small(g, left + lw - 19, bottom - 19, 19, Icon.TAG, "Add a point with a name", can, false, this::addNamed);
      this.drawSide(g, right - side, top, side, bottom - top);
   }

   private void texts() {
      if (this.textVersion == this.route.version && this.textRoute == this.route && this.labels.size() == this.route.size()) {
         return;
      }
      this.textVersion = this.route.version;
      this.textRoute = this.route;
      this.labels.clear();
      int main = 0;
      int sub = 0;
      for (Point p : this.route.points()) {
         sub = p.sub() ? sub + 1 : 0;
         main += p.sub() ? 0 : 1;
         this.labels.add(main + (sub > 0 ? "." + sub : ""));
      }
   }

   private void drawPoints(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      Route r = this.route;
      this.texts();
      this.listY = y;
      this.listH = h;
      if (r.size() == 0) {
         this.centerText(g, "No points yet", x, y + h / 2 - 10, w, TEXT);
         this.centerText(g, "Stand somewhere and add one", x, y + h / 2 + 3, w, DIM);
         return;
      }
      int from = this.dragging ? r.indexOf(this.pressed) : -1;
      int size = this.dragging ? this.block() : 0;
      if (this.dragging) {
         if (this.dragAt < y + 12) {
            this.points.show(this.points.offset() - 5, 1);
         } else if (this.dragAt > y + h - 12) {
            this.points.show(this.points.offset() + h + 5, 1);
         }
      }
      int top = this.beginScroll(g, this.points, x, y, w, h);
      this.rowsY = top;
      if (this.dragging) {
         this.dropAt = this.drop(this.dragAt);
      }
      int first = Math.max(0, (y - top) / ROW - size);
      int last = Math.min(r.size() - 1, (y + h - top) / ROW + size);
      for (int i = first; i <= last; i++) {
         if (this.dragging) {
            if (i < from || i >= from + size) {
               int slot = i > from ? i - size : i;
               this.row(g, i, x, top + (slot >= this.dropAt ? slot + size : slot) * ROW, w);
            }
         } else {
            this.row(g, i, x, top + i * ROW, w);
         }
      }
      if (this.dragging) {
         Draw.roundOutline(g, x, top + this.dropAt * ROW, w, size * ROW, Math.min(Theme.radius(), 6), Theme.accent());
         int dy = this.dragAt - ROW / 2;
         Draw.roundFill(g, x, dy, w, size * ROW, Math.min(Theme.radius(), 6), Theme.raised());
         for (int k = 0; k < size; k++) {
            this.row(g, from + k, x, dy + k * ROW, w);
         }
      }
      this.endScroll(g, this.points, r.size() * ROW);
   }

   private void row(GuiGraphicsExtractor g, int i, int x, int y, int w) {
      Route r = this.route;
      Point p = r.get(i);
      boolean chosen = p == this.selected;
      boolean over = !this.dragging && this.over(x, y, w, ROW);
      if (chosen || over) {
         Draw.roundFill(g, x, y, w, ROW - 1, Math.min(Theme.radius(), 6), chosen ? Theme.raised() : Theme.fade(Theme.raised(), 0.5F));
      }
      int now = r.walk.index();
      boolean current = !r.all && i == now;
      boolean faint = !p.on() || !r.all && i < now;
      int ink = current ? LIGHT : faint ? DIM : TEXT;
      String n = this.labels.get(i);
      int inner = x + (p.sub() ? 14 : 0);
      Fonts.text(g, this.font, n, inner + 13 - Fonts.width(this.font, n) / 2, y + 6, current ? LIGHT : DIM, false);
      int dot = inner + 27;
      Draw.roundFill(g, dot, y + 6, 7, 7, 3, 0xFF000000 | p.color);
      if (p.has(Point.OWN_COLOR)) {
         Draw.roundOutline(g, dot - 1, y + 5, 9, 9, 4, 0x90FFFFFF);
      }
      if (!this.dragging) {
         this.hitAny(x, y, w, ROW, b -> this.pressRow(p, b));
      }
      int tx = dot + 13;
      if (p == this.renaming) {
         this.field(g, this.rename, tx - 5, y + 1, x + w - tx + 3, ROW - 3);
         return;
      }
      int end = x + w - 7;
      String coords = p.x() + ", " + p.y() + ", " + p.z();
      if (w > 170 || p.name.isEmpty()) {
         this.rightText(g, coords, end, y + 6, DIM);
         end -= Fonts.width(this.font, coords) + 6;
      }
      if (!p.on()) {
         this.rightText(g, "off", end, y + 6, Ui.BAD);
         end -= Fonts.width(this.font, "off") + 5;
      }
      List<Kinds> kinds = p.has(Point.DUNGEON) ? Kinds.of(p) : List.of();
      for (int k = 0; k < Math.min(2, kinds.size()); k++) {
         kinds.get(k).icon.draw(g, end - 14, y + 1, LIGHT);
         end -= 15;
      }
      styled(g, this.font, p.name.isEmpty() ? (p.sub() ? "Sub point" : "Point " + n) : p.name, tx, y + 6, end - tx, ink);
      if (over) {
         String does = this.summary(p, current);
         if (!does.isEmpty()) {
            this.tip(does);
         }
      }
   }

   private String summary(Point p, boolean current) {
      List<String> does = new ArrayList<>();
      if (current) {
         does.add("You are here");
      }
      if (p.radius > 0) {
         does.add("Reach " + Texts.number(p.radius));
      }
      if (p.has(Point.BEHIND_WALLS)) {
         does.add("Needs line of sight");
      }
      if (this.dungeon()) {
         if (p.has(Point.ON_MINE)) {
            does.add("Mine");
         }
         if (p.has(Point.ON_CLICK)) {
            does.add("Click");
         }
         if (p.has(Point.ON_STAND)) {
            does.add("Stand");
         }
         Kinds.of(p).forEach(k -> does.add(k.label));
      }
      if (p.sub() && p.has(Point.TINY)) {
         does.add("Tiny");
      }
      if (p.sub() && p.has(Point.FILLED)) {
         does.add("Filled");
      }
      if (p.sub() && p.has(Point.GONE_WITH_PARENT)) {
         does.add("Hides with its main point");
      }
      if (p.style != null && !p.style.isEmpty()) {
         does.add("Own look");
      }
      return String.join(", ", does);
   }

   private void pressRow(Point p, int button) {
      this.keysHere = true;
      if (this.renaming != p) {
         this.finishRename(true);
      }
      int i = this.route.indexOf(p);
      boolean shift = this.minecraft.hasShiftDown();
      if (button == 2) {
         this.select(i);
         this.turn(p);
      } else if (button == 1) {
         if (shift) {
            this.select(i);
            this.sub(p);
         } else {
            this.rowMenu(p, (int)this.clickX, (int)this.clickY);
         }
      } else if (button == 0) {
         if (shift) {
            this.reposition(p);
         } else if (this.doubleClick() && p == this.selected) {
            this.startRename(p);
         } else {
            this.select(i);
            this.pointTab = true;
            this.pressed = p;
            this.pressY = this.clickY;
            this.dragVertical(my -> {
               this.dragAt = (int)my;
               this.dragging |= Math.abs(my - this.pressY) >= 4;
            });
         }
      }
   }

   // ----- the side -----

   private void drawSide(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      this.seg(g, x, y, w, 17, new String[]{"Route", "Point"}, this.pointTab ? 1 : 0, i -> {
         if (i == 1 && this.selected == null) {
            if (this.route.size() == 0) {
               return;
            }
            this.select(Math.clamp(this.route.walk.index(), 0, this.route.size() - 1));
         }
         this.pointTab = i == 1;
         this.side.top();
      });
      int top = this.beginScroll(g, this.side, x, y + 22, w, h - 22);
      int end = this.pointTab && this.selected != null ? this.pointSide(g, x, top, w) : this.routeSide(g, x, top, w);
      this.endScroll(g, this.side, end - top);
   }

   private int routeSide(GuiGraphicsExtractor g, int x, int y, int w) {
      Route r = this.route;
      if (r.size() > 1) {
         this.drawMap(g, x, y, w);
         y += MAP + 5;
      }
      int mode = List.of(COLOR_MODES).indexOf(r.colors);
      this.choice(g, x, y, w, "Colors", COLORS, mode, i -> this.change("", () -> r.colors(COLOR_MODES[i])));
      y += 20;
      if (r.colors == Route.Colors.STATIC) {
         this.swatch(g, x, y, w, "Color", () -> r.single, c -> r.single = c);
         y += 20;
      } else if (r.colors == Route.Colors.AUTO) {
         this.fit(g, "From, to", x, y + 7, w - 44, TEXT);
         this.color(g, x + w - 38, y + 3, 17, 14, false, () -> 0xFF000000 | r.start, c -> this.change("start", () -> r.start = c & 0xFFFFFF));
         this.color(g, x + w - 17, y + 3, 17, 14, false, () -> 0xFF000000 | r.end, c -> this.change("end", () -> r.end = c & 0xFFFFFF));
         y += 20;
      }
      this.toggle(g, x, y, w, "In order", !r.all, v -> this.change("", () -> r.all = !v));
      y += 20;
      if (!r.all) {
         this.toggle(g, x, y, w, "Skip ahead", r.skipAhead, v -> this.change("", () -> r.skipAhead = v));
         y += 20;
      }
      // The steps get wider to the right: most routes stay under 10 blocks, but 100 has to be possible.
      double most = Point.MAX_RADIUS - 0.5;
      this.slider(g, x, y, w, "Reach", Texts.number(r.radius()) + (r.radius() == 1 ? " block" : " blocks"), 0, 1, 0, () -> Math.sqrt((r.radius() - 0.5) / most), v -> {
         double to = Math.round((0.5 + v * v * most) * 2) / 2.0;
         if (to != r.radius()) {
            this.change("radius", () -> {
               r.radius(to);
               r.radiusFrom = "CUSTOM";
            });
         }
      });
      y += 30;
      if (!r.all) {
         this.button(g, x, y, w, 19, "Start over", null, false, () -> {
            r.walk.restart();
            this.library.changed();
         });
         y += 19;
      }
      return y;
   }

   private void swatch(GuiGraphicsExtractor g, int x, int y, int w, String name, java.util.function.IntSupplier get, java.util.function.IntConsumer set) {
      this.fit(g, name, x, y + 7, w - 44, TEXT);
      this.color(g, x + w - 26, y + 3, 26, 14, false, () -> 0xFF000000 | get.getAsInt(), c -> this.change("color", () -> set.accept(c & 0xFFFFFF)));
   }

   private int pointSide(GuiGraphicsExtractor g, int x, int y, int w) {
      Route r = this.route;
      Point p = this.selected;
      int i = this.index();
      int cell = (w - 6) / 3;
      for (int k = 0; k < 3; k++) {
         int fx = x + k * (cell + 3);
         this.field(g, this.at[k], fx, y, cell, 17);
         if (this.over(fx, y, cell, 17)) {
            this.tip("XYZ".charAt(k) + ": type, or use the mouse wheel");
         }
      }
      y += 21;
      boolean can = this.minecraft.player != null;
      this.button(g, x, y, w, "Move to where I stand", null, false, can, this::moveHere);
      y += 22;
      this.button(g, x, y, w, "Move it in the world", null, false, can, () -> this.reposition(p));
      y += 23;
      this.fit(g, "Color", x, y + 7, w - 50, TEXT);
      this.color(g, x + w - 26, y + 3, 26, 14, false, () -> 0xFF000000 | p.color, c -> this.paint(p, c & 0xFFFFFF));
      if (p.has(Point.OWN_COLOR)) {
         this.small(g, x + w - 45, y + 2, 16, Icon.RESET, "Back to the route's color", true, false, () -> this.change("", () -> r.unpick(p)));
      }
      y += 20;
      if (!this.subs(p).isEmpty()) {
         this.toggle(g, x, y, w, "Color sub points too", this.subsToo, v -> this.subsToo = v);
         y += 20;
      }
      this.toggle(g, x, y, w, "Shown", p.on(), v -> this.turn(p));
      y += 20;
      if (i > 0) {
         this.toggle(g, x, y, w, "Sub point", p.sub(), v -> this.sub(p));
         y += 20;
      }
      y = this.flags(g, x, y, w, "Needs line of sight", Point.BEHIND_WALLS);
      if (p.sub()) {
         y = this.flags(g, x, y, w, "Hide with main point", Point.GONE_WITH_PARENT);
         y = this.flags(g, x, y, w, "Filled", Point.FILLED);
         y = this.flags(g, x, y, w, "Tiny", Point.TINY);
      }
      if (this.dungeon()) {
         y += 3;
         this.label(g, "Done when you", x, y);
         y += 9;
         y = this.flags(g, x, y, w, "Mine it", Point.ON_MINE);
         y = this.flags(g, x, y, w, "Click it", Point.ON_CLICK);
         y = this.flags(g, x, y, w, "Stand on it", Point.ON_STAND);
         if (r.steps() && !p.sub()) {
            y = this.flags(g, x, y, w, "In any order", Point.ANY_ORDER);
         }
         y += 3;
         this.label(g, "What it is", x, y);
         y += 12;
         int size = Math.min(24, (w - 9) / 4);
         for (Kinds k : Kinds.values()) {
            int n = k.ordinal();
            this.small(g, x + n % 4 * (size + 3), y + n / 4 * (size + 3), size, k.icon, k.label, true, p.has(k.flag), () -> this.flag(p, k.flag));
         }
         y += (size + 3) * 2 + 3;
      }
      y += 3;
      if (!r.all && p.on()) {
         this.button(g, x, y, w, 19, "Go on from here", null, false, () -> this.aim(p));
         y += 22;
      }
      int own = p.style == null ? 0 : p.style.size();
      this.button(g, x, y, w, 19, own > 0 ? "Its own look (" + own + ")" : "Its own look", null, false, () -> this.go(new SettingsScreen(this, Scope.point(r, p))));
      y += 22;
      this.button(g, x, y, w, 19, "Remove", PixelIcons.TRASH, false, this::remove);
      return y + 19;
   }

   private int flags(GuiGraphicsExtractor g, int x, int y, int w, String name, int flag) {
      Point p = this.selected;
      this.toggle(g, x, y, w, name, p.has(flag), v -> this.flag(p, flag));
      return y + 20;
   }

   /** The route from above, north up. */
   private void drawMap(GuiGraphicsExtractor g, int x, int y, int w) {
      Route r = this.route;
      Draw.roundFill(g, x, y, w, MAP, Math.min(Theme.radius(), 7), Theme.sunken());
      if (this.mapVersion != r.version || this.mapRoute != r || this.mapW != w) {
         this.mapVersion = r.version;
         this.mapRoute = r;
         this.mapW = w;
         this.map = this.layMap(w);
      }
      QuadBatch b = QuadBatch.begin();
      int[] m = this.map;
      int n = m.length / 2;
      int now = r.all ? -1 : r.walk.index();
      for (int i = 0; i + 1 < n; i++) {
         line(b, x + m[i * 2], y + m[i * 2 + 1], x + m[i * 2 + 2], y + m[i * 2 + 3], i < now ? LIGHT : Theme.accent());
      }
      int each = Math.max(1, n / 60);
      for (int i = 0; i < n; i += each) {
         b.fill(x + m[i * 2] - 1, y + m[i * 2 + 1] - 1, x + m[i * 2] + 2, y + m[i * 2 + 1] + 2, LIGHT);
      }
      int mark = this.selected != null ? this.index() : now;
      if (mark >= 0 && mark < n) {
         b.fill(x + m[mark * 2] - 2, y + m[mark * 2 + 1] - 2, x + m[mark * 2] + 3, y + m[mark * 2 + 1] + 3, 0xFFFFFFFF);
      }
      b.submit(g);
   }

   private int[] layMap(int w) {
      Route r = this.route;
      int n = Math.min(400, r.size());
      double x0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, z0 = Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
      for (int i = 0; i < n; i++) {
         Point p = r.get(i);
         x0 = Math.min(x0, p.x());
         x1 = Math.max(x1, p.x());
         z0 = Math.min(z0, p.z());
         z1 = Math.max(z1, p.z());
      }
      double k = Math.min((w - 20) / Math.max(1, x1 - x0), (MAP - 18) / Math.max(1, z1 - z0));
      int[] out = new int[n * 2];
      for (int i = 0; i < n; i++) {
         out[i * 2] = (int)Math.round(w / 2.0 + (r.get(i).x() - (x0 + x1) / 2) * k);
         out[i * 2 + 1] = (int)Math.round(MAP / 2.0 + (r.get(i).z() - (z0 + z1) / 2) * k);
      }
      return out;
   }

   /** A line one pixel wide, in as few pieces as its slope allows. */
   private static void line(QuadBatch b, int x0, int y0, int x1, int y1, int color) {
      int dx = Math.abs(x1 - x0);
      int dy = Math.abs(y1 - y0);
      int steps = Math.min(dx, dy) + 1;
      for (int i = 0; i < steps; i++) {
         double a = (double)i / steps;
         double c = (double)(i + 1) / steps;
         int ax = (int)Math.round(x0 + (x1 - x0) * a), cx = (int)Math.round(x0 + (x1 - x0) * c);
         int ay = (int)Math.round(y0 + (y1 - y0) * a), cy = (int)Math.round(y0 + (y1 - y0) * c);
         if (dx >= dy) {
            b.fill(Math.min(ax, cx), ay, Math.max(ax, cx) + 1, ay + 1, color);
         } else {
            b.fill(ax, Math.min(ay, cy), ax + 1, Math.max(ay, cy) + 1, color);
         }
      }
   }

   /** The menu is out of the way: only a button to bring it back. */
   void drawPeek(GuiGraphicsExtractor g) {
      int bw = this.buttonW("Show the menu", PixelIcons.EYE);
      int bx = (this.width - bw) / 2;
      this.button(g, bx, 8, bw, 19, "Show the menu", PixelIcons.EYE, true, () -> this.peek = false);
   }

   // ----- dragging -----

   private int block() {
      int i = this.route.indexOf(this.pressed);
      return this.pressed.sub() ? 1 : this.route.blockEnd(i) - i;
   }

   /** Where the dragged rows would start, counted without them. */
   private int drop(double my) {
      int from = this.route.indexOf(this.pressed);
      int size = this.block();
      int slot = Math.clamp(Math.round(((float)my - this.rowsY - ROW / 2F) / ROW), 0, this.route.size() - size);
      if (this.pressed.sub()) {
         int main = this.route.main(from);
         return Math.clamp(slot, main + 1, this.route.blockEnd(main) - 1);
      }
      // Between two main points, never into one's sub points: the nearer end counts.
      List<Point> rest = new ArrayList<>(this.route.points());
      rest.subList(from, from + size).clear();
      if (slot < rest.size() && rest.get(slot).sub()) {
         int a = slot;
         int b = slot;
         while (a > 0 && rest.get(a).sub()) {
            a--;
         }
         while (b < rest.size() && rest.get(b).sub()) {
            b++;
         }
         slot = slot - a <= b - slot ? a : b;
      }
      return slot;
   }

   /** Call when the button is let go. */
   void dropPoint() {
      if (this.dragging) {
         Point p = this.pressed;
         int from = this.route.indexOf(p);
         int size = this.block();
         int to = this.drop(this.dragAt);
         this.dragging = false;
         if (to != from) {
            this.change("", () -> this.route.move(from, p.sub() || to < from ? to : to + size - 1));
         }
         this.select(this.route.indexOf(p));
      }
      this.pressed = null;
   }

   // ----- input -----

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      if (!this.popupOpen() && this.pointTab && this.selected != null && !this.peek) {
         for (int i = 0; i < 3; i++) {
            if (Ui.in(mx, my, this.at[i].getX() - 7, this.at[i].getY() - 5, this.at[i].getWidth() + 13, 17)) {
               int now = i == 0 ? this.selected.x() : i == 1 ? this.selected.y() : this.selected.z();
               this.at[i].setFocused(false);
               this.place(i, now + (sy > 0 ? 1 : -1));
               return true;
            }
         }
      }
      return super.mouseScrolled(mx, my, sx, sy);
   }

   boolean editorKey(KeyEvent e, boolean typing) {
      int key = e.key();
      if (this.rename != null && this.getFocused() == this.rename) {
         if (enter(e) || key == InputConstants.KEY_ESCAPE) {
            this.finishRename(key != InputConstants.KEY_ESCAPE);
            return true;
         }
         return false;
      }
      if (typing && enter(e)) {
         this.setFocused(null);
         this.fill();
         return true;
      }
      if (this.route != null && e.hasControlDown() && (key == InputConstants.KEY_Z || key == InputConstants.KEY_Y)) {
         this.travel(key == InputConstants.KEY_Y || e.hasShiftDown());
         return true;
      }
      if (typing || !this.keysHere || this.route == null || this.route.size() == 0) {
         return false;
      }
      int i = this.index();
      switch (key) {
         case InputConstants.KEY_UP -> this.select(i < 0 ? this.route.size() - 1 : Math.max(0, i - 1));
         case InputConstants.KEY_DOWN -> this.select(Math.min(i + 1, this.route.size() - 1));
         case InputConstants.KEY_HOME -> this.select(0);
         case InputConstants.KEY_END -> this.select(this.route.size() - 1);
         case InputConstants.KEY_DELETE -> this.remove();
         case org.lwjgl.sdl.SDLScancode.SDL_SCANCODE_APPLICATION -> {
            if (this.selected != null) {
               this.rowMenu(this.selected, this.x + this.w / 2, Math.clamp(this.rowsY + (i + 1) * ROW, this.listY, this.listY + this.listH));
            }
         }
         default -> {
            if (!enter(e) || this.selected == null) {
               return false;
            }
            this.startRename(this.selected);
         }
      }
      return true;
   }

   @Override
   public void removed() {
      this.finishRename(true);
      super.removed();
   }
}
