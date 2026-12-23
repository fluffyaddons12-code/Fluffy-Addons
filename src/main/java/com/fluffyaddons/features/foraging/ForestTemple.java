package com.fluffyaddons.features.foraging;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/**
 * Forest Temple Solver: how often to click each tile of the terracotta puzzle in Galatea's Forest Temple.
 */
public final class ForestTemple extends Feature {
   public static final ForestTemple INSTANCE = new ForestTemple();
   /** The first tile's column, and where the wall and the floor in front of it are. */
   private static final int EDGE = -633;
   private static final int WALL_Y = 66;
   private static final int WALL_Z = 85;
   private static final int FLOOR_Y = 59;
   private static final int FLOOR_Z = 76;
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
      Guard.endTick(mc -> {
         if (++this.tick % 4 != 0) return;
         this.labels = mc.level != null && this.isEnabled() && Skyblock.area().contains("Forest Temple") && Forest.galatea() ? solve(mc) : List.of();
      });
      Guard.collectSubmits(ctx -> {
         for (Object[] l : this.labels) WorldBoxes.text(ctx, (Vec3)l[0], (String)l[1], 1.6F, true);
      });
   }

   /** Which way an orange glazed tile looks as a number of quarter turns, or -1 if there is no such tile. */
   private static int turned(Minecraft mc, int x, int y, int z) {
      BlockState s = mc.level.getBlockState(new BlockPos(x, y, z));
      return s.is(Blocks.GLAZED_TERRACOTTA.orange()) ? s.getValue(BlockStateProperties.HORIZONTAL_FACING).get2DDataValue() : -1;
   }

   /** The wall shows the answer, eight tiles wide and two high; the floor tile in front of each one has to be its mirror image. */
   private static List<Object[]> solve(Minecraft mc) {
      List<Object[]> out = new ArrayList<>();
      for (int row = 0; row < 2; row++) {
         for (int col = 0; col < 8; col++) {
            int x = EDGE - col;
            int wall = turned(mc, x, WALL_Y - row, WALL_Z);
            int now = turned(mc, x, FLOOR_Y, FLOOR_Z - row);
            if (wall < 0 || now < 0) continue;
            int clicks = 3 - wall - now & 3;
            // Three turns one way is one turn the other way (right click against left click).
            if (clicks != 0) out.add(new Object[]{new Vec3(x + 0.5, FLOOR_Y + 1.5, FLOOR_Z - row + 0.5), clicks == 3 ? "§b-1" : "§a" + clicks});
         }
      }
      return out;
   }
}
