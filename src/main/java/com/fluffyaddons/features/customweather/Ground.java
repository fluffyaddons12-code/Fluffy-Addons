package com.fluffyaddons.features.customweather;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The open top of one chunk: for each column the first height with sky above it, and the surface there that snow or
 * water can lie on. Built a chunk at a time and kept, so drawing never reads blocks. Anything below a roof is never
 * the top of its column, so it gets no snow, puddles or rain.
 */
final class Ground {
   final int cx, cz;
   /** First free height of the column (the top of the highest block that stops movement). */
   final int[] height = new int[256];
   /** Where snow or water lies, or NaN when this column's top can't hold any. */
   final float[] top = new float[256];
   final int[] light = new int[256];
   long builtAt;
   /** Snow layers lying on each column (0 to 8, an eighth of a block each), worked out again when the stamp changes. */
   final byte[] snow = new byte[256];
   long stamp = -1;
   /** Puddle shape at the chunk's half-block corners, filled in as puddles are drawn. */
   float[] puddle;

   Ground(int cx, int cz) {
      this.cx = cx;
      this.cz = cz;
   }

   static boolean loaded(ClientLevel level, int cx, int cz) {
      return level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false) != null;
   }

   void build(ClientLevel level, long now) {
      BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
      for (int i = 0; i < 256; i++) {
         int x = (this.cx << 4) + (i & 15);
         int z = (this.cz << 4) + (i >> 4);
         int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
         this.height[i] = h;
         this.top[i] = Float.NaN;
         p.set(x, h - 1, z);
         BlockState state = level.getBlockState(p);
         if (!state.getFluidState().isEmpty()) continue;
         VoxelShape shape = state.getCollisionShape(level, p);
         if (shape.isEmpty()) continue;
         // Only surfaces that cover the whole block: full blocks, slabs, snow layers and the like.
         if (shape.min(net.minecraft.core.Direction.Axis.X) > 0.01 || shape.max(net.minecraft.core.Direction.Axis.X) < 0.99
            || shape.min(net.minecraft.core.Direction.Axis.Z) > 0.01 || shape.max(net.minecraft.core.Direction.Axis.Z) < 0.99) continue;
         double max = shape.max(net.minecraft.core.Direction.Axis.Y);
         if (max > 1.001 || max >= 0.999 && !net.minecraft.world.level.block.Block.isFaceFull(shape, net.minecraft.core.Direction.UP)) continue;
         this.top[i] = (float) (h - 1 + max);
         if (max < 0.999) p.set(x, h - 1, z);
         else p.set(x, h, z);
         this.light[i] = LightCoordsUtil.getLightCoords(level, p);
      }
      this.builtAt = now;
      this.stamp = -1;
   }
}
