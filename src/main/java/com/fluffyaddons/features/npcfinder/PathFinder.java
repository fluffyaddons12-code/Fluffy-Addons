package com.fluffyaddons.features.npcfinder;

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A walking route over the blocks the client has loaded (A*), worked out a little each tick so it never stalls a
 * frame. It only reads blocks; the player does the walking. When the target can't be reached (too far to be loaded,
 * or no way round) the route ends at the spot that got closest to it.
 */
final class PathFinder {
   private static final int MAX_NODES = 40_000, DROP = 4;
   private static final byte EMPTY = 0, LOW = 1, FULL = 2, TALL = 3, WATER = 4, LADDER = 5, BLOCKED = 6;

   private record Node(long pos, double f) {
   }

   private final ClientLevel level;
   private final int tx, ty, tz;
   private final long start;
   private final PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> Double.compare(a.f, b.f));
   private final Long2DoubleOpenHashMap cost = new Long2DoubleOpenHashMap();
   private final Long2LongOpenHashMap from = new Long2LongOpenHashMap();
   private final LongOpenHashSet closed = new LongOpenHashSet();
   private final Long2ByteOpenHashMap kinds = new Long2ByteOpenHashMap();
   private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
   private long best;
   private double bestH;
   private final double startH;
   private boolean reached;

   PathFinder(ClientLevel level, BlockPos from, BlockPos target) {
      this.level = level;
      this.tx = target.getX();
      this.ty = target.getY();
      this.tz = target.getZ();
      this.start = from.asLong();
      this.best = this.start;
      this.bestH = this.h(from.getX(), from.getY(), from.getZ());
      this.startH = this.bestH;
      this.cost.defaultReturnValue(Double.MAX_VALUE);
      this.kinds.defaultReturnValue((byte) -1);
      this.cost.put(this.start, 0);
      this.open.add(new Node(this.start, this.bestH));
   }

   private double h(int x, int y, int z) {
      double dx = x - this.tx, dy = y - this.ty, dz = z - this.tz;
      return Math.sqrt(dx * dx + dy * dy + dz * dz);
   }

   private byte kind(int x, int y, int z) {
      long key = BlockPos.asLong(x, y, z);
      byte k = this.kinds.get(key);
      if (k >= 0) return k;
      k = this.read(x, y, z);
      this.kinds.put(key, k);
      return k;
   }

   private byte read(int x, int y, int z) {
      if (!this.level.hasChunk(x >> 4, z >> 4)) return BLOCKED;
      this.at.set(x, y, z);
      BlockState s = this.level.getBlockState(this.at);
      if (s.getFluidState().is(FluidTags.LAVA)) return BLOCKED;
      if (s.getBlock() instanceof DoorBlock || s.getBlock() instanceof FenceGateBlock) return EMPTY;
      if (s.is(BlockTags.CLIMBABLE)) return LADDER;
      VoxelShape shape = s.getCollisionShape(this.level, this.at);
      if (shape.isEmpty()) return s.getFluidState().is(FluidTags.WATER) ? WATER : EMPTY;
      double top = shape.max(net.minecraft.core.Direction.Axis.Y);
      return top <= 0.5 ? LOW : top > 1.0 ? TALL : FULL;
   }

   /** Room for the upper half of the player. */
   private boolean clear(int x, int y, int z) {
      byte k = this.kind(x, y, z);
      return k == EMPTY || k == WATER || k == LADDER;
   }

   /** Room for the lower half: air, water, ladder, or something low enough to stand in (carpet, bottom slab). */
   private boolean feet(int x, int y, int z) {
      return this.clear(x, y, z) || this.kind(x, y, z) == LOW;
   }

   private boolean stands(int x, int y, int z) {
      if (!this.feet(x, y, z) || !this.clear(x, y + 1, z)) return false;
      byte k = this.kind(x, y, z);
      return k == LOW || k == WATER || k == LADDER || this.kind(x, y - 1, z) == FULL;
   }

   /** Searches for at most {@code nanos}; true when finished. */
   boolean step(long nanos) {
      long end = System.nanoTime() + nanos;
      int n = 0;
      while (!this.open.isEmpty() && this.closed.size() < MAX_NODES) {
         if ((++n & 15) == 0 && System.nanoTime() > end) return false;
         long p = this.open.poll().pos;
         if (!this.closed.add(p)) continue;
         int x = BlockPos.getX(p), y = BlockPos.getY(p), z = BlockPos.getZ(p);
         double h = this.h(x, y, z);
         if (h < this.bestH) {
            this.bestH = h;
            this.best = p;
         }
         if (Math.abs(x - this.tx) <= 2 && Math.abs(z - this.tz) <= 2 && Math.abs(y - this.ty) <= 2) {
            this.best = p;
            this.reached = true;
            return true;
         }
         this.expand(p, x, y, z);
      }
      return true;
   }

   private void expand(long p, int x, int y, int z) {
      if (this.kind(x, y, z) == LADDER || this.kind(x, y, z) == WATER) {
         if (this.feet(x, y + 1, z) && this.clear(x, y + 2, z)) this.add(p, x, y + 1, z, 1.4);
         if (this.feet(x, y - 1, z) && this.kind(x, y - 1, z) != LOW) this.add(p, x, y - 1, z, 1.2);
      }
      for (int dx = -1; dx <= 1; dx++) {
         for (int dz = -1; dz <= 1; dz++) {
            if (dx == 0 && dz == 0) continue;
            int nx = x + dx, nz = z + dz;
            double d = dx != 0 && dz != 0 ? 1.414 : 1;
            // No cutting corners.
            if (dx != 0 && dz != 0 && !(this.feet(x + dx, y, z) && this.clear(x + dx, y + 1, z) && this.feet(x, y, z + dz) && this.clear(x, y + 1, z + dz)))
               continue;
            if (this.stands(nx, y, nz)) {
               this.add(p, nx, y, nz, this.kind(nx, y, nz) == WATER ? d * 2 : d);
            } else if (this.stands(nx, y + 1, nz) && this.clear(x, y + 2, z)) {
               this.add(p, nx, y + 1, nz, d + 0.5);
            } else if (this.feet(nx, y, nz) && this.clear(nx, y + 1, nz)) {
               for (int down = 1; down <= DROP; down++) {
                  if (this.stands(nx, y - down, nz)) {
                     this.add(p, nx, y - down, nz, d + down * 0.5);
                     break;
                  }
                  if (!this.feet(nx, y - down, nz)) break;
               }
            }
         }
      }
   }

   private void add(long parent, int x, int y, int z, double step) {
      long p = BlockPos.asLong(x, y, z);
      if (this.closed.contains(p)) return;
      double g = this.cost.get(parent) + step;
      if (g >= this.cost.get(p)) return;
      this.cost.put(p, g);
      this.from.put(p, parent);
      this.open.add(new Node(p, g + this.h(x, y, z) * 1.3));
   }

   boolean reached() {
      return this.reached;
   }

   /** The corners of the route from the start; empty when no block got meaningfully closer. */
   List<Vec3> route() {
      if (!this.reached && this.bestH > this.startH - 4) return List.of();
      List<Vec3> all = new ArrayList<>();
      long p = this.best;
      while (true) {
         all.add(new Vec3(BlockPos.getX(p) + 0.5, BlockPos.getY(p) + 0.3, BlockPos.getZ(p) + 0.5));
         if (p == this.start) break;
         p = this.from.get(p);
      }
      Collections.reverse(all);
      List<Vec3> out = new ArrayList<>();
      for (int i = 0; i < all.size(); i++) {
         // Drop the middle points of straight runs.
         if (i > 0 && i < all.size() - 1 && all.get(i).subtract(all.get(i - 1)).equals(all.get(i + 1).subtract(all.get(i)))) continue;
         out.add(all.get(i));
      }
      return out;
   }
}
