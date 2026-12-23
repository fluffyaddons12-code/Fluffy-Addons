package com.fluffyaddons.features.dojo;

import com.fluffyaddons.core.render.WorldBoxes;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.monster.skeleton.WitherSkeleton;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Control: keep looking at a skeleton that runs around you. The ones with a redstone block on their head are fakes. */
final class Control extends DojoTest {
   private static final double PLATFORM = 8.0;
   private WitherSkeleton skeleton;
   /** From where the skeleton is to where it will be when your look reaches the server. */
   private Vec3 ahead = Vec3.ZERO;

   private static double fromMiddle(WitherSkeleton s) {
      return s.position().subtract(CENTRE).horizontalDistanceSqr();
   }

   @Override
   void tick(LocalPlayer me) {
      WitherSkeleton before = this.skeleton;
      this.skeleton = this.inArena() ? this.find(me, before) : null;
      if (this.skeleton == null) return;
      this.ahead = Vec3.ZERO;
      if (this.skeleton == before) {
         Vec3 step = before.position().subtract(before.xo, before.yo, before.zo);
         double ticks = Math.clamp(this.config.controlLead + (this.config.controlPing ? this.ping(me) : 0.0), 0.0, 20.0);
         this.ahead = step.multiply(ticks, 1.0, ticks);
      }
      if (this.config.controlAim && this.mc.gui.screen() == null) Aim.at(me, head(this.skeleton).add(this.ahead), 40.0F);
   }

   private static Vec3 head(WitherSkeleton s) {
      return s.position().add(0.0, 1.5, 0.0);
   }

   /** Sticks to the one it had, else takes the outermost: the platform in the middle has others. */
   private WitherSkeleton find(LocalPlayer me, WitherSkeleton before) {
      List<WitherSkeleton> real = me.level().getEntitiesOfClass(WitherSkeleton.class, arena(25.0),
         s -> s.isAlive() && ZombieTest.helmet(s) != Items.REDSTONE_BLOCK && fromMiddle(s) >= PLATFORM * PLATFORM);
      return real.contains(before) ? before : real.stream().max(Comparator.comparingDouble(Control::fromMiddle)).orElse(null);
   }

   private double ping(LocalPlayer me) {
      PlayerInfo info = me.connection.getPlayerInfo(me.getUUID());
      return info == null ? 0.0 : info.getLatency() / 50.0;
   }

   @Override
   void draw(LevelRenderContext ctx, Vec3 eye, float partialTick) {
      if (this.config.controlHighlight && this.skeleton != null && this.skeleton.isAlive()) {
         WorldBoxes.outline(ctx, shown(this.skeleton, partialTick).move(this.ahead), GREEN, 2.0F, true);
      }
   }

   @Override
   String state() {
      return "skeleton=" + (this.skeleton != null);
   }
}
