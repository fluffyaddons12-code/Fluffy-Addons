package com.fluffyaddons.features.foraging;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.PacketHooks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Hunting Highlight: shows Invisibugs (from their particles) and Cinderbats. How to tell them apart is from NoFrills (GPL-3.0). */
public final class HuntingHighlight extends Feature {
   public static final HuntingHighlight INSTANCE = new HuntingHighlight();
   private static final String ID = "huntinghighlight";
   /** Particles in a row before something counts as an Invisibug. */
   private static final int SURE = 4;

   private static final class Bug {
      Vec3 pos;
      int seen = 1;
      int left = 20;
   }

   private final List<Bug> bugs = new ArrayList<>();
   private boolean marsh;
   private int tick;

   private HuntingHighlight() {
      super(ID, "Hunting Highlight", "Highlights Invisibugs on Galatea and Cinderbats on the Crimson Isle", Category.FORAGING, false);
   }

   @Override
   public String icon() {
      return "◎";
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
      PacketHooks.register(p -> {
         if (this.marsh && p instanceof ClientboundLevelParticlesPacket q && q.particle().getType() == ParticleTypes.CRIT) this.crit(q);
         return false;
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (this.bugs.isEmpty() || !this.marsh) return;
         int rgb = Palette.rgb(Opts.color(ID, "bugColor", 12));
         for (Bug b : this.bugs) {
            if (b.seen < SURE) continue;
            WorldBoxes.filled(ctx, AABB.ofSize(b.pos, 1.0, 1.0, 1.0), 0x80000000 | rgb, true);
            WorldBoxes.text(ctx, b.pos.add(0.0, 1.0, 0.0), "Invisibug", 1.3F, true);
         }
      });
   }

   private void onTick(Minecraft mc) {
      if (!this.bugs.isEmpty()) this.bugs.removeIf(b -> --b.left <= 0);
      if (++this.tick % 5 != 0) return;
      boolean on = mc.level != null && mc.player != null && this.isEnabled();
      this.marsh = on && Opts.b(ID, "bugs", true) && Forest.galatea();
      if (!this.marsh) this.bugs.clear();
      if (!on || !Opts.b(ID, "bats", true) || !Forest.on("Crimson Isle")) {
         Forest.glow(ID, Map.of());
         return;
      }
      Map<Integer, Integer> glow = new HashMap<>();
      int color = Palette.rgb(Opts.color(ID, "batColor", 10));
      for (Entity e : mc.level.entitiesForRendering()) {
         // Its real health is far over the six hearts a bat shows.
         if (e instanceof Bat b && b.isAlive() && b.getHealth() > 1_000_000.0F && b.getMaxHealth() == 6.0F) glow.put(b.getId(), color);
      }
      Forest.glow(ID, glow);
   }

   private void crit(ClientboundLevelParticlesPacket p) {
      if (p.count() != 1 || p.xDist() != 0.0F || p.yDist() != 0.0F || p.zDist() != 0.0F || !p.alwaysShow() || !p.overrideLimiter()
         || p.xMaxSpeed() != 0.0F || p.yMaxSpeed() != 0.0F || p.zMaxSpeed() != 0.0F) return;
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) return;
      Vec3 at = new Vec3(p.x(), p.y(), p.z());
      List<Entity> near = mc.level.getEntities(mc.player, AABB.ofSize(at, 1.0, 2.0, 1.0));
      if (near.size() != 1 || !(near.get(0) instanceof ArmorStand a) || !a.isMarker() || a.hasCustomName() || !a.getMainHandItem().isEmpty()) return;
      for (Bug b : this.bugs) {
         if (b.pos.distanceToSqr(at) <= 0.09) {
            b.pos = at;
            b.seen++;
            b.left = 20;
            return;
         }
      }
      Bug b = new Bug();
      b.pos = at;
      this.bugs.add(b);
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.marsh = false;
      this.bugs.clear();
      Forest.glow(ID, Map.of());
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("bugs", "Invisibugs", true)
         .color("bugColor", "Invisibug colour", 12)
         .toggle("bats", "Cinderbats", true)
         .color("batColor", "Cinderbat colour", 10));
   }
}
