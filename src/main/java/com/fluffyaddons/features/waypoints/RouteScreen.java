package com.fluffyaddons.features.waypoints;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.util.FormattedCharSequence;

/** The editor of one route: its settings on the left, its waypoints on the right. */
final class RouteScreen extends Menu {
   private static final int ROW = 22;
   private static final int SIDE = 156;
   private static final int LIST_X = EDGE + SIDE + EDGE;
   private static final int TOP = 42;
   private static final int SUB_GREEN = 0xFF58C878;
   private static final int ON_ACTION = 0xFF4A3795;
   private static final int ON_STYLE = 0xFF2D6B3E;
   private static final long MESSAGE_MS = 2500;

   /** A small switch at the right side of the selected row. */
   private record Toggle(String name, int flag, Icon icon, int color) {
   }

   private static final Toggle DEPTH = new Toggle("Line of sight only", Point.BEHIND_WALLS, Icon.DEPTH, ON_ACTION);
   private static final List<Toggle> ACTIONS = List.of(DEPTH, new Toggle("Mine to skip", Point.ON_MINE, Icon.MINE, ON_ACTION),
      new Toggle("Interact to skip", Point.ON_CLICK, Icon.CLICK, ON_ACTION), new Toggle("Stand to skip", Point.ON_STAND, Icon.STAND, ON_ACTION));
   private static final List<Toggle> STYLES = List.of(new Toggle("Hide after parent is reached", Point.GONE_WITH_PARENT, Icon.HIDE, ON_STYLE),
      new Toggle("Filled", Point.FILLED, Icon.FILLED, ON_STYLE), new Toggle("Tiny", Point.TINY, Icon.SMALL, ON_STYLE));

   private final Route route;
   private final History history;
   private final Scroll scroll = new Scroll();
   private final Scroll side = new Scroll();
   private final Map<AbstractWidget, Integer> sideHome = new LinkedHashMap<>();
   private Point selected;
   private boolean peek;
   private int bottom;

   private EditBox nameBox;
   private final EditBox[] at = new EditBox[3];
   private Knob undo;
   private Knob redo;
   private Knob moveHere;
   private boolean filling;
   private String wrong = "";

   /** The waypoint whose name is being typed in its row. */
   private EditBox rename;
   private Point renaming;
   private Point typesOf;

   private Point pressed;
   private double pressY;
   private boolean dragging;
   private int dropAt;

   /** Row labels, made again when the route changes. */
   private int textVersion = -1;
   private final List<String> labels = new ArrayList<>();
   private int coordsX;

   RouteScreen(Screen parent, Route route) {
      super("Edit route", parent);
      this.route = Editing.saved(route);
      this.history = new History(this.route);
   }

   boolean exists() {
      return this.library.get(this.route.id) == this.route || this.library.temporaries().contains(this.route);
   }

   void select(int i) {
      this.finishRename(true);
      this.typesOf = null;
      this.selected = i >= 0 && i < this.route.size() ? this.route.get(i) : null;
      this.fillPlace();
      if (this.selected != null && this.bottom > 0) {
         this.scroll.show(i * ROW, i * ROW + ROW);
      }
      this.states();
   }

   private int index() {
      return this.selected == null ? -1 : this.route.indexOf(this.selected);
   }

   private boolean dungeon() {
      return this.route.dungeon || Zones.isCatacombs(this.route.zone());
   }

   private void change(String what, Runnable change) {
      this.history.before(what);
      change.run();
      this.changed();
   }

   private void changed() {
      this.route.changed();
      this.library.edited(this.route);
      this.library.changed();
      if (this.selected != null && this.index() < 0) {
         this.selected = null;
      }
      this.fillPlace();
      this.states();
   }

   // ----- building -----

   @Override
   protected void init() {
      this.sideHome.clear();
      this.rename = null;
      this.renaming = null;
      if (this.peek) {
         this.bottom = this.height - FOOTER - EDGE;
         this.head();
         return;
      }
      this.head();
      List<Foot> feet = feet(
         foot("Add", Icon.PLUS, () -> this.addHere(false)),
         foot("Add Named", Icon.TAG, this::addNamed),
         foot("Export", Icon.EXPORT, () -> this.go(new ExportScreen(this, List.of(this.route), null))),
         foot("Remove", Icon.TRASH, this::remove),
         new Foot(new Knob(0, 0, 0, "", () -> this.step(-1)).icon(Icon.UP).hint("Move up"), 24),
         new Foot(new Knob(0, 0, 0, "", () -> this.step(1)).icon(Icon.DOWN).hint("Move down"), 24));
      this.bottom = this.height - this.footer(feet, foot("Done", null, this::onClose)) - EDGE;
      this.sidebar();
      this.scroll.size(this.bottom - TOP - 4, this.route.size() * ROW);
      this.states();
   }

