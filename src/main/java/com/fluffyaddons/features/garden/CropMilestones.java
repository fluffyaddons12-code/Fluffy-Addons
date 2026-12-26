package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.features.diana.PanelHud;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;

/** Crop Milestones: how far the crop you farm is to its next milestone, which crop is closest, and your Garden level. */
public final class CropMilestones extends Feature {
   public static final CropMilestones INSTANCE = new CropMilestones();
   private static final String ID = "cropmilestones";
   private static final int ACCENT = 0xFFF6D55C;

   private CropMilestones() {
      super(ID, "Crop Milestones", "Garden: progress and time to your crop's next milestone, the best crops to level next, and your Garden level (open the Crop Milestones menu once)", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "↗";
   }

   @Override
   public int iconColor() {
      return ACCENT;
   }

   @Override
   public void init() {
      Garden.use(this);
      PanelHud.register(this, "Crop Milestones", ID, 4, 60, ACCENT, () -> Garden.here && Garden.crop != null, CropMilestones::panel);
      PanelHud.register(this, "Garden Level", "gardenlevel", 4, 150, 0xFF5BE584, () -> Garden.here && Garden.data().gardenXp >= 0L, preview -> {
         long[] l = Garden.level(preview ? 4000L : Garden.data().gardenXp);
         PanelHud.Panel p = new PanelHud.Panel("Garden Level " + l[0]);
         if (l[2] == 0L) {
            // Past the last level every 10,000 experience is a step of its own.
            p.bar = l[1] % 10_000L / 10_000.0;
            p.barText = Math.round(p.bar * 100.0) + "%";
            p.row("Overflow", Garden.count(l[1]));
            return p;
         }
         p.bar = l[1] / (double)l[2];
         p.barText = Math.round(p.bar * 100.0) + "%";
         if (Opts.b(ID, "levelXp", true)) p.row("Experience", Garden.count(l[1]) + " / " + Garden.count(l[2]));
         return p;
      });
   }

   /** Lets the Farming HUD use the shared Garden numbers. */
   public static void share(Feature hud) {
      Garden.use(hud);
   }

   /** Blocks per second and the next milestone, for the Farming HUD. */
   public static void addLines(List<String> out) {
      Crop c = Garden.crop;
      if (!Garden.here || c == null) return;
      out.add("§fBlocks/s: §a" + String.format(java.util.Locale.ROOT, "%.1f", Garden.blocksPerSecond()));
      Long have = Garden.data().crops.get(c);
      if (have == null) return;
      int tier = c.tier(have);
      long need = c.need(tier + 1);
      out.add("§f" + c.label + " " + (tier + 1) + ": §e" + String.format(java.util.Locale.ROOT, "%.1f%%", (have - c.total(tier)) * 100.0 / need));
   }

   private static PanelHud.Panel panel(boolean preview) {
      Crop c = preview ? Crop.WHEAT : Garden.crop;
      if (c == null) return null;
      Long have = preview ? Long.valueOf(2_300_000L) : Garden.data().crops.get(c);
      if (have == null) return new PanelHud.Panel(c.label).note("Open the Crop Milestones menu once", PanelHud.WARN);
      int tier = c.tier(have);
      long need = c.need(tier + 1);
      long in = have - c.total(tier);
      double speed = preview ? 180.0 : Garden.speed(c);
      PanelHud.Panel p = new PanelHud.Panel(c.label + " " + (tier >= Crop.MAX_TIER ? Crop.MAX_TIER + " (+" + (tier - Crop.MAX_TIER) + ")" : String.valueOf(tier)));
      p.bar = in / (double)need;
      p.barText = String.format(java.util.Locale.ROOT, "%.1f%%", p.bar * 100.0);
      if (Opts.b(ID, "next", true)) p.row("To tier " + (tier + 1), Garden.count(in) + " / " + Garden.count(need));
      if (speed > 0.0) p.row("Time left", Garden.time((need - in) / speed));
      if (Opts.b(ID, "maxed", false) && tier < Crop.MAX_TIER) {
         p.row("To tier " + Crop.MAX_TIER, Garden.count(c.total(Crop.MAX_TIER) - have), speed > 0.0 ? Garden.time((c.total(Crop.MAX_TIER) - have) / speed) : null);
      }
      if (Opts.b(ID, "total", false)) p.row("Harvested", Garden.count(have));
      if (Opts.b(ID, "speed", true) && speed > 0.0) p.row("Crops per minute", Garden.count(speed * 60.0));
      if (Opts.b(ID, "blocks", true)) p.row("Blocks per second", String.format(java.util.Locale.ROOT, "%.1f", preview ? 19.8 : Garden.blocksPerSecond()));
      if (Opts.b(ID, "best", true)) best(p);
      return p;
   }

   /** The crops that reach their next milestone soonest, or give the most Garden experience for the time. */
   private static void best(PanelHud.Panel p) {
      boolean xp = Opts.i(ID, "sort", 0) == 1;
      List<Object[]> list = new ArrayList<>();
      for (Crop c : Crop.ALL) {
         Long have = Garden.data().crops.get(c);
         double speed = Garden.speed(c);
         if (have == null || speed <= 0.0) continue;
         int tier = c.tier(have);
         if (tier >= Crop.MAX_TIER) continue;
         double left = (c.total(tier + 1) - have) / speed;
         int gain = tier + 1 > 30 ? 300 : (tier + 1) * 10;
         list.add(new Object[]{c, left, gain, xp ? left / gain : left, tier + 1});
      }
      if (list.isEmpty()) return;
      list.sort(java.util.Comparator.comparingDouble(o -> (double)o[3]));
      p.note(xp ? "Best for Garden XP" : "Next milestones", PanelHud.LABEL);
      int max = Opts.i(ID, "shown", 3);
      for (int i = 0; i < list.size() && i < max; i++) {
         Object[] o = list.get(i);
         p.row(((Crop)o[0]).label + " " + o[4], Garden.time((double)o[1]), "+" + o[2] + " xp", o[0] == Garden.crop ? PanelHud.GOOD : PanelHud.VALUE);
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.header("Milestone")
            .toggle("blocks", "Blocks per second", true)
            .toggle("next", "Crops to the next tier", true)
            .toggle("speed", "Crops per minute", true)
            .toggle("maxed", "Crops left to the last tier", false)
            .toggle("total", "Crops harvested in all", false)
            .header("Best crops")
            .toggle("best", "Show the best crops", true)
            .dropdown("sort", "Best by", new String[]{"Shortest time", "Garden experience"}, 0)
            .slider("shown", "Crops shown", 1, 10, 1, 3, v -> String.valueOf(Math.round(v)))
            .header("HUD");
         PanelHud.options(s, ID, ACCENT);
         s.header("Garden level HUD").toggle("levelXp", "Experience numbers", true);
         PanelHud.options(s, "gardenlevel", 0xFF5BE584);
      });
   }
}
