package com.fluffyaddons.features.wrapped;

import com.mojang.blaze3d.platform.InputConstants;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyBaseScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.util.Ticks;
import com.fluffyaddons.features.wrapped.WrappedData.Drop;
import com.fluffyaddons.features.wrapped.WrappedData.Month;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** One month at a time: an overview, then pages for time, coins and drops, and fights. */
final class WrappedScreen extends FluffyBaseScreen {
   private static final int W = 400;
   private static final int H = 236;
   private static final int PAD = 12;
   private static final int TOP = 48;
   private static final int TEXT = 0xFFF2EEF9;
   private static final int DIM = 0xFFA9A1BA;
   private static final int MUTED = 0xFF857D99;
   private static final int GOOD = 0xFF7BE0A0;
   private static final int BAD = 0xFFF08A98;
   private static final int GOLD = 0xFFFFC66B;
   private static final String[] PAGES = {"Overview", "Time", "Coins & drops", "Fights"};
   private static final String[] WEEK = {"M", "T", "W", "T", "F", "S", "S"};

   private final Screen parent;
   private final WrappedData data;
   private final List<String> keys;
   private int index;
   private int page;
   private long builtAt = Long.MIN_VALUE;
   private long copiedAt;

   /** One line of a list: label, value and how full its bar is (0-1). */
   private record Line(String label, String value, float bar, int color) {
   }

   private record Tile(String label, String value, String note, int noteColor) {
   }

   // Worked out once a second (the running month still counts), not every frame.
   private YearMonth ym;
   private Month m;
   private String title;
   private String subtitle;
   private long mostDay;
   private long mostHour;
   private final List<Tile> tiles = new ArrayList<>();
   private final List<String> facts = new ArrayList<>();
   private final List<Line> islands = new ArrayList<>();
   private final List<Line> drops = new ArrayList<>();
   private final List<Line> coins = new ArrayList<>();
   private final List<Line> slayers = new ArrayList<>();
   private final List<Line> runs = new ArrayList<>();

   private float scale = 1.0F;
   private int left;
   private int top;

   WrappedScreen(Screen parent, WrappedData data) {
      super(Component.literal("SkyBlock Wrapped"), parent);
      this.parent = parent;
      this.data = data;
      this.keys = data.filled();
   }

   void show(String month) {
      this.index = Math.max(0, this.keys.indexOf(month));
   }

   static String monthName(String key) {
      try {
         return YearMonth.parse(key).getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
      } catch (Exception e) {
         return key;
      }
   }

   // ---------------------------------------------------------------- numbers

   static String time(long ms) {
      long min = ms / 60_000L;
      return min >= 60 ? min / 60 + "h " + min % 60 + "m" : min + "m";
   }

   static String num(double v) {
      String sign = v < 0 ? "-" : "";
      v = Math.abs(v);
      if (v >= 1e9) return sign + String.format(Locale.ROOT, "%.2fB", v / 1e9);
      if (v >= 1e6) return sign + String.format(Locale.ROOT, "%.1fM", v / 1e6);
      if (v >= 1e4) return sign + String.format(Locale.ROOT, "%.1fk", v / 1e3);
      return sign + String.format(Locale.ROOT, "%,.0f", v);
   }

   private static String count(int n, String one) {
      return String.format(Locale.ROOT, "%,d ", n) + one + (n == 1 ? "" : "s");
   }

   private static Tile tile(String label, String value, String note) {
      return new Tile(label, value, note, MUTED);
   }

   /** A tile whose note compares with the month before, when there is one worth comparing with. */
   private Tile versus(String label, String value, String note, double now, double before, String beforeName) {
      if (before <= 0.0) return tile(label, value, note);
      long pct = Math.round((now - before) / before * 100.0);
      if (pct == 0L) return tile(label, value, "same as " + beforeName);
      return new Tile(label, value, (pct > 0 ? "+" : "") + pct + "% vs " + beforeName, pct > 0 ? GOOD : BAD);
   }

   private static int best(long[] a) {
      int b = 0;
      for (int i = 1; i < a.length; i++) if (a[i] > a[b]) b = i;
      return b;
   }

   private static String hour(int h) {
      return String.format(Locale.ROOT, "%02d:00", h);
   }

