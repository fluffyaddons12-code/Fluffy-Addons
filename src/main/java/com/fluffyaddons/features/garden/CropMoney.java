package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.features.diana.PanelHud;
import com.fluffyaddons.features.itemvalue.ItemValue;
import com.fluffyaddons.features.profittracker.ProfitTracker;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** Crop Money per Hour: what the crop you farm is worth in an hour, with armour drops, next to your other crops. */
public final class CropMoney extends Feature {
   public static final CropMoney INSTANCE = new CropMoney();
   private static final String ID = "cropmoney";
   private static final int ACCENT = 0xFFFFD166;
   private static final Pattern PIECE = Pattern.compile("^(MELON|CROPIE|SQUASH|FERMENTO|HELIANTHUS)_(?:HELMET|CHESTPLATE|LEGGINGS|BOOTS)$");
   private static final String[] FORM = {"plain", "enchanted", "compact"};

   private CropMoney() {
      super(ID, "Crop Money per Hour", "Garden: how many coins per hour your crop makes with Bazaar prices, compared with your other crops", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "$";
   }

   @Override
   public int iconColor() {
      return ACCENT;
   }

   @Override
   public void init() {
      Garden.use(this);
      PanelHud.register(this, "Crop Money per Hour", ID, 4, 200, ACCENT, () -> Garden.here && Garden.crop != null, CropMoney::panel);
   }

   private static double price(String id) {
      return switch (Opts.i(ID, "price", 0)) {
         case 1 -> ItemValue.unitPrice(id, true);
         case 2 -> ProfitTracker.npc(id);
         default -> ItemValue.unitPrice(id, false);
      };
   }

   /** The best price for one crop, and which form gives it. */
   static double[] best(Crop c) {
      double best = 0.0;
      int form = 0;
      int size = 1;
      for (int i = 0; i < c.items.length; i++, size *= 160) {
         double v = price(c.items[i]) / size;
         if (v > best) {
            best = v;
            form = i;
         }
      }
      return new double[]{best, form};
   }

   /** Pieces of armour that make rare crops drop, counted from the tier the crop needs. */
   static int pieces(int special) {
      int n = 0;
      for (ItemStack s : Garden.armor()) {
         Matcher m = PIECE.matcher(ItemData.id(s));
         if (m.find() && List.of(Crop.ARMOR).indexOf(m.group(1)) >= special) n++;
      }
      return n;
   }

   private static boolean bountiful() {
      CompoundTag t = ItemData.tag(Garden.tool());
      return t != null && t.getStringOr("modifier", "").equals("bountiful");
   }

   /** Coins per hour from the crop itself. */
   private static double hourly(Crop c, double speed) {
      double kept = speed;
      // Replenish takes one crop from every block to plant it again.
      if (c.replenish && Opts.b(ID, "replenish", true)) kept -= c == Garden.crop ? Garden.blocksPerSecond() : 19.9;
      double coins = Math.max(0.0, kept) * best(c)[0];
      if (c == Crop.WHEAT) coins += speed * 1.5 * Math.max(price("SEEDS"), price("ENCHANTED_SEEDS") / 160.0);
      return coins * 3600.0;
   }

   private static PanelHud.Panel panel(boolean preview) {
      PanelHud.Panel p = new PanelHud.Panel("Money per Hour");
      if (preview) return p.row("Wheat", "4.2M", Opts.b(ID, "form", true) ? "compact" : null).row("Cropie", "310K").row("Total", "4.5M", null, PanelHud.GOOD);
      Crop c = Garden.crop;
      if (c == null) return null;
      double speed = Garden.speed(c);
      if (speed <= 0.0) return p.note("Farm for a few seconds", PanelHud.LABEL);
      double sum = hourly(c, speed);
      boolean more = false;
      p.row(c.label, ItemValue.shortNum(sum), Opts.b(ID, "form", true) ? FORM[(int)best(c)[1]] : null);
      if (Opts.b(ID, "armor", true)) {
         double chance = Crop.CHANCE[c.special][Math.min(4, pieces(c.special))];
         if (chance > 0.0) {
            double v = chance / 100.0 * Garden.blocksPerSecond() * 3600.0 * price(Crop.SPECIAL[c.special]);
            sum += v;
            more = true;
            p.row(RareCrops.pretty(Crop.SPECIAL[c.special]), ItemValue.shortNum(v));
         }
      }
      if (bountiful()) {
         double v = speed * 0.2 * 3600.0;
         sum += v;
         more = true;
         p.row("Bountiful", ItemValue.shortNum(v));
      }
      // With one source the total is the line above.
      if (more) p.row("Total", ItemValue.shortNum(sum), null, PanelHud.GOOD);
      if (Opts.b(ID, "others", true)) others(p, c);
      return p;
   }

   private static void others(PanelHud.Panel p, Crop now) {
      List<Object[]> list = new ArrayList<>();
      for (Crop c : Crop.ALL) {
         double speed = c == now ? 0.0 : Garden.speed(c);
         if (speed > 0.0) list.add(new Object[]{c.label, hourly(c, speed)});
      }
      if (list.isEmpty()) return;
      list.sort((a, b) -> Double.compare((double)b[1], (double)a[1]));
      p.note("Your other crops", PanelHud.LABEL);
      int max = Opts.i(ID, "shown", 3);
      for (int i = 0; i < list.size() && i < max; i++) p.row((String)list.get(i)[0], ItemValue.shortNum((double)list.get(i)[1]));
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.dropdown("price", "Prices", new String[]{"Bazaar instant sell", "Bazaar sell offer", "NPC"}, 0)
            .toggle("replenish", "Take off crops used by Replenish", true)
            .toggle("form", "Show which form sells best", true)
            .toggle("armor", "Count rare crops from your armor", true)
            .toggle("others", "Compare with your other crops", true)
            .slider("shown", "Other crops shown", 1, 12, 1, 3, v -> String.valueOf(Math.round(v)))
            .header("HUD");
         PanelHud.options(s, ID, ACCENT);
      });
   }
}
