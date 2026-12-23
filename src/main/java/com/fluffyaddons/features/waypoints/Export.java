package com.fluffyaddons.features.waypoints;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPOutputStream;

/** Routes in the formats other mods read. */
final class Export {
   enum Target {
      OWN("Fluffy-Addons", true, true, true, true, true),
      SKYBLOCKER("Skyblocker", true, true, false, false, false),
      SKYTILS("Skytils", true, true, false, false, false),
      SKYHANNI("SkyHanni", false, false, false, false, false),
      SKYSOFT("SkySoft", true, true, true, false, true),
      ODIN("Odin", true, true, true, false, false),
      NEBULA("Nebula / ColeWeight", true, true, false, false, false);

      final String label;
      final boolean names;
      final boolean colors;
      final boolean radii;
      final boolean flags;
      final boolean meta;

      Target(String label, boolean names, boolean colors, boolean radii, boolean flags, boolean meta) {
         this.label = label;
         this.names = names;
         this.colors = colors;
         this.radii = radii;
         this.flags = flags;
         this.meta = meta;
      }

      /** Only these know dungeon rooms. */
      boolean rooms() {
         return this == OWN || this == ODIN;
      }

      Share.With limit(Share.With w) {
         return new Share.With(this.names && w.names(), this.colors && w.colors(), this.radii && w.radii(), this.flags && w.flags(),
            this.meta && w.meta(), this != OWN || w.island());
      }
   }

   private static final Set<String> SKYBLOCKER = Set.of("dynamic", "garden", "hub", "farming_1", "foraging_1", "foraging_2", "foraging_3", "combat_1",
      "combat_2", "combat_3", "crimson_isle", "mining_1", "mining_2", "mining_3", "fishing_1", "dungeon_hub", "winter", "rift", "dark_auction",
      "crystal_hollows", "dungeon", "kuudra", "mineshaft", "lotus_atoll", "safari", "unknown");
   private static final Set<String> SKYTILS = Set.of("dynamic", "garden", "combat_1", "crimson_isle", "combat_3", "fishing_1", "mining_1", "mining_2",
      "mining_3", "crystal_hollows", "farming_1", "foraging_1", "dungeon", "dungeon_hub", "hub", "dark_auction", "winter", "kuudra", "mineshaft", "rift");
   private static final Set<String> SKYSOFT = Set.of("PRIVATE_ISLAND", "THE_END", "KUUDRA", "DWARVEN_MINES", "GLACITE_TUNNELS", "DUNGEON_HUB", "DUNGEONS",
      "HUB", "THE_FARMING_ISLANDS", "CRYSTAL_HOLLOWS", "THE_PARK", "DEEP_CAVERNS", "GOLD_MINE", "GARDEN", "SPIDERS_DEN", "JERRYS_WORKSHOP", "THE_RIFT",
      "GLACITE_MINESHAFTS", "CRIMSON_ISLE", "BACKWATER_BAYOU", "GALATEA", "TORRHUS_CANYON", "SAFARI", "LOTUS_ATOLL");

   private Export() {
   }

   /** Throws an {@link IllegalArgumentException} that says why when these routes can't be written like that. */
   static String write(List<Route> routes, Target target, Share.With wanted, Prefs prefs, Library library) {
      if (routes.stream().allMatch(r -> r.size() == 0)) {
         throw new IllegalArgumentException("There are no waypoints to export.");
      }
      Share.With with = target.limit(wanted);
      return switch (target) {
         case OWN -> Share.write(routes, with, routes.size() > 1 ? library : null);
         case SKYBLOCKER -> Import.SKYBLOCKER + zipped(skyblocker(routes, with).toString(), Base64.getEncoder());
         case SKYTILS -> Import.SKYTILS + "1):" + zipped(skytils(routes, with).toString(), Base64.getEncoder());
         case SKYHANNI, NEBULA -> list(routes, target, with).toString();
         case SKYSOFT -> skysoft(routes, with, prefs);
         case ODIN -> odin(routes, with);
      };
   }

   private static String zipped(String text, Base64.Encoder encoder) {
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      try (GZIPOutputStream out = new GZIPOutputStream(bytes)) {
         out.write(text.getBytes(StandardCharsets.UTF_8));
      } catch (IOException e) {
         throw new IllegalStateException(e);
      }
      return encoder.encodeToString(bytes.toByteArray());
   }

   private static String routeName(Route r) {
      return r.name.isBlank() ? Zones.name(r.zone()) : r.name;
   }

