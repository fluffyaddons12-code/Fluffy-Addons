package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.diana.PanelHud;
import com.fluffyaddons.features.itemvalue.ItemValue;
import com.fluffyaddons.features.profittracker.ProfitTracker;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.util.ChatBus;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.screens.Screen;

/** Rare Crops: counts the rare crops your armour and tools drop, and what your Dicer rolls. */
public final class RareCrops extends Feature {
   public static final RareCrops INSTANCE = new RareCrops();
   private static final String ID = "rarecrops";
   private static final int ACCENT = 0xFFC9BCFB;
   private static final String[] VIEWS = {"Session", "Total"};
   private static final Pattern CROP = Pattern.compile("^(?:VERY )?RARE CROP! (.+?)(?: \\(.*)?$");
   private static final Pattern DICER = Pattern.compile("^(UNCOMMON|RARE|CRAZY RARE|PRAY TO RNGESUS) DROP! You dropped ([\\d,]+)x (.+?)!");

   public static final class Counts {
      public Map<String, Integer> crops = new HashMap<>();
      /** Dicer drops by rarity. */
      public Map<String, Integer> dicer = new HashMap<>();
      /** Items the Dicer gave, by name. */
      public Map<String, Integer> items = new HashMap<>();
   }

   /** Saved in rare_crops.json. */
   public static final class Data {
      public Counts total = new Counts();
      public int view;
   }

   private static Data data;
   private static Counts session = new Counts();
   private static long lastAt;

   private RareCrops() {
      super(ID, "Rare Crops", "Counts Cropie, Squash, Fermento, Helianthus and other rare crop drops, and your Melon and Pumpkin Dicer drops", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "✦";
   }

   @Override
   public int iconColor() {
      return ACCENT;
   }

   private static Data data() {
      if (data == null) {
         data = JsonConfig.load("rare_crops", Data.class, Data::new);
         if (data.total == null) data.total = new Counts();
      }
      return data;
   }

   private static void save() {
      JsonConfig.save("rare_crops", data());
   }

   static String pretty(String id) {
      return id.charAt(0) + id.substring(1).toLowerCase(Locale.ROOT);
   }

   @Override
   public void init() {
      Garden.use(this);
      PanelHud hud = PanelHud.register(this, "Rare Crops", ID, 4, 220, ACCENT,
         () -> Garden.here && (Garden.crop != null || System.currentTimeMillis() - lastAt < 60_000L), RareCrops::panel)
         .onBadge(() -> {
            data().view = 1 - data().view;
            save();
         })
         .onReset(() -> {
            if (data().view == 1) {
               data().total = new Counts();
               save();
            } else {
               session = new Counts();
            }
         });
      ChatBus.listen((message, overlay) -> {
         if (overlay || !Garden.here || !this.isEnabled()) return;
         String text = PlainText.trimmed(message);
         if (!text.contains("RARE CROP!") && !text.contains("DROP! You dropped")) return;
         Matcher m = CROP.matcher(text);
         if (m.find()) {
            count(c -> c.crops, m.group(1), 1);
         } else {
            m = DICER.matcher(text);
            if (!m.find()) return;
            String rarity = m.group(1);
            count(c -> c.dicer, rarity, 1);
            count(c -> c.items, m.group(3), (int)Garden.number(m.group(2)));
         }
         lastAt = System.currentTimeMillis();
         save();
         hud.refresh();
      });
   }

   private static void count(java.util.function.Function<Counts, Map<String, Integer>> of, String key, int n) {
      of.apply(session).merge(key, n, Integer::sum);
      of.apply(data().total).merge(key, n, Integer::sum);
   }

   private static double value(String name) {
      Map<String, String> ids = ProfitTracker.names();
      String id = ids == null ? null : ids.get(name.toLowerCase(Locale.ROOT));
      return id == null ? 0.0 : Math.max(ItemValue.unitPrice(id, false), ProfitTracker.npc(id));
   }

   private static PanelHud.Panel panel(boolean preview) {
      PanelHud.Panel p = new PanelHud.Panel("Rare Crops");
      p.badge = VIEWS[data().view == 1 ? 1 : 0];
      if (preview) return p.row("Cropie", "12").row("Fermento", "3").row("Dicer rare", "8").row("Worth", "1.4M", null, PanelHud.GOOD);
      Counts c = data().view == 1 ? data().total : session;
      double worth = 0.0;
      List<Map.Entry<String, Integer>> crops = new ArrayList<>(c.crops.entrySet());
      crops.sort((a, b) -> b.getValue() - a.getValue());
      int shown = 0;
      int max = Opts.i(ID, "shown", 6);
      for (Map.Entry<String, Integer> e : crops) {
         worth += e.getValue() * value(e.getKey());
         if (shown++ < max) p.row(e.getKey(), Garden.count(e.getValue()));
      }
      if (Opts.b(ID, "dicer", true) && !c.dicer.isEmpty()) {
         p.note("Dicer drops", PanelHud.LABEL);
         for (String r : new String[]{"UNCOMMON", "RARE", "CRAZY RARE", "PRAY TO RNGESUS"}) {
            Integer n = c.dicer.get(r);
            if (n != null) p.row(r.equals("PRAY TO RNGESUS") ? "RNGesus" : pretty(r), Garden.count(n));
         }
         for (Map.Entry<String, Integer> e : c.items.entrySet()) {
            worth += e.getValue() * value(e.getKey());
            p.row(e.getKey(), Garden.count(e.getValue()));
         }
      }
      if (crops.isEmpty() && c.dicer.isEmpty()) return p.note("No drops yet", PanelHud.DIM);
      if (Opts.b(ID, "worth", true) && worth > 0.0) p.row("Worth", ItemValue.shortNum(worth), null, PanelHud.GOOD);
      return p;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.toggle("dicer", "Dicer drops", true)
            .toggle("worth", "What the drops are worth", true)
            .slider("shown", "Rare crops shown", 1, 20, 1, 6, v -> String.valueOf(Math.round(v)))
            .header("HUD");
         PanelHud.options(s, ID, ACCENT);
         PanelHud.clickRow(s, "Session or Total");
      });
   }
}
