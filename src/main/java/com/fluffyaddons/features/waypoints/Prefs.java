package com.fluffyaddons.features.waypoints;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The settings file, and the looks of zones, routes and single waypoints on top of it. */
final class Prefs {
   static final Logger LOG = LoggerFactory.getLogger("fluffyaddons/waypoints");
   static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
   private static final int SCHEMA = 9;

   private final Path file;
   private final Path dungeonFile;
   /** The files as they were read, so settings of parts we don't have stay in them. */
   private JsonObject saved = new JsonObject();
   private JsonObject dungeonSaved = new JsonObject();
   private boolean readOnly;
   Look all = new Look();
   /** Looks per zone ("mineshaft" and "dungeon" count for all of those) and saved ones by name. */
   private final Map<String, JsonObject> zones = new HashMap<>();
   private final Map<String, JsonObject> named = new HashMap<>();

   private final Map<List<JsonObject>, Look> mixed = new HashMap<>();
   private final Map<Route, Cached> cache = new IdentityHashMap<>();

   private record Cached(int version, JsonObject style, String preset, Look look, int color) {
   }

   Prefs(Path folder) {
      this.file = folder.resolve("config.json");
      this.dungeonFile = folder.resolve("dungeon.json");
   }

   void load() {
      this.saved = this.read(this.file);
      this.dungeonSaved = this.read(this.dungeonFile);
      int schema = this.saved.has("configSchemaVersion") ? this.saved.get("configSchemaVersion").getAsInt() : this.saved.isEmpty() ? SCHEMA : 1;
      this.readOnly |= schema > SCHEMA;
      this.all = new Look();
      for (String name : Look.names()) {
         this.all.set(name, (Look.DUNGEON.contains(name) ? this.dungeonSaved : this.saved).get(name));
      }
      this.upgrade(schema);
      styles(this.saved.get("zoneStyles"), this.zones);
      styles(this.saved.get("namedStyles"), this.named);
      if (this.all.allowBackwardProgress && this.all.skipAheadMechanicEnabled) {
         this.all.allowBackwardProgress = false; // the two would push you back and forth
      }
      this.changed();
   }

   /** Settings saved by older versions. */
   private void upgrade(int schema) {
      Look l = this.all;
      if (!this.saved.has("tempDefaultDurationSec") && this.saved.has("tempDefaultDurationMin")) {
         int min = this.saved.get("tempDefaultDurationMin").getAsInt();
         l.tempDefaultDurationSec = Math.clamp((schema < 2 && min == 10 ? 1 : min) * 60L, 1, 86400);
      }
      if (schema < 2) {
         l.autoAddChatTempWaypoints = false;
         l.tempDefaultMode = l.tempDefaultMode == 2 ? 1 : l.tempDefaultMode;
      }
      if (schema < 6) {
         l.sequencePreviousWaypointCount = this.saved.has("showCompleted") && !this.saved.get("showCompleted").getAsBoolean() ? 0 : 1;
         l.showCurrentSequenceWaypoint = true;
         l.sequenceNextWaypointCount = 1;
      }
      if (schema < 9 && !l.exportIncludeNames && !l.exportIncludeColors && !l.exportIncludeRadii && !l.exportIncludeWaypointFlags
         && !l.exportIncludeGroupMeta && !l.exportIncludeZone) {
         l.exportIncludeNames = l.exportIncludeColors = l.exportIncludeRadii = true;
         l.exportIncludeWaypointFlags = l.exportIncludeGroupMeta = l.exportIncludeZone = true;
      }
   }

   private static void styles(JsonElement from, Map<String, JsonObject> to) {
      to.clear();
      if (from != null && from.isJsonObject()) {
         from.getAsJsonObject().entrySet().forEach(e -> {
            JsonObject style = e.getValue().isJsonObject() ? Point.loadStyle(e.getValue().getAsJsonObject().get("values")) : null;
            if (style != null) {
               to.put(e.getKey(), style);
            }
         });
      }
   }

   private JsonObject read(Path f) {
      if (!Files.exists(f)) {
         return new JsonObject();
      }
      try {
         return JsonParser.parseString(Files.readString(f)).getAsJsonObject();
      } catch (IOException e) {
         LOG.error("[Fluffy-Addons] Can't read {}, so changes to it won't be saved", f, e);
         this.readOnly = true;
      } catch (RuntimeException e) {
         LOG.error("[Fluffy-Addons] {} is damaged, a copy of it is kept", f, e);
         keep(f);
      }
      return new JsonObject();
   }

   /** Puts a damaged file aside. */
   static boolean keep(Path f) {
      try {
         Path to = f.resolveSibling(f.getFileName() + ".damaged");
         for (int i = 1; Files.exists(to); i++) {
            to = f.resolveSibling(f.getFileName() + ".damaged." + i);
         }
         Files.copy(f, to);
         return true;
      } catch (IOException e) {
         LOG.error("[Fluffy-Addons] Can't copy {}", f, e);
         return false;
      }
   }

