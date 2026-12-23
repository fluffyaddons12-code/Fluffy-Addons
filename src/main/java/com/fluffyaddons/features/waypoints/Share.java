package com.fluffyaddons.features.waypoints;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

/** Our own share code: the routes as they are in the saved file, packed into one line of text. */
final class Share {
   static final String PREFIX = "FAWP1:";
   /** Codes of the Waypointer mod. They can only be read with a data file of that mod. */
   static final String FOREIGN = "WP:";
   static final int MOST_CHARS = 8 * 1024 * 1024;
   static final int MOST_ROUTES = 256;
   static final int MOST_POINTS = 20_000;
   static final int MOST_TOGETHER = 50_000;
   private static final String UNREADABLE = "Import code is not readable. If this was copied from Discord, ensure it was inside of a ```code``` block.";
   /** What most codes have in them, so that it takes no room. Changing it makes old codes unreadable. */
   private static final byte[] COMMON = ("crystal_hollowsdwarven_minesmineshaft_private_worldhubgalateathe_endcrimson_islespiders_denthe_parkgardendungeon"
      + "\",\"zone\":\"\"stylePresetId\":\"\",\"styleOverride\":{\"showRouteLines\":\"true\",\"preciseX\":,\"preciseY\":,\"preciseZ\":,\"radius\":\"icon\":\"minecraft:"
      + "\"manualColors\":[\"gradientStartColor\":,\"gradientEndColor\":,\"staticColor\":,\"defaultRadius\":3.0,\"radiusSource\":\"CUSTOM\",\"DEFAULT\""
      + "\"gradientMode\":\"STATIC\"\"MANUAL\"\"AUTO\"\"loadMode\":\"SEQUENCE\"\"STATIC\",\"routeKind\":\"DUNGEON\",\"skipAheadEnabled\":true,false,\"enabled\":"
      + "\",\"zone\":\"mineshaft_{\"f\":[{\"name\":\"Folder 1\"],\"color\":,\"r\":[0,1,2WaypointPoint Start{\"r\":[{\"name\":\"Route 1").getBytes(StandardCharsets.UTF_8);
   private static final Pattern IN_CHAT = Pattern.compile("(?<![A-Za-z0-9])" + PREFIX + "[A-Za-z0-9_-]{3,}");

   /** What goes into a code. */
   record With(boolean names, boolean colors, boolean radii, boolean flags, boolean meta, boolean island) {
      static With of(Look l) {
         return new With(l.exportIncludeNames, l.exportIncludeColors, l.exportIncludeRadii, l.exportIncludeWaypointFlags, l.exportIncludeGroupMeta,
            l.exportIncludeZone);
      }
   }

   /** A code in a chat line. */
   record Found(int start, int end, String code, boolean ok, String name) {
   }

   /** @param from what kind of code it was; @param folders only from our own codes */
   record Read(String from, List<Route> routes, List<Folder> folders, Map<Route, Folder> filed) {
      Read(String from, List<Route> routes) {
         this(from, routes, List.of(), Map.of());
      }

      int points() {
         return this.routes.stream().mapToInt(Route::size).sum();
      }
   }

   private Share() {
   }

   // ----- writing -----

   /** @param library to take the folders from; null leaves them out */
   static String write(List<Route> routes, With with, Library library) {
      JsonArray list = new JsonArray();
      Map<Folder, JsonArray> folders = new LinkedHashMap<>();
      for (Route r : routes) {
         Folder f = library == null || !with.meta ? null : library.folder(r);
         if (f != null) {
            folders.computeIfAbsent(f, k -> new JsonArray()).add(list.size());
         }
         list.add(route(r, with));
      }
      JsonObject root = new JsonObject();
      // The points are most of it, and take far less room as numbers.
      ByteArrayOutputStream numbers = new ByteArrayOutputStream();
      for (JsonElement r : list) {
         writePoints(numbers, (JsonArray)r.getAsJsonObject().remove("waypoints"));
      }
      root.add("r", list);
      if (!folders.isEmpty()) {
         JsonArray out = new JsonArray();
         folders.forEach((f, members) -> {
            JsonObject o = new JsonObject();
            o.addProperty("name", f.name);
            o.addProperty("zone", f.zone);
            o.addProperty("color", f.color);
            o.add("r", members);
            out.add(o);
         });
         root.add("f", out);
      }
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      Deflater best = new Deflater(Deflater.BEST_COMPRESSION, true);
      best.setDictionary(COMMON);
      try (OutputStream out = new DeflaterOutputStream(bytes, best)) {
         ByteArrayOutputStream all = new ByteArrayOutputStream();
         text(all, root.toString());
         all.write(numbers.toByteArray());
         out.write(all.toByteArray());
      } catch (IOException e) {
         throw new IllegalStateException(e);
      } finally {
         best.end();
      }
      return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
   }