   private void head() {
      int right = this.width - EDGE;
      int own = this.route.style == null ? 0 : this.route.style.size();
      String look = own > 0 ? "Appearance (" + own + ")" : "Appearance";
      String peekText = this.peek ? "Show list" : "Peek";
      int lookW = this.font.width("Appearance (99)") + 36;
      int peekW = this.font.width("Show list") + 36;
      boolean small = this.font.width(this.titleText()) + 24 + lookW + peekW + GAP + EDGE * 2 > this.width - EDGE;
      lookW = small ? 24 : lookW;
      peekW = small ? 24 : peekW;
      Knob appearance = new Knob(right - lookW, 10, lookW, small ? "" : look, () -> this.go(new SettingsScreen(this, Scope.route(this.route)))).icon(Icon.BRUSH);
      this.add(small ? appearance.hint(look) : appearance);
      if (this.minecraft.level != null) {
         Knob eye = new Knob(right - lookW - GAP - peekW, 10, peekW, small ? "" : peekText, () -> {
            this.peek = !this.peek;
            this.rebuildWidgets();
         }).icon(this.peek ? Icon.EYE_OFF : Icon.EYE);
         this.add(small ? eye.hint(peekText) : eye);
      }
   }

   private String titleText() {
      String id = this.prefs.all.showRouteIdsInMenus ? this.library.reference(this.route) : null;
      return "Edit: " + (id == null ? "" : id + " · ") + this.route.name;
   }

   private <T extends AbstractWidget> T put(T widget, int y) {
      this.sideHome.put(widget, y);
      return widget;
   }

   private Knob side(int x, int y, int w, String label, Runnable run) {
      return this.put(this.add(new Knob(x, 0, w, label, run)), y);
   }

   private void sidebar() {
      int x = EDGE + GAP;
      int w = SIDE - EDGE;
      int y = GAP;
      Route r = this.route;
      this.nameBox = this.put(this.field(x, 0, w - 52, r.name, "Name", 64), y);
      this.nameBox.setResponder(s -> {
         if (!this.filling) {
            this.change("name", () -> r.name = Texts.clean(s));
         }
      });
      this.undo = this.side(x + w - 48, y, 22, "", () -> this.travel(false)).icon(Icon.UNDO).flat().hint("Undo");
      this.redo = this.side(x + w - 22, y, 22, "", () -> this.travel(true)).icon(Icon.REDO).flat().hint("Redo");
      y += 28;
      String mode = switch (r.colors) {
         case MANUAL -> "Color";
         case AUTO -> "Gradient";
         case STATIC -> "One";
      };
      this.side(x, y, w, "Color: " + mode, () -> {
         this.change("", () -> r.colors(switch (r.colors) {
            case MANUAL -> Route.Colors.AUTO;
            case AUTO -> Route.Colors.STATIC;
            case STATIC -> Route.Colors.MANUAL;
         }));
         this.rebuildWidgets();
      });
      y += 24;
      if (r.colors == Route.Colors.STATIC) {
         this.side(x, y, w, "One color", () -> this.color("Route Color", r.single, c -> r.single = c)).chip(() -> r.single);
         y += 24;
      } else if (r.colors == Route.Colors.AUTO) {
         int half = (w - 4) / 2;
         this.side(x, y, half, "Start", () -> this.color("Gradient Start Color", r.start, c -> r.start = c)).chip(() -> r.start);
         this.side(x + w - half, y, half, "End", () -> this.color("Gradient End Color", r.end, c -> r.end = c)).chip(() -> r.end);
         y += 24;
      }
      this.side(x, y, w, "Mode: " + (r.all ? "Static" : "Sequence"), () -> {
         this.change("", () -> r.all = !r.all);
         this.rebuildWidgets();
      });
      y += 28;
      this.radiusY = y;
      this.side(x, y, 24, "-", () -> this.radius(-0.5)).hint("-0.5 blocks");
      this.side(x + w - 24, y, 24, "+", () -> this.radius(0.5)).hint("+0.5 blocks");
      y += 28;
      this.side(x, y, w, "Skip Ahead: " + (r.skipAhead ? "ON" : "OFF"), () -> {
         this.change("", () -> r.skipAhead = !r.skipAhead);
         this.rebuildWidgets();
      });
      y += 28;
      int cell = (w - 8) / 3;
      for (int i = 0; i < 3; i++) {
         int axis = i;
         this.at[i] = this.put(this.field(x + i * (cell + 4), 0, i == 2 ? w - 2 * (cell + 4) : cell, "", "XYZ".substring(i, i + 1), 9), y);
         this.at[i].setResponder(s -> this.typed(axis, s));
      }
      y += 28;
      this.moveHere = this.side(x, y, w, "Move Waypoint Here", this::moveHere).icon(Icon.PIN);
      y += 28;
      int view = this.bottom - TOP;
      this.side.size(view, y + BUTTON + GAP);
      this.side(x, this.side.needed() ? y : view - GAP - BUTTON, w, "Reset Progress", () -> {
         r.walk.restart();
         this.library.changed();
      }).icon(Icon.RESET);
      this.fillPlace();
   }

   private int radiusY;

   /** Moves the left side with its scroll bar; what doesn't fit whole is hidden. */
   private void placeSide() {
      this.sideHome.forEach((widget, home) -> {
         int y = TOP + home - this.side.at;
         widget.setY(y);
         widget.visible = y >= TOP && y + BUTTON <= this.bottom;
      });
   }

   /** Which buttons can be pressed now. */
   private void states() {
      if (this.undo == null) {
         return;
      }
      this.undo.active = this.history.canUndo();
      this.redo.active = this.history.canRedo();
      this.moveHere.active = this.selected != null && this.minecraft.player != null;
      for (EditBox box : this.at) {
         box.active = this.selected != null;
         box.setEditable(this.selected != null);
      }
   }

