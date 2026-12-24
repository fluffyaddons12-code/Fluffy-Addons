package com.fluffyaddons.features.rift;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PlainText;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.entity.monster.spider.CaveSpider;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Mirrorverse crafting room: the mobs you have to copy stand behind the mirror wall, so each one is drawn again at
 * its mirrored spot on your side. Room position and mirror wall as recorded by SkyHanni.
 */
public final class CraftRoom extends Feature {
   public static final CraftRoom INSTANCE = new CraftRoom();
   private static final AABB ROOM = new AABB(-117, 51, -128, -108, 58, -106);
   private static final double WALL_Z = -116.5;

   private CraftRoom() {
      super("riftcraftroom", "Craft Room Helper", "Mirrorverse crafting room: shows where each mob behind the mirror is on your side", Category.RIFT, false);
   }

   @Override
   public String icon() {
      return "▣";
   }

   @Override
   public void init() {
      Guard.collectSubmits(ctx -> {
         Minecraft mc = Minecraft.getInstance();
         // The room check comes first: it is cheap and keeps the mob search to the few seconds spent in there.
         if (!this.isEnabled() || mc.player == null || mc.level == null || !ROOM.contains(mc.player.position()) || !Rift.inRift()) return;
         for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class, ROOM,
               x -> (x instanceof Zombie || x instanceof Slime || x instanceof CaveSpider) && x.getZ() <= WALL_Z)) {
            double shift = 2 * (WALL_Z - e.getZ());
            WorldBoxes.outline(ctx, e.getBoundingBox().move(0, 0, shift), 0xFF55FFFF, 2.0F, true);
            Vec3 p = e.position().add(0, e.getBbHeight() + 0.4, shift);
            WorldBoxes.text(ctx, p, "§a" + PlainText.of(e.getDisplayName()) + " §c" + Math.round(e.getHealth()) + "♥", 0.8F, true);
         }
      });
   }
}
