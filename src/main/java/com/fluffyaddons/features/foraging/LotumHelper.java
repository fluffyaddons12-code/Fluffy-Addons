package com.fluffyaddons.features.foraging;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Lotum Helper: makes the Lotums on Lotus Atoll glow and draws a line to the nearest one. */
public final class LotumHelper extends Feature {
   public static final LotumHelper INSTANCE = new LotumHelper();
   private static final String ID = "lotumhelper";
   /** How far below and beside its name tag a Lotum can be, in blocks. */
   private static final double DEEP = 6.0;
   private static final double WIDE = 1.5;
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
      Guard.endTick(mc -> {
         if (++this.tick % 5 == 0) this.scan(mc);
      });
      Guard.collectSubmits(ctx -> {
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
      Map<Integer, Integer> glow = new HashMap<>();
      int color = Palette.rgb(Opts.color(ID, "color", 10));
      Entity best = null;
      for (Entity e : mc.level.entitiesForRendering()) {
         if (!(e instanceof ArmorStand tag) || !tag.hasCustomName() || !PlainText.of(tag.getCustomName()).contains("Lotum")) continue;
         Entity lotum = under(tag);
         if (lotum == null) lotum = tag;
         else glow.put(lotum.getId(), color);
         if (best == null || mc.player.distanceToSqr(lotum) < mc.player.distanceToSqr(best)) best = lotum;
      }
      this.nearest = best;
      Forest.glow(ID, Opts.b(ID, "glow", true) ? glow : Map.of());
   }

   /** The frog a name tag floats over: the nearest one in the column below it, or null. */
   private static Frog under(ArmorStand tag) {
      AABB column = new AABB(tag.getX() - WIDE, tag.getY() - DEEP, tag.getZ() - WIDE, tag.getX() + WIDE, tag.getY(), tag.getZ() + WIDE);
      return tag.level().getEntitiesOfClass(Frog.class, column, f -> {
         Vec3 off = f.position().subtract(tag.position());
         return f.isAlive() && off.y < 0.0 && off.horizontalDistance() < WIDE && off.length() < DEEP;
      }).stream().min(Comparator.comparingDouble(tag::distanceToSqr)).orElse(null);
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
