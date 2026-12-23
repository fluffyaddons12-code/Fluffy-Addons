package com.fluffyaddons.features.waypoints;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** A list of waypoints on one island (or in one dungeon room), how it is coloured, and where you are on it. */
final class Route {
   enum Colors {
      STATIC, AUTO, MANUAL
   }

   final String id;
   String name;
   private String zone;
   boolean enabled = true;
   /** Everything at once instead of one after the other. */
   boolean all;
   boolean dungeon;
   boolean skipAhead = true;
   private double radius = 3;
   /** DEFAULT follows the setting, CUSTOM doesn't, "" isn't known yet (old files). */
   String radiusFrom = "";
   int number;
   /** The zone the number was given in. */
   String numberZone;
   Colors colors = Colors.AUTO;
   int single = Point.GREEN;
   int start = 0x00BFFF;
   int end = 0xFF3040;
   String icon = "";
   String preset = "";
   JsonObject style;
   /** Keys from the file this version doesn't use: written back as they were. */
   private JsonObject other = new JsonObject();

   /** Temporary waypoints: never saved. */
   boolean temporary;
   /** The saved room route this one was placed from; null for normal ones. */
   Route source;

   private final List<Point> points = new ArrayList<>();
   /** Goes up with every change, so drawing knows when to look again. */
   int version;
   final Walk walk = new Walk(this);

   Route(String id, String name, String zone) {
      this.id = id;
      this.name = Texts.clean(name);
      this.zone = Zones.canonical(zone);
      this.numberZone = this.zone;
   }

   static Route create(String name, String zone) {
      return new Route(UUID.randomUUID().toString(), name, zone);
   }

   String zone() {
      return this.zone;
   }

   void moveTo(String zone) {
      this.zone = Zones.canonical(zone);
      this.version++;
   }

   double radius() {
      return this.radius;
   }

   void radius(double r) {
      this.radius = Double.isFinite(r) ? Math.clamp(r, 0.5, Point.MAX_RADIUS) : 3;
      this.version++;
   }

   double radius(Point p) {
      return p.radius > 0 ? p.radius : this.radius;
   }

   boolean reaches(Point p, double x, double y, double z) {
      double r = this.radius(p);
      return p.distanceSq(x, y, z) <= r * r;
   }

   /** The setting changed (or the route was just loaded). True if this route follows it. */
   boolean followRadius(double before, double now) {
      if (this.radiusFrom.equals("CUSTOM") || this.radiusFrom.isEmpty() && this.radius != before && this.radius != 3) {
         return false;
      }
      this.radiusFrom = "DEFAULT";
      this.radius(now);
      return true;
   }

   // ----- points -----

   int size() {
      return this.points.size();
   }

   Point get(int i) {
      return this.points.get(i);
   }

   List<Point> points() {
      return this.points;
   }

   int indexOf(Point p) {
      for (int i = 0; i < this.points.size(); i++) {
         if (this.points.get(i) == p) {
            return i;
         }
      }
      return -1;
   }

   /** The main point this one belongs to: itself, or the one its sub points hang on. */
   int main(int i) {
      while (i > 0 && this.points.get(i).sub()) {
         i--;
      }
      return i;
   }

   /** Just past the last sub point of this main point. */
   int blockEnd(int main) {
      int i = main + 1;
      while (i < this.points.size() && this.points.get(i).sub()) {
         i++;
      }
      return i;
   }

   /** The next main point from here on that is turned on, or -1. */
   int mainFrom(int i) {
      for (i = Math.max(0, i); i < this.points.size(); i++) {
         if (!this.points.get(i).sub() && this.points.get(i).on()) {
            return i;
         }
      }
      return -1;
   }

   /** The last main point up to here that is turned on, or -1. */
   int mainUpTo(int i) {
      for (i = Math.min(i, this.points.size() - 1); i >= 0; i--) {
         if (!this.points.get(i).sub() && this.points.get(i).on()) {
            return i;
         }
      }
      return -1;
   }

   int mains(boolean onlyOn) {
      int n = 0;
      for (Point p : this.points) {
         if (!p.sub() && (!onlyOn || p.on())) {
            n++;
         }
      }
      return n;
   }

   /** "#3", or "#3.1" for the first sub point of the third. */
   String label(int i) {
      int main = 0;
      int sub = 0;
      for (int k = 0; k <= i; k++) {
         if (this.points.get(k).sub()) {
            sub++;
         } else {
            main++;
            sub = 0;
         }
      }
      return "#" + main + (sub > 0 ? "." + sub : "");
   }

   void add(Point p) {
      this.points.add(p);
      this.changed();
   }

   void insert(int at, Point p) {
      // Finished stays finished; putting one before the current point keeps the current point.
      Point current = this.walk.point();
      this.points.add(at, p);
      if (this.points.size() > 1) {
         this.walk.pointsMoved(current);
      }
      this.changed();
   }

