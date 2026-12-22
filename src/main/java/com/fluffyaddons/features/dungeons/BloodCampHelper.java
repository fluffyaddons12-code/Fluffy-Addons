package com.fluffyaddons.features.dungeons;

import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Guard;
import net.minecraft.client.gui.screens.Screen;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.Dungeon;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Blood Camp helper: while the Watcher is alive, highlights the mobs around him and draws a tracer to the nearest one,
 * so you can camp the spawn and kill them fast.
 */
public final class BloodCampHelper extends Feature {
   public static final BloodCampHelper INSTANCE = new BloodCampHelper();
   /** The blood room is one 32 block room; the Watcher floats near its middle. */
   private static final double ROOM = 22;
   private final List<Integer> mobs = new ArrayList<>();
   private Entity watcher;
   private int looks;

   private BloodCampHelper() {
      super("bloodcamp", "Blood Camp Helper", "Highlights the blood mobs and tracers the nearest one while you camp the blood room", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "♨";
   }

   @Override
   public int iconColor() {
      return 0xFFFF5555;
   }

   @Override
   public void init() {
      Guard.endTick(mc -> {
         if (!this.isEnabled() || mc.level == null || mc.player == null || !Dungeon.inClear()) {
            this.watcher = null;
            this.mobs.clear();
            return;
         }
         // Between scans the last list stays up: clearing it here made the boxes and tracer blink.
         if (mc.player.tickCount % 3 != 0) return;
         this.mobs.clear();
         if (this.watcher == null || this.watcher.isRemoved() || !this.watcher.isAlive() || this.watcher.level() != mc.level) {
            this.watcher = null;
            if (++this.looks % 4 != 0) return;
            for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(64), WatcherHeads::isWatcher)) this.watcher = e;
            if (this.watcher == null) return;
         }
         // Zombies in other rooms aren't blood mobs: only the ones around the Watcher count.
         for (Entity e : mc.level.getEntities(this.watcher, this.watcher.getBoundingBox().inflate(ROOM), x -> x instanceof Zombie && x.isAlive())) {
            this.mobs.add(e.getId());
         }
      });
      Guard.collectSubmits(ctx -> {
         if (!this.isEnabled() || this.mobs.isEmpty()) return;
         try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) return;
            float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            Vec3 eye = mc.player.getEyePosition(pt);
            Entity nearest = null;
            double best = Double.MAX_VALUE;
            for (int id : this.mobs) {
               Entity e = mc.level.getEntity(id);
               if (e == null || !e.isAlive()) continue;
               Vec3 p = e.getPosition(pt);
               AABB box = e.getBoundingBox().move(p.subtract(e.position()));
               WorldBoxes.outline(ctx, box, Palette.argb(Opts.color("bloodcamp", "color", 0xFFFF5555)), 2.0F, true);
               double d = e.distanceToSqr(mc.player);
               if (d < best) {
                  best = d;
                  nearest = e;
               }
            }
            if (nearest != null) {
               if (Opts.b("bloodcamp", "tracer", true)) WorldBoxes.line(ctx, eye, nearest.getPosition(pt).add(0, nearest.getBbHeight() / 2, 0), Palette.argb(Opts.color("bloodcamp", "color", 0xFFFF5555)), 1.5F, true);
            }
         } catch (Throwable ignored) {
         }
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("tracer", "Tracer to nearest", true).color("color", "Color", 0xFFFF5555));
   }
}
