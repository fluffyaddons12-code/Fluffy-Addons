package com.fluffyaddons.features.dojo;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Help with one of the Dojo's tests. A new one is made whenever a test begins, and dropped when it's over. */
abstract class DojoTest {
   static final int RED = 0xFFFF5555;
   static final int ORANGE = 0xFFFFAA00;
   static final int YELLOW = 0xFFFFFF55;
   static final int GREEN = 0xFF55FF55;
   /** The middle of the arena. */
   static final Vec3 CENTRE = new Vec3(-207.0, 99.0, -598.0);

   final Minecraft mc = Minecraft.getInstance();
   final Dojo.Config config = Dojo.Config.get();

   static AABB arena(double radius) {
      return new AABB(CENTRE, CENTRE).inflate(radius);
   }

   /** Close enough to be in the arena. */
   final boolean inArena() {
      return this.mc.player != null && this.mc.player.position().closerThan(CENTRE, 60.0);
   }

   void tick(LocalPlayer me) {
   }

   void draw(LevelRenderContext ctx, Vec3 eye, float partialTick) {
   }

   void onBlock(BlockPos pos, BlockState now) {
   }

   void onFlame(Vec3 at) {
   }

   /** You hit a zombie. True when that hit should not happen. */
   boolean stops(LocalPlayer me, Zombie zombie) {
      return false;
   }

   /** The test ended early or the module was turned off. */
   void end() {
   }

   /** For /fluffy dojodebug. */
   abstract String state();

   /** The box of an entity where it's drawn in this frame. */
   static AABB shown(Entity e, float partialTick) {
      return e.getBoundingBox().move(e.getPosition(partialTick).subtract(e.position()));
   }
}
