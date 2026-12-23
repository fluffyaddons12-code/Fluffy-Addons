package com.fluffyaddons.features.dungeons.rooms;

import static com.fluffyaddons.features.dungeons.rooms.Floorplan.GRID;
import static com.fluffyaddons.features.dungeons.rooms.Floorplan.START;

import java.util.Arrays;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Reads rooms and doors from the loaded chunks. Every grid step is the middle of its own chunk, so a chunk is read when
 * it arrives; whatever that missed is picked up a few steps per tick. A step is never read again once it is settled.
 */
final class WorldScan {
   private static final int PER_TICK = 8;
   private static final int EMPTY_TRIES = 15;
   private static final long RETRY_MS = 1000L;
   private static final int FIRST_CHUNK = START >> 4;
   private static final boolean[] SETTLED = new boolean[GRID * GRID];
   private static final long[] NOT_BEFORE = new long[GRID * GRID];
   private static final int[] TRIES = new int[GRID * GRID];
   private static int next;

   private WorldScan() {
   }

   static void clear() {
      Arrays.fill(SETTLED, false);
      Arrays.fill(NOT_BEFORE, 0L);
      Arrays.fill(TRIES, 0);
      next = 0;
      for (int i = 0; i < SETTLED.length; i++) {
         SETTLED[i] = i / GRID % 2 == 1 && i % GRID % 2 == 1; // where four cells meet there is never a door
      }
   }

   /** Nothing left to find at this step. */
   static void settle(int gridX, int gridZ) {
      SETTLED[gridZ * GRID + gridX] = true;
   }

   static void chunkArrived(LevelChunk chunk) {
      int x = chunk.getPos().x() - FIRST_CHUNK;
      int z = chunk.getPos().z() - FIRST_CHUNK;
      if (x < 0 || z < 0 || x >= GRID || z >= GRID) {
         return;
      }
      int step = z * GRID + x;
      TRIES[step] = 0;
      NOT_BEFORE[step] = 0L;
      if (!SETTLED[step]) {
         read(step, chunk);
      }
   }

   static void tick(ClientLevel level) {
      long now = System.currentTimeMillis();
      int left = PER_TICK;
      for (int i = 0; i < SETTLED.length && left > 0; i++) {
         int step = next;
         next = (next + 1) % SETTLED.length;
         if (SETTLED[step] || now < NOT_BEFORE[step]) {
            continue;
         }
         LevelChunk chunk = level.getChunkSource().getChunk(FIRST_CHUNK + step % GRID, FIRST_CHUNK + step / GRID, false);
         if (chunk != null) {
            read(step, chunk);
            left--;
         }
      }
   }

   private static void read(int step, LevelChunk chunk) {
      int gridX = step % GRID;
      int gridZ = step / GRID;
      Column column = new Column(chunk, START + gridX * 16, START + gridZ * 16);
      int height = column.height();
      if (height <= 0) {
         // A chunk can arrive before its blocks do.
         NOT_BEFORE[step] = ++TRIES[step] < EMPTY_TRIES ? System.currentTimeMillis() + RETRY_MS : Long.MAX_VALUE;
      } else if (gridX % 2 == 0 && gridZ % 2 == 0) {
         RoomInfo info = column.room(height);
         if (info != null) {
            Floorplan.recognise(gridZ / 2 * Floorplan.CELLS + gridX / 2, info);
            SETTLED[step] = true;
         } else {
            NOT_BEFORE[step] = System.currentTimeMillis() + RETRY_MS;
         }
      } else {
         SETTLED[step] = readBetween(gridX, gridZ, height, column);
      }
   }

   /** Between two cells: doorways have fixed heights, anything else joins the cells of a large room. */
   private static boolean readBetween(int gridX, int gridZ, int height, Column column) {
      if (height == 73 || height == 74 || height == 81 || height == 82) {
         Floorplan.addDoor(gridX, gridZ, doorType(column.at(69).getBlock()));
         return true;
      }
      Room before = Floorplan.cell(gridX / 2, gridZ / 2);
      if (before == null) {
         return false;
      }
      if (before.info.type() == RoomType.ENTRANCE) {
         Floorplan.addDoor(gridX, gridZ, Door.Type.NORMAL);
      }
      return true;
   }

   private static Door.Type doorType(Block block) {
      if (block == Blocks.COAL_BLOCK) {
         return Door.Type.WITHER;
      }
      if (block == Blocks.DYED_TERRACOTTA.red()) {
         return Door.Type.BLOOD;
      }
      return block == Blocks.INFESTED_CHISELED_STONE_BRICKS ? Door.Type.ENTRANCE : Door.Type.NORMAL;
   }
}
