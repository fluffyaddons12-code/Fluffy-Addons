package com.fluffyaddons.features.waypoints;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** All routes and folders, which of them show where you are, and the file they are saved in. */
final class Library {
   private static final int SCHEMA = 2;
   private static final long SAVE_AFTER_MS = 400L;
   private static final int MAX_NUMBER = 1_000_000_000;

   private final Prefs prefs;
   private final Path file;
   private final Map<String, Route> routes = new LinkedHashMap<>();
   private final Map<String, Folder> folders = new LinkedHashMap<>();
   /** Which folder a route is in. */
   private final Map<Route, Folder> filed = new HashMap<>();
   /** The highest route number a zone ever had, so a deleted route's number isn't given out again. */
   private final Map<String, Integer> numbers = new HashMap<>();
   private final Map<String, Route> temporary = new LinkedHashMap<>();

   /** The island (or dungeon floor) you are on; null while it isn't known. */
   private String island;
   private String roomId;
   private RoomRoutes.Room room;
   private boolean boss;
   /** Everything is hidden with the key. */
   boolean hidden;
   /** Edit mode works on one route: only that one shows. */
   private Route alone;
   private boolean editing;
   private Route pinned;
   private Route focusedTemp;
   private final Map<String, Route> lastEdited = new HashMap<>();
   /** The copy of a room's route in the room you are in, and what it was made from. */
   private Route placed;
   private int placedVersion;
   private RoomRoutes.Room placedIn;
   private int placedSteps;

   private List<Route> active;
   /** Goes up when the menu has something new to show. */
   int version;

   private long dirtyAt;
   private boolean readOnly;
   private ExecutorService writer;

   Library(Path folder, Prefs prefs) {
      this.file = folder.resolve("waypoints.json");
      this.prefs = prefs;
   }

   // ----- where you are -----

   /** The zone whose routes show: the dungeon room if you are in one. */
   String here() {
      return this.roomId != null ? this.roomId : this.island;
   }

   String hereOrUnknown() {
      return this.here() == null ? Zones.UNKNOWN : this.here();
   }

   String island() {
      return this.island;
   }

   RoomRoutes.Room room() {
      return this.room;
   }

   /** True if you changed place. */
   boolean moved(String island, String roomId, RoomRoutes.Room room, boolean boss) {
      boolean zone = !java.util.Objects.equals(island, this.island);
      if (!zone && boss == this.boss && java.util.Objects.equals(roomId, this.roomId) && java.util.Objects.equals(room, this.room)) {
         return false;
      }
      if (zone && island != null && Zones.isCatacombs(island) && (this.island == null || !Zones.isCatacombs(this.island))) {
         this.restartRooms();
      }
      this.island = island;
      this.roomId = roomId;
      this.room = room;
      this.boss = boss;
      if (this.focusedTemp != null && !this.focusedTemp.zone().equals(this.here())) {
         this.unfocus();
      }
      this.active = null;
      return true;
   }

   /** A new dungeon: every room starts over. */
   void restartRooms() {
      this.placed = null;
      this.placedIn = null;
      for (Route r : this.routes.values()) {
         if (r.dungeon) {
            r.walk.restart();
         }
      }
      this.active = null;
   }

   /** The routes that show now. */
   List<Route> active() {
      if (this.active == null) {
         this.placeRoom();
         this.active = this.findActive();
      }
      return this.active;
   }

   private List<Route> findActive() {
      if (this.alone != null) {
         Route r = this.alone.dungeon ? this.placed != null && this.placed.source == this.alone ? this.placed : null : this.alone;
         return r == null ? List.of() : List.of(r);
      }
      String here = this.here();
      if (this.hidden || here == null) {
         return List.of();
      }
      List<Route> out = new ArrayList<>();
      for (Route r : this.routes.values()) {
         if (r.enabled && !r.dungeon && Zones.same(r.zone(), here) && (this.boss || !bossRoute(r)) && this.focusedTemp == null) {
            out.add(r);
         }
      }
      if (this.placed != null && (this.focusedTemp == null) && (this.placed.walk.showAll || !this.placed.walk.finished() || !this.prefs.all.hideCompletedRooms)) {
         out.add(this.placed);
      }
      Route temp = this.temporary.get(here);
      if (temp != null && (this.focusedTemp == null || this.focusedTemp == temp)) {
         out.add(temp);
      }
      return out;
   }

