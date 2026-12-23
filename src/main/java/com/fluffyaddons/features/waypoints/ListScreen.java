package com.fluffyaddons.features.waypoints;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/** The first menu: the routes of one island. */
final class ListScreen extends Menu {
   private static final int TOP = 38;
   private static final int ROWS_TOP = TOP + 4 + BUTTON + GAP;
   private static final int ROW = 24;
   private static final int PITCH = 26;
   private static final int CHIP_W = 54;
   private static final int CHIP_H = 14;
   private static final long NOTICE_MS = 2500;
   private static final int TEMP = 0xFF58C878;
   private static final int DUNGEON = 0xFFFF8A8A;

   /** The view you left, for as long as you stay on the same island. */
   private static String keptAt;
   private static String kept;

   /** A folder, a room's header, or a route (with a room: the only route of it, drawn as the room). */
   private record Row(Folder folder, String room, Route route, int indent, int count) {
   }

   private record Removed(Route route, int at, Folder folder) {
   }

   private String zone;
   private String search = "";
   private EditBox searchBox;
   private final Scroll scroll = new Scroll();
   private final ZoneList zones = new ZoneList(this);
   private List<Row> rows = List.of();
   private int builtVersion = -1;
   private String builtHere = "";
   private final LinkedHashSet<Route> selected = new LinkedHashSet<>();
   private Route anchor;
   private Route last;
   private int bottom;
   private int selectorX;
   private int noticeX;
   private int noticeW;
   private Knob hideAll;
   private Knob moveZone;
   private Knob delete;
   private Knob up;
   private Knob down;
   private Knob more;
   private Knob create;
   private long hideUntil;
   private long deleteUntil;
   private long selectUntil;
   private List<Removed> removed = List.of();
   private long undoUntil;
   private Knob undo;

   // Dragging a route.
   private Route pressed;
   private double pressX;
   private double pressY;
   private boolean dragging;

   ListScreen(Screen parent) {
      super("Waypoints", parent);
      String here = this.library.hereOrUnknown();
      this.zone = kept != null && here.equals(keptAt) ? kept : RoomRoutes.isRoom(here) ? ZoneList.ROOMS : here;
      Route r = this.library.target();
      if (r != null && !this.temporary() && this.belongs(r)) {
         this.selected.add(r);
         this.anchor = this.last = r;
      }
   }

   String zone() {
      return this.zone;
   }

   void show(String zone) {
      if (!zone.equals(this.zone)) {
         this.zone = zone;
         keptAt = this.library.hereOrUnknown();
         kept = zone;
         this.selected.clear();
         this.anchor = this.last = null;
         this.scroll.to(0);
      }
      this.rebuildWidgets();
   }

   private boolean temporary() {
      return this.zone.equals(ZoneList.TEMPORARY);
   }

   private boolean dungeon() {
      return this.zone.equals(ZoneList.ROOMS);
   }

   private boolean belongs(Route r) {
      return this.temporary() ? r.temporary : this.dungeon() ? RoomRoutes.isRoom(r.zone()) : r.zone().equals(this.zone);
   }

   /** All routes of this view, in the order they show in. */
   private List<Route> all() {
      if (this.temporary()) {
         return this.library.temporaries().stream().filter(r -> r.size() > 0).toList();
      }
      return this.dungeon() ? this.library.all().stream().filter(this::belongs).toList() : this.library.ordered(this.zone);
   }

   private List<Route> visible() {
      return this.rows.stream().filter(r -> r.route != null).map(Row::route).toList();
   }

   private List<Route> selection() {
      return this.all().stream().filter(this.selected::contains).toList();
   }

   private Route single() {
      return this.selected.size() == 1 ? this.selected.getFirst() : null;
   }

   // ----- rows -----

   private boolean matches(Route r, String word) {
      if (word.isEmpty()) {
         return true;
      }
      String mode = r.all ? "static" : "sequence";
      if (has(r.name, word) || has(r.zone(), word) || has(Scope.zoneName(r.zone()), word) || has(mode, word) || has(progress(r), word)) {
         return true;
      }
      for (int i = 0; i < r.size(); i++) {
         Point p = r.get(i);
         if (has(p.name, word) || has(r.label(i), word) || has(p.x() + "," + p.y() + "," + p.z(), word)) {
            return true;
         }
      }
      return false;
   }

   private static boolean has(String text, String word) {
      return text.toLowerCase(Locale.ROOT).contains(word);
   }