   private void travel(boolean again) {
      int i = this.index();
      this.finishRename(false);
      if (again ? this.history.redo() : this.history.undo()) {
         this.selected = i >= 0 && i < this.route.size() ? this.route.get(i) : null;
         this.changed();
         this.rebuildWidgets();
      }
   }

   // ----- the left side -----

   private void color(String title, int now, java.util.function.IntConsumer set) {
      this.go(new ColorScreen(this, title, now, c -> this.change("", () -> set.accept(c))));
   }

   private void radius(double by) {
      this.change("radius", () -> {
         this.route.radius(this.route.radius() + by);
         this.route.radiusFrom = "CUSTOM";
      });
   }

   private void fillPlace() {
      if (this.at[0] == null) {
         return;
      }
      this.filling = true;
      Point p = this.selected;
      int[] now = p == null ? null : new int[]{p.x(), p.y(), p.z()};
      for (int i = 0; i < 3; i++) {
         String s = now == null ? "" : String.valueOf(now[i]);
         // (While you type "-" or nothing the box is left alone.)
         if (!this.at[i].isFocused() || now == null || !s.equals(String.valueOf(number(this.at[i].getValue())))) {
            this.at[i].setValue(s);
         }
      }
      if (!this.nameBox.isFocused()) {
         this.nameBox.setValue(this.route.name);
      }
      this.wrong = "";
      this.filling = false;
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
      this.wrong = n != null ? "" : "XYZ".charAt(axis) + (s.isBlank() ? " coordinate is required." : " coordinate must be a whole number.");
      if (n != null) {
         this.place(axis, n);
      }
   }

   private void place(int axis, int to) {
      Point p = this.selected;
      this.change("place" + axis, () -> p.block(axis == 0 ? to : p.x(), axis == 1 ? to : p.y(), axis == 2 ? to : p.z()));
   }

   private boolean blocked() {
      if (Editing.canPlace(this.library, this.route)) {
         return false;
      }
      this.say("Enter this route's dungeon room to add or move waypoints.", ORANGE, MESSAGE_MS);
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

   // ----- what the buttons and the row menu do -----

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
      if (sub) {
         this.rebuildWidgets();
      }
   }

   private void addNamed() {
      if (this.minecraft.player != null && !this.blocked()) {
         this.go(new NameScreen(this, this.route, Waypoints.under(this.minecraft), null));
      }
   }

   /** Called by the dialog that asks for a name. */
   void addedNamed(Point p) {
      this.select(this.route.indexOf(p));
   }

   void beforeNamed() {
      this.history.before("");
   }

   private void remove() {
      int i = this.index();
      if (i < 0) {
         return;
      }
      this.change("", () -> this.route.remove(i));
      this.select(Math.min(i, this.route.size() - 1));
   }

   private void step(int by) {
      int i = this.index();
      if (i >= 0) {
         this.change("", () -> this.route.step(i, by));
         this.select(this.index());
      }
   }

   private void flag(Point p, int flag) {
      this.change("", () -> p.set(flag, !p.has(flag)));
   }

