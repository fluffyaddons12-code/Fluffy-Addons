package com.fluffyaddons.features.dojo;

import com.fluffyaddons.core.render.WorldBoxes;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The two tests where wool lights up lime: Mastery (shoot it) and Swiftness (stand on it). */
final class WoolTest {
   private WoolTest() {
   }

   private static void mark(LevelRenderContext ctx, BlockPos wool, Vec3 from, Vec3 to, int colour) {
      WorldBoxes.outline(ctx, new AABB(wool), colour, 2.0F, true);
      WorldBoxes.line(ctx, from, to, colour, 2.0F, true);
   }

   /** Mastery: wool goes from lime over yellow and orange to red. The later it's hit, the more points. */
   static final class Mastery extends DojoTest {
      private static final long LIFE = 6500L;
      private static final int FULL_DRAW = 20;
      /** The next to go is red. */
      private static final int[] COLOURS = {RED, ORANGE, YELLOW, GREEN};
      /** Wool that can be hit, and when it's gone. */
      private final Map<BlockPos, Long> wool = new LinkedHashMap<>();
      /** What the bow is being drawn for. Null while it isn't. */
      private BlockPos aim;

      @Override
      void onBlock(BlockPos pos, BlockState now) {
         if (now.is(Blocks.WOOL.lime())) {
            if (this.mc.player.blockPosition().distSqr(pos) <= 20 * 20) this.wool.put(pos, System.currentTimeMillis() + LIFE);
         } else if (!(now.is(Blocks.WOOL.yellow()) || now.is(Blocks.WOOL.orange()) || now.is(Blocks.WOOL.red()))) {
            this.wool.remove(pos);
         }
      }

      @Override
      void tick(LocalPlayer me) {
         long now = System.currentTimeMillis();
         this.wool.values().removeIf(gone -> gone < now);
         if (this.config.masteryAuto && this.mc.gui.screen() == null && this.inArena()) this.shoot(me, now);
      }

      private void shoot(LocalPlayer me, long now) {
         if (me.isShiftKeyDown()) {
            this.letGo();
            return;
         }
         if (this.aim == null) {
            if (this.wool.isEmpty() || !me.getMainHandItem().is(Items.BOW)) return;
            this.aim = this.byTime().getFirst().getKey();
            this.mc.options.keyUse.setDown(true);
         }
         Long gone = this.wool.get(this.aim);
         if (gone == null) {
            this.letGo();
            return;
         }
         Aim.arrow(me, Vec3.atCenterOf(this.aim));
         if (gone - now < this.config.masteryOffset && me.getTicksUsingItem() >= FULL_DRAW) {
            this.wool.remove(this.aim);
            this.letGo();
         }
      }

      private void letGo() {
         if (this.aim == null) return;
         this.aim = null;
         this.mc.options.keyUse.setDown(false);
      }

      @Override
      void end() {
         this.letGo();
      }

      private List<Map.Entry<BlockPos, Long>> byTime() {
         return this.wool.entrySet().stream().sorted(Comparator.comparingLong(Map.Entry::getValue)).toList();
      }

      @Override
      void draw(LevelRenderContext ctx, Vec3 eye, float partialTick) {
         if (!this.config.masteryTracers || this.wool.isEmpty()) return;
         int n = 0;
         for (Map.Entry<BlockPos, Long> next : this.byTime()) {
            if (n >= this.config.masteryAmount) return;
            mark(ctx, next.getKey(), eye, Vec3.atCenterOf(next.getKey()), COLOURS[n++]);
         }
      }

      @Override
      String state() {
         return "wool=" + this.wool.size();
      }
   }

   /** Swiftness: a parkour where the next block only shows up a little before you need it. */
   static final class Swiftness extends DojoTest {
      private static final BlockPos START = BlockPos.containing(CENTRE);
      private final Set<BlockPos> path = new LinkedHashSet<>();

      @Override
      void onBlock(BlockPos pos, BlockState now) {
         if (!now.is(Blocks.WOOL.lime())) this.path.remove(pos);
         else if (!pos.equals(START)) this.path.add(pos);
      }

      @Override
      void draw(LevelRenderContext ctx, Vec3 eye, float partialTick) {
         if (!this.config.swiftPath) return;
         Vec3 from = eye;
         int colour = GREEN;
         for (BlockPos wool : this.path) {
            Vec3 top = Vec3.upFromBottomCenterOf(wool, 1.0);
            mark(ctx, wool, from, top, colour);
            from = top;
            colour = YELLOW;
         }
      }

      @Override
      String state() {
         return "wool=" + this.path.size();
      }
   }
}
