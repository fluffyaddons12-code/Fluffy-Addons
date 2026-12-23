package com.fluffyaddons.features.dungeons.rooms;

import static com.fluffyaddons.features.dungeons.rooms.Floorplan.CELLS;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads Hypixel's map in the hotbar: the checkmarks, the doors, and the rooms that aren't loaded. How the map is laid
 * out (room sizes, offsets, colours, where a door shows) follows Odin's map scanner (BSD 3-Clause).
 */
public final class HotbarMap {
   private static final int SIZE = 128;
   private static final int GAP = 4;
   private static final int ENTRANCE = 30;
   /** Per floor, entrance to 7: where the first room starts on the map, and how many cells the floor has. */
   private static final int[][] FLOORS = {{22, 22, 4, 4}, {22, 11, 4, 5}, {11, 11, 5, 5}, {11, 11, 5, 5}, {5, 16, 6, 5}, {5, 5, 6, 6}};

   private static int left = -1;
   private static int top = -1;
   private static int room = 16;
   private static int columns = CELLS;
   private static int rows = CELLS;
   /** The entrance was found on the map, so the numbers above are read, not looked up. */
   private static boolean measured;

   private HotbarMap() {
   }

   static void clear() {
      left = -1;
      top = -1;
      room = 16;
      columns = CELLS;
      rows = CELLS;
      measured = false;
   }

   /** Cells across, for this floor. */
   public static int columns() {
      return columns;
   }

   public static int rows() {
      return rows;
   }

   static boolean placed() {
      return left >= 0;
   }

   /** Until the map can be measured, the floor's usual layout. */
   static void assume(int floor) {
      if (placed() || floor < 0) {
         return;
      }
      int[] layout = FLOORS[Math.min(floor, FLOORS.length - 1)];
      left = layout[0];
      top = layout[1];
      columns = layout[2];
      rows = layout[3];
      room = floor <= 3 ? 18 : 16;
   }

   /** A player marker's position (-128 to 127) in map units. */
   static float unitsX(int marker) {
      return units(marker, left);
   }

   static float unitsZ(int marker) {
      return units(marker, top);
   }

   private static float units(int marker, int start) {
      return ((marker + 128) / 2.0F - start - room / 2.0F) * 20 / (room + GAP) + 8;
   }

   static void read(byte[] pixels, int floor) {
      if (pixels.length != SIZE * SIZE || pixels[0] != 0) {
         return; // some other map
      }
      if (!measured) {
         measure(pixels, floor);
      }
      if (placed()) {
         readDoors(pixels);
         readRooms(pixels);
         settleInsides();
      }
   }

   /** The entrance is the first green square, 16 or 18 wide; the other rooms line up with it. */
   private static void measure(byte[] pixels, int floor) {
      for (int z = 0; z < SIZE; z++) {
         int run = 0;
         for (int x = 0; x <= SIZE; x++) {
            if (x < SIZE && pixels[z * SIZE + x] == ENTRANCE) {
               run++;
               continue;
            }
            if (run == 16 || run == 18) {
               room = run;
               left = offset(x - run);
               top = offset(z);
               if (floor >= 0 && floor <= 3) {
                  columns = FLOORS[floor][2];
                  rows = FLOORS[floor][3];
               } else {
                  columns = left == 5 ? 6 : 5;
                  rows = top == 5 ? 6 : 5;
               }
               measured = true;
               return;
            }
            run = 0;
         }
      }
   }

   private static int offset(int entrance) {
      int start = entrance % (room + GAP);
      return start == 0 ? 22 : start;
   }

   private static int pixel(byte[] pixels, int x, int z) {
      return x < SIZE && z < SIZE ? pixels[z * SIZE + x] & 0xFF : 0;
   }

   private static int cellX(int x) {
      return left + x * (room + GAP);
   }

   private static int cellZ(int z) {
      return top + z * (room + GAP);
   }