   /** Leaves out what a fresh route has anyway, so that short routes fit into a chat line. */
   private static JsonObject route(Route r, With with) {
      JsonObject o = r.save().deepCopy();
      for (String key : new String[]{"id", "currentIndex", "routeNumber", "catalogSource", "routePack", "paint", "grottoLayout"}) {
         o.remove(key);
      }
      if (!with.names) {
         o.remove("name");
      }
      if (!with.island) {
         o.remove("zone");
      }
      if (!with.colors) {
         for (String key : new String[]{"gradientMode", "staticColor", "gradientStartColor", "gradientEndColor", "manualColors"}) {
            o.remove(key);
         }
      }
      if (!with.radii) {
         o.remove("defaultRadius");
         o.remove("radiusSource");
      }
      if (!with.meta) {
         for (String key : new String[]{"enabled", "loadMode", "skipAheadEnabled", "icon", "stylePresetId", "styleOverride"}) {
            o.remove(key);
         }
      }
      JsonObject fresh = new Route("", "", Zones.UNKNOWN).save();
      fresh.entrySet().forEach(e -> {
         if (!e.getKey().equals("waypoints") && e.getValue().equals(o.get(e.getKey()))) {
            o.remove(e.getKey());
         }
      });
      boolean own = with.colors && r.colors == Route.Colors.MANUAL;
      JsonArray points = new JsonArray();
      for (int i = 0; i < r.size(); i++) {
         Point p = r.get(i);
         JsonObject q = p.save().deepCopy();
         if (!own && !(with.colors && p.has(Point.OWN_COLOR)) || p.color == Point.GREEN) {
            q.remove("color");
         }
         if (!with.names) {
            q.remove("name");
         }
         if (!with.radii) {
            q.remove("radius");
         }
         if (!with.flags) {
            q.remove("flags");
            q.remove("styleOverride");
         }
         points.add(q);
      }
      o.add("waypoints", points);
      return o;
   }

   // Every number takes 7 bits a byte; places count from the point before.
   private static void number(ByteArrayOutputStream out, int n) {
      for (; (n & ~127) != 0; n >>>= 7) {
         out.write(n & 127 | 128);
      }
      out.write(n);
   }

   private static void signed(ByteArrayOutputStream out, int n) {
      number(out, n << 1 ^ n >> 31);
   }

   private static void text(ByteArrayOutputStream out, String s) {
      byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
      number(out, bytes.length);
      out.writeBytes(bytes);
   }

   private static void writePoints(ByteArrayOutputStream out, JsonArray points) {
      number(out, points.size());
      int[] before = new int[3];
      for (JsonElement e : points) {
         JsonObject p = e.getAsJsonObject();
         JsonElement name = p.remove("name");
         JsonElement color = p.remove("color");
         JsonElement flags = p.remove("flags");
         int[] at = {p.remove("x").getAsInt(), p.remove("y").getAsInt(), p.remove("z").getAsInt()};
         out.write((name != null ? 1 : 0) | (color != null ? 2 : 0) | (flags != null ? 4 : 0) | (p.isEmpty() ? 0 : 8));
         for (int i = 0; i < 3; i++) {
            signed(out, at[i] - before[i]);
         }
         before = at;
         if (name != null) {
            text(out, name.getAsString());
         }
         if (color != null) {
            number(out, color.getAsInt());
         }
         if (flags != null) {
            number(out, flags.getAsInt());
         }
         if (!p.isEmpty()) {
            text(out, p.toString());
         }
      }
   }

   // ----- reading -----

   private static int number(ByteBuffer in) {
      int n = 0;
      for (int shift = 0; shift < 35; shift += 7) {
         int b = in.get();
         n |= (b & 127) << shift;
         if (b >= 0) {
            return n;
         }
      }
      throw new IllegalArgumentException(UNREADABLE);
   }

   private static int signed(ByteBuffer in) {
      int n = number(in);
      return n >>> 1 ^ -(n & 1);
   }

   private static String text(ByteBuffer in) {
      int n = number(in);
      if (n < 0 || n > in.remaining()) {
         throw new IllegalArgumentException(UNREADABLE);
      }
      byte[] bytes = new byte[n];
      in.get(bytes);
      return new String(bytes, StandardCharsets.UTF_8);
   }