   /** Routes of a dungeon floor are for its boss room. */
   private static boolean bossRoute(Route r) {
      return Zones.isCatacombs(r.zone()) && (Zones.isFloor(r.zone()) || r.zone().equals("dungeon"));
   }

   /** Progress or the settings changed what shows, without a change to a saved route. */
   void refresh() {
      this.active = null;
      this.version++;
   }

   private void placeRoom() {
      Look look = this.prefs.all;
      Route from = this.room == null || !look.enabled ? null : this.roomRoute(this.room.id());
      if (from == null) {
         this.placed = null;
         return;
      }
      if (this.placed != null && this.placed.source == from && this.placedVersion == from.version && this.room.equals(this.placedIn)
         && this.placedSteps == look.visibleSecretStages) {
         this.placed.walk.showAll = this.editing;
         return;
      }
      Route now = RoomRoutes.placed(from, this.room, look.visibleSecretStages);
      if (this.placed != null && this.placed.source == from && this.room.equals(this.placedIn)) {
         now.walk.follow(this.placed.walk);
      }
      now.walk.showAll = this.editing;
      this.placed = now;
      this.placedVersion = from.version;
      this.placedIn = this.room;
      this.placedSteps = look.visibleSecretStages;
   }

   /** Only one route per room is placed: the one edited last, else the one that is there already, else the first. */
   private Route roomRoute(String id) {
      if (this.alone != null && this.alone.dungeon && this.alone.zone().equals(id)) {
         return this.alone;
      }
      Route edited = this.lastEdited(id);
      if (edited != null && edited.enabled && edited.size() > 0) {
         return edited;
      }
      Route first = null;
      for (Route r : this.routes.values()) {
         if (r.dungeon && r.enabled && r.size() > 0 && r.zone().equals(id)) {
            if (this.placed != null && this.placed.source == r) {
               return r;
            }
            first = first == null ? r : first;
         }
      }
      return first;
   }

   Route placed() {
      this.active();
      return this.placed;
   }

   boolean hasRoomRoutes() {
      for (Route r : this.routes.values()) {
         if (r.dungeon && r.enabled) {
            return true;
         }
      }
      return false;
   }

   // ----- the route you work on -----

   /** Where new waypoints go: the route you picked, else the one edited last here, else the first one that shows. */
   Route target() {
      String here = this.here();
      if (this.alone != null) {
         return this.alone;
      }
      if (this.pinned != null && this.pinned.enabled && (here == null || Zones.same(this.pinned.zone(), here))) {
         return this.pinned;
      }
      if (here == null) {
         return null;
      }
      Route edited = this.lastEdited(here);
      if (edited != null && edited.enabled) {
         return edited;
      }
      if (this.placed != null && this.placed.source.enabled && this.placed.source.zone().equals(here)) {
         return this.placed.source;
      }
      for (Route r : this.routes.values()) {
         if (r.enabled && Zones.same(r.zone(), here)) {
            return r;
         }
      }
      return null;
   }

   Route targetOrNew(boolean skipAhead) {
      Route r = this.target();
      if (r == null) {
         r = this.create(null, this.hereOrUnknown());
         r.skipAhead = skipAhead;
         this.edited(r);
      }
      return r;
   }

   Route create(String name, String zone) {
      Route r = Route.create(name == null || name.isBlank() ? "Route -- " + Zones.name(zone).toLowerCase(Locale.ROOT) : name, zone);
      r.dungeon = RoomRoutes.isRoom(r.zone());
      r.radiusFrom = this.prefs.all.routesFollowDefaultReachRadius ? "DEFAULT" : "CUSTOM";
      r.radius(this.prefs.all.defaultReachRadius);
      this.add(r);
      return r;
   }

