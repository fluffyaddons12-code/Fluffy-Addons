package com.fluffyaddons.features.foraging;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.itemvalue.ItemValue;
import com.fluffyaddons.features.profittracker.ProfitTracker;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

/**
 * Foraging Tracker: what your tree gifts gave you, with profit per hour. The gift's chat format follows SkyHanni's
 * Foraging Tracker (LGPL-2.1).
 */
public final class ForagingTracker extends Feature {
   public static final ForagingTracker INSTANCE = new ForagingTracker();
   private static final String ID = "foragingtracker";
   private static final String[] VIEWS = {"Session", "Total"};
   private static final Pattern HELPED = Pattern.compile("You helped cut ([\\d.]+)% of the (.+) Tree\\.?");
   private static final Pattern TIMBER = Pattern.compile("TIMBER! You felled the entire .+ Tree!");
   private static final Pattern REWARD = Pattern.compile("(\\S.*?)\\s+(?:x?(?:0-)?([\\d,]+)|\\(([\\d.]+)%\\))");
   private static final Pattern BONUS = Pattern.compile("(\\S.*?) \\([\\d.]+%\\)");
   private static final Pattern BOOK = Pattern.compile("Enchanted Book \\((.+) ([IVXLC]+)\\)");
   /** Gifts further apart than this don't count as time spent foraging. */
   private static final long BREAK_MS = 120_000L;

   static final class Stats {
      Map<String, Long> items = new HashMap<>();
      long gifts;
      long whole;
      long foragingXp;
      long hotfXp;
      long whispers;
      long ms;
   }

   private static Stats total;
   private Stats session = new Stats();
   private boolean open;
   private boolean bonus;
   private long openedAt;
   private long lastGift;
   private long savedAt;
   private boolean dirty;
   private List<String> cache = List.of();
   private long cachedAt;

   private ForagingTracker() {
      super(ID, "Foraging Tracker", "Tracks your tree gifts: drops, experience, Forest Whispers and profit per hour", Category.FORAGING, false);
   }

   @Override
   public String icon() {
      return "$";
   }

   private static Stats total() {
      if (total == null) {
         total = JsonConfig.load(ID, Stats.class, Stats::new);
         if (total.items == null) total.items = new HashMap<>();
      }
      return total;
   }

