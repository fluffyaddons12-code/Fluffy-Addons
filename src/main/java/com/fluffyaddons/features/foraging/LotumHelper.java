package com.fluffyaddons.features.foraging;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

/** Lotum Helper: makes the Lotums on Lotus Atoll glow and draws a line to the nearest one. After Skysoft's (LGPL-3.0). */
public final class LotumHelper extends Feature {
   public static final LotumHelper INSTANCE = new LotumHelper();
   private static final String ID = "lotumhelper";
   private int tick;
   private Entity nearest;

   private LotumHelper() {
      super(ID, "Lotum Helper", "Makes Lotums on Lotus Atoll glow and points a line at the nearest one", Category.FORAGING, false);
   }

   @Override
   public String icon() {
      return "❀";
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (++this.tick % 5 == 0) this.scan(mc);
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         Entity e = this.nearest;
         if (e == null || e.isRemoved() || !this.isEnabled() || !Opts.b(ID, "line", true)) return;
         Minecraft mc = Minecraft.getInstance();
         float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         Vec3 cam = ctx.levelState().cameraRenderState.pos;
         Vec3 from = cam.add(mc.gameRenderer.mainCamera().forwardVector().x() * 0.5, mc.gameRenderer.mainCamera().forwardVector().y() * 0.5,
            mc.gameRenderer.mainCamera().forwardVector().z() * 0.5);
         WorldBoxes.line(ctx, from, e.getPosition(pt).add(0.0, 0.3, 0.0), Palette.argb(Opts.color(ID, "color", 10)), 3.0F, true);
      });
   }

   private void scan(Minecraft mc) {
      if (mc.level == null || mc.player == null || !this.isEnabled() || !Forest.on("Lotus Atoll")) {
         this.nearest = null;
         Forest.glow(ID, Map.of());
         return;
      }
      List<Frog> frogs = new ArrayList<>();
      List<ArmorStand> tags = new ArrayList<>();
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e instanceof Frog f && f.isAlive()) frogs.add(f);
         else if (e instanceof ArmorStand a && a.hasCustomName() && PlainText.of(a.getCustomName()).contains("Lotum")) tags.add(a);
      }
      Map<Integer, Integer> glow = new HashMap<>();
      int color = Palette.rgb(Opts.color(ID, "color", 10));
      Entity best = null;
      double bestD = Double.MAX_VALUE;
      for (ArmorStand tag : tags) {
         Frog own = null;
         double ownD = 36.0;
         for (Frog f : frogs) {
            double d = f.distanceToSqr(tag);
            if (f.getY() < tag.getY() && d < ownD && Math.hypot(f.getX() - tag.getX(), f.getZ() - tag.getZ()) < 1.5) {
               ownD = d;
               own = f;
            }
         }
         Entity at = own == null ? tag : own;
         if (own != null) glow.put(own.getId(), color);
         double d = at.distanceToSqr(mc.player);
         if (d < bestD) {
            bestD = d;
            best = at;
         }
      }
      this.nearest = best;
      Forest.glow(ID, Opts.b(ID, "glow", true) ? glow : Map.of());
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.nearest = null;
      Forest.glow(ID, Map.of());
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("glow", "Glow", true)
         .toggle("line", "Line to the nearest one", true)
         .color("color", "Colour", 10));
   }
}