   private void rows() {
      this.builtVersion = this.library.version;
      this.builtHere = this.library.hereOrUnknown();
      String word = this.search.strip().toLowerCase(Locale.ROOT);
      List<Route> all = this.all();
      this.selected.retainAll(new HashSet<>(all));
      List<Row> out = new ArrayList<>();
      if (this.dungeon()) {
         Map<String, List<Route>> rooms = new LinkedHashMap<>();
         for (Route r : all) {
            rooms.computeIfAbsent(r.zone(), z -> new ArrayList<>()).add(r);
         }
         List<String> order = new ArrayList<>(rooms.keySet());
         order.sort(Comparator.<String, Boolean>comparing(z -> !z.equals(this.builtHere)).thenComparing(z -> rooms.get(z).stream().noneMatch(r -> r.enabled))
            .thenComparing(z -> RoomRoutes.name(z).toLowerCase(Locale.ROOT)));
         for (String z : order) {
            List<Route> in = rooms.get(z).stream().filter(r -> this.matches(r, word)).sorted(Comparator.comparing(r -> !r.enabled)).toList();
            if (in.size() == 1 && rooms.get(z).size() == 1) {
               out.add(new Row(null, z, in.getFirst(), 0, 1));
            } else if (!in.isEmpty()) {
               out.add(new Row(null, z, null, 0, rooms.get(z).size()));
               in.forEach(r -> out.add(new Row(null, null, r, 12, 0)));
            }
         }
      } else {
         if (!this.temporary()) {
            for (Folder f : this.library.foldersIn(this.zone)) {
               List<Route> members = this.library.inside(f);
               boolean named = !word.isEmpty() && has(f.name, word);
               List<Route> in = members.stream().filter(r -> named || this.matches(r, word)).toList();
               if (word.isEmpty() || named || !in.isEmpty()) {
                  out.add(new Row(f, null, null, 0, members.size()));
                  if (!f.collapsed || !word.isEmpty()) {
                     in.forEach(r -> out.add(new Row(f, null, r, 15, 0)));
                  }
               }
            }
         }
         all.stream().filter(r -> this.library.folder(r) == null && this.matches(r, word)).forEach(r -> out.add(new Row(null, null, r, 0, 0)));
      }
      this.rows = out;
      this.scroll.size(this.bottom - ROWS_TOP, out.isEmpty() ? 0 : out.size() * PITCH + GAP);
   }

   /** "2/8 done", "complete" or nothing. */
   private static String progress(Route r) {
      if (r.all || r.size() == 0) {
         return "";
      }
      if (r.walk.finished()) {
         return "complete";
      }
      int total = r.mains(true);
      int done = 0;
      for (int i = 0; i < r.walk.main() && i < r.size(); i++) {
         done += !r.get(i).sub() && r.get(i).on() ? 1 : 0;
      }
      return done == 0 || total == 0 ? "" : done + "/" + total + " done";
   }

   private static String subtitle(Route r) {
      List<String> parts = new ArrayList<>();
      if (r.size() == 0) {
         parts.add("empty");
      } else {
         parts.add(Texts.count(r.size(), "waypoint"));
         if (r.all && !r.temporary) {
            parts.add("static");
         }
         if (!progress(r).isEmpty()) {
            parts.add(progress(r));
         }
      }
      if (r.style != null) {
         parts.add("own look");
      }
      return String.join(" · ", parts);
   }

   private int secrets(String room) {
      return this.library.in(room).stream().mapToInt(r -> (int)r.points().stream().filter(p -> p.has(Point.SECRET)).count()).max().orElse(0);
   }

   // ----- building -----

   @Override
   protected void init() {
      this.selectorX = this.width - EDGE - ZoneList.WIDTH;
      this.add(new Knob(EDGE, 10, 76, "Settings", () -> this.go(new SettingsScreen(this, null))).icon(Icon.GEAR));
      if (this.zones.isOpen()) {
         EditBox box = this.field(this.selectorX, 10, ZoneList.WIDTH, this.zones.search(), "Search zones", 64);
         box.setResponder(this.zones::search);
         this.zones.place(this.selectorX, 34);
         this.setFocused(box);
      } else {
         this.add(new Knob(this.selectorX, 10, ZoneList.WIDTH, ZoneList.label(this.zone), () -> this.openZones(null)).select());
      }
      if (this.dungeon()) {
         this.add(new Knob(this.selectorX - GAP - BUTTON, 10, BUTTON, "", () -> this.go(new SettingsScreen(this, Scope.zone("dungeon")))).icon(Icon.BRUSH)
            .hint("Dungeon route appearance"));
      }
      this.tools();
      this.feet();
      this.rows();
      this.states();
   }

   private void openZones(java.util.function.Consumer<String> move) {
      this.zones.open(this.selectorX, 34, move);
      this.rebuildWidgets();
   }

   private void tools() {
      int left = EDGE + GAP;
      int right = this.width - EDGE - GAP;
      boolean movable = this.zone.equals(Zones.ALONE);
      int full = 80 + (movable ? 92 + GAP : 0);
      boolean compact = right - left - 52 - 4 - GAP * 2 - full < 120;
      int hideW = compact ? 24 : 80;
      int moveW = compact ? 24 : 92;
      this.hideAll = this.add(new Knob(right - hideW, TOP + 4, hideW, "", this::hideAll).icon(Icon.EYE_OFF));
      right -= hideW + GAP;
      this.moveZone = null;
      if (movable) {
         this.moveZone = this.add(new Knob(right - moveW, TOP + 4, moveW, compact ? "" : "Move Zone", () -> this.move(this.selection())).icon(Icon.MOVE));
         right -= moveW + GAP;
      }
      int w = Math.clamp(right - left - 56, 80, 180);
      boolean typing = this.searchBox != null && this.searchBox.isFocused() && !this.zones.isOpen();
      this.searchBox = this.field(left, TOP + 4, w, this.search, "Search routes", 64);
      this.searchBox.moveCursorToEnd(false);
      this.searchBox.setResponder(s -> {
         this.search = s;
         this.scroll.to(0);
         this.rows();
      });
      if (typing) {
         this.setFocused(this.searchBox);
      }
      this.add(new Knob(left + w + 4, TOP + 4, 52, "Clear", () -> {
         this.search = "";
         this.searchBox.setValue("");
      }));
      this.noticeX = left + w + 4 + 52 + GAP;
      this.noticeW = right - this.noticeX;
      this.undo = this.add(new Knob(this.noticeX, TOP + 4, 40, "Undo", this::undo));
      this.undo.visible = false;
   }