   private String day(int d) {
      return this.ym.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " " + (d + 1);
   }

   private void build() {
      long now = Ticks.now();
      if (this.keys.isEmpty() || now - this.builtAt < 20L && this.builtAt != Long.MIN_VALUE) return;
      this.builtAt = now;
      String key = this.keys.get(this.index);
      this.ym = YearMonth.parse(key);
      this.m = this.data.months.get(key);
      Month m = this.m;
      for (Drop d : m.drops.values()) SkyblockWrapped.price(d);
      this.title = monthName(key) + " " + this.ym.getYear();
      boolean running = this.ym.equals(YearMonth.now());
      this.subtitle = running ? "Still counting" + (m.since > 1 ? ", since " + this.day(m.since - 1) : "") : m.since > 1 ? "Counted from " + this.day(m.since - 1) : "";

      // A month that is still running, or was only partly counted, isn't compared with another one.
      String prevKey = this.ym.minusMonths(1).toString();
      Month prev = running || m.since > 1 ? null : this.data.months.get(prevKey);
      if (prev != null && prev.since > 1) prev = null;
      String pn = this.ym.minusMonths(1).getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH);

      long played = m.played();
      int active = 0;
      for (long d : m.days) if (d >= 60_000L) active++;
      int dungeonRuns = Month.sum(m.floors);
      int kuudraRuns = Month.sum(m.kuudra);
      this.tiles.clear();
      this.tiles.add(this.versus("Playtime", time(played), "on " + count(active, "day"), played, prev == null ? 0 : prev.played(), pn));
      this.tiles.add(this.versus("Coins earned", num(m.earned), num(m.spent) + " spent", m.earned, prev == null ? 0 : prev.earned, pn));
      this.tiles.add(this.versus("Rare drops", String.format(Locale.ROOT, "%,d", m.dropCount()), "worth " + num(m.dropValue()), m.dropCount(), prev == null ? 0 : prev.dropCount(), pn));
      this.tiles.add(this.versus("Slayer bosses", String.format(Locale.ROOT, "%,d", m.bosses()), "slain", m.bosses(), prev == null ? 0 : prev.bosses(), pn));
      this.tiles.add(this.versus("Dungeon runs", String.format(Locale.ROOT, "%,d", dungeonRuns), count(m.sPlus, "S+ score"), dungeonRuns, prev == null ? 0 : Month.sum(prev.floors), pn));
      this.tiles.add(this.versus("Kuudra runs", String.format(Locale.ROOT, "%,d", kuudraRuns), "finished", kuudraRuns, prev == null ? 0 : Month.sum(prev.kuudra), pn));

      int bd = best(m.days);
      this.mostDay = m.days[bd];
      this.mostHour = m.hours[best(m.hours)];
      this.facts.clear();
      this.facts.add("Busiest day: §f" + this.day(bd) + "§r with " + time(this.mostDay));
      this.facts.add("Favourite hour: §f" + hour(best(m.hours)) + "§r");
      m.islands.entrySet().stream().max(Map.Entry.comparingByValue())
         .ifPresent(e -> this.facts.add("Home island: §f" + e.getKey() + "§r"));
      Map.Entry<String, Drop> top = m.drops.entrySet().stream().max(java.util.Comparator.comparingDouble(e -> e.getValue().value / Math.max(1, e.getValue().count))).orElse(null);
      if (top != null) this.facts.add("Best drop: §" + top.getValue().color + top.getKey() + "§r");
      if (!m.skillUps.isEmpty()) this.facts.add("Skill levels gained: §f" + Month.sum(m.skillUps) + "§r");
      if (m.commissions > 0) this.facts.add("Commissions done: §f" + String.format(Locale.ROOT, "%,d", m.commissions) + "§r");
      this.facts.add("Deaths: §f" + String.format(Locale.ROOT, "%,d", m.deaths) + "§r");

      this.islands.clear();
      m.islands.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(6)
         .forEach(e -> this.islands.add(new Line(e.getKey(), time(e.getValue()), 0.0F, TEXT)));
      this.bars(this.islands, m.islands.values().stream().sorted(java.util.Comparator.reverseOrder()).limit(6).mapToDouble(v -> v).toArray());

