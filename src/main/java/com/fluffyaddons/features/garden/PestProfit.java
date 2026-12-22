package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.diana.PanelHud;
import com.fluffyaddons.features.itemvalue.ItemValue;
import com.fluffyaddons.features.profittracker.ProfitTracker;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.screens.Screen;

/** Pest Profit Tracker: pests killed, what they dropped and what it is worth, for this session or in all. */
public final class PestProfit extends Feature {
   public static final PestProfit INSTANCE = new PestProfit();
   private static final String ID = "pestprofit";
   private static final int ACCENT = 0xFF5BE584;
   private static final String[] VIEWS = {"Session", "Total"};
   private static final Pattern KILL = Pattern.compile("^You received (?:([\\d,]+)x )?(.+?) for killing an? (.+?)!");
   private static final Pattern RARE = Pattern.compile("^(?:RARE|PET) DROP! (?:You dropped )?(?:([\\d,]+)x )?(.+?)(?: x([\\d,]+))?(?: \\(.*)?!?$");
   private static final Pattern PET = Pattern.compile("\\b(?:Rat|Slug)$");
   /** Rare drops without a vacuum in hand only count this soon after a kill. */
   private static final long NEAR_KILL_MS = 5_000L;

   public static final class Stats {
      public Map<String, Integer> kills = new HashMap<>();
      public Map<String, Integer> items = new HashMap<>();
      public long activeMs;

      int pests() {
         int n = 0;
         for (int v : this.kills.values()) n += v;
         return n;
      }
   }

   /** Saved in pest_profit.json. */
   public static final class Data {
      public Stats total = new Stats();
      public int view;
   }

   private static Data data;
   private static Stats session = new Stats();
   private static long lastAt;
   private static long lastTick;
   private static boolean dirty;

