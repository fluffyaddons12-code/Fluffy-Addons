package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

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
      // The posts and rings are the same every frame, so they are only worked out again for another plot or gap.
      double step = Math.max(1.0, Opts.n(ID, "gap", 12));
      if (step != builtFor) {
         BUILT.clear();
         builtFor = step;
      }
      double[][] l = BUILT.computeIfAbsent(plot, k -> build(x0, z0, x1, z1, step));
      WorldBoxes.lines(ctx, l[0], color, 2.0F, false);
      WorldBoxes.lines(ctx, l[1], 0xFF7BC7FF, 2.0F, false);
   }

   /** Plot id -> its lines in the plot's colour, and the ring at the build limit. */
   private static final Map<Integer, double[][]> BUILT = new HashMap<>();
   private static double builtFor;

   private static double[][] build(double x0, double z0, double x1, double z1, double step) {
      List<double[]> all = new ArrayList<>();
      ring(all, x0, z0, x1, z1, LOW);
      ring(all, x0, z0, x1, z1, HIGH);
      for (double d = 0.0; d < 95.9; d += step) {
         all.add(new double[]{x0 + d, LOW, z0, x0 + d, HIGH, z0});
         all.add(new double[]{x1, LOW, z0 + d, x1, HIGH, z0 + d});
         all.add(new double[]{x1 - d, LOW, z1, x1 - d, HIGH, z1});
         all.add(new double[]{x0, LOW, z1 - d, x0, HIGH, z1 - d});
      }
      List<double[]> limit = new ArrayList<>();
      ring(limit, x0, z0, x1, z1, LIMIT);
      return new double[][]{flat(all), flat(limit)};
   }

   private static double[] flat(List<double[]> l) {
      double[] out = new double[l.size() * 6];
      for (int i = 0; i < l.size(); i++) System.arraycopy(l.get(i), 0, out, i * 6, 6);
      return out;
   }

   private static void ring(List<double[]> out, double x0, double z0, double x1, double z1, double y) {
      out.add(new double[]{x0, y, z0, x1, y, z0});
      out.add(new double[]{x1, y, z0, x1, y, z1});
      out.add(new double[]{x1, y, z1, x0, y, z1});
      out.add(new double[]{x0, y, z1, x0, y, z0});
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
