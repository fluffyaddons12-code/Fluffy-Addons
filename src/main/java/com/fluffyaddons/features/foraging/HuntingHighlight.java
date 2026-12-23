package com.fluffyaddons.features.foraging;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PacketHooks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Hunting Highlight: shows Invisibugs and Cinderbats. An Invisibug can't be seen, but it leaves single crit particles at an
 * empty marker armor stand; enough of them close together are one. A Cinderbat is a bat with far too much health.
 */
public final class HuntingHighlight extends Feature {
   public static final HuntingHighlight INSTANCE = new HuntingHighlight();
   private static final String ID = "huntinghighlight";
   /** Particles in a row before something counts as an Invisibug. */
   private static final int SURE = 4;

   /** It is gone when this long passes without another particle. */
   private static final int GONE_TICKS = 20;
   /** How far it gets between two particles. */
   private static final double STEP = 0.3;

   /** Where the last particle was, how many there were in a row, and the tick it counts as gone. */
   private record Bug(Vec3 pos, int particles, int goneAt) {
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
      Guard.endTick(this::onTick);
      PacketHooks.register(p -> {
         if (this.marsh && p instanceof ClientboundLevelParticlesPacket q && q.particle().getType() == ParticleTypes.CRIT) this.crit(q);
         return false;
      });
      Guard.collectSubmits(ctx -> {
         if (this.bugs.isEmpty() || !this.marsh) return;
         int rgb = Palette.rgb(Opts.color(ID, "bugColor", 12));
         for (Bug b : this.bugs) {
            if (b.particles < SURE) continue;
            WorldBoxes.filled(ctx, AABB.ofSize(b.pos, 1.0, 1.0, 1.0), 0x80000000 | rgb, true);
            WorldBoxes.text(ctx, b.pos.add(0.0, 1.0, 0.0), "Invisibug", 1.3F, true);
         }
      });
   }

   private void onTick(Minecraft mc) {
      int now = ++this.tick;
      if (!this.bugs.isEmpty()) this.bugs.removeIf(b -> now >= b.goneAt);
      if (now % 5 != 0) return;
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
      boolean still = p.xDist() == 0.0F && p.yDist() == 0.0F && p.zDist() == 0.0F && p.xMaxSpeed() == 0.0F && p.yMaxSpeed() == 0.0F && p.zMaxSpeed() == 0.0F;
      if (!still || p.count() != 1 || !p.alwaysShow() || !p.overrideLimiter()) return;
      Vec3 at = new Vec3(p.x(), p.y(), p.z());
      if (!atEmptyMarker(at)) return;
      int known = 0;
      while (known < this.bugs.size() && !this.bugs.get(known).pos.closerThan(at, STEP)) known++;
      if (known == this.bugs.size()) this.bugs.add(new Bug(at, 1, this.tick + GONE_TICKS));
      else this.bugs.set(known, new Bug(at, this.bugs.get(known).particles + 1, this.tick + GONE_TICKS));
   }

   /** Whether a nameless marker armor stand with empty hands is the only entity here. */
   private static boolean atEmptyMarker(Vec3 at) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) return false;
      List<Entity> here = mc.level.getEntities(mc.player, AABB.ofSize(at, 1.0, 2.0, 1.0));
      return here.size() == 1 && here.getFirst() instanceof ArmorStand stand && stand.isMarker() && !stand.hasCustomName() && stand.getMainHandItem().isEmpty();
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