   private void feet() {
      List<Foot> feet = new ArrayList<>();
      Foot io = foot("Import/Export", Icon.SHARE, () -> this.under(this.more, this.importMenu()));
      this.more = io.knob();
      feet.add(io);
      Foot make = foot("New...", Icon.PLUS, () -> this.under(this.create, this.newMenu()));
      this.create = make.knob();
      feet.add(make);
      this.up = new Knob(0, 0, 0, "", () -> this.step(-1)).icon(Icon.UP).hint("Move up");
      this.down = new Knob(0, 0, 0, "", () -> this.step(1)).icon(Icon.DOWN).hint("Move down");
      feet.add(new Foot(this.up, 28));
      feet.add(new Foot(this.down, 28));
      Foot trash = foot("Delete", Icon.TRASH, this::deleteClicked);
      this.delete = trash.knob();
      feet.add(trash);
      this.bottom = this.height - this.footer(feet, new Foot(new Knob(0, 0, 0, "Done", this::onClose), 56)) - EDGE;
   }

   private void under(Knob k, Popup.Items items) {
      int h = items.size() * 22 + 4;
      this.popup.open(this.font, items, k.getX(), k.getY() - h - 2, k.getWidth(), EDGE, 4, this.width - EDGE, k.getY());
   }

   private Popup.Items importMenu() {
      Popup.Items items = new Popup.Items();
      items.add("Import from clipboard", "", Icon.DOWNLOAD, this::importClipboard);
      items.add("Export...", this.selected.isEmpty() ? "" : String.valueOf(this.selected.size()), Icon.EXPORT, this::export);
      return items;
   }

   private Popup.Items newMenu() {
      Popup.Items items = new Popup.Items();
      items.add("New Route", "", Icon.ROUTE, this::newRoute);
      items.add("New Folder", "", Icon.FOLDER, !this.temporary() && !this.dungeon(), () -> this.go(new FolderScreen(this, this.zone, null, this.selection())));
      items.add("Temporary Waypoint Here...", "", Icon.CLOCK, this.minecraft.player != null, () -> this.go(new TempScreen(this)));
      return items;
   }

   @Override
   public void tick() {
      super.tick();
      if (this.builtVersion != this.library.version || !this.builtHere.equals(this.library.hereOrUnknown())) {
         this.rows();
      }
      this.states();
   }

   private void states() {
      long now = System.currentTimeMillis();
      List<Route> shown = this.all();
      boolean any = shown.stream().anyMatch(r -> r.enabled);
      boolean narrow = this.hideAll.getWidth() < 40;
      this.hideAll.label(narrow ? "" : any || shown.isEmpty() ? "Hide All" : "Show All");
      this.hideAll.icon(any || shown.isEmpty() ? Icon.EYE_OFF : Icon.EYE).ink(now < this.hideUntil ? RED : TEXT);
      this.hideAll.active = !shown.isEmpty();
      if (narrow) {
         this.hideAll.hint(any || shown.isEmpty() ? "Hide All" : "Show All");
      }
      if (this.moveZone != null) {
         this.moveZone.active = !this.selected.isEmpty();
         this.moveZone.hint(this.selected.isEmpty() ? "Select one Private World route to move." : this.moveZone.getWidth() < 40 ? "Move Zone" : "");
      }
      Route one = this.single();
      boolean steps = one != null && !one.temporary && this.search.isBlank() && !this.dungeon();
      this.up.active = steps;
      this.down.active = steps;
      this.delete.active = !shown.isEmpty();
      boolean armed = now < this.deleteUntil && !this.selected.isEmpty();
      this.delete.label(armed ? "Confirm?" : now < this.selectUntil ? "Select" : "Delete");
      this.delete.ink(armed ? RED : TEXT);
      this.delete.hint(armed ? "Double click to delete " + (one != null ? "\"" + one.name + "\"" : this.selected.size() + " selected routes") + "." : "");
      this.undo.visible = now < this.undoUntil;
   }

   // ----- actions -----

   private void changed() {
      this.library.changed();
      this.library.refresh();
      this.rows();
      this.states();
   }

   private void hideAll() {
      List<Route> all = this.all();
      List<Route> shown = all.stream().filter(r -> r.enabled).toList();
      if (shown.isEmpty()) {
         all.forEach(r -> r.enabled = true);
      } else if (System.currentTimeMillis() < this.hideUntil) {
         shown.forEach(r -> r.enabled = false);
         this.hideUntil = 0;
         this.say("", TEXT, 0);
      } else {
         this.hideUntil = System.currentTimeMillis() + NOTICE_MS;
         this.say("Click again to hide " + shown.size() + (shown.size() == 1 ? " shown route." : " shown routes."), RED, NOTICE_MS);
         this.states();
         return;
      }
      this.changed();
   }

   private void toggle(Collection<Route> routes, boolean on) {
      routes.forEach(r -> r.enabled = on);
      this.changed();
   }

   private void step(int by) {
      Route r = this.single();
      if (r != null && this.library.step(r, by)) {
         this.rows();
         this.reveal(r);
      }
   }

