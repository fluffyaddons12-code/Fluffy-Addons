package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import net.minecraft.client.gui.screens.Screen;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.diana.BurrowGuesser;
import com.fluffyaddons.features.diana.SpadeCurve;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Pest tracker: finds Garden pests (their name tag has the ൠ mark), boxes them and draws a line to each. */
public final class PestTracker extends Feature {
   public static final PestTracker INSTANCE = new PestTracker();
   private volatile List<Integer> pests = List.of();
   /** Where the vacuum's trail is going, while it is being read. */
   private final List<double[]> trail = new ArrayList<>();
   private volatile long usedAt;
   private Vec3 guess;

   private PestTracker() {
      super("pesttracker", "Pest Tracker", "Marks Garden pests through walls with a line to each one, and shows where your vacuum's particles lead", Category.FARMING, false);
   }

   /** The pest mark is an old letter or one of Hypixel's own font icons. */
   private static boolean pest(String name) {
      return name.indexOf('ൠ') >= 0 || name.indexOf('\uE07F') >= 0 || name.indexOf('\uE018') >= 0;
   }

   /** The vacuum's particles fly along a curve that ends at the closest pest. */
   private boolean onPacket(Packet<?> packet) {
      long used = this.usedAt;
      if (used == 0L || !(packet instanceof ClientboundLevelParticlesPacket p) || p.particle().getType() != ParticleTypes.ANGRY_VILLAGER) return false;
      if (p.count() != 1 || p.xMaxSpeed() != 0.0F || System.currentTimeMillis() - used > 3000L) return false;
      double[] at = {p.x(), p.y(), p.z()};
      Minecraft.getInstance().execute(() -> this.follow(at));
      return false;
   }

   private void follow(double[] at) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) return;
      double[] last = this.trail.isEmpty() ? new double[]{mc.player.getX(), mc.player.getEyeY(), mc.player.getZ()} : this.trail.get(this.trail.size() - 1);
      double far = Math.sqrt((last[0] - at[0]) * (last[0] - at[0]) + (last[1] - at[1]) * (last[1] - at[1]) + (last[2] - at[2]) * (last[2] - at[2]));
      if (far > (this.trail.isEmpty() ? 5.0 : 3.0) || far < 1.0E-4) return;
      this.trail.add(at);
      double[] end = SpadeCurve.extrapolate(this.trail);
      if (end == null || !(Math.abs(end[0]) < 260.0 && Math.abs(end[2]) < 260.0 && end[1] > 40.0 && end[1] < 200.0)) return;
      this.guess = new Vec3(end[0], end[1], end[2]);
   }

   private void forget() {
      this.guess = null;
      this.usedAt = 0L;
      this.trail.clear();
   }

   @Override
   public String icon() {
      return "ൠ";
   }

   @Override
   public int iconColor() {
      return 0xFF55FF55;
   }

   @Override
   public void init() {
      ClientPreAttackCallback.EVENT.register((mc, player, clicks) -> {
         if (clicks > 0 && this.isEnabled() && Opts.b("pesttracker", "vacuum", true) && ItemData.id(player.getMainHandItem()).contains("VACUUM") && Skyblock.area().contains("Garden")) {
            this.trail.clear();
            this.usedAt = System.currentTimeMillis();
         }
         return false;
      });
      PacketHooks.register(this::onPacket);
      ChatBus.listen((message, overlay) -> {
         if (this.usedAt != 0L && !overlay && message.getString().contains("There are not any Pests on your Garden")) this.forget();
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.level == null || mc.player == null || mc.player.tickCount % 10 != 0) return;
         if (!Skyblock.area().contains("Garden")) {
            this.pests = List.of();
            this.forget();
            return;
         }
         if (this.guess != null && this.guess.distanceToSqr(mc.player.position()) < 64.0) this.forget();
         List<Integer> found = new ArrayList<>();
         for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(250), x -> x.hasCustomName())) {
            if (pest(e.getCustomName().getString())) found.add(e.getId());
         }
         this.pests = found;
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         List<Integer> list = this.pests;
         if (!this.isEnabled()) return;
         Vec3 end = this.guess;
         if (end != null) {
            Vec3 cam = ctx.levelState().cameraRenderState.pos;
            BurrowGuesser.beam(ctx, cam, end, Palette.argb(Opts.color("pesttracker", "color", 0xFF55FF55)));
            BurrowGuesser.label(ctx, cam, end.add(0.0, 1.0, 0.0), "§aPest", "§f" + Math.round(end.distanceTo(cam)) + "m");
         }
         if (list.isEmpty()) return;
         try {
            Minecraft mc = Minecraft.getInstance();
            float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            Vec3 eye = mc.player.getEyePosition(pt);
            for (int id : list) {
               Entity e = mc.level.getEntity(id);
               if (e == null) continue;
               Vec3 p = e.getPosition(pt);
               AABB box = new AABB(p.x - 0.5, p.y - 1.5, p.z - 0.5, p.x + 0.5, p.y - 0.5, p.z + 0.5);
               WorldBoxes.outline(ctx, box, Palette.argb(Opts.color("pesttracker", "color", 0xFF55FF55)), 2.0F, true);
               if (Opts.b("pesttracker", "lines", true)) WorldBoxes.line(ctx, eye, p.add(0, -1, 0), Palette.argb(Opts.color("pesttracker", "color", 0xFF55FF55)), 1.5F, true);
            }
         } catch (Throwable ignored) {
         }
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("lines", "Tracer lines", true).toggle("vacuum", "Mark where the vacuum's particles lead", true).color("color", "Color", 0xFF55FF55));
   }
}
