package com.fluffyaddons.features.waypoints;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import org.brotli.dec.BrotliInputStream;

/** Reads routes from share codes and files of other mods (and our own). */
final class Import {
   static final String SKYBLOCKER = "[Skyblocker-Waypoint-Data-V1]";
   private static final String SKYBLOCKER_OLD = "[Skyblocker::OrderedWaypoints::v1]";
   /** Followed by the version and "):". */
   static final String SKYTILS = "<Skytils-Waypoint-Data>(V";
   static final String SKYSOFT = "SKYSOFT:";
   private static final String FIRMAMENT = "FIRM_WAYPOINTS/";
   private static final String UNNAMED = "Imported Route";
   private static final String UNREADABLE = "Not a recognized route code.";

   /** Our zones and what Hypixel's locraw calls them. */
   static final Map<String, String> LOCRAW = Map.ofEntries(Map.entry("private_island", "dynamic"), Map.entry("the_farming_isles", "farming_1"),
      Map.entry("the_park", "foraging_1"), Map.entry("galatea", "foraging_2"), Map.entry("torrhus_canyon", "foraging_3"),
      Map.entry("spiders_den", "combat_1"), Map.entry("the_end", "combat_3"), Map.entry("gold_mine", "mining_1"), Map.entry("deep_caverns", "mining_2"),
      Map.entry("dwarven_mines", "mining_3"), Map.entry("backwater_bayou", "fishing_1"));
   private static final Map<String, String> FROM_LOCRAW = new HashMap<>(Map.of("dungeon", Zones.UNKNOWN));

   /** Odin's areas and our zones. */
   static final Map<String, String> ODIN = new LinkedHashMap<>();
   private static final Map<String, String> ODIN_NAMES = Map.of("SinglePlayer", "Singleplayer", "SpiderDen", "Spider's Den", "FarmingIsland",
      "The Farming Islands", "JerryWorkshop", "Jerry's Workshop", "Rift", "The Rift");

   static {
      LOCRAW.forEach((ours, theirs) -> FROM_LOCRAW.put(theirs, ours));
      String[] odin = {"SinglePlayer", Zones.ALONE, "PrivateIsland", "private_island", "Garden", "garden", "SpiderDen", "spiders_den", "CrimsonIsle",
         "crimson_isle", "TheEnd", "the_end", "GoldMine", "gold_mine", "DeepCaverns", "deep_caverns", "DwarvenMines", "dwarven_mines", "CrystalHollows",
         "crystal_hollows", "FarmingIsland", "the_farming_isles", "ThePark", "the_park", "DungeonHub", "dungeon_hub", "Hub", "hub", "DarkAuction",
         "dark_auction", "JerryWorkshop", "winter", "Mineshaft", Zones.SHAFT, "Rift", "rift", "BackwaterBayou", "backwater_bayou", "MoongladeMarsh",
         "galatea", "LotusAtoll", "lotus_atoll", "TorrhusCanyon", "torrhus_canyon", "Safari", "safari"};
      for (int i = 0; i < odin.length; i += 2) {
         ODIN.put(odin[i], odin[i + 1]);
      }
   }

   private Import() {
   }

   /** Throws an exception that says what is wrong if there is nothing to read. */
   static Share.Read read(String text) {
      if (text == null || text.isBlank()) {
         throw new IllegalArgumentException("No waypoints found.");
      }
      if (text.length() > Share.MOST_CHARS) {
         throw new Share.TooBig();
      }
      String code = unfence(text);
      RuntimeException failure;
      try {
         return check(decode(code));
      } catch (Empty | Share.TooBig e) {
         throw e;
      } catch (RuntimeException e) {
         failure = e;
      }
      // Copied out of a chat or a web page: colour codes, line breaks or other text around it.
      for (String repaired : repairs(code)) {
         try {
            return check(decode(repaired));
         } catch (RuntimeException e) {
            // the first message says more
         }
      }
      String message = failure instanceof IllegalArgumentException && !(failure instanceof NumberFormatException) ? failure.getMessage() : null;
      throw new IllegalArgumentException(message == null || message.isBlank() ? UNREADABLE : message, failure);
   }

   private static final class Empty extends IllegalStateException {
      Empty() {
         super("This share is empty: it has no routes with waypoints.");
      }
   }

   private static Share.Read check(Share.Read read) {
      if (read.points() == 0) {
         throw new Empty();
      }
      if (read.routes().size() > Share.MOST_ROUTES || read.points() > Share.MOST_TOGETHER
         || read.routes().stream().anyMatch(r -> r.size() > Share.MOST_POINTS)) {
         throw new Share.TooBig();
      }
      return read;
   }

