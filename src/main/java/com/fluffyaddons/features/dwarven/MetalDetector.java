package com.fluffyaddons.features.dwarven;

import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PlainText;
import net.minecraft.client.gui.screens.Screen;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Metal Detector (Mines of Divan): reads "TREASURE: 12.3m" from the action bar at several spots and works out where
 * the chest is. Stand still for a moment at two or three spots to get a fix.
 */
public final class MetalDetector extends Feature {
   public static final MetalDetector INSTANCE = new MetalDetector();
   private static final Pattern DIST = Pattern.compile("TREASURE: ([0-9.]+)m");
   /** The number has one decimal. */
   private static final double SLACK = 0.2;
   private static final int HEIGHT = 12;
   /** Where the chest can still be (the block above it). */
   private final List<BlockPos> candidates = new ArrayList<>();
   private Vec3 lastPos, usedPos;
   private double lastDist, usedDist;
   private volatile BlockPos guess;

   private MetalDetector() {
      super("metaldetector", "Metal Detector Solver", "Finds the Mines of Divan treasure chest from the Metal Detector's distance", Category.MINING, true);
   }

   @Override
   public String icon() {
      return "⌖";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD700;
   }

   @Override
   public void init() {
      com.fluffyaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (overlay && this.isEnabled()) this.onBar(PlainText.of(message));
      });
      com.fluffyaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (!overlay && PlainText.of(message).contains("You found") && PlainText.of(message).contains("Metal Detector")) this.clear();
      });
      Guard.collectSubmits(ctx -> {
         BlockPos g = this.guess;
         if (g == null || !this.isEnabled()) return;
         try {
            AABB box = new AABB(g);
            if (Opts.b("metaldetector", "fill", true)) WorldBoxes.filled(ctx, box, (Palette.argb(Opts.color("metaldetector", "color", 0xFFFFD700)) & 0xFFFFFF) | 0x60000000, true);
            WorldBoxes.outline(ctx, box, Palette.argb(Opts.color("metaldetector", "color", 0xFFFFD700)), 2.0F, true);
            WorldBoxes.text(ctx, Vec3.atCenterOf(g).add(0, 1.2, 0), "§6Treasure", 1.0F, true);
         } catch (Throwable ignored) {
         }
      });
   }

   private void clear() {
      this.candidates.clear();
      this.guess = null;
      this.lastPos = null;
   }

   /**
    * Hypixel measures from your feet to the corner of the block above the chest, so every spot is a whole number away. Only
    * readings taken while standing still count: the number runs behind while you move.
    */
   private void onBar(String bar) {
      Matcher m = DIST.matcher(bar);
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || !m.find()) return;
      double d = Double.parseDouble(m.group(1));
      Vec3 at = mc.player.position();
      boolean still = at.equals(this.lastPos) && d == this.lastDist;
      this.lastPos = at;
      this.lastDist = d;
      if (!still || at.equals(this.usedPos) && d == this.usedDist) return;
      this.usedPos = at;
      this.usedDist = d;
      this.candidates.removeIf(c -> !fits(c, at, d));
      if (this.candidates.isEmpty()) {
         this.guess = null; // the first reading, or a new chest
         this.start(at, d);
      }
      this.guess = this.pick(mc, at);
   }

   private static boolean fits(BlockPos c, Vec3 at, double d) {
      double x = c.getX() - at.x, y = c.getY() - at.y, z = c.getZ() - at.z;
      return Math.abs(Math.sqrt(x * x + y * y + z * z) - d) < SLACK;
   }

   private void start(Vec3 at, double d) {
      int x0 = (int) Math.floor(at.x - d - 1), x1 = (int) Math.ceil(at.x + d + 1);
      for (int y = (int) Math.floor(at.y) - HEIGHT; y <= at.y + HEIGHT; y++) {
         double dy = y - at.y;
         for (int x = x0; x <= x1; x++) {
            double dx = x - at.x, flat = dx * dx + dy * dy;
            double out = (d + SLACK) * (d + SLACK) - flat;
            if (out < 0) continue;
            double in = Math.max(0, d - SLACK);
            double far = Math.sqrt(out), near = Math.sqrt(Math.max(0, in * in - flat));
            for (int z = (int) Math.ceil(at.z + near); z <= at.z + far; z++) this.candidates.add(new BlockPos(x, y, z));
            // near 0: the ring is closed here and the two halves would share the middle
            for (int z = (int) Math.ceil(at.z - far); z <= at.z - near && z < Math.ceil(at.z + near); z++) this.candidates.add(new BlockPos(x, y, z));
         }
      }
   }

   /** The chest's block once few spots are left: only ground you can walk over counts, the nearest to your own height first. */
   private BlockPos pick(Minecraft mc, Vec3 at) {
      if (this.candidates.isEmpty() || this.candidates.size() > 80 || mc.level == null) return null;
      BlockPos best = null;
      int open = 0;
      for (BlockPos c : this.candidates) {
         if (mc.level.getBlockState(c.below()).isAir() || !mc.level.getBlockState(c).isAir()) continue;
         open++;
         if (best == null || Math.abs(c.getY() - at.y) < Math.abs(best.getY() - at.y)) best = c;
      }
      if (best != null && open <= 4) return best.below();
      return best == null && this.candidates.size() == 1 ? this.candidates.get(0).below() : null;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("fill", "Filled box", true).color("color", "Color", 0xFFFFD700));
   }
}
