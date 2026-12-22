package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;

/** Watering Helper: bigger water bars over Greenhouse crops, seen through other crops, and fewer particles. */
public final class WateringHelper extends Feature {
   public static final WateringHelper INSTANCE = new WateringHelper();
   private static final String ID = "watering";
   private static final double RANGE_SQ = 32.0 * 32.0;
   private static List<Entity> bars = List.of();
   private static List<String> texts = List.of();
   private static volatile boolean can;

   private WateringHelper() {
      super(ID, "Watering Helper", "Greenhouse: shows the water level of crops bigger and through other crops while you hold a watering can", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "☂";
   }

   @Override
   public int iconColor() {
      return 0xFF7BC7FF;
   }

   private static boolean bar(String name) {
      String s = Skyblock.strip(name).trim();
      if (s.length() < 3) return false;
      for (int i = 0; i < s.length(); i++) if (s.charAt(i) != '|') return false;
      return true;
   }

   @Override
   public void init() {
      Garden.use(this);
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (Garden.tick % 5 != 0) return;
         boolean on = Garden.here && mc.player != null && this.isEnabled();
         CompoundTag t = on ? ItemData.tag(mc.player.getMainHandItem()) : null;
         can = t != null && t.contains("water_level");
         if (!on || !can && Opts.b(ID, "can", true)) {
            bars = List.of();
            texts = List.of();
            return;
         }
         List<Entity> found = new ArrayList<>();
         List<String> names = new ArrayList<>();
         for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof ArmorStand) || !e.hasCustomName() || e.distanceToSqr(mc.player) > RANGE_SQ || !bar(e.getCustomName().getString())) continue;
            found.add(e);
            names.add(ItemData.formatted(e.getCustomName()));
         }
         texts = names;
         bars = found;
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (bars.isEmpty()) return;
         float scale = (float)Opts.n(ID, "scale", 1.5);
         // A second line above the game's own, so the two never overlap.
         for (int i = 0; i < bars.size(); i++) WorldBoxes.text(ctx, bars.get(i).position().add(0.0, 0.9, 0.0), texts.get(i), scale, true);
      });
      PacketHooks.register(packet -> can && packet instanceof ClientboundLevelParticlesPacket p && Opts.b(ID, "particles", false)
         && (p.particle().getType() == ParticleTypes.DRIPPING_WATER || p.particle().getType() == ParticleTypes.ENTITY_EFFECT));
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("can", "Only with a watering can in hand", true)
         .slider("scale", "Size", 0.5, 4, 0.1, 1.5, v -> String.format(java.util.Locale.ROOT, "%.1fx", v))
         .toggle("particles", "Hide water particles while watering", false));
   }
}
