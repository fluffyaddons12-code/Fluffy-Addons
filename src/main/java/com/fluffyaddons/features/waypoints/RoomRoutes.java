package com.fluffyaddons.features.waypoints;

import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.features.dungeons.map.DungeonScan;
import com.fluffyaddons.features.dungeons.rooms.RoomInfo;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;

/**
 * Routes of dungeon rooms. They are saved as if the room stood in its first direction with its corner at 0, and placed
 * into the room you are in; that copy is what you see and walk.
 */
final class RoomRoutes {
   private static Map<String, String> rooms;

   /** The room you are in: which one, which way round, and where its corner is. */
   record Room(String id, int rotation, BlockPos corner) {
      private static int mirror(int fine) {
         int in = Math.floorMod(fine, 16);
         // (The middle of a block stays the middle.)
         return -(fine - in) + (in == 7 || in == 8 ? in : 15 - in);
      }

      /** From the saved place to the world. */
      void place(Point p) {
         int x = p.fineX;
         int z = p.fineZ;
         int cx = this.corner.getX() * 16;
         int cz = this.corner.getZ() * 16;
         switch (this.rotation) {
            case 90 -> p.fine(cx + mirror(z), p.fineY, cz + x);
            case 180 -> p.fine(cx + mirror(x), p.fineY, cz + mirror(z));
            case 270 -> p.fine(cx + z, p.fineY, cz + mirror(x));
            default -> p.fine(cx + x, p.fineY, cz + z);
         }
      }

      /** From the world to the saved place. */
      void unplace(Point p) {
         int x = p.fineX - this.corner.getX() * 16;
         int z = p.fineZ - this.corner.getZ() * 16;
         switch (this.rotation) {
            case 90 -> p.fine(z, p.fineY, mirror(x));
            case 180 -> p.fine(mirror(x), p.fineY, mirror(z));
            case 270 -> p.fine(mirror(z), p.fineY, x);
            default -> p.fine(x, p.fineY, z);
         }
      }
   }

   private RoomRoutes() {
   }

   private static Map<String, String> rooms() {
      if (rooms == null) {
         Map<String, String> all = new TreeMap<>();
         RoomInfo.names().forEach(name -> all.put(slug(name), name));
         rooms = all;
      }
      return rooms;
   }

   static String slug(String name) {
      return name.toLowerCase(Locale.ROOT).replace("'", "").replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
   }

   static Collection<String> all() {
      return rooms().keySet();
   }

   static boolean isRoom(String zone) {
      return rooms().containsKey(zone);
   }

   static String name(String zone) {
      return rooms().get(zone);
   }

   /** The room you are in, once it is recognised and its direction is known. */
   static Room here() {
      if (!Dungeon.inClear() || DungeonScan.currentRoom == null) {
         return null;
      }
      DungeonScan.Unique room = DungeonScan.currentRoom;
      if (room.rotation == null || room.clay == null) {
         return null;
      }
      String id = slug(room.name);
      return id.equals("entrance") || !isRoom(id) ? null : new Room(id, room.rotation, room.clay);
   }

   /** The room's id without waiting for its direction (then routes can't be placed, but the menu knows where you are). */
   static String hereId() {
      if (!Dungeon.inClear() || DungeonScan.currentRoom == null) {
         return null;
      }
      String id = slug(DungeonScan.currentRoom.name);
      return id.equals("entrance") || !isRoom(id) ? null : id;
   }

   static Route placed(Route saved, Room room, int stepsShown) {
      Route r = saved.copy();
      r.source = saved;
      r.colors(Route.Colors.MANUAL);
      for (int i = 0; i < r.size(); i++) {
         Point p = r.get(i);
         p.color = p.picked = saved.get(i).color;
         room.place(p);
      }
      r.dungeon = true;
      r.changed();
      r.walk.stepsShown = stepsShown;
      r.walk.restart();
      return r;
   }
}
