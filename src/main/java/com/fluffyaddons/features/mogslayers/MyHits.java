package com.fluffyaddons.features.mogslayers;

import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.features.dps.DpsMeter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The mobs you hit from range, which no attack on an entity tells us about: your arrows are followed to what they
 * reach, and a damage number that pops up right after an ability or a left click (mage beam, shortbow) marks the mob
 * under it. Both look around only just after you did something.
 */
final class MyHits {
   /** A damage number belongs to you this long after a click. */
   private static final long WINDOW_MS = 1500L;
   /** How far round you an ability's numbers count, and how far along your aim. */
   private static final double AROUND = 10, REACH = 40, BESIDE = 3;

   private final Consumer<Entity> hit;
   /** Your arrows in flight and where each was last tick. */
   private final Map<AbstractArrow, Vec3> arrows = new HashMap<>();
   /** Damage numbers already looked at. */
   private final Set<Integer> seen = new HashSet<>();
   private Object level;
   private long ability;
   private long click;
   private long shot;
   /** Where you aimed at the last click. */
   private Vec3 eye = Vec3.ZERO, look = Vec3.ZERO;

   MyHits(BooleanSupplier on, Consumer<Entity> hit) {
      this.hit = hit;
      UseItemCallback.EVENT.register((player, world, hand) -> {
         if (world.isClientSide() && on.getAsBoolean()) this.used(player, player.getItemInHand(hand).getItem() instanceof BowItem);
         return InteractionResult.PASS;
      });
      UseBlockCallback.EVENT.register((player, world, hand, at) -> {
         if (world.isClientSide() && on.getAsBoolean() && !player.getItemInHand(hand).isEmpty()) {
            this.used(player, player.getItemInHand(hand).getItem() instanceof BowItem);
         }
         return InteractionResult.PASS;
      });
      // Left clicks, hit or miss: the mage beam, or a shortbow's shot.
      ClientPreAttackCallback.EVENT.register((mc, player, clicks) -> {
         if (clicks > 0 && on.getAsBoolean() && !player.getMainHandItem().isEmpty()) {
            this.click = System.currentTimeMillis();
            this.aim(player);
            if (player.getMainHandItem().getItem() instanceof BowItem) this.shot = this.click;
         }
         return false;
      });
      Guard.endTick(mc -> {
         if (on.getAsBoolean() && mc.player != null && mc.level != null) this.tick(mc);
      });
   }

   private void used(Player player, boolean bow) {
      if (player != Minecraft.getInstance().player || player.getMainHandItem().isEmpty()) return;
      long now = System.currentTimeMillis();
      if (bow) {
         this.shot = now;
      } else {
         this.ability = now;
         this.aim(player);
      }
   }

   private void aim(Player player) {
      this.eye = player.getEyePosition();
      this.look = player.getViewVector(1F);
   }

   private void tick(Minecraft mc) {
      long now = System.currentTimeMillis();
      if (mc.level != this.level) {
         this.level = mc.level;
         this.arrows.clear();
         this.seen.clear();
         this.ability = this.click = this.shot = 0L;
      }
      boolean bow = mc.player.getMainHandItem().getItem() instanceof BowItem;
      if (bow && (mc.options.keyAttack.isDown() || mc.player.isUsingItem())) this.shot = now;
      if (now - this.shot < WINDOW_MS) this.findArrows(mc);
      if (!this.arrows.isEmpty()) this.followArrows(mc);
      if (now - this.ability < WINDOW_MS || now - this.click < WINDOW_MS) {
         this.numbers(mc, now);
      } else if (!this.seen.isEmpty()) {
         this.seen.clear();
      }
   }

   private void findArrows(Minecraft mc) {
      for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(12),
         x -> x instanceof AbstractArrow a && a.tickCount <= 3)) {
         AbstractArrow a = (AbstractArrow) e;
         // An arrow with no known shooter is yours if it starts right by you.
         if (a.getOwner() == mc.player || a.getOwner() == null && a.distanceToSqr(mc.player) < 16) {
            // Its first tick is looked at from your eyes, so a point blank hit isn't missed.
            this.arrows.putIfAbsent(a, mc.player.getEyePosition());
         }
      }
   }

   private void followArrows(Minecraft mc) {
      for (Iterator<Map.Entry<AbstractArrow, Vec3>> it = this.arrows.entrySet().iterator(); it.hasNext(); ) {
         Map.Entry<AbstractArrow, Vec3> en = it.next();
         AbstractArrow a = en.getKey();
         Vec3 from = en.getValue(), to = a.position();
         // Gone: it hit something a little further on than where it was last seen.
         boolean done = a.isRemoved() || a.tickCount > 100 || a.tickCount > 3 && from.distanceToSqr(to) < 0.0025;
         if (a.isRemoved()) to = to.add(a.getDeltaMovement());
         this.along(mc, from, to);
         if (done) it.remove();
         else en.setValue(a.position());
      }
   }

   /** Every mob an arrow passed through this tick (piercing goes through several). */
   private void along(Minecraft mc, Vec3 from, Vec3 to) {
      for (Entity e : mc.level.getEntities(mc.player, new AABB(from, to).inflate(1), MyHits::mob)) {
         AABB box = e.getBoundingBox().inflate(0.4);
         if (box.contains(from) || box.contains(to) || box.clip(from, to).isPresent()) this.hit.accept(e);
      }
   }

   /** New damage numbers that can be from your last click, and the mob under each. */
   private void numbers(Minecraft mc, long now) {
      for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(REACH),
         x -> x instanceof ArmorStand && x.tickCount <= 10 && x.hasCustomName())) {
         if (!this.seen.add(e.getId()) || DpsMeter.parse(e.getName().getString()) <= 0) continue;
         Vec3 at = e.position();
         boolean around = now - this.ability < WINDOW_MS && at.distanceToSqr(mc.player.position()) <= AROUND * AROUND;
         if (!around && !this.aimedAt(at)) continue;
         Entity best = null;
         double near = Double.MAX_VALUE;
         for (Entity m : mc.level.getEntities(mc.player, e.getBoundingBox().inflate(1.5, 2.5, 1.5), MyHits::mob)) {
            double d = m.getBoundingBox().getCenter().distanceToSqr(at);
            if (d < near) {
               near = d;
               best = m;
            }
         }
         if (best != null) this.hit.accept(best);
      }
   }

   private boolean aimedAt(Vec3 at) {
      Vec3 to = at.subtract(this.eye);
      double along = to.dot(this.look);
      return along > 0 && along < REACH && to.lengthSqr() - along * along < BESIDE * BESIDE;
   }

   private static boolean mob(Entity e) {
      return e instanceof LivingEntity && !(e instanceof ArmorStand) && !(e instanceof Player && e.getUUID().version() == 4);
   }
}
