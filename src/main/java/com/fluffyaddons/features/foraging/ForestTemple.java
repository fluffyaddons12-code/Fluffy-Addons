package com.fluffyaddons.features.foraging;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/**
 * Forest Temple Solver: how often to click each tile of the terracotta puzzle in Galatea's Forest Temple. Tile positions
 * and how the wall maps to the floor are from Skyblocker (LGPL-3.0).
 */
public final class ForestTemple extends Feature {
   public static final ForestTemple INSTANCE = new ForestTemple();
   private int tick;
   private List<Object[]> labels = List.of();

   private ForestTemple() {
      super("foresttemple", "Forest Temple Solver", "Shows how many clicks each tile needs in Galatea's Forest Temple", Category.FORAGING, false);
   }

   @Override
   public String icon() {
      return "▦";
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (++this.tick % 4 != 0) return;
         this.labels = mc.level != null && this.isEnabled() && Skyblock.area().contains("Forest Temple") && Forest.galatea() ? solve(mc) : List.of();
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         for (Object[] l : this.labels) WorldBoxes.text(ctx, (Vec3)l[0], (String)l[1], 1.6F, true);
      });
   }

   private static Direction facing(Minecraft mc, BlockPos pos) {
      BlockState s = mc.level.getBlockState(pos);
      return s.is(Blocks.GLAZED_TERRACOTTA.orange()) ? s.getValue(BlockStateProperties.HORIZONTAL_FACING) : null;
   }

   /** The wall shows the answer in two rows of eight; the floor has the same tiles in the same order. */
   private static List<Object[]> solve(Minecraft mc) {
      List<Object[]> out = new ArrayList<>();
      int i = 0;
      for (int x = -633; x >= -640; x--) {
         for (int y = 66; y >= 65; y--) {
            Direction wall = facing(mc, new BlockPos(x, y, 85));
            if (wall == null) continue;
            Direction want = switch (wall) {
               case NORTH -> Direction.WEST;
               case EAST -> Direction.SOUTH;
               case SOUTH -> Direction.EAST;
               default -> Direction.NORTH;
            };
            BlockPos tile = new BlockPos(-633 - i / 2, 59, i % 2 == 0 ? 76 : 75);
            i++;
            Direction now = facing(mc, tile);
            if (now == null) continue;
            int turns = 0;
            for (Direction d = now; d != want && turns < 4; d = d.getClockWise()) turns++;
            if (turns == 0) continue;
            // Three turns one way is one turn the other way (right click against left click).
            out.add(new Object[]{Vec3.atCenterOf(tile).add(0.0, 1.0, 0.0), turns == 3 ? "§b-1" : "§a" + turns});
         }
      }
      return out;
   }
}
