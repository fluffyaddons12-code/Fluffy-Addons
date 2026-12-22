package com.fluffyaddons.features.foraging;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Hideonleaf Finder: leads you along the known Hideonleaf spots on Galatea and makes the ones you find glow. */
public final class HideonleafFinder extends Feature {
   private static final String ID = "hideonleaffinder";
   /** Known spots, from SkyHanni-REPO's Galatea map (MIT). */
   private static final int[][] SPOTS = {
      {-699, 121, 18}, {-602, 114, 14}, {-590, 114, 38}, {-712, 120, 82}, {-618, 97, 95}, {-622, 119, 40},
      {-705, 95, 77}, {-745, 120, -14}, {-761, 120, -15}, {-670, 115, -77}, {-559, 125, 78}, {-634, 116, 54},
      {-742, 115, -42}, {-719, 97, 25}, {-707, 118, 63}, {-699, 113, -68}, {-693, 120, 86}, {-595, 114, 23},
      {-677, 121, 63}, {-676, 132, -77}, {-533, 122, 41}, {-582, 98, 58}, {-562, 109, 18}, {-541, 115, -32},
      {-550, 117, -33}, {-610, 114, -36}, {-630, 117, -39}, {-672, 116, -72}, {-668, 119, 86}, {-632, 90, 42},
      {-561, 122, -3}, {-542, 123, -13}, {-676, 127, -61}, {-666, 89, 48}, {-727, 95, 29}, {-603, 100, 21},
      {-593, 96, 39}, {-625, 97, 63}, {-660, 98, 63}, {-688, 96, 56}, {-550, 120, -4}, {-593, 96, 83},
      {-593, 97, 91}, {-698, 103, 32}, {-612, 104, -7}, {-578, 128, 24}, {-589, 124, -52}, {-595, 121, -46},
      {-582, 119, -47}, {-536, 123, 70}, {-597, 114, -39}
   };
   /** Close enough to see whether a Hideonleaf is there. */
   private static final double CHECK_SQ = 12.0 * 12.0;
   /** After SPOTS: the constructor needs its length. */
   public static final HideonleafFinder INSTANCE = new HideonleafFinder();
   private final long[] checkedAt = new long[SPOTS.length];
   private int target = -1;
   private int tick;
   private KeyMapping skip;

   private HideonleafFinder() {
      super(ID, "Hideonleaf Finder", "Marks the next Hideonleaf spot on Galatea, skips the empty ones and makes Hideonleafs glow", Category.FORAGING, false);
   }

   @Override
   public String icon() {
      return "☘";
   }

   @Override
   public void init() {
      this.skip = KeyMappingHelper.registerKeyMapping(
         new KeyMapping("key.fluffyaddons.hideonleaf.skip", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), FluffyAddons.KEY_CATEGORY));
      ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         int t = this.target;
         Minecraft mc = Minecraft.getInstance();
         if (t < 0 || mc.player == null || !Opts.b(ID, "guide", true) || !this.isEnabled()) return;
         int[] p = SPOTS[t];
         int rgb = Palette.rgb(Opts.color(ID, "color", 18));
         AABB box = new AABB(p[0], p[1], p[2], p[0] + 1, p[1] + 1, p[2] + 1);
         WorldBoxes.filled(ctx, box, 0x50000000 | rgb, true);
         WorldBoxes.outline(ctx, box, 0xFF000000 | rgb, 2.0F, true);
         double d = Math.sqrt(mc.player.distanceToSqr(p[0] + 0.5, p[1], p[2] + 0.5));
         // Scaled with distance, so it stays readable from across the island.
         WorldBoxes.text(ctx, new Vec3(p[0] + 0.5, p[1] + 1.8, p[2] + 0.5), "Hideonleaf \u00a77" + (int)d + "m", rgb, (float)Math.max(1.2, d / 12.0), true);
      });
   }

   private void onTick(Minecraft mc) {
      while (this.skip.consumeClick()) if (this.target >= 0) this.checkedAt[this.target] = System.currentTimeMillis();
      if (++this.tick % 5 != 0) return;
      if (mc.level == null || mc.player == null || !this.isEnabled() || !Forest.galatea()) {
         this.target = -1;
         Forest.glow(ID, Map.of());
         return;
      }
      Map<Integer, Integer> glow = new HashMap<>();
      int color = Palette.rgb(Opts.color(ID, "color", 18));
      long now = System.currentTimeMillis();
      long again = Opts.i(ID, "again", 60) * 1000L;
      boolean here = false;
      for (Entity e : mc.level.entitiesForRendering()) {
         if (!(e instanceof Shulker s) || !s.isAlive() || s.getColor() != DyeColor.GREEN) continue;
         glow.put(s.getId(), color);
         if (this.target >= 0 && s.distanceToSqr(center(this.target)) < 9.0) here = true;
      }
      Forest.glow(ID, Opts.b(ID, "glow", true) ? glow : Map.of());
      if (this.target >= 0 && !here && center(this.target).distanceToSqr(mc.player.getEyePosition()) < CHECK_SQ) this.checkedAt[this.target] = now;
      if (this.target >= 0 && now - this.checkedAt[this.target] >= again) return;
      int best = -1;
      double bestD = Double.MAX_VALUE;
      for (int i = 0; i < SPOTS.length; i++) {
         if (now - this.checkedAt[i] < again) continue;
         double d = center(i).distanceToSqr(mc.player.position());
         if (d < bestD) {
            bestD = d;
            best = i;
         }
      }
      this.target = best;
   }

   private static Vec3 center(int i) {
      return new Vec3(SPOTS[i][0] + 0.5, SPOTS[i][1] + 0.5, SPOTS[i][2] + 0.5);
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.target = -1;
      Forest.glow(ID, Map.of());
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("guide", "Mark the next spot", true)
         .toggle("glow", "Glow", true)
         .color("color", "Colour", 18)
         .slider("again", "Check an empty spot again after", 30, 600, 30, 60, v -> Math.round(v) + "s")
         .key("Skip this spot", this.skip));
   }
}
