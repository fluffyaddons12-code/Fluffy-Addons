package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.features.diana.PanelHud;
import com.fluffyaddons.features.equipment.EquipmentDisplay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

/** Farming Fortune: your real fortune for the crop in hand, what pests take from it, and where it comes from. */
public final class FarmingFortune extends Feature {
   public static final FarmingFortune INSTANCE = new FarmingFortune();
   private static final String ID = "farmingfortune";
   private static final int ACCENT = 0xFFFFAA00;
   /** The breakdown reads item lore, so it is only added up once a second. */
   private static final double[] parts = new double[4];
   private static boolean hadBonus;

   private FarmingFortune() {
      super(ID, "Farming Fortune", "Garden: your true fortune for the crop you hold, the pest bonus and penalty, and where the fortune comes from (needs the Stats tab widget)", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "☘";
   }

   @Override
   public int iconColor() {
      return ACCENT;
   }

   @Override
   public void init() {
      Garden.use(this);
      Garden.everySecond(() -> {
         if (!this.isEnabled()) {
            hadBonus = false;
            return;
         }
         if (Garden.pestWidget) {
            boolean bonus = Garden.pestBonus > 0;
            if (hadBonus && !bonus && Opts.b(ID, "expired", true)) Garden.alert(ID, "§cPest bonus is over", "", 0.7F);
            hadBonus = bonus;
         }
         if (Garden.crop == null || !Opts.b(ID, "breakdown", false)) return;
         parts[0] = Garden.loreFortune(Garden.tool());
         parts[1] = 0.0;
         for (ItemStack i : Garden.armor()) parts[1] += Garden.loreFortune(i);
         parts[2] = 0.0;
         for (ItemStack i : EquipmentDisplay.INSTANCE.worn()) parts[2] += Garden.loreFortune(i);
         parts[3] = Garden.data().upgrades.getOrDefault(Garden.crop, 0) * 5.0;
      });
      PanelHud.register(this, "Farming Fortune", ID, 4, 180, ACCENT, () -> Garden.here && Garden.crop != null, FarmingFortune::panel);
   }

   private static PanelHud.Panel panel(boolean preview) {
      PanelHud.Panel p = new PanelHud.Panel("");
      if (preview) {
         p.row("Wheat fortune", "1,642").row("Pest bonus", "+200", "12m 4s", PanelHud.GOOD);
         if (Opts.b(ID, "breakdown", false)) p.row("Tool", "612").row("Armor", "240").row("Equipment", "110").row("Crop upgrade", "45").row("Pet, skills, other", "435");
         return p;
      }
      Crop c = Garden.crop;
      if (c == null) return null;
      boolean live = Garden.farmingFortune >= 0 && Garden.fortuneCrop == c;
      Double all = Garden.data().fortunes.get(c);
      if (all == null) {
         return p.note(Garden.farmingFortune < 0 ? "Farming Fortune: turn on the Stats tab widget (/widget)" : "Break some " + c.label + " to see its fortune", PanelHud.WARN);
      }
      p.row(c.label + " fortune", Garden.count(all), live ? null : "last seen", live ? PanelHud.VALUE : PanelHud.DIM);
      int cut = Garden.pestPenalty();
      if (cut > 0) p.row(Garden.pests + " pests", "-" + cut + "%", null, 0xFFFF7B7B);
      if (Opts.b(ID, "bonus", true) && Garden.pestWidget) {
         if (Garden.pestBonus > 0) p.row("Pest bonus", "+" + Garden.pestBonus, Garden.time((Garden.pestBonusEnd - System.currentTimeMillis()) / 1000.0), PanelHud.GOOD);
         else p.row("Pest bonus", "Inactive", null, PanelHud.DIM);
      }
      if (Opts.b(ID, "breakdown", false)) {
         double left = all;
         String[] names = {"Tool", "Armor", "Equipment", "Crop upgrade"};
         for (int i = 0; i < names.length; i++) {
            left -= parts[i];
            if (parts[i] > 0.0) p.row(names[i], Garden.count(parts[i]));
         }
         if (left > 0.0 && live) p.row("Pet, skills, other", Garden.count(left));
      }
      return p;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.toggle("bonus", "Pest bonus and its time", true)
            .toggle("expired", "Title when the pest bonus runs out", true)
            .toggle("breakdown", "Show where the fortune comes from", false)
            .header("HUD");
         PanelHud.options(s, ID, 0);
      });
   }
}