   /** The names Hypixel's own locraw uses, which most mods save. */
   private static String island(Route r, Set<String> known, String mod) {
      String zone = Zones.canonical(r.zone());
      String id = zone.startsWith("mineshaft") ? "mineshaft" : Zones.isCatacombs(zone) || RoomRoutes.isRoom(zone) ? "dungeon"
         : Import.LOCRAW.getOrDefault(zone, zone);
      if (!known.contains(id)) {
         throw unknown(mod, zone);
      }
      return id;
   }

   private static IllegalArgumentException unknown(String mod, String zone) {
      return new IllegalArgumentException(mod + " does not recognize the " + Zones.name(zone) + " zone; use Fluffy-Addons export instead");
   }

   private static boolean invisible(Point p) {
      return p.has(Point.NO_BEAM) && p.has(Point.NO_NAME);
   }

   private static void place(JsonObject o, Point p) {
      o.addProperty("x", p.x());
      o.addProperty("y", p.y());
      o.addProperty("z", p.z());
   }

   private static JsonArray list(List<Route> routes, Target target, Share.With with) {
      JsonArray out = new JsonArray();
      for (Route r : routes) {
         for (Point p : r.points()) {
            JsonObject o = new JsonObject();
            place(o, p);
            String name = String.valueOf(out.size() + 1);
            if (target == Target.NEBULA) {
               o.addProperty("r", (p.color >> 16 & 255) / 255.0);
               o.addProperty("g", (p.color >> 8 & 255) / 255.0);
               o.addProperty("b", (p.color & 255) / 255.0);
               name = with.names() && !p.name.isEmpty() ? p.name : name;
            } else {
               o.addProperty("r", 0);
               o.addProperty("g", 1);
               o.addProperty("b", 0);
            }
            JsonObject options = new JsonObject();
            options.addProperty("name", name);
            o.add("options", options);
            out.add(o);
         }
      }
      return out;
   }

   private static JsonArray skyblocker(List<Route> routes, Share.With with) {
      JsonArray out = new JsonArray();
      for (Route r : routes) {
         JsonObject group = new JsonObject();
         group.addProperty("name", routeName(r));
         group.addProperty("island", island(r, SKYBLOCKER, "Skyblocker"));
         group.addProperty("ordered", !r.all);
         group.addProperty("renderThroughWalls", r.size() > 0 && r.points().stream().allMatch(p -> p.has(Point.THROUGH_WALLS)));
         JsonArray points = new JsonArray();
         for (Point p : r.points()) {
            JsonObject o = new JsonObject();
            JsonArray pos = new JsonArray();
            pos.add(p.x());
            pos.add(p.y());
            pos.add(p.z());
            o.add("pos", pos);
            o.addProperty("name", with.names() ? p.name : "");
            int rgb = with.colors() ? p.color : Point.GREEN;
            JsonArray color = new JsonArray();
            for (int shift = 16; shift >= 0; shift -= 8) {
               color.add(BigDecimal.valueOf(rgb >> shift & 255).divide(BigDecimal.valueOf(255), 3, RoundingMode.HALF_UP).stripTrailingZeros());
            }
            o.add("colorComponents", color);
            o.addProperty("alpha", 0.5F);
            o.addProperty("shouldRender", !invisible(p));
            points.add(o);
         }
         group.add("waypoints", points);
         out.add(group);
      }
      return out;
   }

   private static JsonObject skytils(List<Route> routes, Share.With with) {
      long now = System.currentTimeMillis();
      JsonArray categories = new JsonArray();
      for (Route r : routes) {
         JsonObject category = new JsonObject();
         category.addProperty("name", routeName(r));
         category.addProperty("island", island(r, SKYTILS, "Skytils"));
         JsonArray points = new JsonArray();
         for (Point p : r.points()) {
            JsonObject o = new JsonObject();
            place(o, p);
            o.addProperty("name", with.names() && !p.name.isEmpty() ? p.name : "Unnamed");
            o.addProperty("enabled", r.enabled && !invisible(p));
            if (with.colors()) {
               o.addProperty("color", 0xFF000000 | p.color);
            }
            o.addProperty("addedAt", now);
            points.add(o);
         }
         category.add("waypoints", points);
         categories.add(category);
      }
      JsonObject root = new JsonObject();
      root.add("categories", categories);
      return root;
   }

   // ----- SkySoft -----

