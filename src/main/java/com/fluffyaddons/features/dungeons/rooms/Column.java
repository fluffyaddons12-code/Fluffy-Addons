package com.fluffyaddons.features.dungeons.rooms;

import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * One column of blocks in the dungeon. Its hash is the one Odin's room list is keyed by: the hash code of the text you
 * get by writing out the column's blocks from y 140 down to 12 with "0" for empty space above the room, without the
 * blocks that differ between copies of a room. The number is worked out directly, the text is never built.
 */
final class Column {
   private static final int TOP = 140;
   private static final int BOTTOM = 12;
   /** Per block: the hash code of its text, and 31 to the power of that text's length. */
   private static final Map<Block, int[]> TEXTS = new IdentityHashMap<>();
   private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();

   private final LevelChunk chunk;
   private final int x;
   private final int z;

   Column(LevelChunk chunk, int x, int z) {
      this.chunk = chunk;
      this.x = x;
      this.z = z;
   }

   BlockState at(int y) {
      return this.chunk.getBlockState(POS.set(this.x, y, this.z));
   }

   /** The highest block (a gold block on top doesn't count), or 0 for an empty column. */
   int height() {
      for (int y = 160; y >= BOTTOM; y--) {
         BlockState state = this.at(y);
         if (!state.isAir()) {
            return state.is(Blocks.GOLD_BLOCK) ? y - 1 : y;
         }
      }
      return 0;
   }

   /** The room this column is the middle of, or null. The list has hashes from the measured height and from y 140. */
   RoomInfo room(int height) {
      RoomInfo room = RoomInfo.byHash(this.hash(Math.clamp(height, BOTTOM - 1, TOP), false));
      return room != null ? room : RoomInfo.byHash(this.hash(TOP, true));
   }

   private int hash(int top, boolean skipEmpty) {
      int hash = zeros(0, TOP - top);
      int bedrock = 0;
      for (int y = top; y >= BOTTOM; y--) {
         BlockState state = this.at(y);
         Block block = state.getBlock();
         if (skipEmpty) {
            if (state.isAir() || block == Blocks.GOLD_BLOCK) {
               hash = zeros(hash, 1);
               continue;
            }
            skipEmpty = false;
         }
         if (block == Blocks.AIR && bedrock > 1 && y < 69) {
            return zeros(hash, y - BOTTOM + 1); // under the floor
         }
         bedrock = block == Blocks.BEDROCK ? bedrock + 1 : 0;
         if (block != Blocks.OAK_PLANKS && block != Blocks.CHEST && block != Blocks.TRAPPED_CHEST) {
            int[] text = TEXTS.computeIfAbsent(block, Column::text);
            hash = hash * text[1] + text[0];
         }
      }
      return hash;
   }

   private static int zeros(int hash, int count) {
      for (int i = 0; i < count; i++) {
         hash = hash * 31 + '0';
      }
      return hash;
   }

   private static int[] text(Block block) {
      String text = block.toString();
      int power = 1;
      for (int i = 0; i < text.length(); i++) {
         power *= 31;
      }
      return new int[]{text.hashCode(), power};
   }
}
