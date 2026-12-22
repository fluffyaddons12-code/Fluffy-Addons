package com.fluffyaddons.features.dungeons;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Spirit Bow Highlight: marks the Spirit Bow on the floor of the Thorn fight (F4 / M4) until someone picks it up. */
public final class SpiritBowHighlight extends Feature {
   public static final SpiritBowHighlight INSTANCE = new SpiritBowHighlight();
   private static final String ID = "spiritbow";
   private static final int PINK = 13;
   private static final int SCAN_TICKS = 4;
   /** The bow's name tag floats; the box goes on the floor at most this far below it. */
   private static final int GROUND_SEARCH = 4;

   /** Bottom centre of every bow lying around, refreshed by the scan. */
   private List<Vec3> bows = List.of();
   private int tick;

   private SpiritBowHighlight() {
      super(ID, "Spirit Bow Highlight", "Highlights the Spirit Bow when it drops in the Thorn fight (F4 / M4)", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "➹";
   }

   @Override
   public int iconColor() {
      return 0xFFF783AC;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .color("color", "Color", PINK)
         .slider("opacity", "Fill opacity", 0, 100, 5, 35, v -> Math.round(v) + "%")
         .toggle("walls", "Show through walls", true)
         .toggle("label", "Show name and distance", true)
         .toggle("line", "Line to the bow", false));
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (++this.tick % SCAN_TICKS == 0) {
            this.bows = this.scan(mc);
         }
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (this.bows.isEmpty()) {
            return;
         }
         try {
            this.render(ctx);
         } catch (Throwable ignored) {
         }
      });
   }

   private List<Vec3> scan(Minecraft mc) {
      if (!this.isEnabled() || mc.level == null || mc.player == null || Dungeon.floor() != 4 || !Dungeon.inBoss()) {
         return List.of();
      }
      List<Vec3> out = null;
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e instanceof ArmorStand && e.isAlive() && e.hasCustomName()
            && PlainText.trimmed(e.getCustomName()).equals("Spirit Bow")) {
            if (out == null) {
               out = new ArrayList<>(1);
            }
            out.add(new Vec3(e.getX(), floorBelow(mc, e.blockPosition(), e.getY()), e.getZ()));
         }
      }
      return out == null ? List.of() : out;
   }

   private static double floorBelow(Minecraft mc, BlockPos from, double fallback) {
      for (int i = 0; i <= GROUND_SEARCH; i++) {
         BlockPos p = from.below(i);
         if (!mc.level.getBlockState(p).getCollisionShape(mc.level, p).isEmpty()) {
            return p.getY() + 1.0;
         }
      }
      return fallback;
   }

   private void render(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      if (!this.isEnabled() || mc.player == null) {
         return;
      }
      int argb = Palette.argb(Opts.color(ID, "color", PINK));
      int alpha = Math.round((float)Opts.n(ID, "opacity", 35) * 2.55F) << 24;
      boolean walls = Opts.b(ID, "walls", true);
      for (Vec3 b : this.bows) {
         AABB box = new AABB(b.x - 0.35, b.y, b.z - 0.35, b.x + 0.35, b.y + 2.0, b.z + 0.35);
         if (alpha != 0) {
            WorldBoxes.filled(ctx, box, alpha | argb & 0xFFFFFF, walls);
         }
         WorldBoxes.outline(ctx, box, argb, 2.5F, walls);
         if (Opts.b(ID, "label", true)) {
            WorldBoxes.text(ctx, b.add(0, 2.5, 0), "Spirit Bow " + Math.round(Math.sqrt(mc.player.distanceToSqr(b))) + "m", argb & 0xFFFFFF, 1.0F, walls);
         }
         if (Opts.b(ID, "line", false)) {
            Vec3 cam = ctx.levelState().cameraRenderState.pos;
            WorldBoxes.line(ctx, cam.add(mc.player.getLookAngle()), b.add(0, 1.0, 0), argb, 2.0F, true);
         }
      }
   }
}
