package com.fluffyaddons.features.waypoints;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Whose look is being changed: a zone's, a route's or one waypoint's. What it doesn't set itself comes from the ones above it. */
final class Scope {
   enum Level {
      ZONE, ROUTE, POINT
   }

   /** Looks that count for more than one zone. */
   static final List<String> WIDE = List.of("dungeon", "mineshaft", "crystal_hollows");
   private static final Set<String> NOT_ROUTE = Set.of("defaultWaypointColor");
   private static final Set<String> NOT_POINT = Set.of("defaultWaypointColor", "waypointSkipFadeMs", "colorSequenceWaypointsByRole",
      "sequencePreviousWaypointColor", "sequenceCurrentWaypointColor", "sequenceNextWaypointColor", "dimSequenceContextWaypoints",
      "sequencePreviousOpacity", "sequenceContextOpacity", "showRouteLines", "useEtherwarpHeight", "routeLineColor", "routeMinRenderDistance",
      "routeMaxRenderDistance", "routeLineOpacity", "hideTracerOnStaticRoutes", "showRouteProgress", "maxStaticWaypointRenderDistance");

   private record Above(String name, JsonObject style) {
   }

   private static JsonObject copied;
   private static String copiedFrom = "";

   final Level level;
   final String name;
   /** The colour its name is written in, or -1. */
   final int color;
   final String zone;
   private final Route route;
   private final Point point;

   private Scope(Level level, String name, int color, String zone, Route route, Point point) {
      this.level = level;
      this.name = name;
      this.color = color;
      this.zone = zone;
      this.route = route;
      this.point = point;
   }

   static Scope zone(String zone) {
      return new Scope(Level.ZONE, zoneName(zone), -1, zone, null, null);
   }

   static Scope route(Route r) {
      r = Editing.saved(r);
      return new Scope(Level.ROUTE, r.name, r.size() == 0 ? r.single : r.get(0).color, r.zone(), r, null);
   }

   static Scope point(Route r, Point p) {
      return new Scope(Level.POINT, p.name.isBlank() ? "Waypoint " + r.label(r.indexOf(p)) : p.name, p.color, r.zone(), r, p);
   }

   static String zoneName(String zone) {
      return switch (zone) {
         case "dungeon" -> "All dungeon rooms";
         case "mineshaft" -> "All mineshafts";
         case "crystal_hollows" -> "Crystal Hollows";
         default -> RoomRoutes.isRoom(zone) ? RoomRoutes.name(zone) : Zones.name(zone);
      };
   }

   private static Prefs prefs() {
      return Waypoints.INSTANCE.prefs;
   }

   boolean has(String key) {
      return switch (this.level) {
         case ZONE -> true;
         case ROUTE -> !NOT_ROUTE.contains(key);
         case POINT -> !NOT_POINT.contains(key);
      };
   }

   JsonObject style() {
      JsonObject s = switch (this.level) {
         case ZONE -> prefs().zoneStyle(this.zone);
         case ROUTE -> this.route.style;
         case POINT -> this.point.style;
      };
      return s == null ? new JsonObject() : s;
   }

   private void style(JsonObject now) {
      JsonObject s = now == null || now.isEmpty() ? null : now;
      Library library = Waypoints.INSTANCE.library;
      if (this.level == Level.ZONE) {
         prefs().zoneStyle(this.zone, s);
         prefs().save();
         library.refresh();
         return;
      }
      if (this.level == Level.ROUTE) {
         this.route.style = s;
      } else {
         this.point.style = s;
      }
      this.route.version++;
      prefs().changed();
      library.changed();
      library.refresh();
   }

   int count() {
      return this.style().size();
   }

   boolean set(String key) {
      return this.style().has(key);
   }

   private List<Above> above() {
      List<Above> out = new ArrayList<>();
      for (String z : Prefs.zonesOf(this.zone)) {
         if (this.level != Level.ZONE || !z.equals(this.zone)) {
            out.add(new Above(zoneName(z), prefs().zoneStyle(z)));
         }
      }
      if (this.level != Level.ZONE && prefs().named(this.route.preset) != null) {
         out.add(new Above("Style: " + this.route.preset, prefs().named(this.route.preset)));
      }
      if (this.level == Level.POINT) {
         out.add(new Above("Route", this.route.style));
      }
      out.removeIf(a -> a.style == null);
      return out;
   }

   /** The look without its own values. */
   Look inherited() {
      Look l = prefs().all.copy();
      l.apply(prefs().named(prefs().all.preferredStyleId));
      this.above().forEach(a -> l.apply(a.style));
      return l;
   }

   Look look() {
      Look l = this.inherited();
      l.apply(this.style());
      return l;
   }

   /** Where a value comes from that isn't set here; empty for the normal settings. */
   String source(String key) {
      String from = "";
      for (Above a : this.above()) {
         from = a.style.has(key) ? a.name : from;
      }
      return from;
   }

   List<String> path() {
      List<String> out = new ArrayList<>(List.of("Global"));
      if (this.level != Level.ZONE) {
         Prefs.zonesOf(this.zone).forEach(z -> out.add(zoneName(z)));
      }
      if (this.level == Level.POINT) {
         out.add("Route");
      }
      return out;
   }

   /** What it falls back to, for texts. */
   String parent() {
      return this.level == Level.POINT ? "its route" : this.level == Level.ROUTE ? "its zone and Global" : "Global";
   }

   /** The same value as above it isn't a value of its own. */
   void set(String key, JsonElement value) {
      JsonObject s = this.style().deepCopy();
      if (value == null || value.equals(this.inherited().json(key))) {
         s.remove(key);
      } else {
         s.add(key, value);
      }
      this.style(s);
   }

   void clear() {
      this.style(null);
   }

   // ----- copy and paste -----

   static JsonObject copied() {
      return copied;
   }

   static String copiedFrom() {
      return copiedFrom;
   }

   private static String keep(JsonObject style, String from) {
      if (style.isEmpty()) {
         return from + " changes nothing to copy.";
      }
      copied = style.deepCopy();
      copiedFrom = from;
      return "Copied " + style.size() + " settings from " + from;
   }

   String copy() {
      return keep(this.style(), this.name);
   }

   static boolean canLayer(String key) {
      Options.Option o = Options.get(key);
      return o != null && o.own();
   }

   static String copyAll() {
      JsonObject s = new JsonObject();
      for (String key : Look.names()) {
         if (canLayer(key) && !prefs().all.isDefault(key)) {
            s.add(key, prefs().all.json(key));
         }
      }
      return keep(s, "Everywhere");
   }

   String paste() {
      Look inherited = this.inherited();
      JsonObject s = this.style().deepCopy();
      int n = 0;
      for (Map.Entry<String, JsonElement> e : copied.entrySet()) {
         if (this.has(e.getKey())) {
            n++;
            if (e.getValue().equals(inherited.json(e.getKey()))) {
               s.remove(e.getKey());
            } else {
               s.add(e.getKey(), e.getValue());
            }
         }
      }
      this.style(s);
      int left = copied.size() - n;
      return "Pasted " + n + " settings on " + this.name + (left > 0 ? "; " + left + " don't apply here" : "");
   }

   static String pasteAll() {
      prefs().all.apply(copied);
      prefs().save();
      return "Pasted " + copied.size() + " settings on Everywhere";
   }
}