   @Override
   public void init() {
      ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled() && Forest.trees()) this.onChat(message);
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (this.dirty && System.currentTimeMillis() - this.savedAt > 30_000L) this.save();
      });
      ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
         if (this.dirty) this.save();
      });
      Forest.hud(this, "Foraging Tracker", 0.01F, 0.25F, preview -> {
         if (preview) return build(sample(), "Session");
         if (!Forest.trees()) return List.of();
         long now = System.currentTimeMillis();
         if (now - this.cachedAt > 500L) {
            this.cachedAt = now;
            int view = Opts.i(ID, "view", 0);
            Stats s = view == 1 ? total() : this.session;
            this.cache = s.gifts == 0L ? List.of() : build(s, VIEWS[view == 1 ? 1 : 0]);
         }
         return this.cache;
      });
   }

   private void save() {
      this.dirty = false;
      this.savedAt = System.currentTimeMillis();
      JsonConfig.save(ID, total());
   }

   private static Stats sample() {
      Stats s = new Stats();
      s.items.put("FIG_LOG", 5120L);
      s.items.put("ENCHANTED_FIG_LOG", 96L);
      s.gifts = 48L;
      s.whole = 6L;
      s.whispers = 14_400L;
      s.foragingXp = 512_000L;
      s.ms = 1_800_000L;
      return s;
   }

   private void onChat(Component message) {
      String l = PlainText.trimmed(message);
      if (l.isEmpty()) return;
      long now = System.currentTimeMillis();
      if (l.equals("TREE GIFT")) {
         this.open = true;
         this.bonus = false;
         this.openedAt = now;
         return;
      }
      if (TIMBER.matcher(l).matches()) {
         this.session.whole++;
         total().whole++;
         this.dirty = true;
         return;
      }
      if (!this.open) return;
      if (l.startsWith("▬▬▬") || now - this.openedAt > 5000L) {
         this.open = false;
         return;
      }
      if (l.equals("BONUS GIFT")) {
         this.bonus = true;
         return;
      }
      if (HELPED.matcher(l).matches()) {
         long gap = now - this.lastGift;
         if (this.lastGift != 0L && gap < BREAK_MS) {
            this.session.ms += gap;
            total().ms += gap;
         }
         this.lastGift = now;
         this.session.gifts++;
         total().gifts++;
         this.dirty = true;
         return;
      }
      if (l.contains("rewards gained!")) {
         List<String> hover = new ArrayList<>();
         hovers(message, hover);
         for (String h : hover) for (String line : h.split("\n")) this.reward(line.trim());
         return;
      }
      if (this.bonus) {
         Matcher m = BONUS.matcher(l);
         if (m.matches()) this.item(m.group(1), 1L);
      }
   }

   private static void hovers(Component c, List<String> out) {
      if (c.getStyle().getHoverEvent() instanceof HoverEvent.ShowText st) {
         String t = Skyblock.strip(st.value().getString());
         if (!out.contains(t)) out.add(t);
      }
      for (Component s : c.getSiblings()) hovers(s, out);
   }

   private void reward(String line) {
      Matcher m = REWARD.matcher(line);
      if (!m.matches()) return;
      long n = m.group(2) == null ? 1L : Long.parseLong(m.group(2).replace(",", ""));
      Stats t = total();
      switch (m.group(1)) {
         case "Foraging Experience" -> {
            this.session.foragingXp += n;
            t.foragingXp += n;
         }
         case "HOTF Experience" -> {
            this.session.hotfXp += n;
            t.hotfXp += n;
         }
         case "Forest Whispers" -> {
            this.session.whispers += n;
            t.whispers += n;
         }
         default -> this.item(m.group(1), n);
      }
   }

   private void item(String name, long n) {
      String id = id(name);
      this.session.items.merge(id, n, Long::sum);
      total().items.merge(id, n, Long::sum);
      this.dirty = true;
   }

   /** Price-list key of a drop's display name. */
   private static String id(String name) {
      Matcher m = BOOK.matcher(name);
      if (m.matches()) return m.group(1).toUpperCase(Locale.ROOT).replace(' ', '_').replace("'", "") + ";" + roman(m.group(2));
      if (name.endsWith(" Shard")) return Shards.product(name.substring(0, name.length() - 6));
      Map<String, String> names = ProfitTracker.names();
      String id = names == null ? null : names.get(name.toLowerCase(Locale.ROOT));
      return id != null ? id : name.toUpperCase(Locale.ROOT).replace(' ', '_');
   }

   private static int roman(String s) {
      int out = 0;
      int last = 0;
      for (int i = s.length() - 1; i >= 0; i--) {
         int v = switch (s.charAt(i)) {
            case 'I' -> 1;
            case 'V' -> 5;
            case 'X' -> 10;
            case 'L' -> 50;
            default -> 100;
         };
         out += v < last ? -v : v;
         last = v;
      }
      return out;
   }

   private static double price(String id) {
      boolean offer = Opts.b(ID, "offer", false);
      double p = ItemValue.unitPrice(id, offer);
      // Ultimate enchants carry their prefix in the price lists but not in chat.
      return p == 0.0 && id.contains(";") ? ItemValue.unitPrice("ULTIMATE_" + id, offer) : p;
   }

   private static String label(String id) {
      String s = id.startsWith("SHARD_") ? id.substring(6) + " Shard" : id.replace(';', ' ');
      StringBuilder out = new StringBuilder();
      for (String w : s.split("[_ ]+")) {
         if (w.isEmpty()) continue;
         if (!out.isEmpty()) out.append(' ');
         out.append(w.charAt(0)).append(w.substring(1).toLowerCase(Locale.ROOT));
      }
      return out.toString();
   }

   private static List<String> build(Stats s, String view) {
      List<String> out = new ArrayList<>();
      out.add("§2Foraging Tracker §8" + view);
      List<Object[]> rows = new ArrayList<>();
      double profit = 0.0;
      for (Map.Entry<String, Long> e : s.items.entrySet()) {
         double v = price(e.getKey()) * e.getValue();
         profit += v;
         rows.add(new Object[]{e.getKey(), e.getValue(), v});
      }
      rows.sort((a, b) -> Double.compare((double)b[2], (double)a[2]));
      int max = Opts.i(ID, "max", 6);
      for (int i = 0; i < Math.min(max, rows.size()); i++) {
         Object[] r = rows.get(i);
         out.add("§7" + ItemValue.shortNum((long)r[1]) + "x §f" + label((String)r[0]) + "§7: §6" + ((double)r[2] > 0.0 ? ItemValue.shortNum((double)r[2]) : "?"));
      }
      if (rows.size() > max) out.add("§8+" + (rows.size() - max) + " more");
      out.add("§7Tree gifts: §a" + String.format(Locale.ROOT, "%,d", s.gifts) + (s.whole > 0L ? " §8(" + s.whole + " whole)" : ""));
      if (Opts.b(ID, "xp", true)) {
         if (s.foragingXp > 0L) out.add("§7Foraging XP: §3" + ItemValue.shortNum(s.foragingXp));
         if (s.hotfXp > 0L) out.add("§7HOTF XP: §a" + ItemValue.shortNum(s.hotfXp));
         if (s.whispers > 0L) out.add("§7Whispers: §b" + ItemValue.shortNum(s.whispers));
      }
      double hours = s.ms / 3_600_000.0;
      out.add("§7Profit: §6" + ItemValue.shortNum(profit) + (s.ms >= 60_000L ? " §8(" + ItemValue.shortNum(profit / hours) + "/h)" : ""));
      return out;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.dropdown("view", "Show", VIEWS, 0)
         .slider("max", "Items shown", 1, 15, 1, 6, v -> Long.toString(Math.round(v)))
         .toggle("xp", "Experience and Whispers", true)
         .toggle("offer", "Sell offer prices", false)
         .button("Reset session", "Reset", () -> this.session = new Stats())
         .button("Reset total", "Reset", () -> {
            total = new Stats();
            this.save();
         }));
   }
}