   private static String skysoft(List<Route> routes, Share.With with, Prefs prefs) {
      if (routes.size() > Share.MOST_ROUTES) {
         throw new IllegalArgumentException("SkySoft exports require between 1 and 256 routes.");
      }
      if (routes.stream().mapToInt(Route::size).sum() > 20_000) {
         throw new IllegalArgumentException("SkySoft exports require between 1 and 20,000 waypoints.");
      }
      JsonArray groups = new JsonArray();
      routes.forEach(r -> groups.add(skysoft(r, with, prefs)));
      JsonObject library = new JsonObject();
      library.addProperty("version", 2);
      library.add("groups", groups);
      JsonObject root = new JsonObject();
      root.addProperty("formatVersion", 1);
      root.addProperty("type", "waypoints");
      root.addProperty("schemaVersion", 2);
      root.addProperty("payload", library.toString());
      String json = root.toString();
      String code = Import.SKYSOFT + zipped(json, Base64.getUrlEncoder().withoutPadding());
      if (json.getBytes(StandardCharsets.UTF_8).length > 2_000_000 || code.length() > 1_000_000) {
         throw new IllegalArgumentException("SkySoft share is too large.");
      }
      return code;
   }

   private static JsonObject skysoft(Route r, Share.With with, Prefs prefs) {
      if (r.name.isBlank()) {
         throw new IllegalArgumentException("SkySoft route names cannot be blank.");
      }
      String island = switch (r.zone()) {
         case "the_farming_isles" -> "THE_FARMING_ISLANDS";
         case "rift" -> "THE_RIFT";
         case "winter" -> "JERRYS_WORKSHOP";
         case Zones.SHAFT -> "GLACITE_MINESHAFTS";
         case "dungeon" -> "DUNGEONS";
         default -> r.zone().toUpperCase(Locale.ROOT);
      };
      if (!SKYSOFT.contains(island)) {
         throw new IllegalArgumentException("SkySoft cannot represent the route area: " + r.zone());
      }
      Look look = prefs.look(r);
      JsonArray styles = styles(look, null);
      JsonObject o = new JsonObject();
      o.addProperty("name", r.name);
      o.addProperty("island", island);
      o.addProperty("enabled", !with.meta() || r.enabled);
      o.addProperty("route", !r.all);
      o.addProperty("loop", with.meta() && !r.all && prefs.all.restartRouteWhenComplete);
      o.addProperty("skipAhead", with.meta() && r.skipAhead);
      if (with.radii()) {
         o.addProperty("radius", skysoftRadius(r.radius()));
      }
      if (with.colors()) {
         o.addProperty("color", r.single);
      }
      o.add("styles", styles);
      o.addProperty("filled", filled(look));
      o.addProperty("lines", !r.all && look.showRouteLines && look.routeLineOpacity > 0);
      o.addProperty("scope", "ISLAND");
      JsonArray points = new JsonArray();
      for (Point p : r.points()) {
         JsonObject q = new JsonObject();
         q.addProperty("name", with.names() ? p.name : "");
         q.addProperty("x", p.fineX / 16.0 - 0.5);
         q.addProperty("y", p.fineY / 16.0 - 0.5);
         q.addProperty("z", p.fineZ / 16.0 - 0.5);
         q.addProperty("enabled", p.on());
         if (with.colors()) {
            q.addProperty("color", prefs.color(r, p));
         }
         JsonArray own = styles(prefs.look(r, p), p);
         if (!own.equals(styles)) {
            q.add("styles", own);
         }
         if (with.radii() && p.radius > 0) {
            q.addProperty("radius", skysoftRadius(p.radius));
         }
         points.add(q);
      }
      o.add("points", points);
      return o;
   }

   private static double skysoftRadius(double r) {
      if (r < 0.25 || r > 32) {
         throw new IllegalArgumentException("SkySoft arrival distance must be between 0.25 and 32 blocks.");
      }
      return r;
   }

   private static boolean filled(Look l) {
      return l.boxStyle.fill() && l.beaconOpacity > 0;
   }

   private static JsonArray styles(Look l, Point p) {
      JsonArray out = new JsonArray();
      if (filled(l) || l.boxStyle.lines() && l.waypointOutlineOpacity > 0 || p != null && p.has(Point.FILLED) && l.beaconOpacity > 0) {
         out.add(l.waypointMarkerScale < 0.5 || p != null && p.has(Point.TINY) ? "MARKER" : "BLOCK");
      }
      if (l.beaconBeamMode != Look.Beam.OFF && l.beaconOpacity > 0 && (p == null || !p.has(Point.NO_BEAM))) {
         out.add("BEACON");
      }
      return out;
   }

   // ----- Odin -----

   private static String odin(List<Route> routes, Share.With with) {
      long rooms = routes.stream().filter(Export::room).count();
      if (rooms > 0 && rooms < routes.size()) {
         throw new IllegalArgumentException("Odin keeps dungeon room waypoints apart from island waypoints; export them separately");
      }
      return rooms > 0 ? zipped(odinRooms(routes, with).toString(), Base64.getEncoder()) : odinAreas(routes, with).toString();
   }