   /** A door is a mark in the middle of the gap with nothing beside it; a large room fills the gap to its edge. */
   private static void readDoors(byte[] pixels) {
      int half = room / 2;
      int gap = room + GAP / 2;
      for (int z = 0; z < rows; z++) {
         for (int x = 0; x < columns; x++) {
            int px = cellX(x);
            int pz = cellZ(z);
            if (x + 1 < columns && pixel(pixels, px + gap, pz + half - 4) == 0) {
               readDoor(x * 2 + 1, z * 2, pixel(pixels, px + gap, pz + half));
            }
            if (z + 1 < rows && pixel(pixels, px + half - 4, pz + gap) == 0) {
               readDoor(x * 2, z * 2 + 1, pixel(pixels, px + half, pz + gap));
            }
         }
      }
   }

   private static void readDoor(int gridX, int gridZ, int colour) {
      if (colour == 0) {
         return;
      }
      Door door = Floorplan.door(gridX, gridZ);
      if (door == null) {
         door = Floorplan.addDoor(gridX, gridZ, Door.Type.NORMAL);
         WorldScan.settle(gridX, gridZ);
      }
      door.readMap(colour);
   }

   private static void readRooms(byte[] pixels) {
      RoomType[] types = new RoomType[CELLS * CELLS];
      // The first cell of the room each cell is in. Cells of one room have the same colour, with the gap filled in.
      int[] first = new int[CELLS * CELLS];
      for (int z = 0; z < rows; z++) {
         for (int x = 0; x < columns; x++) {
            int cell = z * CELLS + x;
            first[cell] = cell;
            types[cell] = RoomType.ofMapColour(pixel(pixels, cellX(x), cellZ(z)));
            if (types[cell] == null) {
               continue;
            }
            if (x > 0 && types[cell - 1] == types[cell] && pixel(pixels, cellX(x) - GAP / 2, cellZ(z)) != 0) {
               connect(first, cell, cell - 1);
            }
            if (z > 0 && types[cell - CELLS] == types[cell] && pixel(pixels, cellX(x), cellZ(z) - GAP / 2) != 0) {
               connect(first, cell, cell - CELLS);
            }
         }
      }
      List<Integer> cells = new ArrayList<>(4);
      for (int start = 0; start < first.length; start++) {
         if (types[start] == null || first[start] != start) {
            continue;
         }
         cells.clear();
         for (int cell = start; cell < first.length; cell++) {
            if (types[cell] != null && first[cell] == start) {
               cells.add(cell);
            }
         }
         readState(pixels, Floorplan.fromMap(cells, types[start]), cells, types[start]);
      }
   }

   private static void connect(int[] first, int a, int b) {
      int low = Math.min(first[a], first[b]);
      int high = Math.max(first[a], first[b]);
      for (int i = 0; i < first.length; i++) {
         if (first[i] == high) {
            first[i] = low;
         }
      }
   }

   /** Only one cell of a large room has the checkmark: the one with the most telling colour counts. */
   private static void readState(byte[] pixels, Room target, List<Integer> cells, RoomType type) {
      int half = room / 2;
      int best = Integer.MAX_VALUE;
      int middle = 0;
      int corner = 0;
      for (int cell : cells) {
         int px = cellX(cell % CELLS);
         int pz = cellZ(cell / CELLS);
         int colour = pixel(pixels, px + half, pz + half);
         int rank = colour == ENTRANCE && type != RoomType.ENTRANCE ? 0 : colour == 18 && type == RoomType.PUZZLE ? 1 : colour == 34 ? 2 : 3;
         if (rank < best) {
            best = rank;
            middle = colour;
            corner = pixel(pixels, px, pz);
         }
      }
      target.readMap(middle, corner);
   }

   /** There is nothing to look for in the world between two cells of the same room. */
   private static void settleInsides() {
      for (int z = 0; z < CELLS; z++) {
         for (int x = 0; x < CELLS; x++) {
            Room here = Floorplan.cell(x, z);
            if (here != null && here == Floorplan.cell(x + 1, z)) {
               WorldScan.settle(x * 2 + 1, z * 2);
            }
            if (here != null && here == Floorplan.cell(x, z + 1)) {
               WorldScan.settle(x * 2, z * 2 + 1);
            }
         }
      }
   }
}