   private void deleteClicked() {
      long now = System.currentTimeMillis();
      if (this.selected.isEmpty()) {
         this.selectUntil = now + 1500;
      } else if (now < this.deleteUntil) {
         this.remove();
         return;
      } else {
         this.deleteUntil = now + NOTICE_MS;
      }
      this.states();
   }

   private void remove() {
      List<Route> gone = this.selection();
      this.deleteUntil = 0;
      if (gone.isEmpty()) {
         return;
      }
      if (this.temporary()) {
         gone.forEach(this.library.temporaries()::remove);
         this.library.temporaryWent();
         this.changed();
         return;
      }
      this.removed = gone.stream().map(r -> new Removed(r, this.library.position(r), this.library.folder(r))).sorted(Comparator.comparingInt(Removed::at)).toList();
      gone.forEach(this.library::remove);
      this.selected.clear();
      this.say(gone.size() == 1 ? "Deleted \"" + gone.getFirst().name + "\"" : "Deleted " + gone.size() + " routes", TEXT, 10000);
      this.undoUntil = System.currentTimeMillis() + 10000;
      this.changed();
   }

   private void undo() {
      // From the front, so each one's old place counts the ones before it.
      this.removed.forEach(r -> this.library.restore(r.route, r.at, r.folder));
      this.selected.clear();
      this.removed.forEach(r -> this.selected.add(r.route));
      this.say(this.removed.size() == 1 ? "Restored \"" + this.removed.getFirst().route.name + "\"" : "Restored " + this.removed.size() + " routes", TEXT, NOTICE_MS);
      this.undoUntil = 0;
      this.removed = List.of();
      this.changed();
   }

   private void newRoute() {
      String z = this.zone;
      if (this.dungeon() || this.temporary()) {
         z = this.library.hereOrUnknown();
         if (this.dungeon() && !RoomRoutes.isRoom(z)) {
            this.say("Stand in a detected dungeon room to create a room route.", YELLOW, NOTICE_MS);
            return;
         }
      }
      if (z.equals(Zones.UNKNOWN)) {
         this.say("Choose a route zone first.", YELLOW, NOTICE_MS);
         return;
      }
      Set<String> taken = this.library.in(z).stream().map(r -> r.name.strip()).collect(Collectors.toSet());
      int n = 1;
      while (taken.contains("Route " + n)) {
         n++;
      }
      Route r = this.library.create("Route " + n, z);
      this.library.edited(r);
      this.library.refresh();
      this.pick(r);
      this.edit(r);
   }

   private void edit(Route r) {
      this.go(new RouteScreen(this, r));
   }

   private void importClipboard() {
      String z = this.zone.equals(Zones.UNKNOWN) || this.temporary() || this.dungeon() ? null : this.zone;
      Importing.clipboard(z, done -> {
         if (this.minecraft.gui.screen() != this || done.routes().isEmpty()) {
            return;
         }
         String to = done.routes().getFirst().zone();
         this.show(RoomRoutes.isRoom(to) ? ZoneList.ROOMS : to);
         this.selected.clear();
         done.routes().stream().filter(this::belongs).forEach(this.selected::add);
         this.rows();
         this.states();
         this.reveal(done.routes().getFirst());
      });
   }

   private void export() {
      List<Route> now = this.selection();
      if (now.isEmpty()) {
         now = this.visible().isEmpty() ? this.all() : this.visible();
         if (now.isEmpty()) {
            this.say("Nothing to export in " + ZoneList.label(this.zone) + ".", YELLOW, NOTICE_MS);
            return;
         }
         this.go(new ExportScreen(this, now, ZoneList.label(this.zone)));
         return;
      }
      Folder f = this.library.folder(now.getFirst());
      boolean whole = f != null && new HashSet<>(this.library.inside(f)).equals(new HashSet<>(now));
      this.go(new ExportScreen(this, now, whole ? f.name : null));
   }

   private void move(List<Route> routes) {
      if (routes.isEmpty()) {
         this.say("Select one Private World route to move.", YELLOW, NOTICE_MS);
      } else if (routes.stream().anyMatch(r -> RoomRoutes.isRoom(r.zone()))) {
         this.say("Dungeon room routes use room-local coordinates and cannot move to an island.", YELLOW, NOTICE_MS);
      } else if (routes.stream().anyMatch(r -> r.temporary)) {
         this.say("Temporary routes cannot be moved.", YELLOW, NOTICE_MS);
      } else {
         this.openZones(z -> {
            routes.forEach(r -> {
               this.library.put(r, null, null);
               r.moveTo(z);
            });
            this.library.changed();
            this.library.refresh();
            this.show(z);
            this.selected.addAll(routes);
            this.rows();
            this.states();
            this.say("Moved " + (routes.size() == 1 ? "\"" + routes.getFirst().name + "\"" : routes.size() + " routes") + " to " + Zones.name(z) + ".", TEXT, NOTICE_MS);
         });
      }
   }

