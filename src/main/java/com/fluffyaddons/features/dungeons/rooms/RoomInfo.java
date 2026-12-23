package com.fluffyaddons.features.dungeons.rooms;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.LoggerFactory;

/**
 * What is known about a room. A room is recognised by the hash of its middle column of blocks ({@link Column}); the
 * list of hashes, names and secrets is Odin's (BSD 3-Clause, see LICENSE-Odin-BSD-3.txt).
 */
public record RoomInfo(String name, RoomType type, boolean known, int secrets, int trappedChests) {
   private static final Map<Integer, RoomInfo> BY_HASH = new HashMap<>(512);

   /** A room that is only seen on the hotbar map so far. */
   static RoomInfo unknown(RoomType type) {
      return new RoomInfo("Unknown", type, false, 0, 0);
   }

   static RoomInfo byHash(int hash) {
      return BY_HASH.get(hash);
   }

   /** The names of all rooms (once each, no matter how many looks a room has). */
   public static java.util.Set<String> names() {
      if (BY_HASH.isEmpty()) {
         load();
      }
      java.util.Set<String> names = new java.util.TreeSet<>();
      BY_HASH.values().forEach(room -> names.add(room.name()));
      return names;
   }

   static void load() {
      try (InputStreamReader in = new InputStreamReader(
         RoomInfo.class.getResourceAsStream("/assets/fluffyaddons/dungeon_rooms.json"), StandardCharsets.UTF_8)) {
         for (JsonElement entry : JsonParser.parseReader(in).getAsJsonArray()) {
            JsonObject room = entry.getAsJsonObject();
            RoomInfo info = new RoomInfo(room.get("name").getAsString(), RoomType.valueOf(room.get("type").getAsString()), true,
               number(room, "maxSecrets"), number(room, "trappedChests"));
            for (JsonElement hash : room.getAsJsonArray("cores")) {
               BY_HASH.put(hash.getAsInt(), info);
            }
         }
      } catch (Exception e) {
         LoggerFactory.getLogger("fluffyaddons").warn("[Fluffy-Addons] The dungeon room list failed to load", e);
      }
   }

   private static int number(JsonObject room, String key) {
      return room.has(key) ? room.get(key).getAsInt() : 0;
   }
}