      this.drops.clear();
      m.drops.entrySet().stream().sorted((a, b) -> {
         int c = Double.compare(b.getValue().value, a.getValue().value);
         return c != 0 ? c : Integer.compare(b.getValue().count, a.getValue().count);
      }).limit(11).forEach(e -> {
         Drop d = e.getValue();
         this.drops.add(new Line((d.count > 1 ? "§7" + d.count + "x " : "") + "§" + d.color + e.getKey(), d.value > 0.0 ? num(d.value) : "?", -1.0F, GOLD));
      });

      double net = m.earned - m.spent;
      this.coins.clear();
      this.coins.add(new Line("Earned", num(m.earned), -1.0F, GOOD));
      this.coins.add(new Line("Spent", num(m.spent), -1.0F, BAD));
      this.coins.add(new Line("Left over", num(net), -1.0F, net < 0 ? BAD : GOOD));
      this.coins.add(new Line("Biggest gain", num(m.biggestGain), -1.0F, GOLD));
      int bc = 0;
      for (int i = 1; i < 31; i++) if (m.earnedDays[i] > m.earnedDays[bc]) bc = i;
      if (m.earnedDays[bc] > 0.0) this.coins.add(new Line("Best day", this.day(bc) + ", " + num(m.earnedDays[bc]), -1.0F, GOLD));
      if (played >= 3_600_000L) this.coins.add(new Line("Earned per hour", num(m.earned / (played / 3_600_000.0)), -1.0F, GOLD));

      this.slayers.clear();
      List<Map.Entry<String, int[]>> bosses = new ArrayList<>(m.slayers.entrySet());
      bosses.sort((a, b) -> Month.sum(b.getValue()) - Month.sum(a.getValue()));
      double[] n = new double[bosses.size()];
      for (int i = 0; i < n.length; i++) {
         int[] t = bosses.get(i).getValue();
         n[i] = Month.sum(t);
         int hi = 4;
         while (hi > 0 && t[hi] == 0) hi--;
         this.slayers.add(new Line(bosses.get(i).getKey(), String.format(Locale.ROOT, "%,d", (int)n[i]) + " §7(" + t[hi] + " T" + (hi + 1) + ")", 0.0F, TEXT));
      }
      this.bars(this.slayers, n);

