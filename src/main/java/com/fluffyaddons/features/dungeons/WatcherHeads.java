package com.fluffyaddons.features.dungeons;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.Dungeon;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Watcher head prediction: in the Blood Room the Watcher throws skulls (armor stands with a player head) that fly in a
 * straight line to where the blood mob spawns. Tracks each skull's speed and draws a box at the predicted landing spot,
 * a line from the skull to it, and a countdown until the mob spawns.
 */
public final class WatcherHeads extends Feature {
   public static final WatcherHeads INSTANCE = new WatcherHeads();

   private static final class Head {
      Vec3 start;
      Vec3 last;
      int firstTick;
      int lastTick;
      Vec3 vel = Vec3.ZERO;
   }

   private final Map<Integer, Head> heads = new HashMap<>();
   private int tick;

   private WatcherHeads() {
      super("watcherheads", "Watcher Head Prediction", "Predicts where the Watcher's skulls land in the Blood Room and when the mob spawns", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "☠";
   }

   @Override
   public int iconColor() {
      return 0xFFFF55FF;
   }

   private int travel() {
      return (int) Opts.n("watcherheads", "ticks", 40);
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         this.tick++;
         if (!this.isEnabled() || mc.level == null || mc.player == null || !Dungeon.inDungeon()) {
            synchronized (this.heads) {
               this.heads.clear();
            }
            return;
         }
         AABB area = mc.player.getBoundingBox().inflate(64);
         synchronized (this.heads) {
            Map<Integer, Head> seen = new HashMap<>();
            for (Entity e : mc.level.getEntities(mc.player, area, x -> x instanceof ArmorStand && x.isAlive())) {
               ArmorStand a = (ArmorStand) e;
               if (!a.getItemBySlot(EquipmentSlot.HEAD).is(Items.PLAYER_HEAD)) continue;
               Head h = this.heads.get(a.getId());
               Vec3 p = a.position();
               if (h == null) {
                  h = new Head();
                  h.start = p;
                  h.last = p;
                  h.firstTick = this.tick;
                  h.lastTick = this.tick;
               } else if (!p.equals(h.last)) {
                  int dt = Math.max(1, this.tick - h.firstTick);
                  h.vel = p.subtract(h.start).scale(1.0 / dt);
                  h.last = p;
                  h.lastTick = this.tick;
               }
               seen.put(a.getId(), h);
            }
            this.heads.clear();
            this.heads.putAll(seen);
         }
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (!this.isEnabled()) return;
         try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            int color = Palette.argb(Opts.color("watcherheads", "color", 0xFFFF55FF));
            synchronized (this.heads) {
               for (Map.Entry<Integer, Head> en : this.heads.entrySet()) {
                  Head h = en.getValue();
                  // stopped heads (landed / decoration) and ones with no speed yet are skipped
                  if (h.vel.lengthSqr() < 1.0E-4 || this.tick - h.lastTick > 30) continue;
                  int left = h.firstTick + this.travel() - this.tick;
                  if (left < 0) continue;
                  Vec3 land = h.start.add(h.vel.scale(this.travel()));
                  AABB box = new AABB(land.x - 0.5, land.y + 1.4, land.z - 0.5, land.x + 0.5, land.y + 2.4, land.z + 0.5);
                  WorldBoxes.outline(ctx, box, color, 2.0F, true);
                  Entity e = mc.level.getEntity(en.getKey());
                  if (e != null && Opts.b("watcherheads", "line", true)) {
                     WorldBoxes.line(ctx, e.getPosition(pt).add(0, 1.9, 0), land.add(0, 1.9, 0), 0xFF55FFFF, 1.5F, true);
                  }
                  if (Opts.b("watcherheads", "timer", true)) {
                     WorldBoxes.text(ctx, land.add(0, 1.9, 0), String.format("§f%.1f", (left - pt) / 20.0), 1.2F, true);
                  }
               }
            }
         } catch (Throwable ignored) {
         }
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("line", "Line from skull", true).toggle("timer", "Spawn countdown", true)
            .slider("ticks", "Skull travel time", 20, 80, 1, 40, v -> Math.round(v) + " ticks").color("color", "Box color", 0xFFFF55FF));
   }
}
