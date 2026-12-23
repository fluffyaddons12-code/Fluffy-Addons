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
      try (OutputStream out = new DeflaterOutputStream(bytes, best)) {
         out.write(root.toString().getBytes(StandardCharsets.UTF_8));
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

   // ----- reading -----

   static Read read(String code) {
      JsonObject root = json(unpack(code.substring(PREFIX.length()))).getAsJsonObject();
      List<Route> routes = new ArrayList<>();
      for (JsonElement e : root.getAsJsonArray("r")) {
         JsonObject o = e.getAsJsonObject();
         o.remove("id");
         if (o.get("waypoints") instanceof JsonArray points) {
            for (JsonElement p : points) {
               if (!p.getAsJsonObject().has("color")) {
                  p.getAsJsonObject().addProperty("color", Point.GREEN);
               }
            }
         }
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

   private static String unpack(String body) {
      try (InputStream in = new InflaterInputStream(new ByteArrayInputStream(Base64.getUrlDecoder().decode(body)), new java.util.zip.Inflater(true))) {
         return text(in);
      } catch (IOException | IllegalArgumentException e) {
         throw new IllegalArgumentException("Import code is not readable. If this was copied from Discord, ensure it was inside of a ```code``` block.", e);
      }
   }

   /** Reads it all, but not more than a share can sensibly be. */
   static String text(InputStream in) throws IOException {
      byte[] bytes = in.readNBytes(MOST_CHARS + 1);
      if (bytes.length > MOST_CHARS) {
         throw new TooBig();
      }
      return new String(bytes, StandardCharsets.UTF_8);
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
