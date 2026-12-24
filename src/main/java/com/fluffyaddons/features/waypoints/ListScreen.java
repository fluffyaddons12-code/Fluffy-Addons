package com.fluffyaddons.features.waypoints;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.TypeBox;
import com.fluffyaddons.core.ui.Ui;
import com.fluffyaddons.core.ui.WindowScreen;
import com.mojang.blaze3d.platform.InputConstants;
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
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/** The waypoint window: the routes of one island on the left, the chosen one on the right. */
final class ListScreen extends RouteEditor {
   private static final int LIST_W = 196;
   private static final int HEAD_H = 21;
   private static final int ROW = 27;
   private static final int GREEN = 0xFF7FE6A6;
   private static final int ROOM = 0xFFFF8A8A;

   /** The view you left, for as long as you stay on the same island. */
   private static String keptAt;
   private static String kept;

   /** A folder, a room's header, or a route (with a room: the only route of it, drawn as the room). */
   private record Row(Folder folder, String room, Route route, int count, int y, int h) {
      boolean inside() {
         return this.route != null && this.room == null && this.folder != null;
      }
   }

   private record Removed(Route route, int at, Folder folder) {
   }

   private String zone;
   private String search = "";
   private EditBox searchBox;
   private final Scroll scroll = new Scroll();
   private List<Row> rows = List.of();
   private int contentH;
   private int builtVersion = -1;
   private String builtHere = "";
   private final LinkedHashSet<Route> chosen = new LinkedHashSet<>();
   private Route anchor;
   private Route last;
   /** On a narrow screen the list and the route take turns. */
   private boolean split;
   private boolean routePage;
   private int listY;
   private int rowsY;
   private int listH;

   private Route pressed;
   private double pressY;
   private boolean dragging;
   private int dragAt;

   ListScreen(Screen parent) {
      super("Waypoints", parent, 580, 344);
      String here = this.library.hereOrUnknown();
      this.zone = kept != null && here.equals(keptAt) ? kept : RoomRoutes.isRoom(here) ? ZoneList.ROOMS : here;
   }

   /** The window with this route open. */
   static ListScreen of(Route r) {
      ListScreen s = new ListScreen(null);
      Route saved = Editing.saved(r);
      s.zone = saved.temporary ? ZoneList.TEMPORARY : RoomRoutes.isRoom(saved.zone()) ? ZoneList.ROOMS : saved.zone();
      s.chosen.add(saved);
      s.anchor = s.last = saved;
      s.edit(saved);
      s.routePage = true;
      s.keysHere = true;
      return s;
   }

   void show(String zone) {
      if (!zone.equals(this.zone)) {
         this.zone = zone;
         keptAt = this.library.hereOrUnknown();
         kept = zone;
         this.chosen.clear();
         this.anchor = this.last = null;
         this.scroll.top();
         this.routePage = false;
      }
      this.rows();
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
      return this.all().stream().filter(this.chosen::contains).toList();
   }