   private static String unfence(String text) {
      String s = text.strip();
      if (s.length() < 6 || !s.startsWith("```") || !s.endsWith("```")) {
         return s;
      }
      int line = s.indexOf('\n');
      String inside = s.substring(line < 0 || line > s.length() - 3 ? 3 : line + 1, s.length() - 3).strip();
      return inside.isEmpty() ? s : inside;
   }

   private static Set<String> repairs(String s) {
      Set<String> out = new java.util.LinkedHashSet<>();
      String plain = s.replaceAll("§.?", "").replaceAll("[\\u200B-\\u200D\\uFEFF]", "").strip();
      out.add(plain);
      if (!json(plain)) {
         out.add(plain.replaceAll("\\s+", ""));
      }
      int own = plain.indexOf(Share.PREFIX);
      if (own >= 0) {
         out.add(plain.substring(own).split("[^A-Za-z0-9_:-]", 2)[0]);
      }
      // JSON with something before or after it.
      int from = 0;
      for (int tries = 0; tries < 16 && from < plain.length(); tries++) {
         while (from < plain.length() && plain.charAt(from) != '{' && plain.charAt(from) != '[') {
            from++;
         }
         int end = end(plain, from);
         if (end > from) {
            out.add(plain.substring(from, end));
         }
         from = Math.max(from + 1, end);
      }
      out.remove(s);
      return out;
   }

   /** Just past the bracket that closes the one here, or -1. */
   private static int end(String s, int from) {
      int depth = 0;
      boolean quoted = false;
      for (int i = from; i < s.length(); i++) {
         char c = s.charAt(i);
         if (quoted) {
            if (c == '\\') {
               i++;
            } else if (c == '"') {
               quoted = false;
            }
         } else if (c == '"') {
            quoted = true;
         } else if (c == '{' || c == '[') {
            depth++;
         } else if ((c == '}' || c == ']') && --depth == 0) {
            return i + 1;
         }
      }
      return -1;
   }

   private static boolean json(String s) {
      return s.startsWith("{") || s.startsWith("[") && !s.startsWith("[Skyblocker");
   }

   private static Share.Read decode(String s) {
      if (s.startsWith(Share.PREFIX)) {
         return Share.read(s);
      }
      if (s.startsWith(Share.FOREIGN)) {
         throw new IllegalArgumentException("Codes that start with WP: can't be read any more. Ask for the route in another format, like Skyblocker.");
      }
      if (s.startsWith(SKYBLOCKER)) {
         return skyblocker(Share.json(gunzip(s.substring(SKYBLOCKER.length()))));
      }
      if (s.startsWith(SKYBLOCKER_OLD)) {
         return new Share.Read("SKYBLOCKER", any(Share.json(gunzip(s.substring(SKYBLOCKER_OLD.length())))).routes());
      }
      if (s.startsWith(SKYTILS)) {
         return skytils(s);
      }
      if (s.startsWith(SKYSOFT)) {
         JsonObject root = Share.json(gunzip(s.substring(SKYSOFT.length()))).getAsJsonObject();
         if (!"waypoints".equals(text(root, "", "type")) || whole(root.get("formatVersion")) != 1) {
            throw new IllegalArgumentException("SkySoft share does not contain waypoints");
         }
         return skysoft(Share.json(root.get("payload").getAsString()).getAsJsonObject());
      }
      if (json(s)) {
         return any(Share.json(s));
      }
      byte[] bytes;
      try {
         bytes = bytes(s);
      } catch (IllegalArgumentException e) {
         throw new IllegalArgumentException(UNREADABLE);
      }
      if (bytes.length > 5 && bytes[0] == 1 && bytes[1] == 0) {
         return soopy(bytes);
      }
      String inside = bytes.length > 2 && bytes[0] == 0x1F && (bytes[1] & 255) == 0x8B ? gunzip(s) : new String(bytes, StandardCharsets.UTF_8);
      if (inside.startsWith(FIRMAMENT)) {
         return firmament(Share.json(inside.substring(FIRMAMENT.length())).getAsJsonObject());
      }
      if (!json(inside)) {
         throw new IllegalArgumentException(UNREADABLE);
      }
      return any(Share.json(inside));
   }

   private static byte[] bytes(String s) {
      try {
         return Base64.getDecoder().decode(s.strip());
      } catch (IllegalArgumentException e) {
         return Base64.getUrlDecoder().decode(s.strip());
      }
   }