   void remove(int at) {
      Point gone = this.points.get(at);
      Point current = this.walk.point();
      int now = this.walk.index();
      this.points.remove(at);
      if (!gone.sub()) {
         for (int i = at; i < this.points.size() && this.points.get(i).sub(); i++) {
            this.points.get(i).set(Point.SUB | Point.SUB_LOOK, false);
         }
      }
      this.walk.shuffled(!gone.sub() || this.all);
      if (current == gone) {
         this.walk.stayAt(now);
      } else {
         this.walk.pointsMoved(current);
      }
      this.changed();
   }

   /** Moves a point (a main one with its sub points) next to another. Returns where it ended up. */
   int move(int from, int to) {
      if (from == to || to < 0 || to >= this.points.size()) {
         return from;
      }
      Point moving = this.points.get(from);
      Point current = this.walk.main() < 0 ? null : this.points.get(this.walk.main());
      if (moving.sub()) {
         int main = this.main(from);
         int at = Math.clamp(to, main + 1, this.blockEnd(main) - 1);
         if (at == from) {
            return from;
         }
         this.points.remove(from);
         this.points.add(at, moving);
      } else {
         int blockEnd = this.blockEnd(from);
         if (to > from && to < blockEnd) {
            return from;
         }
         int at = to < from ? this.main(to) : this.blockEnd(this.main(to)) - (blockEnd - from);
         if (at == from) {
            return from;
         }
         List<Point> block = new ArrayList<>(this.points.subList(from, blockEnd));
         this.points.subList(from, blockEnd).clear();
         this.points.addAll(at, block);
      }
      this.walk.shuffled(true);
      this.walk.leave();
      this.walk.pointsMoved(current);
      this.changed();
      return this.indexOf(moving);
   }

   /** One place up or down. */
   int step(int from, int by) {
      Point p = this.points.get(from);
      if (p.sub()) {
         int main = this.main(from);
         return this.move(from, Math.clamp(from + by, main + 1, this.blockEnd(main) - 1));
      }
      int to = by < 0 ? from == 0 ? -1 : this.main(from - 1) : this.blockEnd(from);
      return to < 0 || to >= this.points.size() ? from : this.move(from, to);
   }

   void replaceAll(List<Point> now) {
      int at = this.walk.index();
      this.points.clear();
      this.points.addAll(now);
      this.walk.jump(Math.min(at, now.size()));
      this.changed();
   }

   /** Turns a point off or on again. */
   void toggle(int i) {
      this.points.get(i).set(Point.OFF, this.points.get(i).on());
      this.walk.toggled();
      this.changed();
   }

   /** Call after changing a point. */
   void changed() {
      if (!this.points.isEmpty()) {
         this.points.getFirst().set(Point.SUB | Point.SUB_LOOK, false);
      }
      this.recolor();
      this.walk.check();
      this.version++;
   }

   // ----- colours -----

   private void recolor() {
      Gradient gradient = this.colors == Colors.AUTO ? Gradient.of(this.start, this.end) : null;
      int count = this.mains(false);
      int main = 0;
      int color = 0;
      for (Point p : this.points) {
         if (this.colors == Colors.STATIC) {
            p.color = this.single;
         } else if (this.colors == Colors.MANUAL || p.has(Point.OWN_COLOR)) {
            p.color = p.picked;
            color = p.sub() ? color : p.color;
            main += p.sub() ? 0 : 1;
         } else {
            color = p.sub() ? color : gradient.at(main++, count);
            p.color = color;
         }
      }
   }

   void colors(Colors now) {
      // What you see is what hand-picked colours start from.
      if (this.colors == Colors.MANUAL && now != Colors.MANUAL) {
         this.points.forEach(p -> p.picked = p.color);
      }
      this.colors = now;
      this.changed();
   }

   /** Gives one point its own colour. */
   void pick(Point p, int rgb) {
      if (this.colors == Colors.STATIC) {
         this.points.forEach(q -> q.picked = q.color);
         this.colors = Colors.MANUAL;
      }
      p.picked = rgb & 0xFFFFFF;
      p.set(Point.OWN_COLOR, true);
      this.changed();
   }

   void unpick(Point p) {
      p.set(Point.OWN_COLOR, false);
      this.changed();
   }

   // ----- dungeon -----

   /** Room routes go step by step; so do boss floor routes once a point asks for an action. */
   boolean steps() {
      if (this.dungeon) {
         return true;
      }
      if (this.temporary || !Zones.isCatacombs(this.zone)) {
         return false;
      }
      for (Point p : this.points) {
         if (p.has(Point.ACTIONS)) {
            return true;
         }
      }
      return false;
   }

   // ----- file -----