   private Route single() {
      return this.chosen.size() == 1 ? this.chosen.getFirst() : null;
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
      this.chosen.retainAll(new HashSet<>(all));
      List<Row> out = new ArrayList<>();
      this.contentH = 0;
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
               this.put(out, null, z, in.getFirst(), 1);
            } else if (!in.isEmpty()) {
               this.put(out, null, z, null, rooms.get(z).size());
               in.forEach(r -> this.put(out, null, null, r, 0));
            }
         }
      } else {
         if (!this.temporary()) {
            for (Folder f : this.library.foldersIn(this.zone)) {
               List<Route> members = this.library.inside(f);
               boolean named = !word.isEmpty() && has(f.name, word);
               List<Route> in = members.stream().filter(r -> named || this.matches(r, word)).toList();
               if (word.isEmpty() || named || !in.isEmpty()) {
                  this.put(out, f, null, null, members.size());
                  if (!f.collapsed || !word.isEmpty()) {
                     in.forEach(r -> this.put(out, f, null, r, 0));
                  }
               }
            }
         }
         all.stream().filter(r -> this.library.folder(r) == null && this.matches(r, word)).forEach(r -> this.put(out, null, null, r, 0));
      }
      this.rows = out;
      if (this.chosen.isEmpty() && !out.isEmpty()) {
         // Something to look at right away: the first route that's shown.
         List<Route> shown = this.visible();
         Route first = shown.stream().filter(r -> r.enabled).findFirst().orElse(shown.isEmpty() ? null : shown.getFirst());
         if (first != null) {
            this.chosen.add(first);
            this.anchor = this.last = first;
         }
      }
      this.edit(this.single());
   }

   private void put(List<Row> out, Folder f, String room, Route r, int count) {
      int h = r == null ? HEAD_H : ROW;
      if (r == null && !out.isEmpty()) {
         this.contentH += 4;
      }
      out.add(new Row(f, room, r, count, this.contentH, h));
      this.contentH += h;
   }

   private static String subtitle(Route r) {
      return r.size() == 0 ? "Empty" : Texts.count(r.size(), "point") + (progress(r).isEmpty() ? "" : ", " + progress(r));
   }

   /** "2/8 done", "done" or nothing. */
   private static String progress(Route r) {
      if (r.all || r.size() == 0) {
         return "";
      }
      if (r.walk.finished()) {
         return "done";
      }
      int total = r.mains(true);
      int done = 0;
      for (int i = 0; i < r.walk.main() && i < r.size(); i++) {
         done += !r.get(i).sub() && r.get(i).on() ? 1 : 0;
      }
      return done == 0 || total == 0 ? "" : done + "/" + total + " done";
   }

   private int secrets(String room) {
      return this.library.in(room).stream().mapToInt(r -> (int)r.points().stream().filter(p -> p.has(Point.SECRET)).count()).max().orElse(0);
   }

   // ----- building -----

   @Override
   protected void init() {
      super.init();
      this.split = this.w >= 480;
      this.searchBox = this.searchBox("Search routes", this.search, s -> {
         this.search = s;
         this.scroll.top();
         this.routePage = false;
         this.rows();
      });
      this.rows();
   }

   @Override
   public void tick() {
      super.tick();
      if (!this.dragging && (this.builtVersion != this.library.version || !this.builtHere.equals(this.library.hereOrUnknown()))) {
         this.rows();
      }
   }

   private boolean alone() {
      return !this.split && this.routePage;
   }

   @Override
   protected boolean back() {
      return super.back() || this.alone();
   }

   @Override
   public void onClose() {
      if (this.peek) {
         this.peek = false;
      } else if (this.alone()) {
         this.routePage = false;
      } else {
         super.onClose();
      }
   }

   // ----- actions -----

   private void refresh() {
      this.library.changed();
      this.library.refresh();
      this.rows();
   }

   private void hideAll() {
      List<Route> all = this.all();
      List<Route> shown = all.stream().filter(r -> r.enabled).toList();
      if (shown.isEmpty()) {
         all.forEach(r -> r.enabled = true);
      } else {
         shown.forEach(r -> r.enabled = false);
         this.say("Hid " + Texts.count(shown.size(), "route"), "Undo", () -> this.toggle(shown, true));
      }
      this.refresh();
   }

   private void toggle(Collection<Route> routes, boolean on) {
      routes.forEach(r -> r.enabled = on);
      this.refresh();
   }

   @Override
   void deleteRoute() {
      List<Route> now = this.selection();
      if (now.isEmpty()) {
         return;
      }
      int points = now.stream().mapToInt(Route::size).sum();
      Route one = now.size() == 1 ? now.getFirst() : null;
      if (points == 0) {
         this.remove();
         return;
      }
      this.confirm(one != null ? "Delete " + (one.name.isBlank() ? "this route" : Texts.styled(one.name).getString()) + "?" : "Delete " + now.size() + " routes?",
         (points == 1 ? "Its point goes too." : "The " + points + " points in " + (one != null ? "it" : "them") + " go too.") + (this.temporary() ? "" : " You can undo it right after."),
         "Delete", this::remove);
   }

   private void remove() {
      List<Route> gone = this.selection();
      if (gone.isEmpty()) {
         return;
      }
      this.routePage = false;
      if (this.temporary()) {
         this.library.unfocus();
         gone.forEach(this.library.temporaries()::remove);
         this.library.temporaryWent();
         this.refresh();
         return;
      }
      List<Removed> removed = gone.stream().map(r -> new Removed(r, this.library.position(r), this.library.folder(r))).sorted(Comparator.comparingInt(Removed::at)).toList();
      gone.forEach(this.library::remove);
      this.chosen.clear();
      this.say(gone.size() == 1 ? "Deleted " + Texts.styled(gone.getFirst().name).getString() : "Deleted " + gone.size() + " routes", "Undo", () -> {
         // From the front, so each one's old place counts the ones before it.
         removed.forEach(r -> this.library.restore(r.route, r.at, r.folder));
         this.chosen.clear();
         removed.forEach(r -> this.chosen.add(r.route));
         this.refresh();
      });
      this.refresh();
   }

   private void newRoute() {
      String z = this.zone;
      if (this.dungeon() || this.temporary()) {
         z = this.library.hereOrUnknown();
         if (this.dungeon() && !RoomRoutes.isRoom(z)) {
            this.say("Stand in a dungeon room to make a route for it.", Ui.WARN, SHORT);
            return;
         }
      }
      if (z.equals(Zones.UNKNOWN)) {
         this.say("Choose an island first.", Ui.WARN, SHORT);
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
      if (!this.belongs(r)) {
         this.show(z);
      }
      this.search = "";
      this.searchBox.setValue("");
      this.rows();
      this.pick(r);
      this.reveal(r);
      this.routePage = true;
   }

   private void importClipboard() {
      String z = this.zone.equals(Zones.UNKNOWN) || this.temporary() || this.dungeon() ? null : this.zone;
      Importing.clipboard(z, done -> {
         if (this.minecraft.gui.screen() != this || done.routes().isEmpty()) {
            return;
         }
         String to = done.routes().getFirst().zone();
         this.show(RoomRoutes.isRoom(to) ? ZoneList.ROOMS : to);
         this.chosen.clear();
         done.routes().stream().filter(this::belongs).forEach(this.chosen::add);
         this.rows();
         this.reveal(done.routes().getFirst());
      });
   }

   private void export() {
      List<Route> now = this.selection();
      if (now.isEmpty()) {
         now = this.visible().isEmpty() ? this.all() : this.visible();
         if (now.isEmpty()) {
            this.say("Nothing to share in " + ZoneList.label(this.zone) + ".", Ui.WARN, SHORT);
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
         return;
      }
      if (routes.stream().anyMatch(r -> RoomRoutes.isRoom(r.zone()))) {
         this.say("Dungeon room routes can't move to an island.", Ui.WARN, SHORT);
      } else if (routes.stream().anyMatch(r -> r.temporary)) {
         this.say("Temporary routes can't be moved.", Ui.WARN, SHORT);
      } else {
         this.openZones((int)this.clickX, (int)this.clickY, z -> {
            routes.forEach(r -> {
               this.library.put(r, null, null);
               r.moveTo(z);
            });
            this.library.changed();
            this.library.refresh();
            this.show(z);
            this.chosen.clear();
            this.chosen.addAll(routes);
            this.rows();
            this.say("Moved " + (routes.size() == 1 ? routes.getFirst().name : routes.size() + " routes") + " to " + Zones.name(z), TEXT, SHORT);
         });
      }
   }

   private void newFolder(List<Route> put) {
      if (this.temporary() || this.dungeon()) {
         this.say("Folders are for the routes of an island.", Ui.WARN, SHORT);
         return;
      }
      this.go(new FolderScreen(this, this.zone, null, put));
   }

   private void icon(List<Route> now) {
      Route r = now.getFirst();
      this.go(new IconScreen(this, r.icon == null ? "" : r.icon, r.zone(), s -> {
         now.forEach(o -> o.icon = s);
         this.library.changed();
      }));
   }

   private void routeMenu(int x, int y) {
      List<Route> now = this.selection();
      if (now.isEmpty()) {
         return;
      }
      Route r = now.getFirst();
      boolean one = now.size() == 1;
      Items items = new Items();
      if (!this.split) {
         items.add("Open", "", Icon.PENCIL, one, () -> this.routePage = true);
      }
      boolean on = now.stream().anyMatch(o -> o.enabled);
      items.add(on ? "Hide" : "Show", "Space", on ? Icon.EYE_OFF : Icon.EYE, () -> this.toggle(now, !on));
      items.add("Share", "", Icon.EXPORT, this::export);
      if (!r.temporary) {
         items.add("Icon", "", Icon.CHEST, () -> this.icon(now));
      }
      if (one) {
         Scope scope = Scope.route(r);
         items.add("Its own look", scope.count() > 0 ? scope.count() + " set" : "", Icon.BRUSH, () -> this.go(new SettingsScreen(this, scope)));
         if (scope.count() > 0) {
            items.add("Copy look", "", Icon.SHARE, () -> this.say(scope.copy(), TEXT, SHORT));
         }
      }
      if (Scope.copied() != null) {
         items.add("Paste look (" + Scope.copied().size() + ")", "", Icon.DOWNLOAD, () -> {
            String said = "";
            for (Route o : now) {
               said = Scope.route(o).paste();
            }
            this.say(one ? said : "Pasted " + Scope.copied().size() + " settings on " + now.size() + " routes", TEXT, SHORT);
         });
      }
      String id = one ? this.library.reference(r) : null;
      if (id != null) {
         items.add("Copy route ID", id, Icon.SHARE, () -> {
            this.minecraft.keyboardHandler.setClipboard(id);
            this.say("Copied " + id, TEXT, SHORT);
         });
      }
      if (!r.temporary && !this.dungeon()) {
         items.add("New folder with " + (one ? "it" : "them"), "", Icon.FOLDER, () -> this.newFolder(now));
         items.add("Move to another island", "", Icon.MOVE, () -> this.move(now));
         if (one && this.search.isBlank()) {
            items.add("Move up", "", Icon.UP, () -> this.step(r, -1));
            items.add("Move down", "", Icon.DOWN, () -> this.step(r, 1));
         }
      }
      items.danger(one ? "Delete" : "Delete " + now.size() + " routes", "Delete", this::deleteRoute);
      this.openActions(items, x, y);
   }

   private void step(Route r, int by) {
      if (this.library.step(r, by)) {
         this.rows();
         this.reveal(r);
      }
   }

   private void folderMenu(Folder f, int x, int y) {
      Items items = new Items();
      items.add("Select its routes", "", Icon.CHECK, () -> this.selectAll(this.library.inside(f), false));
      items.add("Name and color", "", Icon.PENCIL, () -> this.go(new FolderScreen(this, f.zone, f, List.of())));
      items.add(f.collapsed ? "Open" : "Close", "click", f.collapsed ? Icon.FOLDER_OPEN : Icon.FOLDER, () -> this.fold(f));
      this.openActions(items, x, y);
   }

   private void fold(Folder f) {
      f.collapsed = !f.collapsed;
      this.library.changed();
      this.rows();
   }

   // ----- choosing -----

   private void chose() {
      this.keysHere = false;
      this.edit(this.single());
   }

   private void selectAll(List<Route> routes, boolean add) {
      if (!add) {
         this.chosen.clear();
      }
      this.chosen.addAll(routes);
      this.last = this.anchor = routes.isEmpty() ? null : routes.getFirst();
      this.chose();
   }

   private void pick(Route r) {
      this.chosen.clear();
      this.chosen.add(r);
      this.anchor = this.last = r;
      this.library.pin(r);
      this.chose();
   }

   private void pick(Route r, boolean shift, boolean ctrl) {
      List<Route> shown = this.visible();
      if (shift && this.anchor != null && shown.contains(this.anchor)) {
         int a = shown.indexOf(this.anchor);
         int b = shown.indexOf(r);
         if (!ctrl) {
            this.chosen.clear();
         }
         this.chosen.addAll(shown.subList(Math.min(a, b), Math.max(a, b) + 1));
         this.last = r;
         this.chose();
      } else if (ctrl) {
         if (!this.chosen.remove(r)) {
            this.chosen.add(r);
         }
         this.anchor = this.last = r;
         this.chose();
      } else {
         this.pick(r);
      }
   }

   private void reveal(Route r) {
      for (Row row : this.rows) {
         if (row.route == r) {
            this.scroll.show(row.y, row.h);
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

   @Override
   protected void drawBehind(GuiGraphicsExtractor g) {
      if (!this.peek) {
         super.drawBehind(g);
      }
   }

   @Override
   protected void drawFrame(GuiGraphicsExtractor g) {
      if (!this.peek) {
         super.drawFrame(g);
      }
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      if (this.peek) {
         this.drawPeek(g);
         return;
      }
      this.tools(g);
      int y = this.top();
      int h = this.y + this.h - 12 - y;
      if (this.split) {
         this.list(g, this.left(), y, LIST_W, h);
         this.rightSide(g, this.left() + LIST_W + 10, y, this.right() - this.left() - LIST_W - 10, h);
      } else if (this.routePage && this.chosen.size() == 1) {
         this.rightSide(g, this.left(), y, this.right() - this.left(), h);
      } else {
         this.routePage = false;
         this.list(g, this.left(), y, this.right() - this.left(), h);
      }
      this.drawSaid(g);
   }

   private void tools(GuiGraphicsExtractor g) {
      int x = this.headRight;
      int y = this.y + 9;
      if (this.split) {
         int bw = this.buttonW("New route", PixelIcons.PLUS);
         this.button(g, x -= bw, y, bw, 19, "New route", PixelIcons.PLUS, true, this::newRoute);
         bw = this.buttonW("Import", PixelIcons.DOWNLOAD);
         this.button(g, x -= bw + 6, y, bw, 19, "Import", PixelIcons.DOWNLOAD, false, this::importClipboard);
         if (this.over(x, y, bw, 19)) {
            this.tip("Reads a route code from the clipboard");
         }
      } else {
         this.icon(g, x -= 19, y, 19, PixelIcons.PLUS, "New route", true, this::newRoute);
         this.icon(g, x -= 23, y, 19, PixelIcons.DOWNLOAD, "Import a route code from the clipboard", true, this::importClipboard);
      }
      String label = ZoneList.label(this.zone);
      int zw = Math.min(Fonts.width(this.font, label) + 26, Math.max(50, x - 6 - this.left() - 24 - Fonts.titleWidth(this.font, this.heading(), Ui.H1) - 8));
      int zx = x - 6 - zw;
      Theme.button(g, zx, y, zw, 19, this.over(zx, y, zw, 19) ? 1.0F : 0.0F, false);
      this.fit(g, label, zx + 8, y + 6, zw - 24, TEXT);
      PixelIcons.DOWN.draw(g, zx + zw - 13, y + 8, DIM);
      this.hit(zx, y, zw, 19, () -> this.openZones(zx, y + 21, null));
   }

   private void list(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      int foot = y + h - 19;
      this.listY = y;
      this.listH = foot - 7 - y;
      List<Route> all = this.all();
      boolean any = all.stream().anyMatch(r -> r.enabled);
      String hide = any || all.isEmpty() ? "Hide all" : "Show all";
      int bw = this.buttonW(hide, PixelIcons.EYE);
      this.button(g, x, foot, bw, 19, hide, PixelIcons.EYE, false, this::hideAll);
      int ix = x + w - 19;
      this.icon(g, ix, foot, 19, PixelIcons.GEAR, "Waypoint settings", true, () -> this.go(new SettingsScreen(this, null)));
      if (this.dungeon()) {
         this.small(g, ix -= 23, foot, 19, Icon.BRUSH, "How dungeon routes look", true, false, () -> this.go(new SettingsScreen(this, Scope.zone("dungeon"))));
      } else {
         this.icon(g, ix -= 23, foot, 19, PixelIcons.FOLDER, "New folder", true, () -> this.newFolder(List.of()));
      }
      this.small(g, ix - 23, foot, 19, Icon.CLOCK, "Add a temporary point where I stand", this.minecraft.player != null, false, () -> this.go(new TempScreen(this)));
      if (this.rows.isEmpty()) {
         String title = !this.search.isBlank() ? "Nothing found" : this.dungeon() ? "No dungeon room routes" : this.temporary() ? "No temporary points" : "No routes here yet";
         this.centerText(g, title, x, y + this.listH / 2 - 8, w, DIM);
         return;
      }
      if (this.dragging) {
         if (this.dragAt < y + 12) {
            this.scroll.show(this.scroll.offset() - 5, 1);
         } else if (this.dragAt > y + this.listH - 12) {
            this.scroll.show(this.scroll.offset() + this.listH + 5, 1);
         }
      }
      int top = this.beginScroll(g, this.scroll, x, y, w, this.listH);
      this.rowsY = top;
      for (Row r : this.rows) {
         if (top + r.y + r.h > y && top + r.y < y + this.listH) {
            this.row(g, r, x, top + r.y, w);
         }
      }
      if (this.dragging) {
         this.dragged(g, x, w);
      }
      this.endScroll(g, this.scroll, this.contentH);
   }

   private void row(GuiGraphicsExtractor g, Row row, int x, int y, int w) {
      boolean over = this.over(x, y, w, row.h);
      if (row.route == null) {
         this.header(g, row, x, y, w, over);
         return;
      }
      this.routeRow(g, row, x + (row.inside() ? 9 : 0), y, w - (row.inside() ? 9 : 0), over);
      this.hitAny(x, y, w, row.h, b -> this.pressRoute(row.route, b, (int)this.clickX >= x + w - 32));
   }

   private void header(GuiGraphicsExtractor g, Row row, int x, int y, int w, boolean over) {
      if (over) {
         Draw.roundFill(g, x, y, w, row.h - 1, Math.min(Theme.radius(), 6), Theme.fade(Theme.raised(), 0.5F));
      }
      String count = String.valueOf(row.count);
      int end = x + w - 9 - Fonts.width(this.font, count);
      if (row.folder == null) {
         boolean here = row.room.equals(this.builtHere);
         this.fit(g, RoomRoutes.name(row.room) + (here ? " (you are here)" : ""), x + 7, y + 7, end - x - 12, here ? GREEN : ROOM);
         this.text(g, count, end, y + 7, DIM);
         this.hitAny(x, y, w, row.h, b -> {
            this.selectAll(this.visible().stream().filter(r -> r.zone().equals(row.room)).toList(), this.minecraft.hasControlDown());
            if (b == 1) {
               this.routeMenu((int)this.clickX, (int)this.clickY);
            }
         });
         return;
      }
      Folder f = row.folder;
      boolean open = !f.collapsed || !this.search.isBlank();
      (open ? PixelIcons.DOWN : PixelIcons.RIGHT).centered(g, x + 3, y, 10, row.h - 1, DIM);
      PixelIcons.FOLDER.centered(g, x + 15, y, 12, row.h - 1, 0xFF000000 | SettingsScreen.readable(f.color));
      styled(g, this.font, f.name, x + 32, y + 7, end - x - 38 - (over ? 20 : 0), over ? TEXT : DIM);
      this.text(g, count, end, y + 7, DIM);
      this.hitAny(x, y, w, row.h, b -> {
         if (b == 1) {
            this.folderMenu(f, (int)this.clickX, (int)this.clickY);
         } else if (b == 0) {
            this.fold(f);
         }
      });
      if (over) {
         this.icon(g, end - 20, y + 2, 16, PixelIcons.EDIT, "Name and color", false, () -> this.go(new FolderScreen(this, f.zone, f, List.of())));
      }
   }

   private void routeRow(GuiGraphicsExtractor g, Row row, int x, int y, int w, boolean over) {
      Route r = row.route;
      boolean on = this.chosen.contains(r);
      if (on || over) {
         Draw.roundFill(g, x, y, w, row.h - 1, Math.min(Theme.radius(), 7), on ? Theme.raised() : Theme.fade(Theme.raised(), 0.5F));
      }
      if (on && this.split && this.chosen.size() == 1) {
         Draw.roundOutline(g, x, y, w, row.h - 1, Math.min(Theme.radius(), 7), Theme.accent());
      }
      int tx = x + 20;
      if (r.temporary) {
         Icon.CLOCK.draw(g, x + 2, y + 5, GREEN);
      } else if (ItemIcons.item(r.icon) != null) {
         item(g, ItemIcons.stack(r.icon), x + 5, y + 6, 13);
         tx = x + 24;
      } else {
         int from = 0xFF000000 | (r.colors == Route.Colors.STATIC ? r.single : r.colors == Route.Colors.AUTO ? r.start : r.size() > 0 ? r.get(0).color : r.single);
         int to = 0xFF000000 | (r.colors == Route.Colors.STATIC ? r.single : r.colors == Route.Colors.AUTO ? r.end : r.size() > 0 ? r.get(r.size() - 1).color : r.single);
         Draw.roundGradient(g, x + 8, y + 6, 4, 14, 2, from, to);
      }
      int end = x + w - 8 - Theme.SWITCH_W;
      Theme.toggle(g, end, y + 8, this.anim(r, r.enabled, 16.0F));
      int room = end - 6 - tx;
      int ink = r.enabled ? TEXT : DIM;
      if (row.room != null) {
         boolean here = row.room.equals(this.builtHere);
         int secrets = this.secrets(row.room);
         this.fit(g, RoomRoutes.name(row.room), tx, y + 5, room, here ? GREEN : ink);
         this.fit(g, r.name + (secrets > 0 ? ", " + Texts.count(secrets, "secret") : "") + (here ? ", you are here" : ""), tx, y + 15, room, DIM);
         return;
      }
      String id = this.prefs.all.showRouteIdsInMenus ? this.library.reference(r) : null;
      int nw = styled(g, this.font, r.temporary ? "Temporary" : r.name.isBlank() ? "No name" : r.name, tx, y + 5, room, ink);
      String extra = (id == null ? "" : id) + (r.temporary ? (id == null ? "" : " ") + Zones.name(r.zone()) : "");
      if (!extra.isEmpty() && room - nw > 20) {
         this.fit(g, extra, tx + nw + 6, y + 5, room - nw - 6, DIM);
      }
      this.fit(g, subtitle(r), tx, y + 15, room, DIM);
   }

   private void pressRoute(Route r, int button, boolean onSwitch) {
      this.finishRename(true);
      boolean shift = this.minecraft.hasShiftDown();
      boolean ctrl = this.minecraft.hasControlDown();
      if (button == 1) {
         if (!this.chosen.contains(r)) {
            this.pick(r);
         }
         if (shift) {
            this.move(this.selection());
         } else {
            this.routeMenu((int)this.clickX, (int)this.clickY);
         }
      } else if (button == 0) {
         if (onSwitch) {
            this.toggle(List.of(r), !r.enabled);
            return;
         }
         this.pick(r, shift, ctrl);
         if (shift || ctrl) {
            return;
         }
         if (!r.temporary && !this.dungeon() && this.search.isBlank()) {
            this.pressed = r;
            this.pressY = this.clickY;
            this.dragVertical(my -> {
               this.dragAt = (int)my;
               this.dragging |= Math.abs(my - this.pressY) > 4;
            });
         }
         if (!this.split && !this.dragging) {
            this.routePage = true;
         }
      }
   }

   private void rightSide(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      if (this.route != null && this.chosen.size() == 1) {
         this.drawEditor(g, x, y, w, h);
         return;
      }
      this.card(g, x, y, w, h);
      List<Route> now = this.selection();
      int cx = x + (w - 190) / 2;
      int cy = y + h / 2;
      if (now.size() < 2) {
         String title = !this.search.isBlank() && this.rows.isEmpty() ? "Nothing found" : this.dungeon() ? "Routes for dungeon rooms" : this.temporary() ? "Temporary points" : "Make your first route here";
         String hint = this.dungeon() ? "Stand in a room, then press New route." : this.temporary() ? "Places from chat and your own quick marks show here until they run out."
            : "Press New route and add points where you stand, or import a route code you copied. A code pasted in chat works too.";
         int tw = Fonts.titleWidth(this.font, title, Ui.H1);
         Fonts.title(g, this.font, title, x + (w - tw) / 2, cy - 30, Ui.H1, TEXT);
         int ly = cy - 12;
         for (String line : Ui.wrap(this.font, hint, Math.min(230, w - 30), 4)) {
            this.centerText(g, line, x, ly, w, DIM);
            ly += 11;
         }
         return;
      }
      String title = now.size() + " routes";
      Fonts.title(g, this.font, title, x + (w - Fonts.titleWidth(this.font, title, Ui.H1)) / 2, cy - 72, Ui.H1, TEXT);
      this.centerText(g, Texts.count(now.stream().mapToInt(Route::size).sum(), "point") + " together", x, cy - 55, w, DIM);
      boolean on = now.stream().anyMatch(r -> r.enabled);
      int by = cy - 36;
      this.button(g, cx, by, 190, 19, "Share", PixelIcons.EXPORT, true, this::export);
      this.button(g, cx, by += 23, 190, 19, on ? "Hide them" : "Show them", PixelIcons.EYE, false, () -> this.toggle(now, !on));
      if (!this.temporary()) {
         this.button(g, cx, by += 23, 190, 19, "Change their icon", PixelIcons.IMAGE, false, () -> this.icon(now));
      }
      if (!this.temporary() && !this.dungeon()) {
         this.button(g, cx, by += 23, 190, 19, "Put them in a new folder", PixelIcons.FOLDER, false, () -> this.newFolder(now));
         this.button(g, cx, by += 23, 190, 19, "Move to another island", PixelIcons.GLOBE, false, () -> this.move(now));
      }
      this.button(g, cx, by + 23, 190, 19, "Delete", PixelIcons.TRASH, false, this::deleteRoute);
   }

   // ----- the list of islands -----

   /** With move, picks where routes go to; else what the list shows. */
   private void openZones(int x, int y, Consumer<String> move) {
      ZoneList zones = new ZoneList(this.library, this.zone, move != null);
      TypeBox box = new TypeBox(40);
      int lineH = 17;
      Popup p = new Popup() {
         private List<ZoneList.Row> rows = zones.rows();
         private int first;

         private int shown() {
            return (this.h - 30) / lineH;
         }

         private void again() {
            this.rows = zones.rows();
            this.h = 30 + Math.clamp(this.rows.size(), 1, Math.clamp((ListScreen.this.height - 4 - this.y - 30) / lineH, 1, 14)) * lineH;
            this.first = Math.clamp(this.first, 0, Math.max(0, this.rows.size() - this.shown()));
         }

         @Override
         protected void draw(WindowScreen s, GuiGraphicsExtractor g, int mx, int my) {
            Theme.popup(g, this.x, this.y, this.w, this.h);
            box.draw(g, ListScreen.this.font, this.x + 5, this.y + 5, this.w - 10, 17, move != null ? "Move it to..." : "Search islands", true);
            if (this.rows.isEmpty()) {
               ListScreen.this.centerText(g, "Nothing found", this.x, this.y + 32, this.w, DIM);
            }
            int ty = this.y + 26;
            for (int k = 0; k < this.shown() && this.first + k < this.rows.size(); k++) {
               this.line(g, this.rows.get(this.first + k), ty + k * lineH, Ui.in(mx, my, this.x, ty + k * lineH, this.w, lineH));
            }
            Ui.scrollbar(g, this.x + this.w - 5, ty, this.shown() * lineH, this.rows.size() * lineH, this.first * lineH);
         }

         private void line(GuiGraphicsExtractor g, ZoneList.Row r, int y, boolean over) {
            boolean on = r.zone() != null && move == null && r.zone().equals(ListScreen.this.zone);
            if (over || on) {
               Draw.roundFill(g, this.x + 4, y, this.w - 12, lineH - 1, Math.min(Theme.radius(), 5), on ? Theme.raised() : Theme.fade(Theme.raised(), 0.5F));
            }
            int ink = on || over ? TEXT : r.family() != null || r.count() > 0 ? 0xFFD8D2E6 : DIM;
            if (r.zone() == null && r.family() == null) {
               ListScreen.this.centerText(g, zones.more ? "Show fewer" : "Show every island", this.x, y + 5, this.w, over ? TEXT : LIGHT);
               return;
            }
            int tx = this.x + 11 + (r.inside() ? 10 : 0);
            if (r.family() != null) {
               (zones.unfolded.contains(r.family()) ? PixelIcons.DOWN : PixelIcons.RIGHT).centered(g, tx - 3, y, 9, lineH - 1, DIM);
               tx += 11;
            }
            String count = r.count() > 0 ? String.valueOf(r.count()) : "";
            int end = this.x + this.w - 14 - Fonts.width(ListScreen.this.font, count);
            ListScreen.this.text(g, count, end, y + 5, DIM);
            boolean here = r.zone() != null && r.zone().equals(zones.here());
            if (here) {
               Draw.roundFill(g, end - 9, y + 6, 4, 4, 2, GREEN);
            }
            ListScreen.this.fit(g, r.family() != null ? r.family() : ZoneList.label(r.zone()), tx, y + 5, end - 12 - tx, ink);
         }

         @Override
         protected void click(double mx, double my) {
            int k = Math.floorDiv((int)my - this.y - 26, lineH);
            if (k >= 0 && k < this.shown() && this.first + k < this.rows.size()) {
               this.pick(this.rows.get(this.first + k));
            }
         }

         private void pick(ZoneList.Row r) {
            if (r.family() != null) {
               if (!zones.unfolded.remove(r.family())) {
                  zones.unfolded.add(r.family());
               }
               this.again();
            } else if (r.zone() == null) {
               zones.more = !zones.more;
               this.again();
            } else {
               box.focus(false);
               ListScreen.this.closePopup();
               if (move != null) {
                  move.accept(r.zone());
               } else {
                  ListScreen.this.show(r.zone());
               }
            }
         }

         @Override
         protected void scroll(double by) {
            this.first = Math.clamp(this.first - (int)Math.signum(by) * 3, 0, Math.max(0, this.rows.size() - this.shown()));
         }

         @Override
         protected boolean typing() {
            return true;
         }

         @Override
         protected void type(CharacterEvent e) {
            if (box.type(e)) {
               this.changed();
            }
         }

         private void changed() {
            zones.search = box.value;
            this.first = 0;
            this.again();
         }

         @Override
         protected void key(KeyEvent e) {
            if (e.key() == InputConstants.KEY_ESCAPE) {
               box.focus(false);
               ListScreen.this.closePopup();
            } else if (enter(e)) {
               this.rows.stream().filter(r -> r.zone() != null).findFirst().ifPresent(this::pick);
            } else if (box.erase(e)) {
               this.changed();
            }
         }
      };
      this.putPopup(p, x, y, 190, 30 + Math.clamp(zones.rows().size(), 1, Math.clamp((this.height - 60) / lineH, 5, 14)) * lineH);
      box.focus(true);
   }

   // ----- dragging -----

   /** Where the dragged route would land: a row to go in front of, or a folder's header to go into. */
   private int drop(int my) {
      int at = my - this.rowsY;
      for (int i = 0; i < this.rows.size(); i++) {
         Row r = this.rows.get(i);
         if (at < r.y + r.h) {
            return r.route != null && at > r.y + r.h / 2 ? i + 1 : i;
         }
      }
      return this.rows.size();
   }

   private void dragged(GuiGraphicsExtractor g, int x, int w) {
      int i = this.drop(this.dragAt);
      if (i < this.rows.size() && this.rows.get(i).route == null) {
         Row r = this.rows.get(i);
         Draw.roundOutline(g, x, this.rowsY + r.y, w, r.h - 1, Math.min(Theme.radius(), 6), Theme.accent());
      } else {
         boolean inside = i > 0 && this.rows.get(i - 1).folder != null && (i == this.rows.size() || this.rows.get(i).folder != null);
         int y = this.rowsY + (i < this.rows.size() ? this.rows.get(i).y : this.contentH);
         g.fill(x + (inside ? 9 : 0), y - 1, x + w, y + 1, Theme.accent());
      }
      int top = this.dragAt - ROW / 2;
      Draw.roundFill(g, x, top, w, ROW - 1, Math.min(Theme.radius(), 7), Theme.raised());
      this.routeRow(g, new Row(null, null, this.pressed, 0, 0, ROW), x, top, w, false);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      boolean done = super.mouseReleased(e);
      this.dropPoint();
      if (this.dragging) {
         this.dragging = false;
         int i = this.drop(this.dragAt);
         Route r = this.pressed;
         if (i < this.rows.size()) {
            Row to = this.rows.get(i);
            this.library.put(r, to.folder, to.route);
            if (to.route == null && to.folder != null) {
               to.folder.collapsed = false;
            }
         } else {
            this.library.put(r, null, null);
         }
         this.rows();
         this.reveal(r);
      }
      this.pressed = null;
      return done;
   }

   // ----- keys -----

   @Override
   boolean key(KeyEvent e, boolean typing) {
      if (this.peek) {
         return false;
      }
      int key = e.key();
      if (key == InputConstants.KEY_F && e.hasControlDown()) {
         this.setFocused(this.searchBox);
         this.searchBox.setFocused(true);
         return true;
      }
      if ((this.split || this.routePage) && this.editorKey(e, typing)) {
         return true;
      }
      if (typing || this.keysHere) {
         return false;
      }
      boolean shift = e.hasShiftDown();
      int page = Math.max(1, this.listH / ROW - 1);
      switch (key) {
         case InputConstants.KEY_UP -> this.walk(-1, shift);
         case InputConstants.KEY_DOWN -> this.walk(1, shift);
         case InputConstants.KEY_PAGEUP -> this.walk(-page, shift);
         case InputConstants.KEY_PAGEDOWN -> this.walk(page, shift);
         case InputConstants.KEY_HOME -> this.walk(-100000, shift);
         case InputConstants.KEY_END -> this.walk(100000, shift);
         case InputConstants.KEY_A -> {
            if (!e.hasControlDown()) {
               return false;
            }
            this.selectAll(this.visible(), false);
         }
         case InputConstants.KEY_DELETE -> this.deleteRoute();
         case InputConstants.KEY_SPACE -> {
            List<Route> now = this.selection();
            this.toggle(now, now.stream().noneMatch(r -> r.enabled));
         }
         case org.lwjgl.sdl.SDLScancode.SDL_SCANCODE_APPLICATION -> this.routeMenu(this.left() + 40, this.listY + 10);
         default -> {
            if (!enter(e) || this.single() == null) {
               return false;
            }
            this.routePage = true;
            this.keysHere = true;
         }
      }
      return true;
   }
}
