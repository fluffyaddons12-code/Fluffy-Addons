package com.fluffyaddons.features.dungeons.rooms;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The current dungeon: 6 x 6 cells of 32 blocks. Between the middles of the cells lies a grid of 11 x 11 steps of 16
 * blocks: even steps are cells, a step between two cells is a doorway, the inside of a large room, or a wall.
 */
public final class Floorplan {
   /** World x and z of the middle of the first cell. */
   public static final int START = -185;
   public static final int CELLS = 6;
   public static final int GRID = 11;

   private static final Room[] CELL = new Room[CELLS * CELLS];
   private static final Door[] DOOR = new Door[GRID * GRID];
   private static final List<Room> ROOMS = new ArrayList<>();
   private static final List<Door> DOORS = new ArrayList<>();
   private static final Map<String, Room> BY_NAME = new HashMap<>();
   static Room current;
   static Room mimic;

   private Floorplan() {
   }

   /** The recognised room the player is in, or null. */
   public static Room currentRoom() {
      return current;
   }

   public static List<Room> rooms() {
      return ROOMS;
   }

   public static List<Door> doors() {
      return DOORS;
   }

   /** The room with this cell, or null, also when it is outside the dungeon. */
   public static Room cell(int x, int z) {
      return x < 0 || z < 0 || x >= CELLS || z >= CELLS ? null : CELL[z * CELLS + x];
   }

   public static Room at(double worldX, double worldZ) {
      return cell((int)Math.floor((worldX - START + 16) / 32), (int)Math.floor((worldZ - START + 16) / 32));
   }

   /** The doorway at a grid step, or null. */
   public static Door door(int gridX, int gridZ) {
      return DOOR[gridZ * GRID + gridX];
   }

   /** The rooms you can get to from a room, itself included, without going through another one. Null in, none out. */
   public static Set<Room> connected(Room from, Room without) {
      Set<Room> found = new HashSet<>();
      if (from == null || from == without) {
         return found;
      }
      found.add(from);
      for (boolean more = true; more;) {
         more = false;
         for (Door door : DOORS) {
            Room a = cell(door.gridX / 2, door.gridZ / 2);
            Room b = cell((door.gridX + 1) / 2, (door.gridZ + 1) / 2);
            if (a != null && b != null && a != without && b != without && found.contains(a) != found.contains(b)) {
               found.add(a);
               found.add(b);
               more = true;
            }
         }
      }
      return found;
   }

   public static Room mimicRoom() {
      return mimic;
   }

   static void clear() {
      Arrays.fill(CELL, null);
      Arrays.fill(DOOR, null);
      ROOMS.clear();
      DOORS.clear();
      BY_NAME.clear();
      current = null;
      mimic = null;
   }

   static Door addDoor(int gridX, int gridZ, Door.Type type) {
      Door door = new Door(gridX, gridZ, type);
      DOOR[gridZ * GRID + gridX] = door;
      DOORS.add(door);
      return door;
   }

   /** The world shows which room this cell belongs to. */
   static void recognise(int cell, RoomInfo info) {
      Room seen = CELL[cell];
      Room room = BY_NAME.get(info.name());
      if (room == null) {
         room = seen != null && !seen.identified() ? seen : create(info);
         BY_NAME.put(info.name(), room);
      }
      if (!room.identified()) {
         room.info = info;
      }
      join(room, seen);
      take(room, cell);
   }

   /** The hotbar map shows that these cells are one room. */
   static Room fromMap(List<Integer> cells, RoomType type) {
      Room room = null;
      for (int cell : cells) {
         Room seen = CELL[cell];
         if (seen != null && (room == null || !room.identified() && seen.identified())) {
            room = seen;
         }
      }
      if (room == null) {
         room = create(RoomInfo.unknown(type));
      } else if (!room.identified() && room.info.type() != type) {
         room.info = RoomInfo.unknown(type);
      }
      for (int cell : cells) {
         join(room, CELL[cell]);
         take(room, cell);
      }
      return room;
   }

   private static Room create(RoomInfo info) {
      Room room = new Room(info);
      ROOMS.add(room);
      return room;
   }

   private static void take(Room room, int cell) {
      room.add(cell);
      CELL[cell] = room;
   }

   private static void join(Room room, Room other) {
      if (other == null || other == room) {
         return;
      }
      room.absorb(other);
      for (int cell : other.cells) {
         CELL[cell] = room;
      }
      BY_NAME.replaceAll((name, r) -> r == other ? room : r);
      ROOMS.remove(other);
      current = current == other ? room : current;
      mimic = mimic == other ? room : mimic;
   }
}