   private static JsonArray readPoints(ByteBuffer in) {
      int n = number(in);
      if (n < 0 || n > MOST_POINTS) {
         throw new IllegalArgumentException("The code has too many waypoints.");
      }
      JsonArray out = new JsonArray();
      int[] at = new int[3];
      for (int k = 0; k < n; k++) {
         int has = in.get();
         for (int i = 0; i < 3; i++) {
            at[i] += signed(in);
         }
         String name = (has & 1) != 0 ? text(in) : null;
         int color = (has & 2) != 0 ? number(in) : Point.GREEN;
         int flags = (has & 4) != 0 ? number(in) : 0;
         JsonObject p = (has & 8) != 0 ? json(text(in)).getAsJsonObject() : new JsonObject();
         p.addProperty("x", at[0]);
         p.addProperty("y", at[1]);
         p.addProperty("z", at[2]);
         p.addProperty("color", color);
         if (name != null) {
            p.addProperty("name", name);
         }
         if (flags != 0) {
            p.addProperty("flags", flags);
         }
         out.add(p);
      }
      return out;
   }

   static Read read(String code) {
      ByteBuffer in = ByteBuffer.wrap(unpack(code.substring(PREFIX.length())));
      try {
         return read(in);
      } catch (java.nio.BufferUnderflowException | IllegalStateException | NullPointerException | IndexOutOfBoundsException e) {
         throw new IllegalArgumentException(UNREADABLE, e);
      }
   }

   private static Read read(ByteBuffer in) {
      JsonObject root = json(text(in)).getAsJsonObject();
      List<Route> routes = new ArrayList<>();
      for (JsonElement e : root.getAsJsonArray("r")) {
         JsonObject o = e.getAsJsonObject();
         o.remove("id");
         o.add("waypoints", readPoints(in));
         routes.add(Route.load(o, null));
      }
      List<Folder> folders = new ArrayList<>();
      Map<Route, Folder> filed = new LinkedHashMap<>();
      if (root.get("f") instanceof JsonArray list) {
         for (JsonElement e : list) {
            JsonObject o = e.getAsJsonObject();
            Folder f = new Folder(java.util.UUID.randomUUID().toString(), Texts.clean(o.get("name").getAsString()), o.get("zone").getAsString(), false,
               o.get("color").getAsInt());
            folders.add(f);
            for (JsonElement i : o.getAsJsonArray("r")) {
               filed.put(routes.get(i.getAsInt()), f);
            }
         }
      }
      return new Read("Fluffy-Addons", routes, folders, filed);
   }

   private static byte[] unpack(String body) {
      Inflater inflater = new Inflater(true);
      inflater.setDictionary(COMMON);
      try (InputStream in = new InflaterInputStream(new ByteArrayInputStream(Base64.getUrlDecoder().decode(body)), inflater)) {
         return bytes(in);
      } catch (IOException | IllegalArgumentException e) {
         throw new IllegalArgumentException(UNREADABLE, e);
      } finally {
         inflater.end();
      }
   }

   /** Reads it all, but not more than a share can sensibly be. */
   private static byte[] bytes(InputStream in) throws IOException {
      byte[] bytes = in.readNBytes(MOST_CHARS + 1);
      if (bytes.length > MOST_CHARS) {
         throw new TooBig();
      }
      return bytes;
   }

   static String text(InputStream in) throws IOException {
      return new String(bytes(in), StandardCharsets.UTF_8);
   }

   static final class TooBig extends IllegalStateException {
      TooBig() {
         super("The code exceeds the import size limit.");
      }
   }

   /** Strict, so that a piece of text with a bracket in front isn't taken for routes. */
   static JsonElement json(String text) {
      try (JsonReader reader = new JsonReader(new StringReader(text))) {
         reader.setStrictness(Strictness.STRICT);
         JsonElement e = JsonParser.parseReader(reader);
         if (reader.peek() != JsonToken.END_DOCUMENT) {
            throw new IllegalArgumentException("malformed waypoint payload");
         }
         return e;
      } catch (IOException | JsonParseException e) {
         throw new IllegalArgumentException("malformed waypoint payload", e);
      }
   }

   static List<Found> inChat(String text) {
      if (!text.contains(PREFIX)) {
         return List.of();
      }
      List<Found> out = new ArrayList<>();
      Matcher m = IN_CHAT.matcher(text);
      while (m.find()) {
         String name = "";
         boolean ok;
         try {
            Read read = read(m.group());
            ok = read.points() > 0;
            name = read.routes.size() == 1 ? read.routes.getFirst().name : "";
         } catch (RuntimeException e) {
            ok = false;
         }
         out.add(new Found(m.start(), m.end(), m.group(), ok, name));
      }
      return out;
   }
}