   private void sub(Point p) {
      int i = this.route.indexOf(p);
      if (i <= 0) {
         this.say("The first waypoint can't be a subwaypoint.", ORANGE, MESSAGE_MS);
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
      this.rebuildWidgets();
   }

   private void pickColor(Point p) {
      int i = this.route.indexOf(p);
      List<Point> subs = p.sub() ? List.of() : List.copyOf(this.route.points().subList(i + 1, this.route.blockEnd(i)));
      this.go(new ColorScreen(this, "Waypoint " + this.route.label(i) + " Color", p.color, !subs.isEmpty(), (c, withSubs) -> this.change("", () -> {
         this.route.pick(p, c);
         if (withSubs) {
            subs.forEach(s -> this.route.pick(s, c));
         }
      })));
   }

   private void startRename(Point p) {
      this.finishRename(true);
      int i = this.route.indexOf(p);
      this.scroll.show(i * ROW, i * ROW + ROW);
      this.renaming = p;
      int x = LIST_X + 2 + this.coordsX + this.font.width(coords(p)) + GAP;
      EditBox box = this.field(x - 4, 0, Math.max(60, this.width - EDGE - 6 - x), p.name, "", 256);
      box.moveCursorToEnd(false);
      box.addFormatter((visible, offset) -> this.colored(visible));
      this.rename = box;
      this.setFocused(box);
   }

   /** Colour codes show what they will do, but stay readable. */
   private FormattedCharSequence colored(String visible) {
      var plain = net.minecraft.network.chat.Component.empty();
      var styled = Texts.styled(visible).toFlatList();
      return styled.size() == 1 && styled.getFirst().getString().equals(visible) ? styled.getFirst().getVisualOrderText()
         : plain.append(net.minecraft.network.chat.Component.literal(visible).withStyle(styled.isEmpty() ? net.minecraft.network.chat.Style.EMPTY
            : styled.getLast().getStyle())).getVisualOrderText();
   }

   private void finishRename(boolean keep) {
      if (this.rename == null) {
         return;
      }
      Point p = this.renaming;
      String now = Texts.clean(this.rename.getValue());
      this.removeWidget(this.rename);
      this.rename = null;
      this.renaming = null;
      if (keep && !now.equals(p.name) && this.route.indexOf(p) >= 0) {
         this.change("", () -> p.name = now);
      }
   }

   private void rowMenu(Point p, int x, int y) {
      int i = this.route.indexOf(p);
      this.select(i);
      int own = p.style == null ? 0 : p.style.size();
      Popup.Items items = new Popup.Items();
      items.add("Set current here", "", Icon.TARGET, p.on() && !this.route.all, () -> {
         this.route.walk.aim(i);
         this.library.changed();
      });
      items.add("Rename", "double-click", Icon.PENCIL, () -> this.startRename(p));
      items.add(p.on() ? "Disable" : "Enable", "middle-click", p.on() ? Icon.EYE_OFF : Icon.EYE, () -> this.turn(p));
      items.add(p.sub() ? "Turn into main waypoint" : "Turn into subwaypoint", i == 0 ? "first waypoint" : "shift-right-click", Icon.ROUTE, i > 0, () -> this.sub(p));
      items.add("Add subwaypoint here", "", Icon.PLUS, this.minecraft.player != null, () -> this.addHere(true));
      items.add("Reposition in world", "shift-click", Icon.MOVE, this.minecraft.player != null, () -> this.reposition(p));
      items.add("Edit color...", "", Icon.BRUSH, () -> this.pickColor(p));
      if (p.has(Point.OWN_COLOR)) {
         items.add("Reset to route color", "shift-click color", Icon.RESET, () -> this.change("", () -> this.route.unpick(p)));
      }
      items.add("Appearance...", own > 0 ? own + " set" : "", Icon.GEAR, () -> this.go(new SettingsScreen(this, Scope.point(this.route, p))));
      if (own > 0) {
         items.add("Copy look", "", Icon.SHARE, () -> this.say(Scope.point(this.route, p).copy(), TEXT, MESSAGE_MS));
      }
      if (Scope.copied() != null) {
         items.add("Paste look (" + Scope.copied().size() + ")", "", Icon.DOWNLOAD, () -> {
            this.history.before("");
            this.say(Scope.point(this.route, p).paste(), TEXT, MESSAGE_MS);
            this.changed();
         });
      }
      if (this.dungeon()) {
         items.add("Waypoint types...", "", Icon.TAG, () -> this.typesOf = p);
      }
      if (this.route.steps() && !p.sub()) {
         items.add(p.has(Point.ANY_ORDER) ? "Do in order" : "Do in any order", "", Icon.PREV_NEXT, () -> this.flag(p, Point.ANY_ORDER));
      }
      String id = this.library.reference(this.route);
      if (id != null) {
         String full = id + this.route.label(i);
         items.add("Copy waypoint ID", full, Icon.SHARE, () -> {
            this.minecraft.keyboardHandler.setClipboard(full);
            this.say("Copied " + full, TEXT, MESSAGE_MS);
         });
      }
      items.danger("Remove", "Delete", this::remove);
      this.popup.open(this.font, items, x, y, 0, EDGE, 4, this.width - EDGE, this.height - 4);
   }

   private void turn(Point p) {
      this.change("", () -> this.route.toggle(this.route.indexOf(p)));
   }

   private void reposition(Point p) {
      if (this.minecraft.player != null && !this.blocked()) {
         this.feature.editing.move(this.route, p, true);
      }
   }

   // ----- rows -----

   private static String coords(Point p) {
      return "(" + p.x() + ", " + p.y() + ", " + p.z() + ")";
   }

   private int rowsTop() {
      return TOP + 2 - this.scroll.at;
   }

   private int rowRight() {
      return this.width - EDGE - 2 - (this.scroll.needed() ? 5 : 0);
   }

   /** The row at a height, or -1. */
   private int rowAt(double mx, double my) {
      if (mx < LIST_X || mx >= this.rowRight() || my < TOP + 2 || my >= this.bottom - 2) {
         return -1;
      }
      int i = Math.floorDiv((int)my - this.rowsTop(), ROW);
      return i < this.route.size() ? i : -1;
   }

   private int buttonX(int slot) {
      return this.rowRight() - 24 - 24 * slot;
   }

   private int slots(Point p) {
      return (this.dungeon() ? 5 : 1) + (p.sub() ? 3 : 0);
   }

   private Toggle toggle(Point p, int slot) {
      int actions = this.dungeon() ? 5 : 1;
      return slot < Math.min(4, actions) ? ACTIONS.get(slot) : slot >= actions && p.sub() ? STYLES.get(slot - actions) : null;
   }

   /** The switch under the cursor in the selected row, or -1. */
   private int slotAt(double mx, double my) {
      int i = this.rowAt(mx, my);
      if (i < 0 || i != this.index()) {
         return -1;
      }
      int slot = (int)Math.floor((this.rowRight() - 4 - mx) / 24);
      int y = (int)my - this.rowsTop() - i * ROW;
      return slot >= 0 && slot < this.slots(this.selected) && mx < this.buttonX(slot) + 20 && mx >= this.buttonX(slot) && y >= 1 && y < 21 ? slot : -1;
   }

   private boolean onSwatch(int i, double mx) {
      int x = LIST_X + 12 + (this.route.get(i).sub() ? 16 : 0);
      return mx >= x && mx < x + 14;
   }

   private void texts() {
      if (this.textVersion == this.route.version && this.labels.size() == this.route.size()) {
         return;
      }
      this.textVersion = this.route.version;
      this.labels.clear();
      int main = 0;
      int sub = 0;
      int widest = 0;
      for (Point p : this.route.points()) {
         if (p.sub()) {
            sub++;
         } else {
            main++;
            sub = 0;
         }
         String s = "#" + main + (sub > 0 ? "." + sub : "");
         this.labels.add(s);
         widest = Math.max(widest, this.font.width(s) + (p.sub() ? 16 : 0));
      }
      this.coordsX = 10 + 14 + 6 + widest + GAP;
   }

   @Override
   void paint(GuiGraphicsExtractor g, int mx, int my) {
      String title = this.titleText();
      int room = this.width - EDGE * 2 - 260;
      int w = this.clip(g, title, EDGE, EDGE, Math.max(80, room), TEXT);
      this.titleW = w;
      if (this.peek) {
         return;
      }
      String line = !this.wrong.isEmpty() ? this.wrong : this.status();
      if (!line.isEmpty()) {
         this.clip(g, line, EDGE, 30, this.width - EDGE * 2, !this.wrong.isEmpty() ? RED : this.statusColor());
      }
      g.fill(EDGE, TOP, EDGE + SIDE, this.bottom, faded(0xD0101216));
      g.fill(EDGE + SIDE, TOP, EDGE + SIDE + 1, this.bottom, BORDER);
      this.placeSide();
      int ry = TOP + this.radiusY - this.side.at;
      if (ry >= TOP && ry + BUTTON <= this.bottom) {
         String radius = "Radius " + String.format(Locale.ROOT, "%.1f", this.route.radius());
         g.text(this.font, radius, EDGE + SIDE / 2 - this.font.width(radius) / 2, ry + 6, TEXT, false);
      }
      this.side.draw(g, EDGE + SIDE - 1, TOP, mx, my);
      this.list(g, mx, my);
   }

   private int titleW;

   private void list(GuiGraphicsExtractor g, int mx, int my) {
      int right = this.width - EDGE;
      g.fill(LIST_X, TOP, right, this.bottom, faded(0xCC161222));
      this.texts();
      this.scroll.size(this.bottom - TOP - 4, this.route.size() * ROW);
      if (this.route.size() == 0) {
         g.text(this.font, "No waypoints yet.", LIST_X + GAP, TOP + 8, TEXT, false);
         g.text(this.font, "Click Add to place a waypoint where you are standing.", LIST_X + GAP, TOP + 22, DIM, false);
         return;
      }
      g.enableScissor(LIST_X, TOP, right, this.bottom);
      int first = Math.max(0, (this.scroll.at - ROW) / ROW);
      int last = Math.min(this.route.size() - 1, (this.scroll.at + this.bottom - TOP) / ROW);
      if (this.dragging) {
         this.dragged(g, mx, my, first, last);
      } else {
         this.lines(g, first, last);
         for (int i = first; i <= last; i++) {
            this.row(g, i, this.rowsTop() + i * ROW, mx, my);
         }
      }
      if (this.rename != null) {
         int y = this.rowsTop() + this.route.indexOf(this.renaming) * ROW + 1;
         this.rename.setY(y);
         this.rename.visible = y >= TOP && y + BUTTON <= this.bottom;
      }
      g.disableScissor();
      this.scroll.draw(g, right - 1, TOP + 2, mx, my);
   }

   /** The lines that join the coloured boxes. */
   private void lines(GuiGraphicsExtractor g, int first, int last) {
      int x = LIST_X + 2 + 10 + 7;
      int from = this.route.main(first);
      for (int i = from; i <= last; i = this.route.blockEnd(i)) {
         Point p = this.route.get(i);
         int end = this.route.blockEnd(i);
         int y = this.rowsTop() + i * ROW + ROW / 2;
         if (end < this.route.size()) {
            g.fillGradient(x - 1, y, x + 1, this.rowsTop() + end * ROW + ROW / 2 + 1, line(p.color), line(this.route.get(end).color));
         } else if (end - 1 > i) {
            g.fillGradient(x - 1, y, x + 1, this.rowsTop() + (end - 1) * ROW + ROW / 2 + 1, line(p.color), line(p.color));
         }
         for (int k = i + 1; k < end && k <= last; k++) {
            int sy = this.rowsTop() + k * ROW + ROW / 2;
            g.fill(x + 1, sy - 1, x + 16, sy + 1, line(this.route.get(k).color));
         }
      }
   }

   private static int line(int rgb) {
      return 0xCC000000 | rgb & 0xFFFFFF;
   }

   private void row(GuiGraphicsExtractor g, int i, int y, int mx, int my) {
      Point p = this.route.get(i);
      int x = LIST_X + 2;
      int right = this.rowRight();
      boolean chosen = p == this.selected;
      boolean hot = !this.dragging && this.rowAt(mx, my) == i;
      if (chosen || hot) {
         g.fill(x, y, right, y + ROW, chosen ? SELECTED : HOVER);
      }
      if (hot) {
         g.requestCursor(chosen && !this.onSwatch(i, mx) && this.slotAt(mx, my) < 0 ? CursorTypes.IBEAM : CursorTypes.POINTING_HAND);
      }
      if (chosen) {
         g.fill(x, y, x + 2, y + ROW, p.sub() ? SUB_GREEN : accent());
      }
      int indent = p.sub() ? 16 : 0;
      int box = x + 10 + indent;
      g.fill(box, y + 4, box + 14, y + 18, 0xFF000000 | p.color);
      if (p.has(Point.OWN_COLOR)) {
         g.outline(box - 1, y + 3, 16, 16, 0xFFFFFFFF);
      }
      int now = this.route.walk.index();
      boolean current = !this.route.all && i == now;
      int ink = !p.on() ? MUTED : current ? YELLOW : !this.route.all && i < now ? MUTED : p.sub() ? DIM : TEXT;
      int end = right - GAP;
      if (chosen) {
         this.toggles(g, p, y, mx, my);
         end = this.buttonX(this.slots(p) - 1) - GAP;
      }
      // What it does is only written out where there are no switches to see it on.
      String trail = !p.on() ? "disabled" : p.radius > 0 ? String.format(Locale.ROOT, "radius %.1f", p.radius) : current ? "current" : "";
      if (!chosen) {
         String does = this.summary(p);
         if (!does.isEmpty()) {
            g.text(this.font, does, end - this.font.width(does), y + 7, MUTED, false);
            end -= this.font.width(does) + GAP;
         }
      }
      if (p.sub()) {
         g.text(this.font, "subwaypoint", end - this.font.width("subwaypoint"), y + 7, SUB_GREEN, false);
         end -= this.font.width("subwaypoint") + GAP;
      }
      if (!trail.isEmpty()) {
         g.text(this.font, trail, end - this.font.width(trail), y + 7, !p.on() ? RED : p.radius > 0 ? DIM : YELLOW, false);
         end -= this.font.width(trail) + GAP;
      }
      g.text(this.font, this.labels.get(i), box + 20, y + 7, ink, false);
      String coords = coords(p);
      this.clip(g, coords, x + this.coordsX, y + 7, end - x - this.coordsX, ink);
      if (!p.name.isEmpty() && p != this.renaming) {
         int nameX = x + this.coordsX + this.font.width(coords) + GAP;
         clip(g, this.font, Texts.styled(p.name), nameX, y + 7, end - nameX, DIM);
      }
   }

   private String summary(Point p) {
      List<String> does = new ArrayList<>();
      if (p.has(Point.BEHIND_WALLS)) {
         does.add("LOS");
      }
      if (this.dungeon()) {
         if (p.has(Point.ON_MINE)) {
            does.add("Mine");
         }
         if (p.has(Point.ON_CLICK)) {
            does.add("Interact");
         }
         if (p.has(Point.ON_STAND)) {
            does.add("Stand");
         }
         Kinds.of(p).forEach(k -> does.add(k.label));
      }
      if (p.sub()) {
         if (p.has(Point.TINY)) {
            does.add("Tiny");
         }
         if (p.has(Point.FILLED)) {
            does.add("Filled");
         }
         if (p.has(Point.GONE_WITH_PARENT)) {
            does.add("Hide");
         }
      }
      if (p.style != null && !p.style.isEmpty()) {
         does.add("◆ Own look");
      }
      return String.join(" · ", does);
   }

   private static void cell(GuiGraphicsExtractor g, int x, int y, boolean hot, int fill, Icon icon, int ink) {
      g.fill(x, y, x + 20, y + 20, fill);
      g.outline(x, y, 20, 20, hot ? BORDER_STRONG : BORDER);
      icon.draw(g, x, y, 20, 20, ink);
   }

   private void toggles(GuiGraphicsExtractor g, Point p, int y, int mx, int my) {
      int over = this.slotAt(mx, my);
      for (int slot = 0; slot < this.slots(p); slot++) {
         int x = this.buttonX(slot);
         boolean hot = slot == over;
         Toggle t = this.toggle(p, slot);
         if (t != null) {
            boolean on = p.has(t.flag);
            cell(g, x, y + 1, hot, on ? t.color : hot ? 0xFF2C2540 : 0xFF221D30, t.icon, on || hot ? TEXT : DIM);
            continue;
         }
         List<Kinds> kinds = Kinds.of(p);
         boolean open = this.typesOf == p;
         cell(g, x, y + 1, hot || open, open ? ON_ACTION : hot ? 0xFF2C2540 : 0xFF221D30, kinds.isEmpty() ? Icon.TAG : kinds.getFirst().icon,
            !kinds.isEmpty() || hot || open ? TEXT : MUTED);
         if (kinds.size() > 1) {
            String n = String.valueOf(kinds.size());
            g.text(this.font, n, x + 19 - this.font.width(n), y + 12, accent(), false);
         }
      }
   }

   // ----- the list of dungeon types -----

   private int[] typesPlace() {
      int w = 8 + 4 * 20 + 3 * 4;
      int h = 8 + 14 + 2 * 20 + 4;
      int x = Math.clamp(this.buttonX(4) + 20 - w, LIST_X + 2, Math.max(LIST_X + 2, this.rowRight() - w));
      int y = this.rowsTop() + this.route.indexOf(this.typesOf) * ROW;
      return new int[]{x, y + ROW + 4 + h <= this.bottom - 2 ? y + ROW + 4 : Math.max(TOP + 2, y - 4 - h), w, h};
   }

   private void types(GuiGraphicsExtractor g, int mx, int my) {
      int[] at = this.typesPlace();
      g.nextStratum();
      box(g, at[0], at[1], at[2], at[3]);
      g.text(this.font, "Waypoint types", at[0] + 4, at[1] + 4, TEXT, false);
      for (Kinds k : Kinds.values()) {
         int x = at[0] + 4 + k.ordinal() % 4 * 24;
         int y = at[1] + 18 + k.ordinal() / 4 * 24;
         boolean hot = in(mx, my, x, y, 20, 20);
         boolean on = this.typesOf.has(k.flag);
         cell(g, x, y, hot, on ? ON_STYLE : hot ? 0xFF2C2540 : 0xFF221D30, k.icon, on ? TEXT : DIM);
         if (hot) {
            g.requestCursor(CursorTypes.POINTING_HAND);
            g.setTooltipForNextFrame(this.font, net.minecraft.network.chat.Component.literal(k.label), mx, my);
         }
      }
   }

   @Override
   void over(GuiGraphicsExtractor g, int mx, int my) {
      if (this.typesOf != null && !this.peek) {
         this.types(g, mx, my);
         return;
      }
      if (!this.peek) {
         int slot = this.slotAt(mx, my);
         if (slot >= 0) {
            Toggle t = this.toggle(this.selected, slot);
            String kinds = Kinds.of(this.selected).stream().map(k -> k.label).collect(Collectors.joining(" · "));
            g.setTooltipForNextFrame(this.font, net.minecraft.network.chat.Component.literal(t != null ? t.name : "Waypoint types: " + (kinds.isEmpty() ? "None" : kinds)), mx, my);
         }
      }
      List<String> info = new ArrayList<>(List.of("Click", "Select a waypoint row", "Double-click selected", "Rename that waypoint", "Right-click", "Open the waypoint menu",
         "Middle-click", "Enable or disable the waypoint", "Shift-left-click", "Move in world", "Shift-right-click", "Toggle subwaypoint",
         "Color swatch", "Edit color; Shift-click unlocks", "{distance}", "Name: distance to waypoint", "{index}", "Name: waypoint number",
         "{total}", "Name: total main waypoints", "{route}", "Name: route name"));
      if (this.dungeon()) {
         info.addAll(List.of("Types", "Label the selected dungeon waypoint", "No trigger", "Skip when near", "Stand", "Skip when standing for 0.5 seconds",
            "Interact", "Right-click to skip", "Mine", "Break to skip", "Skip Ahead", "Waypoints can be skipped"));
      }
      this.info(g, EDGE + this.titleW + 6, EDGE - 2, mx, my, "Route editor controls", info.toArray(String[]::new));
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
      int slot = Math.clamp(Math.round(((float)my - this.rowsTop() - ROW / 2F) / ROW), 0, this.route.size() - size);
      if (this.pressed.sub()) {
         int main = this.route.main(from);
         return Math.clamp(slot, main + 1, this.route.blockEnd(main) - 1);
      }
      // Between two main waypoints, never into one's subwaypoints: the nearer end counts.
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

   private void dragged(GuiGraphicsExtractor g, int mx, int my, int first, int last) {
      int from = this.route.indexOf(this.pressed);
      int size = this.block();
      if (my < TOP + 12) {
         this.scroll.to(this.scroll.at - 3);
      } else if (my > this.bottom - 12) {
         this.scroll.to(this.scroll.at + 3);
      }
      this.dropAt = this.drop(my);
      for (int i = Math.max(0, first - size); i <= Math.min(this.route.size() - 1, last + size); i++) {
         if (i >= from && i < from + size) {
            continue;
         }
         int slot = i > from ? i - size : i;
         this.row(g, i, this.rowsTop() + (slot >= this.dropAt ? slot + size : slot) * ROW, -1, -1);
      }
      int x = LIST_X + 2;
      int target = this.rowsTop() + this.dropAt * ROW;
      dashes(g, x, target, this.rowRight(), target + size * ROW, true);
      int y = my - ROW / 2;
      g.fill(x, y, this.rowRight(), y + size * ROW, 0xFF161222);
      for (int k = 0; k < size; k++) {
         this.row(g, from + k, y + k * ROW, -1, -1);
      }
      dashes(g, x, y, this.rowRight(), y + size * ROW, false);
      g.requestCursor(CursorTypes.POINTING_HAND);
   }

   private void dropped() {
      Point p = this.pressed;
      int from = this.route.indexOf(p);
      int size = this.block();
      int to = this.dropAt;
      if (to != from) {
         this.change("", () -> {
            if (p.sub()) {
               this.route.move(from, to);
            } else {
               this.route.move(from, to < from ? to : to + size - 1);
            }
         });
      }
      this.select(this.route.indexOf(p));
   }

   // ----- input -----

   @Override
   boolean press(MouseButtonEvent e, boolean twice) {
      if (this.peek) {
         return false;
      }
      double mx = e.x();
      double my = e.y();
      if (this.typesOf != null) {
         int[] at = this.typesPlace();
         if (in(mx, my, at[0], at[1], at[2], at[3])) {
            for (Kinds k : Kinds.values()) {
               if (in(mx, my, at[0] + 4 + k.ordinal() % 4 * 24, at[1] + 18 + k.ordinal() / 4 * 24, 20, 20)) {
                  click();
                  this.flag(this.typesOf, k.flag);
               }
            }
            return true;
         }
         this.typesOf = null;
         return true;
      }
      if (this.rename != null) {
         if (this.rename.isMouseOver(mx, my)) {
            return false;
         }
         this.finishRename(true);
      }
      if (this.scroll.press(mx, my) || this.side.press(mx, my)) {
         return true;
      }
      int i = this.rowAt(mx, my);
      if (i < 0) {
         return false;
      }
      this.setFocused(null);
      Point p = this.route.get(i);
      if (e.button() == InputConstants.MOUSE_BUTTON_MIDDLE) {
         this.select(i);
         this.turn(p);
         return true;
      }
      if (e.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
         if (e.hasShiftDown()) {
            this.select(i);
            this.sub(p);
         } else {
            this.rowMenu(p, (int)mx, (int)my);
         }
         return true;
      }
      if (e.button() != InputConstants.MOUSE_BUTTON_LEFT) {
         return false;
      }
      int slot = this.slotAt(mx, my);
      if (slot >= 0) {
         click();
         Toggle t = this.toggle(p, slot);
         if (t == null) {
            this.typesOf = p;
         } else {
            this.flag(p, t.flag);
         }
         return true;
      }
      if (this.onSwatch(i, mx)) {
         this.select(i);
         if (e.hasShiftDown()) {
            this.change("", () -> this.route.unpick(p));
         } else {
            this.pickColor(p);
         }
         return true;
      }
      if (e.hasShiftDown()) {
         this.reposition(p);
         return true;
      }
      if (twice && p == this.selected) {
         this.startRename(p);
         return true;
      }
      this.select(i);
      this.pressed = p;
      this.pressY = my;
      return true;
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      if (this.scroll.drag(e.y()) || this.side.drag(e.y())) {
         return true;
      }
      if (this.pressed != null) {
         this.dragging |= Math.abs(e.y() - this.pressY) >= 4;
         return true;
      }
      return super.mouseDragged(e, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      this.scroll.release();
      this.side.release();
      if (this.dragging) {
         this.dragging = false;
         this.dropAt = this.drop(e.y());
         this.dropped();
      }
      this.pressed = null;
      return super.mouseReleased(e);
   }

   @Override
   boolean wheel(double mx, double my, double by) {
      if (this.peek) {
         return false;
      }
      for (int i = 0; i < 3; i++) {
         if (this.at[i].isMouseOver(mx, my) && this.selected != null) {
            int now = i == 0 ? this.selected.x() : i == 1 ? this.selected.y() : this.selected.z();
            this.place(i, now + (by > 0 ? 1 : -1));
            this.at[i].setValue(String.valueOf(now + (by > 0 ? 1 : -1)));
            return true;
         }
      }
      if (mx >= LIST_X) {
         this.scroll.wheel(by, ROW);
      } else {
         this.side.wheel(by, 16);
      }
      return true;
   }

   @Override
   boolean key(KeyEvent e, boolean typing) {
      if (this.peek) {
         return false;
      }
      int key = e.key();
      if (this.rename != null && this.getFocused() == this.rename) {
         if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER || key == InputConstants.KEY_ESCAPE) {
            this.finishRename(key != InputConstants.KEY_ESCAPE);
            return true;
         }
         return false;
      }
      if (key == InputConstants.KEY_ESCAPE && this.typesOf != null) {
         this.typesOf = null;
         return true;
      }
      if (e.hasControlDown() && (key == InputConstants.KEY_Z || key == InputConstants.KEY_Y)) {
         this.travel(key == InputConstants.KEY_Y || e.hasShiftDown());
         return true;
      }
      if (typing || this.getFocused() != null) {
         return false;
      }
      int i = this.index();
      switch (key) {
         case InputConstants.KEY_UP -> this.select(i < 0 ? this.route.size() - 1 : Math.max(0, i - 1));
         case InputConstants.KEY_DOWN -> this.select(Math.min(i + 1, this.route.size() - 1));
         case InputConstants.KEY_HOME -> this.select(0);
         case InputConstants.KEY_END -> this.select(this.route.size() - 1);
         case InputConstants.KEY_DELETE -> this.remove();
         case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> {
            if (this.selected != null) {
               this.startRename(this.selected);
            }
         }
         case org.lwjgl.sdl.SDLScancode.SDL_SCANCODE_APPLICATION -> {
            if (this.selected != null) {
               this.rowMenu(this.selected, LIST_X + 40, this.rowsTop() + i * ROW + ROW);
            }
         }
         default -> {
            return false;
         }
      }
      return true;
   }

   @Override
   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float dt) {
      if (!this.peek) {
         super.extractBackground(g, mx, my, dt);
      }
   }

   @Override
   public void onClose() {
      this.finishRename(true);
      super.onClose();
   }
}