   void save() {
      this.changed();
      if (this.readOnly) {
         return;
      }
      for (String name : Look.names()) {
         (Look.DUNGEON.contains(name) ? this.dungeonSaved : this.saved).add(name, this.all.json(name));
      }
      this.saved.addProperty("configSchemaVersion", SCHEMA);
      JsonObject zoneStyles = new JsonObject();
      this.zones.forEach((zone, style) -> {
         JsonObject o = new JsonObject();
         o.add("values", style);
         zoneStyles.add(zone, o);
      });
      this.saved.add("zoneStyles", zoneStyles);
      write(this.file, GSON.toJson(this.saved));
      write(this.dungeonFile, GSON.toJson(this.dungeonSaved));
   }

   /** Keeps the best time of a room's route. Returns the best one before this, or 0. */
   long roomTime(String route, long took) {
      JsonObject all = this.dungeonSaved.get("roomBestMillis") instanceof JsonObject o ? o : new JsonObject();
      long best = all.get(route) instanceof JsonElement e && e.isJsonPrimitive() ? e.getAsLong() : 0;
      if (best <= 0 || took < best) {
         all.addProperty(route, took);
         this.dungeonSaved.add("roomBestMillis", all);
         if (!this.readOnly) {
            write(this.dungeonFile, GSON.toJson(this.dungeonSaved));
         }
      }
      return best;
   }

   /** Written next to it first, so a crash never leaves half a file. */
   static void write(Path f, String text) {
      try {
         Files.createDirectories(f.getParent());
         Path half = f.resolveSibling(f.getFileName() + ".tmp");
         Files.writeString(half, text);
         Files.move(half, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (IOException e) {
         LOG.error("[Fluffy-Addons] Can't save {}", f, e);
      }
   }

   // ----- layers -----

   /** Forget what was put together before. */
   void changed() {
      this.mixed.clear();
      this.cache.clear();
   }

   /** Zones whose look counts here, the wider one first. */
   static List<String> zonesOf(String zone) {
      String wide = zone.startsWith("mineshaft") ? "mineshaft" : Zones.isCatacombs(zone) || RoomRoutes.isRoom(zone) ? "dungeon"
         : zone.startsWith("crystal_hollows_") ? "crystal_hollows" : zone;
      return wide.equals(zone) ? List.of(zone) : List.of(wide, zone);
   }

   JsonObject zoneStyle(String zone) {
      return this.zones.get(zone);
   }

   void zoneStyle(String zone, JsonObject style) {
      if (style == null || style.isEmpty()) {
         this.zones.remove(zone);
      } else {
         this.zones.put(zone, style);
      }
   }

   JsonObject named(String name) {
      return this.named.get(name);
   }

   private Look mix(List<JsonObject> layers) {
      if (layers.isEmpty()) {
         return this.all;
      }
      // (Two equal lists of values make the same look; the copies keep later edits out of the key.)
      Look known = this.mixed.get(layers);
      if (known != null) {
         return known;
      }
      Look look = this.all.copy();
      layers.forEach(look::apply);
      List<JsonObject> key = new ArrayList<>();
      layers.forEach(l -> key.add(l.deepCopy()));
      this.mixed.put(key, look);
      return look;
   }

   private List<JsonObject> layers(Route route) {
      List<JsonObject> layers = new ArrayList<>();
      add(layers, this.named.get(this.all.preferredStyleId));
      zonesOf(route.zone()).forEach(z -> add(layers, this.zones.get(z)));
      add(layers, this.named.get(route.preset));
      add(layers, route.style);
      return layers;
   }

   private static void add(List<JsonObject> layers, JsonObject style) {
      if (style != null && !style.isEmpty()) {
         layers.add(style);
      }
   }

   private Cached cached(Route route) {
      Cached c = this.cache.get(route);
      if (c == null || c.version != route.version || c.style != route.style || !c.preset.equals(route.preset)) {
         List<JsonObject> layers = this.layers(route);
         int color = -1;
         for (JsonObject layer : layers) {
            color = color(layer, color);
         }
         if (this.cache.size() > 2000) {
            this.cache.clear();
         }
         c = new Cached(route.version, route.style, route.preset, this.mix(layers), color);
         this.cache.put(route, c);
      }
      return c;
   }

   Look look(Route route) {
      return route == null ? this.all : this.cached(route).look;
   }

   Look look(Route route, Point p) {
      if (p == null || p.style == null || p.style.isEmpty()) {
         return this.look(route);
      }
      List<JsonObject> layers = this.layers(route);
      layers.add(p.style);
      return this.mix(layers);
   }

   private static int color(JsonObject style, int or) {
      try {
         return style != null && style.has("defaultWaypointColor") ? style.get("defaultWaypointColor").getAsInt() & 0xFFFFFF : or;
      } catch (NumberFormatException e) {
         return or;
      }
   }

   /** A colour set for the zone or route beats the point's own, one set for the point beats both. */
   int color(Route route, Point p) {
      int layered = this.cached(route).color;
      return color(p.style, layered < 0 ? p.color : layered);
   }

   /** Whether a zone, preset, route or saved look sets this, not just the menu. */
   boolean layered(Route route, String name) {
      return this.layers(route).stream().anyMatch(l -> l.has(name));
   }

   Set<String> styledZones() {
      return this.zones.keySet();
   }
}