   private PestProfit() {
      super(ID, "Pest Profit Tracker", "Garden: counts pest kills and drops, and shows what they are worth in all and per hour", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "☠";
   }

   @Override
   public int iconColor() {
      return ACCENT;
   }

   private static Data data() {
      if (data == null) {
         data = JsonConfig.load("pest_profit", Data.class, Data::new);
         if (data.total == null) data.total = new Stats();
      }
      return data;
   }

   private static void save() {
      dirty = false;
      JsonConfig.save("pest_profit", data());
   }

   @Override
   public void init() {
      Garden.use(this);
      PanelHud hud = PanelHud.register(this, "Pest Profit", ID, 160, 190, ACCENT, () -> {
         if (!Garden.here) return false;
         int min = Opts.i(ID, "idle", 3);
         return min == 0 || Garden.vacuum() || System.currentTimeMillis() - lastAt < min * 60_000L;
      }, PestProfit::panel).onBadge(() -> {
         data().view = 1 - data().view;
         save();
      }).onReset(() -> {
         if (data().view == 1) {
            data().total = new Stats();
            save();
         } else {
            session = new Stats();
         }
      });
      Garden.everySecond(() -> {
         long now = System.currentTimeMillis();
         // Time only runs while you hunt: two minutes after the last pest it stops.
         if (this.isEnabled() && lastAt > 0L && now - lastAt < 120_000L && now - lastTick < 5000L) {
            session.activeMs += now - lastTick;
            data().total.activeMs += now - lastTick;
            dirty = true;
         } else if (dirty) {
            save();
         }
         lastTick = now;
      });
      ChatBus.listen((message, overlay) -> {
         if (overlay || !Garden.here || !this.isEnabled()) return;
         String text = PlainText.trimmed(message);
         long now = System.currentTimeMillis();
         if (text.startsWith("You received ")) {
            Matcher m = KILL.matcher(text);
            if (!m.find()) return;
            String item = m.group(2);
            String pest = m.group(3);
            // Field Mice and Lunar Moths send a line for every drop; one of them stands for the kill.
            boolean kill = pest.equals("Field Mouse") ? item.equals("Dung") : pest.equals("Lunar Moth") ? item.equals("Enchanted Sunflower") : !item.equals("Overclocker 3000");
            add(item, count(m.group(1)));
            if (kill) {
               session.kills.merge(pest, 1, Integer::sum);
               data().total.kills.merge(pest, 1, Integer::sum);
            }
         } else if (text.startsWith("RARE DROP!") || text.startsWith("PET DROP!")) {
            if (now - lastAt > NEAR_KILL_MS && !Garden.vacuum() || text.contains("You dropped")) return;
            Matcher m = RARE.matcher(text);
            if (!m.find()) return;
            String item = m.group(2).trim();
            if (text.startsWith("PET") && !PET.matcher(item).find()) return;
            add(item, count(m.group(1) != null ? m.group(1) : m.group(3)));
         } else {
            return;
         }
         lastAt = now;
         save();
         hud.refresh();
      });
   }

   private static int count(String s) {
      return s == null ? 1 : (int)Garden.number(s);
   }

   private static void add(String item, int n) {
      session.items.merge(item, n, Integer::sum);
      data().total.items.merge(item, n, Integer::sum);
   }

   private static double price(String name) {
      Map<String, String> ids = ProfitTracker.names();
      String id = ids == null ? null : ids.get(name.toLowerCase(Locale.ROOT));
      if (id == null) return 0.0;
      return Math.max(ProfitTracker.npc(id), ItemValue.unitPrice(id, Opts.i(ID, "price", 0) == 1));
   }

   private static PanelHud.Panel panel(boolean preview) {
      PanelHud.Panel p = new PanelHud.Panel("Pest Profit");
      p.badge = VIEWS[data().view == 1 ? 1 : 0];
      if (preview) {
         return p.row("64x Enchanted Potato", "42K").row("2x Dung", "8K").row("Pests", "21").row("Profit", "1.2M", null, PanelHud.GOOD).row("Per hour", "3.4M");
      }
      Stats s = data().view == 1 ? data().total : session;
      List<Object[]> rows = new ArrayList<>();
      double sum = 0.0;
      for (Map.Entry<String, Integer> e : s.items.entrySet()) {
         double v = e.getValue() * price(e.getKey());
         sum += v;
         rows.add(new Object[]{e.getValue() + "x " + e.getKey(), v});
      }
      rows.sort((a, b) -> Double.compare((double)b[1], (double)a[1]));
      int max = Opts.i(ID, "shown", 6);
      for (int i = 0; i < rows.size() && i < max; i++) p.row((String)rows.get(i)[0], ItemValue.shortNum((double)rows.get(i)[1]));
      if (rows.size() > max) p.note("+" + (rows.size() - max) + " more", PanelHud.DIM);
      p.row("Pests", String.valueOf(s.pests()));
      if (Opts.b(ID, "kinds", false)) {
         List<Map.Entry<String, Integer>> kinds = new ArrayList<>(s.kills.entrySet());
         kinds.sort((a, b) -> b.getValue() - a.getValue());
         for (Map.Entry<String, Integer> e : kinds) p.row("  " + e.getKey(), String.valueOf(e.getValue()), null, PanelHud.LABEL);
      }
      p.row("Profit", ItemValue.shortNum(sum), null, PanelHud.GOOD);
      if (Opts.b(ID, "hour", true) && s.activeMs > 60_000L) p.row("Per hour", ItemValue.shortNum(sum * 3_600_000.0 / s.activeMs));
      return p;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.dropdown("price", "Prices", new String[]{"Instant sell", "Sell offer"}, 0)
            .slider("shown", "Drops shown", 1, 20, 1, 6, v -> String.valueOf(Math.round(v)))
            .toggle("kinds", "Kills of every pest", false)
            .toggle("hour", "Profit per hour", true)
            .slider("idle", "Hide after the last pest", 0, 30, 1, 3, v -> v < 0.5 ? "Never" : Math.round(v) + " min")
            .header("HUD");
         PanelHud.options(s, ID, ACCENT);
         PanelHud.clickRow(s, "Session or Total");
      });
   }
}
