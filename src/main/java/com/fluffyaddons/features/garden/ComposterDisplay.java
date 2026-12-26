package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.TabLines;
import java.util.ArrayList;
import java.util.List;

/** Composter Display: the Garden's composter tab widget (time left, organic matter, fuel, stored compost). */
public final class ComposterDisplay extends Feature {
   public static final ComposterDisplay INSTANCE = new ComposterDisplay();

   private ComposterDisplay() {
      super("composterdisplay", "Composter Display", "Shows the Garden composter's time left, organic matter, fuel and stored compost on screen (needs the Composter tab widget on)", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "♻";
   }

   /** Saved HUD position. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos pos = new HudPos(0.01F, 0.40F);

      static Cfg get() {
         if (instance == null) instance = JsonConfig.load("composter", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         JsonConfig.save("composter", this);
      }
   }

   @Override
   public void init() {
      TextHud.register("Composter", "composterdisplay", () -> Cfg.get().pos, new HudPos(0.01F, 0.40F), () -> this.isEnabled() && (com.fluffyaddons.core.util.Skyblock.area().contains("Garden")), () -> Cfg.get().save(), () -> true, () -> 130, preview -> {
         List<String> out = new ArrayList<>(TabLines.widget("Composter"));
         if (out.isEmpty() && preview) return List.of("§7Time Left: §e12m 4s", "§7Stored Compost: §a6", "§7Organic Matter: §e40k", "§7Fuel: §225k");
         // The widget's own "Composter:" line says nothing.
         if (!out.isEmpty()) out.remove(0);
         for (int i = 0; i < out.size(); i++) {
            String p = Skyblock.strip(out.get(i));
            if (p.contains("INACTIVE") || p.contains("Time Left: 0s")) out.set(i, out.get(i) + " §c§l!");
         }
         return out;
      });
   }
}
