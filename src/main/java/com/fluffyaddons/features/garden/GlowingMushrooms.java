package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.Skyblock;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Glowing Mushrooms: marks the mushrooms that glow in the Glowing Mushroom Cave. */
public final class GlowingMushrooms extends Feature {
   public static final GlowingMushrooms INSTANCE = new GlowingMushrooms();
   private static final String ID = "glowingmushrooms";
   private static final Set<BlockPos> MARKED = new HashSet<>();
   private static volatile boolean here;
   private static int tick;

   private GlowingMushrooms() {
      super(ID, "Glowing Mushrooms", "Marks the glowing mushrooms in the Glowing Mushroom Cave through walls", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "♠";
   }

   @Override
   public int iconColor() {
      return 0xFFFF7B7B;
   }

   private static boolean mushroom(BlockPos pos) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) return false;
      Block b = mc.level.getBlockState(pos).getBlock();
      return b == Blocks.RED_MUSHROOM || b == Blocks.BROWN_MUSHROOM;
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (++tick % 10 != 0) return;
         here = mc.level != null && this.isEnabled() && Skyblock.area().contains("Glowing Mushroom Cave");
         if (!here) MARKED.clear();
         else MARKED.removeIf(p -> !mushroom(p));
      });
      PacketHooks.register(packet -> {
         if (here && packet instanceof ClientboundLevelParticlesPacket p && p.particle().getType() == ParticleTypes.ENTITY_EFFECT) {
            BlockPos pos = BlockPos.containing(p.x(), p.y(), p.z());
            Minecraft.getInstance().execute(() -> {
               if (here && mushroom(pos)) MARKED.add(pos);
            });
         }
         return false;
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (!here || MARKED.isEmpty()) return;
         int c = Palette.argb(Opts.color(ID, "color", 0xFF55FF55));
         for (BlockPos p : MARKED) {
            AABB box = new AABB(p.getX() + 0.2, p.getY(), p.getZ() + 0.2, p.getX() + 0.8, p.getY() + 0.6, p.getZ() + 0.8);
            WorldBoxes.filled(ctx, box, c & 0xFFFFFF | 0x60000000, true);
            WorldBoxes.outline(ctx, box, c, 2.0F, true);
         }
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.color("color", "Colour", 0xFF55FF55));
   }
}