   private void routeMenu(int x, int y) {
      List<Route> now = this.selection();
      if (now.isEmpty()) {
         return;
      }
      Route r = now.getFirst();
      boolean one = now.size() == 1;
      Popup.Items items = new Popup.Items();
      if (one) {
         items.add("Edit", "double-click", Icon.PENCIL, () -> this.edit(r));
      }
      if (!r.temporary) {
         items.add("Icon...", "", Icon.CHEST, () -> this.go(new IconScreen(this, r.icon == null ? "" : r.icon, r.zone(), s -> {
            now.forEach(o -> o.icon = s);
            this.library.changed();
         })));
      }
      if (one) {
         Scope scope = Scope.route(r);
         items.add("Appearance...", scope.count() > 0 ? scope.count() + " set" : "", Icon.BRUSH, () -> this.go(new SettingsScreen(this, scope)));
         if (scope.count() > 0) {
            items.add("Copy look", "", Icon.SHARE, () -> this.say(scope.copy(), TEXT, NOTICE_MS));
         }
      }
      if (Scope.copied() != null) {
         items.add("Paste look (" + Scope.copied().size() + ")", "", Icon.DOWNLOAD, () -> {
            String said = "";
            for (Route o : now) {
               said = Scope.route(o).paste();
            }
            this.say(one ? said : "Pasted " + Scope.copied().size() + " settings on " + now.size() + " routes", TEXT, NOTICE_MS);
         });
      }
      boolean on = now.stream().anyMatch(o -> o.enabled);
      items.add(on ? "Hide" : "Show", "Space", on ? Icon.EYE_OFF : Icon.EYE, () -> this.toggle(now, !on));
      items.add("Export...", "", Icon.EXPORT, this::export);
      String id = one ? this.library.reference(r) : null;
      if (id != null) {
         items.add("Copy route ID", id, Icon.SHARE, () -> {
            this.minecraft.keyboardHandler.setClipboard(id);
            this.say("Copied " + id, TEXT, NOTICE_MS);
         });
      }
      if (!r.temporary && !this.dungeon()) {
         items.add("Move to zone...", "shift-right-click", Icon.MOVE, () -> this.move(now));
      }
      items.danger(one ? "Delete" : "Delete " + now.size() + " routes", "Delete", this::remove);
      this.popup.open(this.font, items, x, y, 0, EDGE, 4, this.width - EDGE, this.height - 4);
   }

   private void selectAll(List<Route> routes, boolean add) {
      if (!add) {
         this.selected.clear();
      }
      this.selected.addAll(routes);
      this.last = this.anchor = routes.isEmpty() ? null : routes.getFirst();
      this.states();
   }

   private void folderMenu(Folder f, int x, int y) {
      Popup.Items items = new Popup.Items();
      items.add("Select", "", Icon.CHECK, () -> this.selectAll(this.library.inside(f), false));
      items.add("Edit", "", Icon.PENCIL, () -> this.go(new FolderScreen(this, f.zone, f, List.of())));
      items.add(f.collapsed ? "Expand" : "Collapse", "click", f.collapsed ? Icon.FOLDER_OPEN : Icon.FOLDER, () -> this.fold(f));
      this.popup.open(this.font, items, x, y, 0, EDGE, 4, this.width - EDGE, this.height - 4);
   }

   private void fold(Folder f) {
      f.collapsed = !f.collapsed;
      this.library.changed();
      this.rows();
   }

   // ----- choosing -----

   private void pick(Route r) {
      this.selected.clear();
      this.selected.add(r);
      this.anchor = this.last = r;
      this.library.pin(r);
      this.deleteUntil = 0;
      this.states();
   }

   private void pick(Route r, boolean shift, boolean ctrl) {
      List<Route> shown = this.visible();
      if (shift && this.anchor != null && shown.contains(this.anchor)) {
         int a = shown.indexOf(this.anchor);
         int b = shown.indexOf(r);
         if (!ctrl) {
            this.selected.clear();
         }
         this.selected.addAll(shown.subList(Math.min(a, b), Math.max(a, b) + 1));
         this.last = r;
         this.deleteUntil = 0;
         this.states();
      } else if (ctrl) {
         if (!this.selected.remove(r)) {
            this.selected.add(r);
         }
         this.anchor = this.last = r;
         this.deleteUntil = 0;
         this.states();
      } else {
         this.pick(r);
      }
   }

   private void reveal(Route r) {
      for (int i = 0; i < this.rows.size(); i++) {
         if (this.rows.get(i).route == r) {
            this.scroll.show(i * PITCH, (i + 1) * PITCH);
         }
      }
   }

   private void walk(int by, boolean shift) {
      List<Route> shown = this.visible();
      if (shown.isEmpty()) {
         return;
      }
      int at = shown.indexOf(this.last);
      Route r = shown.get(at < 0 ? by > 0 ? 0 : shown.size() - 1 : Math.clamp(at + by, 0, shown.size() - 1));
      this.pick(r, shift, false);
      this.reveal(r);
   }

   // ----- drawing -----

   private int left() {
      return EDGE + 2;
   }

   private int right() {
      return this.width - EDGE - 2 - (this.scroll.needed() ? 6 : 0);
   }

   private int rowAt(double mx, double my) {
      double y = my - ROWS_TOP + this.scroll.at;
      int i = (int)Math.floor(y / PITCH);
      return mx >= this.left() && mx < this.right() && my >= ROWS_TOP && my < this.bottom && i < this.rows.size() && y - i * PITCH < ROW ? i : -1;
   }