      this.runs.clear();
      List<Object[]> all = new ArrayList<>();
      m.floors.forEach((f, c) -> all.add(new Object[]{f.equals("E") ? "Entrance" : f.equals("?") ? "Dungeon" : (f.charAt(0) == 'M' ? "Master " : "Floor ") + f.substring(1), c}));
      m.kuudra.forEach((t, c) -> all.add(new Object[]{t.equals("?") ? "Kuudra" : "Kuudra " + t, c}));
      all.sort((a, b) -> (int)b[1] - (int)a[1]);
      List<Object[]> shown = all.subList(0, Math.min(6, all.size()));
      for (Object[] r : shown) this.runs.add(new Line((String)r[0], String.format(Locale.ROOT, "%,d", (int)r[1]), 0.0F, TEXT));
      this.bars(this.runs, shown.stream().mapToDouble(r -> (int)r[1]).toArray());
   }

   /** Fills in how long each line's bar is, against the first (largest) one. */
   private void bars(List<Line> lines, double[] v) {
      for (int i = 0; i < lines.size(); i++) {
         Line l = lines.get(i);
         lines.set(i, new Line(l.label, l.value, (float)(v[i] / Math.max(1.0, v[0])), l.color));
      }
   }

   // ---------------------------------------------------------------- drawing

   private void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
      Fonts.text(g, this.font, s, x, y, color, false);
   }

   private void right(GuiGraphicsExtractor g, String s, int x, int y, int color) {
      this.text(g, s, x - Fonts.width(this.font, s), y, color);
   }

   private String fit(String s, int w) {
      if (Fonts.width(this.font, s) <= w) return s;
      while (s.length() > 1 && Fonts.width(this.font, s + "...") > w) s = s.substring(0, s.length() - 1);
      return s + "...";
   }

   private void place() {
      // Small windows get it smaller instead of cut off.
      this.scale = Math.min(1.0F, Math.min((this.width - 8.0F) / W, (this.height - 8.0F) / H));
      this.left = Math.round((this.width - W * this.scale) / 2.0F);
      this.top = Math.round((this.height - H * this.scale) / 2.0F);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
      super.extractRenderState(g, mouseX, mouseY, delta);
      this.place();
      this.build();
      Theme.dim(g, this.width, this.height);
      int mx = (int)((mouseX - this.left) / this.scale);
      int my = (int)((mouseY - this.top) / this.scale);
      g.pose().pushMatrix();
      g.pose().translate(this.left, this.top);
      g.pose().scale(this.scale, this.scale);
      Theme.panel(g, 0, 0, W, H);
      if (this.keys.isEmpty()) {
         this.empty(g);
      } else {
         this.header(g, mx, my);
         switch (this.page) {
            case 0 -> this.overview(g);
            case 1 -> this.timePage(g, mx, my);
            case 2 -> this.coinPage(g);
            default -> this.fightPage(g);
         }
      }
      g.pose().popMatrix();
   }

   private void empty(GuiGraphicsExtractor g) {
      String a = "Nothing counted yet";
      String b = SkyblockWrapped.INSTANCE.isEnabled() ? "Play some SkyBlock and your month shows up here" : "Turn SkyBlock Wrapped on in /fluffy to start counting";
      this.text(g, a, (W - Fonts.width(this.font, a)) / 2, H / 2 - 12, TEXT);
      this.text(g, b, (W - Fonts.width(this.font, b)) / 2, H / 2 + 2, DIM);
   }

   private void header(GuiGraphicsExtractor g, int mx, int my) {
      this.arrow(g, "<", PAD, this.index < this.keys.size() - 1, mx, my);
      this.arrow(g, ">", PAD + 18, this.index > 0, mx, my);
      this.text(g, this.title, PAD + 40, 13, TEXT);
      this.text(g, this.subtitle, PAD + 46 + Fonts.width(this.font, this.title), 13, MUTED);
      int[] c = this.copyBox();
      Theme.button(g, c[0], c[1], c[2], c[3], in(c, mx, my) ? 1.0F : 0.0F, false);
      this.text(g, this.copyLabel(), c[0] + 6, c[1] + 4, TEXT);
      for (int i = 0; i < PAGES.length; i++) {
         int[] t = this.tab(i);
         boolean on = i == this.page;
         this.text(g, PAGES[i], t[0], t[1] + 2, on ? TEXT : in(t, mx, my) ? DIM : MUTED);
         if (on) g.fill(t[0], t[1] + 13, t[0] + t[2], t[1] + 14, Theme.accent());
      }
      g.fill(PAD, 42, W - PAD, 43, Theme.line());
   }

   private void arrow(GuiGraphicsExtractor g, String s, int x, boolean on, int mx, int my) {
      Theme.button(g, x, 9, 15, 15, on && in(new int[]{x, 9, 15, 15}, mx, my) ? 1.0F : 0.0F, false);
      this.text(g, s, x + 8 - Fonts.width(this.font, s) / 2, 13, on ? TEXT : 0xFF4A4458);
   }

   private String copyLabel() {
      return System.currentTimeMillis() - this.copiedAt < 1500L ? "Copied" : "Copy as text";
   }

   private int[] copyBox() {
      int w = Fonts.width(this.font, this.copyLabel()) + 12;
      return new int[]{W - PAD - w, 9, w, 15};
   }

   private int[] tab(int i) {
      int x = PAD;
      for (int k = 0; k < i; k++) x += Fonts.width(this.font, PAGES[k]) + 14;
      return new int[]{x, 29, Fonts.width(this.font, PAGES[i]), 14};
   }

   private static boolean in(int[] b, double x, double y) {
      return x >= b[0] && x < b[0] + b[2] && y >= b[1] && y < b[1] + b[3];
   }

   private void card(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      Draw.roundFill(g, x, y, w, h, Math.min(Theme.radius(), 6), Theme.card());
   }

   private void overview(GuiGraphicsExtractor g) {
      int w = (W - PAD * 2 - 12) / 3;
      for (int i = 0; i < this.tiles.size(); i++) {
         Tile t = this.tiles.get(i);
         int x = PAD + i % 3 * (w + 6);
         int y = TOP + 2 + i / 3 * 56;
         this.card(g, x, y, w, 50);
         this.text(g, t.label, x + 8, y + 7, DIM);
         g.pose().pushMatrix();
         g.pose().translate(x + 8, y + 18);
         g.pose().scale(1.75F, 1.75F);
         this.text(g, t.value, 0, 0, TEXT);
         g.pose().popMatrix();
         this.text(g, this.fit(t.note, w - 14), x + 8, y + 37, t.noteColor);
      }
      int half = (W - PAD * 2) / 2;
      for (int i = 0; i < this.facts.size(); i++) {
         this.text(g, this.fit(this.facts.get(i), half - 6), PAD + 2 + i % 2 * half, TOP + 121 + i / 2 * 14, DIM);
      }
   }

   private void timePage(GuiGraphicsExtractor g, int mx, int my) {
      int cell = 17;
      int gx = PAD + 2;
      int gy = TOP + 16;
      for (int i = 0; i < 7; i++) this.text(g, WEEK[i], gx + i * cell + 5, TOP + 4, MUTED);
      int first = this.ym.atDay(1).getDayOfWeek().getValue() - DayOfWeek.MONDAY.getValue();
      LocalDate today = LocalDate.now();
      String hover = null;
      for (int d = 0; d < this.ym.lengthOfMonth(); d++) {
         int x = gx + (first + d) % 7 * cell;
         int y = gy + (first + d) / 7 * cell;
         boolean known = d + 1 >= this.m.since && !this.ym.atDay(d + 1).isAfter(today);
         float f = this.mostDay <= 0L ? 0.0F : (float)this.m.days[d] / this.mostDay;
         int color = this.m.days[d] <= 0L ? known ? Theme.card() : Theme.sunken() : Theme.mix(Theme.card(), Theme.accent(), 0.2F + 0.8F * f);
         Draw.roundFill(g, x, y, cell - 2, cell - 2, 3, color);
         String n = Integer.toString(d + 1);
         this.text(g, n, x + (cell - 2 - Fonts.width(this.font, n)) / 2 + 1, y + 4, this.m.days[d] > 0L ? TEXT : known ? MUTED : 0xFF4A4458);
         if (in(new int[]{x, y, cell, cell}, mx, my)) hover = this.day(d) + ": " + (this.m.days[d] > 0L ? time(this.m.days[d]) : known ? "not played" : "not counted");
      }
      int rx = PAD + 7 * cell + 16;
      int rw = W - PAD - rx;
      this.text(g, "Where you were", rx, TOP + 4, DIM);
      this.list(g, this.islands, rx, TOP + 19, rw, 16);
      // Hours of the day, under both.
      int hy = H - 20;
      int step = 15;
      int hx = PAD + (W - PAD * 2 - 24 * step) / 2;
      for (int h = 0; h < 24; h++) {
         int tall = this.mostHour <= 0L ? 0 : Math.round(30.0F * this.m.hours[h] / this.mostHour);
         int x = hx + h * step;
         g.fill(x, hy - 1, x + step - 3, hy, Theme.line());
         if (tall > 0) g.fill(x, hy - tall, x + step - 3, hy, h == best(this.m.hours) ? Theme.accentLight() : Theme.accent());
         if (h % 6 == 0) this.text(g, hour(h), x, hy + 5, MUTED);
         if (in(new int[]{x, hy - 32, step, 34}, mx, my)) hover = hour(h) + " to " + hour((h + 1) % 24) + ": " + time(this.m.hours[h]);
      }
      if (hover != null) this.tip(g, hover, mx, my);
   }

   private void tip(GuiGraphicsExtractor g, String s, int mx, int my) {
      int w = Fonts.width(this.font, s) + 10;
      int x = Math.min(mx + 8, W - w - 4);
      int y = Math.max(4, my - 18);
      g.nextStratum();
      Theme.popup(g, x, y, w, 16);
      this.text(g, s, x + 5, y + 4, TEXT);
   }

   private void coinPage(GuiGraphicsExtractor g) {
      int lw = 216;
      this.text(g, "Rare drops, by what they were worth", PAD + 2, TOP + 4, DIM);
      if (this.drops.isEmpty()) this.text(g, "No rare drops this month", PAD + 2, TOP + 20, MUTED);
      this.list(g, this.drops, PAD + 2, TOP + 19, lw - 4, 14);
      int x = PAD + lw + 10;
      int w = W - PAD - x;
      this.card(g, x, TOP + 2, w, 22 + this.coins.size() * 14);
      this.text(g, "Coins", x + 8, TOP + 9, DIM);
      this.list(g, this.coins, x + 8, TOP + 23, w - 16, 14);
   }

   private void fightPage(GuiGraphicsExtractor g) {
      int w = (W - PAD * 2 - 16) / 2;
      int x = PAD + 2;
      this.text(g, "Slayer bosses", x, TOP + 4, DIM);
      if (this.slayers.isEmpty()) this.text(g, "No bosses this month", x, TOP + 20, MUTED);
      this.list(g, this.slayers, x, TOP + 19, w, 20);
      int x2 = PAD + 2 + w + 14;
      this.text(g, "Dungeons and Kuudra", x2, TOP + 4, DIM);
      if (this.runs.isEmpty()) this.text(g, "No runs this month", x2, TOP + 20, MUTED);
      this.list(g, this.runs, x2, TOP + 19, w, 20);
      this.text(g, "S+ runs: §f" + this.m.sPlus + "§r     Deaths: §f" + this.m.deaths, x, H - 24, DIM);
   }

   /** Label left, value right, and a thin bar under lines that have one. */
   private void list(GuiGraphicsExtractor g, List<Line> lines, int x, int y, int w, int step) {
      for (Line l : lines) {
         int vw = Fonts.width(this.font, l.value);
         this.text(g, this.fit(l.label, w - vw - 8), x, y, TEXT);
         this.right(g, l.value, x + w, y, l.color);
         if (l.bar >= 0.0F) {
            g.fill(x, y + 10, x + w, y + 12, Theme.card());
            g.fill(x, y + 10, x + Math.max(2, Math.round(w * l.bar)), y + 12, Theme.accent());
         }
         y += step;
      }
   }

   // ---------------------------------------------------------------- input

   private void step(int d) {
      int next = Math.max(0, Math.min(this.keys.size() - 1, this.index + d));
      if (next == this.index) return;
      this.index = next;
      this.builtAt = Long.MIN_VALUE;
   }

   private String summary() {
      StringBuilder b = new StringBuilder("My SkyBlock Wrapped, ").append(this.title).append('\n');
      for (Tile t : this.tiles) b.append(t.label).append(": ").append(t.value).append('\n');
      for (String f : this.facts) b.append(com.fluffyaddons.core.util.Skyblock.strip(f)).append('\n');
      return b.toString().trim();
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
      this.place();
      this.build();
      double mx = (e.x() - this.left) / this.scale;
      double my = (e.y() - this.top) / this.scale;
      if (this.keys.isEmpty()) return super.mouseClicked(e, twice);
      if (in(new int[]{PAD, 9, 15, 15}, mx, my)) {
         this.step(1);
         return true;
      }
      if (in(new int[]{PAD + 18, 9, 15, 15}, mx, my)) {
         this.step(-1);
         return true;
      }
      if (in(this.copyBox(), mx, my)) {
         Minecraft.getInstance().keyboardHandler.setClipboard(this.summary());
         this.copiedAt = System.currentTimeMillis();
         return true;
      }
      for (int i = 0; i < PAGES.length; i++) {
         if (in(this.tab(i), mx, my)) {
            this.page = i;
            return true;
         }
      }
      return super.mouseClicked(e, twice);
   }

   @Override
   public boolean mouseScrolled(double x, double y, double sx, double sy) {
      this.page = Math.max(0, Math.min(PAGES.length - 1, this.page + (sy < 0.0 ? 1 : -1)));
      return true;
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      if (e.key() == InputConstants.KEY_LEFT) this.step(1);
      else if (e.key() == InputConstants.KEY_RIGHT) this.step(-1);
      else return super.keyPressed(e);
      return true;
   }

   @Override
   public void onClose() {
      Minecraft.getInstance().gui.setScreen(this.parent);
   }
}