   void edited(Route r) {
      if (r != null && r.source != null) {
         r = r.source;
      }
      if (r != null && !r.temporary) {
         this.lastEdited.put(r.zone(), r);
      }
   }

   private Route lastEdited(String zone) {
      Route r = this.lastEdited.get(zone);
      return r != null && this.routes.get(r.id) == r && r.zone().equals(zone) ? r : null;
   }

   Route pinned() {
      return this.pinned;
   }

   void pin(Route r) {
      this.pinned = r == null || r.temporary ? null : r;
   }

   void editing(boolean on, Route alone) {
      this.editing = on;
      this.alone = alone;
      if (alone != null) {
         this.edited(alone);
      }
      this.refresh();
   }

   // ----- routes -----

   Collection<Route> all() {
      return this.routes.values();
   }

   Route get(String id) {
      return this.routes.get(id);
   }

   List<Route> in(String zone) {
      List<Route> out = new ArrayList<>();
      for (Route r : this.routes.values()) {
         if (r.zone().equals(zone)) {
            out.add(r);
         }
      }
      return out;
   }

   /** The order the menu shows them in: folder after folder, then the loose ones. */
   List<Route> ordered(String zone) {
      List<Route> all = this.in(zone);
      List<Route> out = new ArrayList<>();
      for (Folder f : this.foldersIn(zone)) {
         all.stream().filter(r -> this.filed.get(r) == f).forEach(out::add);
      }
      all.stream().filter(r -> this.filed.get(r) == null).forEach(out::add);
      return out;
   }

   void add(Route r) {
      this.routes.put(r.id, r);
      this.changed();
   }

   void remove(Route r) {
      if (this.routes.remove(r.id, r)) {
         this.filed.remove(r);
         this.changed();
      }
   }

   /** Puts a removed route back where it was. */
   void restore(Route r, int at, Folder folder) {
      List<Route> order = new ArrayList<>(this.routes.values());
      order.add(Math.clamp(at, 0, order.size()), r);
      this.order(order);
      if (folder != null && this.folders.get(folder.id) == folder) {
         this.filed.put(r, folder);
      }
      this.changed();
   }

   int position(Route r) {
      return new ArrayList<>(this.routes.values()).indexOf(r);
   }

   private void order(List<Route> order) {
      this.routes.clear();
      order.forEach(r -> this.routes.put(r.id, r));
   }

   /** Up or down among its neighbours in the same folder. */
   boolean step(Route r, int by) {
      List<Route> order = new ArrayList<>(this.routes.values());
      int from = order.indexOf(r);
      for (int i = from + by; i >= 0 && i < order.size(); i += by) {
         Route other = order.get(i);
         if (other.zone().equals(r.zone()) && other.dungeon == r.dungeon && this.filed.get(other) == this.filed.get(r)) {
            java.util.Collections.swap(order, from, i);
            this.order(order);
            this.changed();
            return true;
         }
      }
      return false;
   }

   /** Into a folder (null = none), in front of a route or at the end. */
   void put(Route r, Folder folder, Route before) {
      if (folder != null && (!folder.zone.equals(r.zone()) || r.dungeon) || r == before) {
         return;
      }
      List<Route> order = new ArrayList<>(this.routes.values());
      int from = order.indexOf(r);
      order.remove(r);
      int at = before == null ? -1 : order.indexOf(before);
      if (at < 0) {
         at = Math.min(from, order.size());
         for (int i = 0; i < order.size(); i++) {
            Route other = order.get(i);
            if (other.zone().equals(r.zone()) && other.dungeon == r.dungeon && this.filed.get(other) == folder) {
               at = i + 1;
            }
         }
      }
      order.add(at, r);
      this.order(order);
      if (folder == null) {
         this.filed.remove(r);
      } else {
         this.filed.put(r, folder);
      }
      this.changed();
   }

   // ----- folders -----

   Collection<Folder> folders() {
      return this.folders.values();
   }

   List<Folder> foldersIn(String zone) {
      List<Folder> out = new ArrayList<>();
      for (Folder f : this.folders.values()) {
         if (f.zone.equals(zone)) {
            out.add(f);
         }
      }
      return out;
   }

