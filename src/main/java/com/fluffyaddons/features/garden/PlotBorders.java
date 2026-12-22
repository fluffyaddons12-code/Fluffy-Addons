package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.phys.Vec3;

/** Plot Borders: lines around the Garden plot you stand in, or around every plot near you. */
public final class PlotBorders extends Feature {
   public static final PlotBorders INSTANCE = new PlotBorders();
   private static final String ID = "plotborders";
   private static final double LOW = 66.0;
   private static final double HIGH = 102.0;
   /** Nothing can be built above this height. */
   private static final double LIMIT = 77.0;
   private static KeyMapping key;
   private static boolean hidden;

   private PlotBorders() {
      super(ID, "Plot Borders", "Garden: draws the borders of the plot you're in, with a key to show and hide them", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "▣";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD166;
   }

   @Override
   public void onToggle(boolean on) {
      hidden = false;
   }

   @Override
   public void init() {
      Garden.use(this);
      key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.fluffyaddons.plotborders", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), FluffyAddons.KEY_CATEGORY));
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         while (key.consumeClick()) if (this.isEnabled()) hidden = !hidden;
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (hidden || !Garden.here || !this.isEnabled()) return;
         Minecraft mc = Minecraft.getInstance();
         if (mc.player == null) return;
         int color = Palette.argb(Opts.color(ID, "color", 0xFFFFD166));
         int here = Garden.plotHere();
         if (here >= 0) draw(ctx, here, color);
         if (!Opts.b(ID, "pests", true) || Garden.pestPlots.isEmpty()) return;
         int red = Palette.argb(Opts.color(ID, "pestColor", 0xFFFF5555));
         for (int p : Garden.pestPlots) if (p != here) draw(ctx, p, red);
      });
   }

   private static void draw(LevelRenderContext ctx, int plot, int color) {
      int[] c = Garden.corner(plot);
      if (c == null) return;
      // Nudged in, so two plots next to each other don't share a line.
      double x0 = c[0] + 0.05;
      double z0 = c[1] + 0.05;
      double x1 = c[0] + 95.95;
      double z1 = c[1] + 95.95;
      double step = Opts.n(ID, "gap", 12);
      float w = 2.0F;
      for (double y : new double[]{LOW, LIMIT, HIGH}) ring(ctx, x0, z0, x1, z1, y, y == LIMIT ? 0xFF7BC7FF : color, w);
      for (double d = 0.0; d < 95.9; d += step) {
         post(ctx, x0 + d, z0, color, w);
         post(ctx, x1, z0 + d, color, w);
         post(ctx, x1 - d, z1, color, w);
         post(ctx, x0, z1 - d, color, w);
      }
   }

   private static void post(LevelRenderContext ctx, double x, double z, int color, float w) {
      WorldBoxes.line(ctx, new Vec3(x, LOW, z), new Vec3(x, HIGH, z), color, w, false);
   }

   private static void ring(LevelRenderContext ctx, double x0, double z0, double x1, double z1, double y, int color, float w) {
      Vec3 a = new Vec3(x0, y, z0);
      Vec3 b = new Vec3(x1, y, z0);
      Vec3 c = new Vec3(x1, y, z1);
      Vec3 d = new Vec3(x0, y, z1);
      WorldBoxes.line(ctx, a, b, color, w, false);
      WorldBoxes.line(ctx, b, c, color, w, false);
      WorldBoxes.line(ctx, c, d, color, w, false);
      WorldBoxes.line(ctx, d, a, color, w, false);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.key("Show or hide", key)
         .slider("gap", "Space between the upright lines", 4, 48, 4, 12, v -> Math.round(v) + " blocks")
         .color("color", "Colour", 0xFFFFD166)
         .toggle("pests", "Also around plots with pests", true)
         .color("pestColor", "Colour with pests", 0xFFFF5555));
   }
}