   @Override
   void paint(GuiGraphicsExtractor g, int mx, int my) {
      g.fill(EDGE, TOP, this.width - EDGE, this.bottom, faded(SURFACE & 0xFFFFFF | 0xA0000000));
      int tw = this.font.width(this.title);
      int tx = Math.max(EDGE + 84, Math.min((this.width - tw - 17) / 2, this.selectorX - tw - 25 - (this.dungeon() ? 28 : 0)));
      g.text(this.font, this.title, tx, 16, TEXT, false);
      String notice = this.status();
      if (!notice.isEmpty()) {
         int x = this.noticeX + (this.undo.visible ? 46 : 0);
         this.clip(g, notice, x, TOP + 10, this.noticeW - (x - this.noticeX), this.statusColor());
      }
      if (this.rows.isEmpty()) {
         this.empty(g);
         return;
      }
      boolean blocked = this.zones.isOpen();
      int over = blocked ? -1 : this.rowAt(mx, my);
      g.enableScissor(EDGE, ROWS_TOP, this.width - EDGE, this.bottom);
      for (int i = this.scroll.at / PITCH; i < this.rows.size() && i * PITCH - this.scroll.at < this.bottom - ROWS_TOP; i++) {
         this.row(g, this.rows.get(i), ROWS_TOP + i * PITCH - this.scroll.at, i == over, blocked ? -1 : mx, my);
      }
      if (this.dragging) {
         this.dragged(g, mx, my);
      }
      g.disableScissor();
      this.scroll.draw(g, this.width - EDGE - 1, ROWS_TOP, mx, my);
   }

   private void empty(GuiGraphicsExtractor g) {
      String title = !this.search.isBlank() ? "No routes match search." : this.dungeon() ? "No dungeon room routes." : this.temporary() ? "No temporary waypoints."
         : "No routes in this zone.";
      String hint = !this.search.isBlank() ? "" : this.dungeon() ? "Stand in a detected room, then click \"New Route\"."
         : this.temporary() ? "Chat coords and Add Temp markers will appear here." : "Click \"New Route\" to start, or paste a share code into chat.";
      int cx = this.width / 2;
      int y = ROWS_TOP + Math.max(0, (this.bottom - ROWS_TOP - 70) / 2);
      g.pose().pushMatrix();
      g.pose().translate(cx - 16, y);
      g.pose().scale(2, 2);
      (!this.search.isBlank() ? Icon.SEARCH : this.temporary() ? Icon.CLOCK : this.dungeon() ? Icon.SKULL : Icon.ROUTE).draw(g, 0, 0, MUTED);
      g.pose().popMatrix();
      g.text(this.font, title, cx - this.font.width(title) / 2, y + 40, TEXT, false);
      int w = Math.min(this.font.width(hint), this.width - EDGE * 4);
      this.clip(g, hint, cx - w / 2, y + 54, w, DIM);
   }

   private void chip(GuiGraphicsExtractor g, int right, int y, String text, boolean on, int mx, int my) {
      int x = right - CHIP_W;
      boolean hot = in(mx, my, x, y - 5, CHIP_W, ROW);
      g.fill(x, y, right, y + CHIP_H, hot ? 0xF02C2540 : 0xF0221D30);
      g.outline(x, y, CHIP_W, CHIP_H, on ? accent() : hot ? BORDER_STRONG : BORDER);
      g.text(this.font, text, x + (CHIP_W - this.font.width(text)) / 2, y + 3, on ? TEXT : DIM, false);
   }

   private void row(GuiGraphicsExtractor g, Row row, int y, boolean hot, int mx, int my) {
      int left = this.left();
      int right = this.right();
      int my2 = my >= ROWS_TOP && my < this.bottom ? my : -100;
      if (hot) {
         g.requestCursor(CursorTypes.POINTING_HAND);
      }
      if (row.route == null && row.folder != null) {
         this.folder(g, row, y, hot, left, right, mx, my2);
         return;
      }
      boolean current = row.room != null && row.room.equals(this.builtHere);
      if (current) {
         g.fill(left, y, right, y + ROW, row.route != null && this.selected.contains(row.route) ? 0x553A8A50 : 0x332A7040);
      }
      if (row.route == null) {
         if (hot) {
            g.fill(left, y, right, y + ROW, HOVER);
         }
         g.fill(left, y + ROW - 1, right, y + ROW, BORDER);
         int secrets = this.secrets(row.room);
         this.clip(g, RoomRoutes.name(row.room), left + 10, y + 4, right - left - 20, current ? TEMP : DUNGEON);
         this.clip(g, Texts.count(row.count, "route") + (secrets > 0 ? "  " + Texts.count(secrets, "secret") : "") + (current ? "  current" : ""), left + 10, y + 14,
            right - left - 20, DIM);
         return;
      }
      Route r = row.route;
      boolean chosen = this.selected.contains(r);
      int band = left + (row.folder != null ? 18 : 0);
      if (chosen || hot) {
         g.fill(band, y, right, y + ROW, chosen && !current ? SELECTED : HOVER);
      }
      if (chosen) {
         g.fill(band, y, band + 2, y + ROW, current ? TEMP : r.temporary ? TEMP : this.dungeon() ? DUNGEON : accent());
      }
      int x = left + 10 + row.indent;
      if (r.temporary) {
         Icon.CLOCK.draw(g, x, y + 4, TEMP);
      } else {
         ItemIcons.draw(g, ItemIcons.of(r), x, y + 4);
      }
      x += 22;
      int end = right - GAP - CHIP_W;
      this.chip(g, right - GAP, y + 5, r.enabled ? "Shown" : "Hidden", r.enabled, mx, my2);
      int room = end - GAP - x;
      if (row.room != null) {
         int secrets = this.secrets(row.room);
         this.clip(g, RoomRoutes.name(row.room), x, y + 4, room, current ? TEMP : r.enabled ? TEXT : DIM);
         this.clip(g, r.name + (secrets > 0 ? " · " + Texts.count(secrets, "secret") : "") + (current ? " · current" : ""), x, y + 14, room, DIM);
         return;
      }
      String id = this.prefs.all.showRouteIdsInMenus ? this.library.reference(r) : null;
      String name = r.temporary ? "Temporary" : r.name.isBlank() ? "(unnamed)" : r.name;
      int w = clip(g, this.font, Texts.styled(name), x, y + 4, room, r.enabled ? TEXT : DIM);
      String extra = (id == null ? "" : id) + (r.temporary || !r.zone().equals(this.zone) && !this.dungeon() ? (id == null ? "" : " ") + "(" + Zones.name(r.zone()) + ")" : "");
      if (!extra.isEmpty()) {
         this.clip(g, extra, x + w + 6, y + 4, room - w - 6, MUTED);
      }
      this.clip(g, subtitle(r), x, y + 14, room, DIM);
   }