   Folder folder(Route r) {
      return this.filed.get(r);
   }

   Folder folderByName(String zone, String name) {
      for (Folder f : this.foldersIn(zone)) {
         if (f.name.equalsIgnoreCase(name.strip())) {
            return f;
         }
      }
      return null;
   }

   List<Route> inside(Folder f) {
      List<Route> out = new ArrayList<>();
      for (Route r : this.routes.values()) {
         if (this.filed.get(r) == f) {
            out.add(r);
         }
      }
      return out;
   }

   void add(Folder f, Collection<Route> members) {
      this.folders.put(f.id, f);
      for (Route r : members) {
         if (r.zone().equals(f.zone) && !r.dungeon) {
            this.filed.put(r, f);
         }
      }
      this.changed();
   }

   /** Its routes stay, loose. */
   void remove(Folder f) {
      this.folders.remove(f.id);
      this.filed.values().removeIf(g -> g == f);
      this.changed();
   }

   // ----- temporary waypoints -----

   Collection<Route> temporaries() {
      return this.temporary.values();
   }

   Route temporary(boolean make) {
      String zone = this.hereOrUnknown();
      Route r = this.temporary.get(zone);
      if (r == null && make) {
         r = new Route("temp:" + zone, "Temporary", zone);
         r.temporary = true;
         r.all = true;
         r.colors(Route.Colors.MANUAL);
         this.temporary.put(zone, r);
         this.active = null;
      }
      return r;
   }

   Point addTemporary(int x, int y, int z, String name, String sender, Point.Until until, long expires, int color) {
      Route r = this.temporary(true);
      Point p = new Point(x, y, z);
      p.name = Texts.clean(name).strip();
      p.color = p.picked = color & 0xFFFFFF;
      p.sender = sender;
      p.until = until;
      p.expires = until == Point.Until.TIME ? expires : 0;
      r.add(p);
      this.refresh();
      return p;
   }

   void focus(Route temp, Point p) {
      this.unfocus();
      this.focusedTemp = temp;
      temp.walk.only = p;
      this.refresh();
   }

   boolean focused() {
      return this.focusedTemp != null;
   }

   void unfocus() {
      if (this.focusedTemp != null) {
         this.focusedTemp.walk.only = null;
         this.focusedTemp = null;
         this.refresh();
      }
   }

   int clearTemporary() {
      int n = 0;
      for (Route r : this.temporary.values()) {
         n += r.size();
      }
      this.temporary.clear();
      this.unfocus();
      this.refresh();
      return n;
   }

   int removeTemporary(java.util.function.Predicate<Point> gone) {
      int n = 0;
      for (Route r : this.temporary.values()) {
         for (int i = r.size() - 1; i >= 0; i--) {
            if (gone.test(r.get(i))) {
               r.remove(i);
               n++;
            }
         }
      }
      if (n > 0) {
         this.temporaryWent();
      }
      return n;
   }

   /** After temporary waypoints went away. */
   void temporaryWent() {
      if (this.focusedTemp != null && this.focusedTemp.walk.only == null) {
         this.focusedTemp = null;
      }
      this.temporary.values().removeIf(r -> r.size() == 0);
      this.refresh();
   }

   // ----- route ids -----

   String reference(Route r) {
      if (r.temporary || r.number <= 0) {
         return null;
      }
      String zone = Zones.shortName(r.zone());
      return zone.matches("[a-z0-9_-]{1,64}") ? "@" + zone + (Character.isDigit(zone.charAt(zone.length() - 1)) || this.needsColon(zone) ? ":" : "") + r.number : null;
   }

   /** "f" + 7 would read as the seventh floor. */
   private boolean needsColon(String zone) {
      return zone.equals("f") || zone.equals("m") || zone.startsWith("ms") && zone.length() > 3;
   }