   JsonObject save() {
      JsonObject o = new JsonObject();
      o.addProperty("id", this.id);
      o.addProperty("name", this.name);
      o.addProperty("zone", this.zone);
      o.addProperty("enabled", this.enabled);
      o.addProperty("currentIndex", this.walk.index());
      o.addProperty("gradientMode", this.colors.name());
      o.addProperty("loadMode", this.all ? "STATIC" : "SEQUENCE");
      o.addProperty("routeKind", this.dungeon ? "DUNGEON" : "REGULAR");
      o.addProperty("defaultRadius", this.radius);
      if (!this.radiusFrom.isEmpty()) {
         o.addProperty("radiusSource", this.radiusFrom);
      }
      if (this.number > 0) {
         o.addProperty("routeNumber", this.number);
      }
      o.addProperty("skipAheadEnabled", this.skipAhead);
      o.addProperty("staticColor", this.single);
      o.addProperty("gradientStartColor", this.start);
      o.addProperty("gradientEndColor", this.end);
      if (!this.icon.isEmpty()) {
         o.addProperty("icon", this.icon);
      }
      if (!this.preset.isEmpty()) {
         o.addProperty("stylePresetId", this.preset);
      }
      if (this.style != null && !this.style.isEmpty()) {
         o.add("styleOverride", this.style);
      }
      this.other.entrySet().forEach(e -> o.add(e.getKey(), e.getValue()));
      JsonArray list = new JsonArray();
      JsonArray picked = new JsonArray();
      boolean differs = false;
      for (Point p : this.points) {
         list.add(p.save());
         picked.add(p.picked);
         differs |= p.picked != p.color;
      }
      o.add("waypoints", list);
      if (differs) {
         o.add("manualColors", picked);
      }
      return o;
   }

   /** @param damage gets a line for every waypoint that can't be read; null to fail instead */
   static Route load(JsonObject o, List<String> damage) {
      Route r = new Route(o.has("id") ? o.get("id").getAsString() : UUID.randomUUID().toString(), text(o, "name", ""), text(o, "zone", "unknown"));
      r.dungeon = RoomRoutes.isRoom(r.zone);
      List<Integer> lost = new ArrayList<>();
      int index = 0;
      for (Map.Entry<String, JsonElement> e : o.entrySet()) {
         JsonElement v = e.getValue();
         if (v.isJsonNull()) {
            continue;
         }
         switch (e.getKey()) {
            case "id", "name", "zone", "currentIndex", "manualColors" -> {
            }
            case "enabled" -> r.enabled = v.getAsBoolean();
            case "gradientMode" -> r.colors = pick(Colors.class, v.getAsString(), r.colors);
            case "loadMode" -> r.all = v.getAsString().equalsIgnoreCase("STATIC");
            case "routeKind" -> r.dungeon = v.getAsString().equalsIgnoreCase("DUNGEON");
            case "defaultRadius" -> r.radius(v.getAsDouble());
            case "radiusSource" -> r.radiusFrom = v.getAsString().equals("UNKNOWN") ? "" : v.getAsString();
            case "routeNumber" -> r.number = Math.max(0, v.getAsInt());
            case "skipAheadEnabled" -> r.skipAhead = v.getAsBoolean();
            case "staticColor" -> r.single = v.getAsInt() & 0xFFFFFF;
            case "gradientStartColor" -> r.start = v.getAsInt() & 0xFFFFFF;
            case "gradientEndColor" -> r.end = v.getAsInt() & 0xFFFFFF;
            case "icon" -> r.icon = v.getAsString();
            case "stylePresetId" -> r.preset = v.getAsString().strip();
            case "styleOverride" -> r.style = Point.loadStyle(v);
            case "waypoints" -> {
               for (JsonElement p : v.getAsJsonArray()) {
                  try {
                     r.points.add(Point.load(p.getAsJsonObject()));
                  } catch (RuntimeException bad) {
                     if (damage == null) {
                        throw bad;
                     }
                     damage.add("waypoint " + (index + 1) + " of route " + r.id);
                     lost.add(index);
                  }
                  index++;
               }
            }
            default -> r.other.add(e.getKey(), v);
         }
      }
      if (o.get("manualColors") instanceof JsonArray picked && picked.size() == index) {
         int at = 0;
         for (int i = 0; i < index; i++) {
            if (!lost.contains(i)) {
               r.points.get(at++).picked = picked.get(i).getAsInt() & 0xFFFFFF;
            }
         }
      }
      r.changed();
      if (o.has("currentIndex")) {
         r.walk.jump(o.get("currentIndex").getAsInt());
      }
      return r;
   }

   private static String text(JsonObject o, String key, String or) {
      return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : or;
   }

   static <E extends Enum<E>> E pick(Class<E> type, String name, E or) {
      try {
         return Enum.valueOf(type, name.strip().toUpperCase(Locale.ROOT));
      } catch (IllegalArgumentException e) {
         return or;
      }
   }

   /** The same route with its own id and without progress. */
   Route copy() {
      JsonObject o = this.save().deepCopy();
      for (String key : new String[]{"id", "currentIndex", "routeNumber", "catalogSource", "routePack"}) {
         o.remove(key);
      }
      return load(o, null);
   }
}