   private void folder(GuiGraphicsExtractor g, Row row, int y, boolean hot, int left, int right, int mx, int my) {
      Folder f = row.folder;
      int color = SettingsScreen.readable(f.color);
      g.fill(left, y, right, y + ROW, 0x24000000 | f.color);
      if (hot) {
         g.fill(left, y, right, y + ROW, HOVER);
      }
      g.fill(left, y + ROW - 1, right, y + ROW, BORDER);
      (f.collapsed && this.search.isBlank() ? Icon.FOLDER : Icon.FOLDER_OPEN).draw(g, left + 8, y + 4, 0xFF000000 | color);
      int edit = right - GAP;
      int select = edit - CHIP_W - GAP;
      this.chip(g, edit, y + 5, "Edit", false, mx, my);
      this.chip(g, select, y + 5, "Select", false, mx, my);
      int x = left + 32;
      int room = select - CHIP_W - GAP - x;
      clip(g, this.font, Texts.styled(f.name), x, y + 4, room, TEXT);
      this.clip(g, Texts.count(row.count, "route") + (this.search.isBlank() ? "" : "  search"), x, y + 14, room, DIM);
   }

   @Override
   void over(GuiGraphicsExtractor g, int mx, int my) {
      boolean open = this.zones.isOpen();
      int tw = this.font.width(this.title);
      int tx = Math.max(EDGE + 84, Math.min((this.width - tw - 17) / 2, this.selectorX - tw - 25 - (this.dungeon() ? 28 : 0)));
      this.info(g, tx + tw + 6, 14, open ? -1 : mx, my, "Route list controls", "Double-click", "open a route in the editor", "Right-click", "open the route menu",
         "Ctrl / Shift-click", "select multiple routes", "Shown/Hidden chip", "toggle a route in the world", "Ctrl+A", "select all matching routes", "Space",
         "show or hide the focused route", "Delete key", "delete the selection (confirm)");
      if (open) {
         g.nextStratum();
         this.zones.draw(g, this.font, mx, my);
      }
   }

   // ----- dragging -----

   /** Where the dragged route would land: a row to go in front of, or a folder's header to go into. */
   private int drop(double my) {
      double at = my - ROWS_TOP + this.scroll.at;
      int i = Math.clamp((int)Math.floor(at / PITCH), 0, this.rows.size());
      if (i < this.rows.size() && this.rows.get(i).route != null && at - i * PITCH > PITCH / 2.0) {
         i++;
      }
      return i;
   }

   private void dragged(GuiGraphicsExtractor g, int mx, int my) {
      if (my < ROWS_TOP + 12) {
         this.scroll.to(this.scroll.at - 3);
      } else if (my > this.bottom - 12) {
         this.scroll.to(this.scroll.at + 3);
      }
      int i = this.drop(my);
      int y = ROWS_TOP + i * PITCH - this.scroll.at;
      if (i < this.rows.size() && this.rows.get(i).route == null) {
         dashes(g, this.left(), y, this.right(), y + ROW, true);
      } else {
         boolean inside = i > 0 && this.rows.get(i - 1).folder != null && (i == this.rows.size() || this.rows.get(i).folder != null);
         g.fill(this.left() + (inside ? 18 : 0), y - 2, this.right(), y, accent());
      }
      int top = my - ROW / 2;
      g.fill(this.left(), top, this.right(), top + ROW, 0xFF161222);
      this.row(g, new Row(null, null, this.pressed, 0, 0), top, false, -1, -1);
      dashes(g, this.left(), top, this.right(), top + ROW, false);
      g.requestCursor(CursorTypes.POINTING_HAND);
   }

   private void dropped(double my) {
      int i = this.drop(my);
      Route r = this.pressed;
      if (i < this.rows.size()) {
         Row to = this.rows.get(i);
         if (to.route == null) {
            this.library.put(r, to.folder, null);
            to.folder.collapsed = false;
         } else {
            this.library.put(r, to.folder, to.route);
         }
      } else {
         this.library.put(r, null, null);
      }
      this.rows();
      this.reveal(r);
   }

   // ----- input -----