   /** Finds "@dm1", "@f7:2", "@1" or "@dm" (when there is only one). The number after # is left to the caller. */
   Route find(String ref) {
      String s = ref.strip().toLowerCase(Locale.ROOT);
      if (!s.startsWith("@")) {
         return null;
      }
      int hash = s.indexOf('#');
      s = hash < 0 ? s.substring(1) : s.substring(1, hash);
      String zone;
      int number = 0;
      int colon = s.indexOf(':');
      int digits = colon < 0 ? s.length() : colon + 1;
      while (colon < 0 && digits > 0 && Character.isDigit(s.charAt(digits - 1))) {
         digits--;
      }
      // "@f7" is a zone, "@dm7" the seventh route of one.
      if (colon < 0 && digits > 0 && Zones.known(Zones.fromShortName(s))) {
         digits = s.length();
      }
      try {
         number = digits < s.length() ? Integer.parseInt(s.substring(digits)) : 0;
      } catch (NumberFormatException e) {
         return null;
      }
      zone = colon < 0 ? s.substring(0, digits) : s.substring(0, colon);
      zone = zone.isEmpty() ? this.hereOrUnknown() : Zones.fromShortName(zone);
      Route found = this.find(zone, number);
      return found == null ? this.find(Zones.shared(zone), number) : found;
   }

   private Route find(String zone, int number) {
      List<Route> here = this.in(zone);
      if (number > 0) {
         return here.stream().filter(r -> r.number == number).findFirst().orElse(null);
      }
      List<Route> shown = here.stream().filter(r -> r.enabled).toList();
      return here.size() == 1 ? here.getFirst() : shown.size() == 1 ? shown.getFirst() : null;
   }

   private void giveNumbers() {
      Map<String, Set<Integer>> used = new HashMap<>();
      List<Route> without = new ArrayList<>();
      for (Route r : this.routes.values()) {
         if (r.number <= 0 || r.number > MAX_NUMBER || !r.numberZone.equals(r.zone()) || !used.computeIfAbsent(r.zone(), z -> new HashSet<>()).add(r.number)) {
            without.add(r);
         } else {
            this.numbers.merge(r.zone(), r.number, Math::max);
         }
      }
      for (Route r : without) {
         r.number = this.numbers.merge(r.zone(), 1, Integer::sum);
         r.numberZone = r.zone();
      }
   }

   // ----- progress -----

   /** Joined a world. */
   void restartAll() {
      boolean moved = false;
      for (Route r : this.routes.values()) {
         int before = r.walk.index();
         r.walk.restart();
         moved |= before != r.walk.index();
      }
      if (moved) {
         this.changed();
      }
   }

   void followRadius(double before) {
      if (this.prefs.all.routesFollowDefaultReachRadius) {
         boolean any = false;
         for (Route r : this.routes.values()) {
            any |= r.followRadius(before, this.prefs.all.defaultReachRadius);
         }
         if (any) {
            this.changed();
         }
      }
   }

   // ----- file -----

   /** Something that is saved changed. */
   void changed() {
      this.giveNumbers();
      this.filed.entrySet().removeIf(e -> e.getKey().dungeon || !e.getKey().zone().equals(e.getValue().zone));
      if (this.pinned != null && this.routes.get(this.pinned.id) != this.pinned) {
         this.pinned = null;
      }
      if (this.alone != null && this.routes.get(this.alone.id) != this.alone) {
         this.alone = null;
      }
      this.dirtyAt = System.currentTimeMillis();
      this.refresh();
   }

   void load() {
      this.routes.clear();
      this.folders.clear();
      this.filed.clear();
      if (!Files.exists(this.file)) {
         return;
      }
      JsonObject root;
      try {
         root = JsonParser.parseString(Files.readString(this.file)).getAsJsonObject();
      } catch (IOException e) {
         Prefs.LOG.error("[Fluffy-Addons] Can't read {}, so changes to routes won't be saved", this.file, e);
         this.readOnly = true;
         return;
      } catch (RuntimeException e) {
         Prefs.LOG.error("[Fluffy-Addons] {} is damaged, a copy of it is kept", this.file, e);
         this.readOnly = !Prefs.keep(this.file);
         return;
      }
      List<String> damage = new ArrayList<>();
      try {
         this.readOnly = root.has("schema") && root.get("schema").getAsInt() > SCHEMA;
         this.read(root, damage);
      } catch (RuntimeException e) {
         damage.add(e.toString());
      }
      if (!damage.isEmpty()) {
         Prefs.LOG.warn("[Fluffy-Addons] Parts of {} can't be read ({}), a copy of it is kept", this.file, String.join(", ", damage));
         this.readOnly |= !Prefs.keep(this.file);
      }
      this.followRadius(this.prefs.all.defaultReachRadius);
      this.giveNumbers();
      this.refresh();
      this.dirtyAt = 0;
   }

