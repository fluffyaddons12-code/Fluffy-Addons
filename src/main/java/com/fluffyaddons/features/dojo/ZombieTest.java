package com.fluffyaddons.features.dojo;

import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.util.PlainText;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The two tests about hitting the right zombies: Force and Discipline. Their helmet tells what they are. */
abstract class ZombieTest extends DojoTest {
   /** The zombies to mark, looked up once a tick. */
   private List<Zombie> marked = List.of();
   private final int colour;
   private final double radius;

   ZombieTest(int colour, double radius) {
      this.colour = colour;
      this.radius = radius;
   }

   /** Whether anything is marked at the moment. */
   abstract boolean marksNow(LocalPlayer me);

   abstract boolean marks(LocalPlayer me, Zombie zombie);

   @Override
   void tick(LocalPlayer me) {
      this.marked = this.marksNow(me) && this.inArena()
         ? me.level().getEntitiesOfClass(Zombie.class, arena(this.radius), z -> z.isAlive() && this.marks(me, z)) : List.of();
   }

   @Override
   void draw(LevelRenderContext ctx, Vec3 eye, float partialTick) {
      for (Zombie z : this.marked) {
         AABB box = shown(z, partialTick);
         WorldBoxes.filled(ctx, box, this.colour & 0x44FFFFFF, true);
         WorldBoxes.outline(ctx, box, this.colour, 2.0F, true);
      }
   }

   @Override
   String state() {
      return "marked=" + this.marked.size();
   }

   static Item helmet(LivingEntity e) {
      return e.getItemBySlot(EquipmentSlot.HEAD).getItem();
   }

   /** What stands over a mob: its own name, or else that of the closest armor stand above it. */
   static String tag(LivingEntity mob) {
      Component name = mob.getCustomName();
      if (name == null) {
         double closest = Double.MAX_VALUE;
         AABB over = AABB.ofSize(mob.position().add(0.0, 1.6, 0.0), 1.2, 3.2, 1.2);
         for (ArmorStand stand : mob.level().getEntitiesOfClass(ArmorStand.class, over, ArmorStand::hasCustomName)) {
            double away = stand.distanceToSqr(mob);
            if (away >= closest) continue;
            closest = away;
            name = stand.getCustomName();
         }
      }
      return name == null ? "" : PlainText.of(name);
   }

   /** Force: some zombies cost points. They wear leather, and their tag shows a minus. */
   static final class Force extends ZombieTest {
      Force() {
         super(RED, 11.0);
      }

      static boolean costsPoints(LivingEntity zombie) {
         return helmet(zombie) == Items.LEATHER_HELMET || tag(zombie).indexOf('-') >= 0;
      }

      @Override
      boolean marksNow(LocalPlayer me) {
         return this.config.forceHighlight;
      }

      @Override
      boolean marks(LocalPlayer me, Zombie zombie) {
         return costsPoints(zombie);
      }

      @Override
      boolean stops(LocalPlayer me, Zombie zombie) {
         return this.config.forceBlock && costsPoints(zombie);
      }
   }

   /** Discipline: every zombie has to be hit with the sword made of the same material as its helmet. */
   static final class Discipline extends ZombieTest {
      private enum Material {
         WOOD(Items.WOODEN_SWORD, Items.LEATHER_HELMET),
         IRON(Items.IRON_SWORD, Items.IRON_HELMET),
         GOLD(Items.GOLDEN_SWORD, Items.GOLDEN_HELMET),
         DIAMOND(Items.DIAMOND_SWORD, Items.DIAMOND_HELMET);

         final Item sword;
         final Item helmet;

         Material(Item sword, Item helmet) {
            this.sword = sword;
            this.helmet = helmet;
         }

         /** The last word of a tag can name it too: "Gold", "Wooden". */
         boolean isCalled(String word) {
            String name = this.name().toLowerCase(Locale.ROOT);
            return word.equals(name) || word.equals(name + "en") && (this == WOOD || this == GOLD);
         }
      }

      Discipline() {
         super(GREEN, 16.0);
      }

      private static boolean isTestSword(ItemStack held) {
         for (Material m : Material.values()) {
            if (held.is(m.sword)) return true;
         }
         return false;
      }

      /** The sword for a zombie, or null when nothing tells. */
      static Item swordFor(LivingEntity zombie) {
         Item helmet = helmet(zombie);
         for (Material m : Material.values()) {
            if (m.helmet == helmet) return m.sword;
         }
         String tag = tag(zombie).trim().toLowerCase(Locale.ROOT);
         String word = tag.substring(tag.lastIndexOf(' ') + 1);
         for (Material m : Material.values()) {
            if (m.isCalled(word)) return m.sword;
         }
         return null;
      }

      @Override
      boolean marksNow(LocalPlayer me) {
         return this.config.disciplineHighlight && isTestSword(me.getMainHandItem());
      }

      @Override
      boolean marks(LocalPlayer me, Zombie zombie) {
         Item sword = swordFor(zombie);
         return sword != null && me.getMainHandItem().is(sword);
      }

      @Override
      boolean stops(LocalPlayer me, Zombie zombie) {
         Item sword = swordFor(zombie);
         if (sword == null || me.getMainHandItem().is(sword)) return false;
         if (this.config.disciplineSwap && takeInHand(me.getInventory(), sword)) return false;
         return this.config.disciplineBlock && isTestSword(me.getMainHandItem());
      }

      /** The game tells the server about the new slot before it sends the hit. */
      private static boolean takeInHand(Inventory items, Item sword) {
         for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            if (!items.getItem(slot).is(sword)) continue;
            items.setSelectedSlot(slot);
            return true;
         }
         return false;
      }
   }
}