   static boolean room(Route r) {
      return r.dungeon || RoomRoutes.isRoom(r.zone());
   }

   private static String odinText(Point p, Share.With with) {
      return with.names() ? p.name.replaceAll("&(?=[0-9a-fk-orA-FK-OR])", "§") : "";
   }

   private static String odinColor(Point p, Share.With with) {
      return String.format(Locale.ROOT, "#%06XFF", with.colors() ? p.color : Point.GREEN);
   }

   private static JsonObject odinRooms(List<Route> routes, Share.With with) {
      Map<String, JsonArray> rooms = new LinkedHashMap<>();
      for (Route r : routes) {
         String name = RoomRoutes.isRoom(r.zone()) ? RoomRoutes.name(r.zone()) : r.name.isBlank() ? r.zone() : r.name.strip();
         JsonArray list = rooms.computeIfAbsent(name, k -> new JsonArray());
         for (Point p : r.points()) {
            JsonObject at = new JsonObject();
            place(at, p);
            JsonObject o = new JsonObject();
            o.add("blockPos", at);
            o.addProperty("color", odinColor(p, with));
            o.addProperty("filled", false);
            o.addProperty("depth", false);
            JsonObject box = new JsonObject();
            for (String axis : new String[]{"X", "Y", "Z"}) {
               box.addProperty("min" + axis, 0.0);
               box.addProperty("max" + axis, 1.0);
            }
            o.add("aabb", box);
            String text = odinText(p, with);
            if (!text.isEmpty()) {
               o.addProperty("title", text);
            }
            if (p.has(Point.ETHERWARP)) {
               o.addProperty("type", "ETHERWARP");
            } else if (p.has(Point.SECRET | Point.ITEM | Point.BAT)) {
               o.addProperty("type", "SECRET");
            }
            list.add(o);
         }
      }
      JsonObject root = new JsonObject();
      rooms.forEach(root::add);
      return root;
   }

   private static JsonArray odinAreas(List<Route> routes, Share.With with) {
      JsonArray out = new JsonArray();
      for (Route r : routes) {
         for (String area : areas(r.zone())) {
            for (int i = 0; i < r.size(); i++) {
               Point p = r.get(i);
               boolean ball = with.radii() && p.radius > 0;
               int more = ball ? 0 : 1;
               String text = odinText(p, with);
               JsonObject o = new JsonObject();
               o.addProperty("area", area);
               o.add("blockPos", corner(p.x(), p.y(), p.z()));
               o.add("endPos", corner(p.x() + more, p.y() + more, p.z() + more));
               o.addProperty("label", text.isEmpty() && !r.all ? String.valueOf(i + 1) : text);
               o.addProperty("color", odinColor(p, with));
               o.addProperty("trigger", "VISUAL");
               if (ball) {
                  o.addProperty("radius", (float) Math.min(10, p.radius));
               }
               o.addProperty("enabled", p.on());
               out.add(o);
            }
         }
      }
      return out;
   }

   private static JsonObject corner(double x, double y, double z) {
      JsonObject o = new JsonObject();
      o.addProperty("x", x);
      o.addProperty("y", y);
      o.addProperty("z", z);
      return o;
   }

   /** Odin splits the bosses into their phases, so such a route goes into each of them. */
   private static List<String> areas(String zone) {
      String shared = Zones.shared(zone);
      if (shared.startsWith("mineshaft")) {
         return List.of("ISLAND_Mineshaft");
      }
      switch (shared) {
         case "kuudra" -> {
            return List.of("KUUDRA_T1", "KUUDRA_T2", "KUUDRA_T3", "KUUDRA_T4", "KUUDRA_T5");
         }
         case "dungeon_f6" -> {
            return List.of("F6_TERRACOTTAS", "F6_GIANTS", "F6_CLEARED");
         }
         case "dungeon_f7" -> {
            return List.of("F7_MAXOR", "F7_STORM", "F7_TERMINALS", "F7_GOLDOR", "F7_NECRON", "F7_CLEARED");
         }
         default -> {
            if (Zones.isFloor(shared)) {
               return List.of("FLOOR_" + shared.charAt(shared.length() - 1));
            }
         }
      }
      for (Map.Entry<String, String> e : Import.ODIN.entrySet()) {
         if (e.getValue().equals(shared)) {
            return List.of("ISLAND_" + e.getKey());
         }
      }
      throw unknown("Odin", zone);
   }
}