   private void read(JsonObject root, List<String> damage) {
      if (root.get("routeNumberHighWatermarks") instanceof JsonObject marks) {
         marks.entrySet().forEach(e -> this.numbers.merge(Zones.canonical(e.getKey()), Math.clamp(e.getValue().getAsLong(), 0, MAX_NUMBER), Math::max));
      }
      if (root.get("groups") instanceof JsonArray list) {
         for (JsonElement e : list) {
            try {
               Route r = Route.load(e.getAsJsonObject(), damage);
               if (this.routes.putIfAbsent(r.id, r) != null) {
                  damage.add("route " + r.id + " is there twice");
               }
            } catch (RuntimeException bad) {
               damage.add("a route: " + bad.getMessage());
            }
         }
      } else {
         damage.add("no routes");
      }
      if (root.get("folders") instanceof JsonArray list) {
         for (JsonElement e : list) {
            try {
               JsonObject o = e.getAsJsonObject();
               Folder f = new Folder(o.get("id").getAsString(), o.get("name").getAsString(), o.get("zone").getAsString(),
                  o.has("collapsed") && o.get("collapsed").getAsBoolean(), o.has("color") ? o.get("color").getAsInt() : Folder.COLOR);
               this.folders.put(f.id, f);
               for (JsonElement id : o.getAsJsonArray("groupIds")) {
                  Route r = this.routes.get(id.getAsString());
                  if (r != null && !r.dungeon && r.zone().equals(f.zone)) {
                     this.filed.putIfAbsent(r, f);
                  }
               }
            } catch (RuntimeException bad) {
               damage.add("a folder: " + bad.getMessage());
            }
         }
      }
   }

   JsonObject save() {
      JsonObject root = new JsonObject();
      root.addProperty("schema", SCHEMA);
      JsonObject marks = new JsonObject();
      this.numbers.forEach(marks::addProperty);
      root.add("routeNumberHighWatermarks", marks);
      JsonArray groups = new JsonArray();
      this.routes.values().forEach(r -> groups.add(r.save()));
      root.add("groups", groups);
      JsonArray list = new JsonArray();
      for (Folder f : this.folders.values()) {
         JsonObject o = new JsonObject();
         o.addProperty("id", f.id);
         o.addProperty("name", f.name);
         o.addProperty("zone", f.zone);
         o.addProperty("collapsed", f.collapsed);
         o.addProperty("color", f.color);
         JsonArray ids = new JsonArray();
         this.inside(f).forEach(r -> ids.add(r.id));
         o.add("groupIds", ids);
         list.add(o);
      }
      root.add("folders", list);
      return root;
   }

   /** Every tick: saves once nothing changed for a moment. Writing happens off the game's thread. */
   void tick() {
      if (this.dirtyAt != 0 && System.currentTimeMillis() - this.dirtyAt >= SAVE_AFTER_MS) {
         this.write();
      }
   }

   private void write() {
      this.dirtyAt = 0;
      if (this.readOnly) {
         return;
      }
      JsonObject now = this.save().deepCopy();
      if (this.writer == null) {
         this.writer = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "Fluffy-Addons waypoints");
            t.setDaemon(true);
            return t;
         });
      }
      this.writer.execute(() -> Prefs.write(this.file, Prefs.GSON.toJson(now)));
   }

   /** The game closes. */
   void close() {
      if (this.dirtyAt != 0) {
         this.write();
      }
      if (this.writer != null) {
         this.writer.shutdown();
         try {
            this.writer.awaitTermination(5, TimeUnit.SECONDS);
         } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
         }
      }
   }
}