   private static String gunzip(String s) {
      try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(bytes(s)))) {
         return Share.text(in);
      } catch (IOException | IllegalArgumentException e) {
         throw new IllegalArgumentException("Import code is not readable.", e);
      }
   }

   // ----- small helpers -----

   private static Route route(String name, String zone, boolean all, Route.Colors colors) {
      Route r = Route.create(name, zone);
      r.dungeon = RoomRoutes.isRoom(r.zone());
      r.all = all;
      r.colors(colors);
      return r;
   }

   /** Fills a route; its points keep the colours they came with. */
   private static Route fill(Route r, List<Point> points) {
      points.forEach(p -> p.picked = p.color);
      r.replaceAll(points);
      r.walk.restart();
      return r;
   }

   private static Point point(int[] at, String name, int color, int flags, double radius) {
      Point p = new Point(at[0], at[1], at[2]);
      p.name = Texts.clean(name);
      p.color = color & 0xFFFFFF;
      p.flags = flags;
      p.radius = Point.cleanRadius(radius);
      return p;
   }

   private static boolean number(JsonElement e) {
      return e instanceof JsonPrimitive p && p.isNumber();
   }

   private static String text(JsonObject o, String or, String... keys) {
      for (String key : keys) {
         if (o.get(key) instanceof JsonPrimitive p && p.isString()) {
            return p.getAsString();
         }
      }
      return or;
   }

   private static boolean yes(JsonObject o, String key, boolean or) {
      return o.get(key) instanceof JsonPrimitive p ? p.getAsBoolean() : or;
   }

   private static JsonArray list(JsonObject o, String... keys) {
      for (String key : keys) {
         if (o.get(key) instanceof JsonArray a) {
            return a;
         }
      }
      return null;
   }

   /** A whole number; "12.0" is one, "12.5" isn't. */
   private static int whole(JsonElement e) {
      try {
         int v = e.getAsBigDecimal().intValueExact();
         if (Math.abs((long) v) > 134_000_000L) {
            throw new ArithmeticException();
         }
         return v;
      } catch (RuntimeException bad) {
         throw new IllegalArgumentException("waypoint coordinate must be a whole number", bad);
      }
   }

   /** Where a point is, in one of the ways mods write that; null if it isn't one. */
   private static int[] place(JsonObject o) {
      try {
         if (o.has("x") && o.has("y") && o.has("z")) {
            return new int[]{whole(o.get("x")), whole(o.get("y")), whole(o.get("z"))};
         }
         JsonArray a = list(o, "pos", "coords", "position", "location");
         return a == null || a.size() < 3 ? null : new int[]{whole(a.get(0)), whole(a.get(1)), whole(a.get(2))};
      } catch (IllegalArgumentException e) {
         return null;
      }
   }

   private static int rgb(double r, double g, double b) {
      return channel(r * 255) << 16 | channel(g * 255) << 8 | channel(b * 255);
   }

   private static int channel(double v) {
      return (int) Math.clamp(Math.round(v), 0, 255);
   }

   private static boolean bytesColor(JsonObject o) {
      return number(o.get("r")) && o.get("g") instanceof JsonPrimitive && o.get("b") instanceof JsonPrimitive;
   }

   private static int hex(String s, int or) {
      try {
         return Integer.parseUnsignedInt(s, 16);
      } catch (NumberFormatException e) {
         return or;
      }
   }

   private static int color(JsonObject o) {
      if (o.get("color") instanceof JsonPrimitive c) {
         if (c.isNumber()) {
            return c.getAsInt() & 0xFFFFFF;
         }
         String s = c.getAsString().strip();
         s = s.startsWith("#") ? s.substring(1) : s;
         String[] part = s.split(":");
         if (part.length >= 5) {
            // Skytils' old "chroma:alpha:r:g:b"
            return (hex(part[2], 0) & 255) << 16 | (hex(part[3], 0) & 255) << 8 | hex(part[4], 0) & 255;
         }
         if (part.length == 1 && s.matches("[0-9a-fA-F]{1,8}")) {
            return hex(s, 0) & 0xFFFFFF;
         }
      }
      JsonArray parts = list(o, "colorComponents");
      if (parts != null && parts.size() >= 3) {
         return rgb(parts.get(0).getAsDouble(), parts.get(1).getAsDouble(), parts.get(2).getAsDouble());
      }
      if (bytesColor(o)) {
         return channel(o.get("r").getAsDouble()) << 16 | channel(o.get("g").getAsDouble()) << 8 | channel(o.get("b").getAsDouble());
      }
      return Point.GREEN;
   }

   static String zone(String raw) {
      String s = raw == null ? "" : raw.strip().toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
      return Zones.canonical(FROM_LOCRAW.getOrDefault(s, s));
   }

   // ----- JSON of any kind -----

   private static Share.Read any(JsonElement root) {
      JsonObject o = root instanceof JsonObject obj ? obj : null;
      if (o != null && o.has("version") && o.get("groups") instanceof JsonArray groups
         && (groups.isEmpty() || groups.asList().stream().anyMatch(g -> g instanceof JsonObject x && x.has("points")))) {
         return skysoft(o);
      }
      JsonArray list = root instanceof JsonArray a ? a : list(o, "waypoints");
      if (list != null && objects(list).stream().anyMatch(p -> spot(p) && (p.has("coal") || p.has("blocks") || p.has("xzSpan") || p.has("ySpan")))) {
         return new Share.Read("CHUNKLOGGER", List.of(chunkLogger(list)));
      }
      if (list != null && objects(list).stream().anyMatch(p -> spot(p) && p.get("options") instanceof JsonObject)) {
         boolean soopy = objects(list).stream().anyMatch(p -> spot(p) && (p.get("x").isJsonNull() || p.get("y").isJsonNull() || p.get("z").isJsonNull()));
         return new Share.Read(soopy ? "SOOPY" : "SKYHANNI", List.of(coleweight(list)));
      }
      List<Route> routes = new ArrayList<>();
      String from = "JSON";
      if (o == null) {
         List<JsonObject> all = objects(list);
         if (!all.isEmpty() && all.size() == list.size() && all.stream().allMatch(p -> p.get("area") instanceof JsonPrimitive && p.get("blockPos") instanceof JsonObject)) {
            return new Share.Read("ODIN", odinAreas(all));
         }
         if (all.stream().anyMatch(g -> g.has("waypoints") || g.has("points"))) {
            all.forEach(g -> routes.add(group(g)));
         } else {
            routes.add(fill(route(UNNAMED, Zones.UNKNOWN, false, Route.Colors.MANUAL), loose(list)));
         }
      } else if (list(o, "categories") != null) {
         objects(list(o, "categories")).forEach(g -> routes.add(group(g)));
         from = "SKYTILS";
      } else if (list != null) {
         routes.add(group(o));
         from = "SKYTILS";
      } else if (list(o, "groups") != null) {
         objects(list(o, "groups")).forEach(g -> routes.add(group(g)));
      } else if (o.entrySet().stream().anyMatch(e -> e.getValue() instanceof JsonArray a && objects(a).stream().anyMatch(p -> p.get("blockPos") instanceof JsonObject))) {
         return new Share.Read("ODIN", odinRooms(o));
      } else {
         named(o, routes);
         from = "SKYBLOCKER";
      }
      routes.removeIf(r -> r.size() == 0);
      return new Share.Read(from, routes);
   }

   private static List<JsonObject> objects(JsonArray a) {
      List<JsonObject> out = new ArrayList<>();
      for (JsonElement e : a) {
         if (e instanceof JsonObject o) {
            out.add(o);
         }
      }
      return out;
   }

   private static boolean spot(JsonObject p) {
      return p.has("x") && p.has("y") && p.has("z");
   }

   private static List<Point> loose(JsonArray a) {
      List<Point> out = new ArrayList<>();
      for (JsonObject o : objects(a)) {
         int[] at = place(o);
         if (at != null) {
            // "r" alone is a radius, together with g and b it is red.
            boolean radius = number(o.get("r")) && !bytesColor(o) && list(o, "pos", "coords", "position", "location") == null;
            out.add(point(at, text(o, "", "name", "label", "title"), color(o), 0, radius ? o.get("r").getAsDouble() : 0));
         }
      }
      return out;
   }

   private static Route group(JsonObject o) {
      String zone = text(o, Zones.UNKNOWN, "island", "zone", "world", "category");
      String name = Texts.clean(text(o, "", "name", "label"));
      boolean gradient = o.get("ordered") instanceof JsonPrimitive p && p.isBoolean() && p.getAsBoolean();
      Route r = route(name.isEmpty() ? zone : name, zone(zone), false, gradient ? Route.Colors.AUTO : Route.Colors.MANUAL);
      r.enabled = yes(o, "enabled", true);
      JsonArray points = list(o, "waypoints", "points");
      return points == null ? r : fill(r, loose(points));
   }

   /** {"Hub": [points], "Mines": {"waypoints": [...]}} */
   private static void named(JsonObject o, List<Route> routes) {
      o.entrySet().forEach(e -> {
         if (e.getValue() instanceof JsonArray a) {
            routes.add(fill(route(e.getKey(), zone(e.getKey()), false, Route.Colors.MANUAL), loose(a)));
         } else if (e.getValue() instanceof JsonObject g && g.has("waypoints")) {
            Route r = group(g);
            if (r.name.isBlank()) {
               r.name = Texts.clean(e.getKey());
            }
            r.colors(Route.Colors.AUTO);
            routes.add(r);
         }
      });
   }

   /** SkyHanni, ColeWeight, Soopy, Nebula: numbered names give the order. */
   private static Route coleweight(JsonArray a) {
      List<JsonObject> points = new ArrayList<>(objects(a));
      points.removeIf(p -> place(p) == null);
      if (points.stream().allMatch(p -> optionName(p).matches("[+-]?\\d{1,9}"))) {
         points.sort(Comparator.comparingInt(p -> Integer.parseInt(optionName(p))));
      }
      List<Point> out = new ArrayList<>();
      for (JsonObject p : points) {
         boolean colored = p.has("r") && p.has("g") && p.has("b");
         out.add(point(place(p), optionName(p), colored ? rgb(p.get("r").getAsDouble(), p.get("g").getAsDouble(), p.get("b").getAsDouble()) : Point.GREEN, 0, 0));
      }
      return fill(route(UNNAMED, Zones.UNKNOWN, false, Route.Colors.AUTO), out);
   }

   private static String optionName(JsonObject p) {
      return p.get("options") instanceof JsonObject o && o.get("name") instanceof JsonPrimitive n ? n.getAsString() : "";
   }

   /** Each point can have a list of coal blocks around it, three bytes for each. */
   private static Route chunkLogger(JsonArray a) {
      List<Point> out = new ArrayList<>();
      for (JsonObject o : objects(a)) {
         int[] at = spot(o) ? place(o) : null;
         if (at == null) {
            continue;
         }
         out.add(point(at, "", Point.GREEN, 0, 0));
         byte[] coal;
         try {
            coal = Base64.getDecoder().decode(text(o, "", "coal"));
         } catch (IllegalArgumentException e) {
            continue;
         }
         for (int i = 0; i + 2 < coal.length; i += 3) {
            out.add(point(new int[]{at[0] + coal[i], at[1] + coal[i + 1], at[2] + coal[i + 2]}, "", Point.GREEN, Point.SUB, 0));
         }
         if (out.size() > Share.MOST_POINTS) {
            throw new Share.TooBig();
         }
      }
      return fill(route(UNNAMED, Zones.UNKNOWN, false, Route.Colors.MANUAL), out);
   }

   // ----- Skyblocker, Skytils, Soopy, Firmament -----

   private static Share.Read skyblocker(JsonElement root) {
      JsonArray list = root.getAsJsonArray();
      if (objects(list).stream().noneMatch(g -> g.has("waypoints") || g.has("points"))) {
         return new Share.Read("SKYBLOCKER", any(root).routes());
      }
      List<Route> routes = new ArrayList<>();
      for (JsonObject o : objects(list)) {
         String island = text(o, Zones.UNKNOWN, "island");
         int walls = yes(o, "renderThroughWalls", true) ? Point.THROUGH_WALLS : 0;
         List<Point> points = new ArrayList<>();
         JsonArray from = list(o, "waypoints");
         for (JsonObject p : from == null ? List.<JsonObject>of() : objects(from)) {
            int[] at = place(p);
            if (at != null) {
               String name = p.get("name") instanceof JsonObject styled ? text(styled, "", "text") : p.get("name") instanceof JsonPrimitive n ? n.getAsString() : "";
               points.add(point(at, name, color(p), walls | (yes(p, "shouldRender", true) ? 0 : Point.NO_BEAM | Point.NO_NAME), 0));
            }
         }
         if (!points.isEmpty()) {
            routes.add(fill(route(text(o, island, "name"), zone(island), !yes(o, "ordered", false), Route.Colors.MANUAL), points));
         }
      }
      return new Share.Read("SKYBLOCKER", routes);
   }

   private static Share.Read skytils(String s) {
      int end = s.indexOf("):", SKYTILS.length());
      if (end < 0) {
         throw new IllegalArgumentException("Skytils payload is missing its version terminator");
      }
      String version = s.substring(SKYTILS.length(), end);
      String body = s.substring(end + 2);
      String json;
      if (version.equals("1")) {
         json = gunzip(body);
      } else if (version.equals("2")) {
         try (BrotliInputStream in = new BrotliInputStream(new ByteArrayInputStream(bytes(body)))) {
            json = Share.text(in);
         } catch (IOException | IllegalArgumentException e) {
            throw new IllegalArgumentException("Import code is not readable.", e);
         }
      } else {
         throw new IllegalArgumentException("unknown Skytils waypoint version " + version);
      }
      List<Route> routes = new ArrayList<>();
      for (JsonObject o : objects(Share.json(json).getAsJsonObject().getAsJsonArray("categories"))) {
         List<Point> points = new ArrayList<>();
         for (JsonObject p : objects(o.getAsJsonArray("waypoints"))) {
            int[] at = place(p);
            if (at == null) {
               throw new IllegalArgumentException("Skytils waypoint has invalid coordinates");
            }
            points.add(point(at, text(p, "", "name"), number(p.get("color")) ? p.get("color").getAsInt() : 0xFF0000,
               yes(p, "enabled", true) ? 0 : Point.NO_BEAM | Point.NO_NAME, 0));
         }
         if (!points.isEmpty()) {
            String name = Texts.clean(text(o, "", "name"));
            routes.add(fill(route(name.isBlank() ? "Uncategorized" : name, zone(text(o, "", "island")), true, Route.Colors.MANUAL), points));
         }
      }
      return new Share.Read("SKYTILS", routes);
   }

   /** Version, count, then for each: id, x, y, z, colour halved, area, name. */
   private static Share.Read soopy(byte[] bytes) {
      Map<String, List<Point>> areas = new LinkedHashMap<>();
      try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
         in.readUnsignedByte();
         int count = in.readInt();
         if (count <= 0 || count > Share.MOST_TOGETHER) {
            throw new IllegalArgumentException(UNREADABLE);
         }
         for (int i = 0; i < count; i++) {
            String id = in.readUTF();
            float x = in.readFloat();
            float y = in.readFloat();
            float z = in.readFloat();
            int color = channel(in.readByte() * 2) << 16 | channel(in.readByte() * 2) << 8 | channel(in.readByte() * 2);
            String area = in.readUTF().strip();
            String name = Texts.clean(in.readUTF());
            if (!(Math.abs(x) < 1.3E8F && Math.abs(y) < 1.3E8F && Math.abs(z) < 1.3E8F)) {
               throw new IllegalArgumentException("Soopy waypoint has invalid coordinates");
            }
            areas.computeIfAbsent(area, k -> new ArrayList<>()).add(point(new int[]{(int) x, (int) y, (int) z}, name.isBlank() ? id : name, color, 0, 0));
         }
         if (in.available() > 0) {
            throw new IllegalArgumentException(UNREADABLE);
         }
      } catch (IOException e) {
         throw new IllegalArgumentException(UNREADABLE, e);
      }
      List<Route> routes = new ArrayList<>();
      areas.forEach((area, points) -> routes.add(fill(route(area.isBlank() ? "Soopy Waypoints" : "Soopy - " + area, zone(area), true, Route.Colors.MANUAL), points)));
      return new Share.Read("SOOPY", routes);
   }

   private static Share.Read firmament(JsonObject o) {
      if (o.has("isRelativeTo") && !o.get("isRelativeTo").isJsonNull() && !RELATIVE.get()) {
         throw new IllegalArgumentException(
            "relative Firmament waypoints have no fixed position; use /wp import relative to place them from where you stand");
      }
      boolean ordered = yes(o, "isOrdered", false);
      String name = Texts.clean(text(o, "", "label"));
      name = name.isBlank() ? Texts.clean(text(o, "", "id")) : name;
      List<Point> points = new ArrayList<>();
      for (JsonObject p : objects(o.getAsJsonArray("waypoints"))) {
         int[] at = place(p);
         if (at == null) {
            throw new IllegalArgumentException("Firmament waypoint has invalid coordinates");
         }
         points.add(point(at, ordered ? String.valueOf(points.size() + 1) : "", Point.GREEN, 0, 0));
      }
      return new Share.Read("FIRMAMENT", List.of(fill(route(name.isBlank() ? "Firmament Waypoints" : name, Zones.UNKNOWN, !ordered,
         ordered ? Route.Colors.AUTO : Route.Colors.MANUAL), points)));
   }

   private static final ThreadLocal<Boolean> RELATIVE = ThreadLocal.withInitial(() -> false);

   /** For "/wp import relative": the routes get moved so that the first waypoint is where you stand. */
   static Share.Read readRelative(String text, int x, int y, int z) {
      RELATIVE.set(true);
      Share.Read read;
      try {
         read = read(text);
      } finally {
         RELATIVE.remove();
      }
      Point first = read.routes().stream().filter(r -> r.size() > 0).findFirst().orElseThrow().get(0);
      int dx = (x - first.x()) * 16;
      int dy = (y - first.y()) * 16;
      int dz = (z - first.z()) * 16;
      for (Route r : read.routes()) {
         r.points().forEach(p -> p.fine(p.fineX + dx, p.fineY + dy, p.fineZ + dz));
         r.changed();
      }
      return read;
   }

   // ----- SkySoft -----

   private static Share.Read skysoft(JsonObject root) {
      int version = whole(root.get("version"));
      if (version < 1 || version > 2) {
         throw new IllegalArgumentException("unsupported SkySoft waypoint version " + version);
      }
      List<Route> routes = new ArrayList<>();
      for (JsonElement e : root.getAsJsonArray("groups")) {
         JsonObject o = e.getAsJsonObject();
         JsonArray from = o.getAsJsonArray("points");
         boolean ordered = yes(o, "route", false);
         boolean filled = yes(o, "filled", false);
         Route r = route(text(o, "Imported Skysoft route", "name"), skysoftZone(text(o, Zones.UNKNOWN, "island")), !ordered, Route.Colors.MANUAL);
         r.enabled = yes(o, "enabled", true);
         r.skipAhead = yes(o, "skipAhead", false);
         r.radius(o.has("radius") ? skysoftRadius(o) : 3);
         int color = o.has("color") ? o.get("color").getAsInt() & 0xFFFFFF : 0x45A3FF;
         r.single = color;
         r.style = style(styles(o, version, Set.of("MARKER")), filled);
         r.style.addProperty("showRouteLines", String.valueOf(ordered && yes(o, "lines", true)));
         r.style.addProperty("colorSequenceWaypointsByRole", "false");
         List<Point> points = new ArrayList<>();
         for (JsonObject p : objects(from)) {
            Point to = new Point(0, 0, 0);
            to.fine(fine(p, "x"), fine(p, "y"), fine(p, "z"));
            to.name = Texts.clean(text(p, "", "name"));
            to.color = p.has("color") ? p.get("color").getAsInt() & 0xFFFFFF : color != 0x45A3FF ? color : between(points.size(), from.size());
            to.set(Point.OFF, !yes(p, "enabled", true));
            to.radius = p.has("radius") ? skysoftRadius(p) : 0;
            Set<String> own = styles(p, version, null);
            to.style = own == null ? null : style(own, filled);
            points.add(to);
         }
         routes.add(fill(r, points));
      }
      return new Share.Read("SKYSOFT", routes);
   }

   private static String skysoftZone(String island) {
      return switch (island.toLowerCase(Locale.ROOT)) {
         case "private_islands" -> "private_island";
         case "the_farming_islands" -> "the_farming_isles";
         case "dungeons", "catacombs" -> Zones.UNKNOWN;
         case "the_rift" -> "rift";
         case "glacite_mineshafts" -> Zones.SHAFT;
         case "jerrys_workshop" -> "winter";
         default -> zone(island);
      };
   }

   private static int fine(JsonObject p, String axis) {
      double v = number(p.get(axis)) ? p.get(axis).getAsDouble() : Double.NaN;
      if (!(Math.abs(v) <= 30_000_000)) {
         throw new IllegalArgumentException("SkySoft coordinate is missing or out of range");
      }
      return (int) Math.floor((v + 0.5) * 16);
   }

   private static double skysoftRadius(JsonObject o) {
      double r = o.get("radius").getAsDouble();
      if (!(r >= 0.25 && r <= 32)) {
         throw new IllegalArgumentException("invalid SkySoft radius");
      }
      return r;
   }

   /** Their own blues, from the first to the last point. */
   private static int between(int i, int count) {
      float at = i / (float) Math.max(1, count - 1);
      int out = 0;
      for (int shift = 0; shift <= 16; shift += 8) {
         int a = 0x1A87C4 >> shift & 255;
         int b = 0x2BB1FB >> shift & 255;
         out |= (int) (a + (b - a) * at) << shift;
      }
      return out;
   }

   private static Set<String> styles(JsonObject o, int version, Set<String> or) {
      Set<String> out = new HashSet<>();
      if (version == 1 && o.has("style")) {
         out.add(o.get("style").getAsString());
         if (out.contains("BEACON")) {
            out.add("MARKER");
         }
      } else if (version == 2 && o.has("styles")) {
         o.getAsJsonArray("styles").forEach(s -> out.add(s.getAsString()));
      } else {
         return or;
      }
      if (!Set.of("MARKER", "BLOCK", "BEACON").containsAll(out)) {
         throw new IllegalArgumentException("unsupported SkySoft style");
      }
      return out;
   }

   private static JsonObject style(Set<String> styles, boolean filled) {
      boolean block = styles.contains("BLOCK");
      JsonObject o = new JsonObject();
      o.addProperty("boxStyle", block && filled ? "FILLED_OUTLINED" : "OUTLINED");
      o.addProperty("waypointMarkerScale", block ? "1.0" : "0.25");
      o.addProperty("waypointOutlineOpacity", block || styles.contains("MARKER") ? "1.0" : "0.0");
      o.addProperty("matchWaypointOutlineToWaypointColor", "true");
      o.addProperty("beaconOpacity", block && filled ? String.valueOf(48 / 255.0) : "1.0");
      o.addProperty("beaconBeamMode", styles.contains("BEACON") ? "ALL_VISIBLE" : "OFF");
      o.addProperty("useBeaconBeamTextures", "false");
      o.addProperty("beaconBeamExtendsBelowWaypoint", "false");
      o.addProperty("beaconWidthScale", "0.1");
      return o;
   }

   // ----- Odin -----

   private static int odinColor(JsonObject o) {
      String s = text(o, "", "color").strip();
      s = s.startsWith("#") ? s.substring(1) : s;
      return s.length() == 8 || s.length() == 6 ? hex(s.substring(0, 6), Point.GREEN) & 0xFFFFFF : Point.GREEN;
   }

   private static double[] corner(JsonElement e) {
      try {
         JsonObject o = e.getAsJsonObject();
         double[] v = {o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble()};
         return Math.abs(v[0]) < 1.3E8 && Math.abs(v[1]) < 1.3E8 && Math.abs(v[2]) < 1.3E8 ? v : null;
      } catch (RuntimeException bad) {
         return null;
      }
   }

   private static List<Route> odinAreas(List<JsonObject> all) {
      Map<String, List<Point>> areas = new LinkedHashMap<>();
      for (JsonObject o : all) {
         double[] a = corner(o.get("blockPos"));
         if (a == null) {
            continue;
         }
         double[] b = corner(o.get("endPos"));
         b = b == null ? a : b;
         int[] at = {(int) Math.floor((a[0] + b[0]) / 2), (int) Math.floor(Math.min(a[1], b[1])), (int) Math.floor((a[2] + b[2]) / 2)};
         double radius = number(o.get("radius")) && o.get("radius").getAsDouble() > 0 ? Math.clamp(o.get("radius").getAsDouble(), 0.5, Point.MAX_RADIUS) : 0;
         areas.computeIfAbsent(o.get("area").getAsString().strip(), k -> new ArrayList<>())
            .add(point(at, text(o, "", "label").replace('§', '&'), odinColor(o), yes(o, "enabled", true) ? 0 : Point.OFF, radius));
      }
      List<Route> routes = new ArrayList<>();
      areas.forEach((area, points) -> {
         int floor = odinFloor(area);
         String zone = area.startsWith("ISLAND_") ? ODIN.getOrDefault(area.substring(7), Zones.UNKNOWN) : area.startsWith("KUUDRA_") ? "kuudra"
            : floor > 0 ? "dungeon_f" + floor : Zones.UNKNOWN;
         routes.add(fill(route(odinName(area, floor), zone, true, Route.Colors.MANUAL), points));
      });
      return routes;
   }

   private static int odinFloor(String area) {
      return area.matches("FLOOR_[1-7]") ? area.charAt(6) - '0' : area.matches("F[1-7]_.*") ? area.charAt(1) - '0' : 0;
   }

   private static String odinName(String area, int floor) {
      if (area.startsWith("ISLAND_")) {
         String key = area.substring(7);
         return ODIN_NAMES.getOrDefault(key, key.replaceAll("(?<=[a-z])(?=[A-Z])", " "));
      }
      if (area.startsWith("KUUDRA_")) {
         return "Kuudra " + area.substring(7);
      }
      if (area.startsWith("FLOOR_") && floor > 0) {
         return "F" + floor + " / M" + floor + " Boss";
      }
      if (floor > 0) {
         String phase = area.substring(3).toLowerCase(Locale.ROOT);
         return phase.isEmpty() ? "F" + floor : "F" + floor + " " + Character.toUpperCase(phase.charAt(0)) + phase.substring(1);
      }
      return area.isEmpty() ? "Odin waypoints" : area;
   }

   /** Room name to its points, measured from the room's corner like ours. */
   private static List<Route> odinRooms(JsonObject root) {
      List<Route> routes = new ArrayList<>();
      root.entrySet().forEach(e -> {
         if (!(e.getValue() instanceof JsonArray list)) {
            return;
         }
         List<Point> points = new ArrayList<>();
         for (JsonObject o : objects(list)) {
            if (o.get("blockPos") instanceof JsonObject at) {
               // Older versions of Odin saved the game's internal names.
               int[] pos = spot(at) ? place(at) : place(renamed(at));
               if (pos != null) {
                  String name = text(o, "", "title").strip();
                  points.add(point(pos, name.equalsIgnoreCase("Enter text") ? "" : name, odinColor(o), 0, 0));
               }
            }
         }
         if (!points.isEmpty()) {
            String id = RoomRoutes.slug(e.getKey());
            String name = RoomRoutes.isRoom(id) ? RoomRoutes.name(id) : e.getKey().strip();
            routes.add(fill(route(name.isEmpty() ? "Odin Dungeon Waypoints" : name, id.isEmpty() ? Zones.UNKNOWN : id, true, Route.Colors.MANUAL), points));
         }
      });
      return routes;
   }

   private static JsonObject renamed(JsonObject at) {
      JsonObject o = new JsonObject();
      if (at.has("field_11175") && at.has("field_11174") && at.has("field_11173")) {
         o.add("x", at.get("field_11175"));
         o.add("y", at.get("field_11174"));
         o.add("z", at.get("field_11173"));
      }
      return o;
   }
}
