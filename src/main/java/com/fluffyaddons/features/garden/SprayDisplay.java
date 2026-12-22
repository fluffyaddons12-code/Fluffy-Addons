package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.features.diana.PanelHud;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.screens.Screen;

/** Spray Display: what each plot is sprayed with and for how long. */
public final class SprayDisplay extends Feature {
   public static final SprayDisplay INSTANCE = new SprayDisplay();
   private static final String ID = "spraydisplay";
   private static final int ACCENT = 0xFF7BC7FF;

   private SprayDisplay() {
      super(ID, "Spray Display", "Garden: shows the Sprayonator effect of the plot you're in, the other sprayed plots, and tells you when one runs out", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "≋";
   }

   @Override
   public int iconColor() {
      return ACCENT;
   }

   @Override
   public void init() {
      Garden.use(this);
      Garden.everySecond(() -> {
         if (!this.isEnabled() || Garden.data().sprays.isEmpty()) return;
         long now = System.currentTimeMillis();
         Garden.data().sprays.entrySet().removeIf(e -> {
            if (e.getValue().until > now) return false;
            Garden.changed();
            // One that ran out while you were away is no news.
            if (now - e.getValue().until < 5000L && Opts.b(ID, "expired", true)) {
               Garden.alert(ID, "§eSpray is over", "§7Plot §b" + Garden.plotName(e.getKey()) + " §7(" + e.getValue().type + ")", 0.8F);
            }
            return true;
         });
      });
      PanelHud.register(this, "Sprays", ID, 160, 165, ACCENT,
         () -> Garden.here && (!Garden.data().sprays.isEmpty() || Opts.b(ID, "none", true) && Garden.plotHere() > 0), SprayDisplay::panel);
   }

   private static PanelHud.Panel panel(boolean preview) {
      PanelHud.Panel p = new PanelHud.Panel("Sprays");
      if (preview) return p.row("This plot", "Compost", "21m 4s").row("Plot 7", "Dung", "4m 10s");
      long now = System.currentTimeMillis();
      int here = Garden.plotHere();
      Garden.Spray mine = Garden.data().sprays.get(here);
      if (mine != null) p.row("This plot", mine.type, Garden.time((mine.until - now) / 1000.0), PanelHud.GOOD);
      else if (here > 0 && Opts.b(ID, "none", true)) p.row("This plot", "Not sprayed", null, PanelHud.WARN);
      if (!Opts.b(ID, "all", true)) return p;
      List<Map.Entry<Integer, Garden.Spray>> list = new ArrayList<>(Garden.data().sprays.entrySet());
      list.sort(java.util.Comparator.comparingLong(e -> e.getValue().until));
      for (Map.Entry<Integer, Garden.Spray> e : list) {
         if (e.getKey() != here && e.getValue().until > now) p.row("Plot " + Garden.plotName(e.getKey()), e.getValue().type, Garden.time((e.getValue().until - now) / 1000.0));
      }
      return p;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.toggle("all", "Show the other sprayed plots", true)
            .toggle("none", "Say when this plot isn't sprayed", true)
            .toggle("expired", "Title when a spray runs out", true)
            .header("HUD");
         PanelHud.options(s, ID, ACCENT);
      });
   }
}