   @Override
   boolean press(MouseButtonEvent e, boolean twice) {
      if (this.zones.isOpen()) {
         if (!this.zones.click(e.x(), e.y()) && !in(e.x(), e.y(), this.selectorX, 10, ZoneList.WIDTH, BUTTON)) {
            this.zones.close();
         }
         if (!this.zones.isOpen()) {
            this.rebuildWidgets();
            return true;
         }
         return !in(e.x(), e.y(), this.selectorX, 10, ZoneList.WIDTH, BUTTON);
      }
      if (this.scroll.press(e.x(), e.y())) {
         return true;
      }
      int i = this.rowAt(e.x(), e.y());
      if (i < 0) {
         return false;
      }
      this.setFocused(null);
      Row row = this.rows.get(i);
      boolean right = e.button() == InputConstants.MOUSE_BUTTON_RIGHT;
      int end = this.right() - GAP;
      if (row.route == null) {
         if (row.room != null) {
            this.selectAll(this.visible().stream().filter(r -> r.zone().equals(row.room)).toList(), e.hasControlDown());
            if (right) {
               this.routeMenu((int)e.x(), (int)e.y());
            }
         } else if (right) {
            this.folderMenu(row.folder, (int)e.x(), (int)e.y());
         } else if (e.x() >= end - CHIP_W && e.x() < end) {
            click();
            this.go(new FolderScreen(this, row.folder.zone, row.folder, List.of()));
         } else if (e.x() >= end - CHIP_W * 2 - GAP && e.x() < end - CHIP_W - GAP) {
            click();
            this.selectAll(this.library.inside(row.folder), e.hasControlDown());
         } else {
            click();
            this.fold(row.folder);
         }
         return true;
      }
      Route r = row.route;
      if (right) {
         if (!this.selected.contains(r)) {
            this.pick(r);
         }
         if (e.hasShiftDown()) {
            this.move(this.selection());
         } else {
            this.routeMenu((int)e.x(), (int)e.y());
         }
      } else if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
         if (e.x() >= end - CHIP_W - 4) {
            click();
            this.toggle(List.of(r), !r.enabled);
         } else if (twice && this.selected.contains(r) && !e.hasControlDown() && !e.hasShiftDown()) {
            this.edit(r);
         } else {
            this.pick(r, e.hasShiftDown(), e.hasControlDown());
            if (!r.temporary && !this.dungeon() && this.search.isBlank() && !e.hasShiftDown() && !e.hasControlDown()) {
               this.pressed = r;
               this.pressX = e.x();
               this.pressY = e.y();
            }
         }
      }
      return true;
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      if (this.zones.isOpen()) {
         return this.zones.drag(e.y());
      }
      if (this.pressed != null) {
         this.dragging |= Math.hypot(e.x() - this.pressX, e.y() - this.pressY) > 4;
         return true;
      }
      return this.scroll.drag(e.y()) || super.mouseDragged(e, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      this.scroll.release();
      this.zones.release();
      if (this.dragging) {
         this.dropped(e.y());
      }
      this.dragging = false;
      this.pressed = null;
      return super.mouseReleased(e);
   }

   @Override
   boolean wheel(double mx, double my, double by) {
      if (this.zones.isOpen()) {
         this.zones.wheel(by);
      } else {
         this.scroll.wheel(by, PITCH);
      }
      return true;
   }

   @Override
   boolean key(KeyEvent e, boolean typing) {
      int key = e.key();
      boolean enter = key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER;
      if (this.zones.isOpen()) {
         if (key == InputConstants.KEY_ESCAPE) {
            this.zones.close();
            this.rebuildWidgets();
            return true;
         }
         if (enter) {
            this.zones.first();
            return true;
         }
         return false;
      }
      if (key == InputConstants.KEY_F && e.hasControlDown()) {
         this.setFocused(this.searchBox);
         return true;
      }
      if (typing || this.getFocused() != null && (enter || key == InputConstants.KEY_SPACE)) {
         return false;
      }
      int page = Math.max(1, (this.bottom - ROWS_TOP) / PITCH - 1);
      switch (key) {
         case InputConstants.KEY_UP -> this.walk(-1, e.hasShiftDown());
         case InputConstants.KEY_DOWN -> this.walk(1, e.hasShiftDown());
         case InputConstants.KEY_PAGEUP -> this.walk(-page, e.hasShiftDown());
         case InputConstants.KEY_PAGEDOWN -> this.walk(page, e.hasShiftDown());
         case InputConstants.KEY_HOME -> this.walk(-100000, e.hasShiftDown());
         case InputConstants.KEY_END -> this.walk(100000, e.hasShiftDown());
         case InputConstants.KEY_A -> {
            if (!e.hasControlDown()) {
               return false;
            }
            this.selectAll(this.visible(), false);
         }
         case InputConstants.KEY_DELETE -> this.deleteClicked();
         case InputConstants.KEY_SPACE -> {
            List<Route> now = this.selection();
            this.toggle(now, now.stream().noneMatch(r -> r.enabled));
         }
         case org.lwjgl.sdl.SDLScancode.SDL_SCANCODE_APPLICATION -> this.routeMenu(this.left() + 40, ROWS_TOP + GAP);
         default -> {
            if (!enter || this.single() == null) {
               return false;
            }
            this.edit(this.single());
         }
      }
      return true;
   }
}
