package com.fluffyaddons.features.wrapped;

import com.mojang.blaze3d.platform.InputConstants;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.Ui;
import com.fluffyaddons.core.ui.WindowScreen;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** One month at a time: an overview, then pages for time, coins and drops, and fights. */
final class WrappedScreen extends WindowScreen {
   private static final int GAP = 7;
   private static final int TEXT = FluffyScreen.TEXT;
   private static final int DIM = FluffyScreen.TEXT_DIM;
   private static final int MUTED = FluffyScreen.TEXT_MUTED;
   private static final int GOOD = Ui.OK;
   private static final int BAD = Ui.BAD;
   private static final int GOLD = Ui.GOLD;
   private static final String[] PAGES = {"Overview", "Time", "Coins and drops", "Fights"};
   private static final String[] WEEK = {"M", "T", "W", "T", "F", "S", "S"};

   private final WrappedData data;
   private final List<String> keys;
   private int index;
   private int page;
   private long builtAt = Long.MIN_VALUE;
   private long copiedAt;

   /** One line of a list: label, value and how full its bar is (0-1). */
   private record Line(String label, String value, float bar, int color) {
   }

   private record Tile(String label, String value, String note, int noteColor, Item icon, int color) {
      Tile with(Item icon, int color) {
         return new Tile(this.label, this.value, this.note, this.noteColor, icon, color);
      }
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

   /** The month's best drop, colored, or null. */
   private String bestDrop;
   private double bestWorth;
   private String playedNote = "";
   WrappedScreen(Screen parent, WrappedData data) {
      super("SkyBlock Wrapped", parent, 540, 320);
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
      return new Tile(label, value, note, DIM, null, TEXT);
   }

   /** A tile whose note compares with the month before, when there is one worth comparing with. */
   private Tile versus(String label, String value, String note, double now, double before, String beforeName) {
      if (before <= 0.0) return tile(label, value, note);
      long pct = Math.round((now - before) / before * 100.0);
      if (pct == 0L) return tile(label, value, "same as " + beforeName);
      return new Tile(label, value, (pct > 0 ? "+" : "") + pct + "% vs " + beforeName, pct > 0 ? GOOD : BAD, null, TEXT);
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
      this.tiles.add(this.versus("Coins earned", num(m.earned), num(m.spent) + " spent", m.earned, prev == null ? 0 : prev.earned, pn).with(Items.GOLD_INGOT, GOLD));
      this.tiles.add(this.versus("Rare drops", String.format(Locale.ROOT, "%,d", m.dropCount()), "worth " + num(m.dropValue()), m.dropCount(), prev == null ? 0 : prev.dropCount(), pn).with(Items.NETHER_STAR, Theme.accentLight()));
      this.tiles.add(this.versus("Slayer bosses", String.format(Locale.ROOT, "%,d", m.bosses()), "slain", m.bosses(), prev == null ? 0 : prev.bosses(), pn).with(Items.ROTTEN_FLESH, TEXT));
      this.tiles.add(this.versus("Dungeon runs", String.format(Locale.ROOT, "%,d", dungeonRuns), count(m.sPlus, "S+ score"), dungeonRuns, prev == null ? 0 : Month.sum(prev.floors), pn).with(Items.WITHER_SKELETON_SKULL, TEXT));
      this.tiles.add(this.versus("Kuudra runs", String.format(Locale.ROOT, "%,d", kuudraRuns), "finished", kuudraRuns, prev == null ? 0 : Month.sum(prev.kuudra), pn).with(Items.MAGMA_CREAM, TEXT));

      Tile first = this.tiles.get(0);
      this.playedNote = "Played on " + count(active, "day") + (first.note.startsWith("on ") ? "" : ", §" + (first.noteColor == BAD ? "c" : "a") + first.note);
      int bd = best(m.days);
      this.mostDay = m.days[bd];
      this.mostHour = m.hours[best(m.hours)];
      this.facts.clear();
      this.facts.add("Busiest day: §f" + this.day(bd) + "§r with " + time(this.mostDay));
      this.facts.add("Favorite hour: §f" + hour(best(m.hours)) + "§r");
      m.islands.entrySet().stream().max(Map.Entry.comparingByValue())
         .ifPresent(e -> this.facts.add("Home island: §f" + e.getKey() + "§r"));
      Map.Entry<String, Drop> top = m.drops.entrySet().stream().max(java.util.Comparator.comparingDouble(e -> e.getValue().value / Math.max(1, e.getValue().count))).orElse(null);
      this.bestDrop = top == null ? null : "§" + top.getValue().color + top.getKey();
      this.bestWorth = top == null ? 0.0 : top.getValue().value / Math.max(1, top.getValue().count);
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
      }).limit(14).forEach(e -> {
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

   @Override
   protected String heading() {
      return this.keys.isEmpty() ? super.heading() : this.title;
   }

   @Override
   protected void drawBehind(GuiGraphicsExtractor g) {
      this.build();
      super.drawBehind(g);
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      if (this.keys.isEmpty()) {
         int cy = this.y + this.h / 2;
         this.centerText(g, "Nothing counted yet", this.x, cy - 12, this.w, TEXT);
         this.centerText(g, SkyblockWrapped.INSTANCE.isEnabled() ? "Play some SkyBlock and your month shows up here" : "Turn SkyBlock Wrapped on in /fluffy to start counting",
            this.x, cy + 3, this.w, DIM);
         return;
      }
      this.header(g);
      switch (this.page) {
         case 0 -> this.overview(g);
         case 1 -> this.timePage(g);
         case 2 -> this.coinPage(g);
         default -> this.fightPage(g);
      }
   }

   private void header(GuiGraphicsExtractor g) {
      String copy = System.currentTimeMillis() - this.copiedAt < 1500L ? "Copied" : "Copy as text";
      int hx = this.headRight, y = this.y + 9;
      int tight = this.w < 500 ? 18 : this.buttonW("Copy as text", PixelIcons.COPY);
      hx -= tight;
      Runnable run = () -> {
         Minecraft.getInstance().keyboardHandler.setClipboard(this.summary());
         this.copiedAt = System.currentTimeMillis();
      };
      if (tight == 18) {
         this.icon(g, hx, y, 18, PixelIcons.COPY, copy, true, run);
      } else {
         this.button(g, hx, y, tight, 18, copy, PixelIcons.COPY, false, run);
      }
      int sw = Ui.segWidth(this.font, PAGES);
      hx -= sw + 6;
      this.seg(g, hx, y, sw, 18, PAGES, this.page, i -> this.page = i);
      if (this.keys.size() > 1) {
         int tx = this.x + Ui.PAD + (this.parent == null ? 20 : 26) + Fonts.titleWidth(this.font, this.title, Ui.H1) + 7;
         if (tx + 38 < hx) {
            this.icon(g, tx, y, 18, PixelIcons.LEFT, "Month before", this.index < this.keys.size() - 1, () -> this.step(1));
            this.icon(g, tx + 20, y, 18, PixelIcons.RIGHT, "Month after", this.index > 0, () -> this.step(-1));
         }
      }
   }

   private void head(GuiGraphicsExtractor g, String s, String note, int x, int y, int w) {
      Fonts.title(g, this.font, s, x + 10, y + 9, 1.15F, TEXT);
      int room = w - 28 - Fonts.titleWidth(this.font, s, 1.15F);
      if (!note.isEmpty()) this.rightText(g, FluffyScreen.fit(this.font, note, room), x + w - 10, y + 10, DIM);
   }

   private void overview(GuiGraphicsExtractor g) {
      int x = this.left(), y = this.top() + 2, w = this.right() - x, h = this.bottom() - y;
      int lw = (w - GAP) * 56 / 100, dh = Math.min(100, h * 38 / 100), th = h - dh - GAP;
      // How long, and a few things about the month
      Draw.roundGradient(g, x, y, lw, th, Theme.radius(), Theme.mix(Theme.card(), Theme.accent(), 0.42F), Theme.card());
      float size = th > 130 ? 3.6F : 2.6F;
      Fonts.title(g, this.font, this.tiles.get(0).value, x + 13, y + 14, size, TEXT);
      int fy = y + 14 + Math.round(size * 8) + 6;
      this.fit(g, this.playedNote, x + 13, fy, lw - 26, TEXT);
      if (!this.subtitle.isEmpty()) this.fit(g, this.subtitle, x + 13, fy + 12, lw - 26, DIM);
      int narrow = lw < 230 ? 1 : 2, rows = (this.facts.size() + narrow - 1) / narrow, half = (lw - 26) / narrow, ly = y + th - rows * 14 - 6;
      for (int i = 0; i < this.facts.size(); i++) {
         int fly = ly + i / narrow * 14;
         if (fly > fy + 18) this.fit(g, this.facts.get(i), x + 13 + i % narrow * half, fly, half - 6, DIM);
      }
      this.dayBars(g, x, y + th + GAP, lw, dh);
      // The counts
      int rx = x + lw + GAP, cw = (x + w - rx - GAP) / 2, ch = (h - 2 * GAP) / 3;
      for (int i = 0; i < 6; i++) {
         int tx = rx + i % 2 * (cw + GAP), ty = y + i / 2 * (ch + GAP);
         this.card(g, tx, ty, cw, ch);
         boolean tall = ch >= 78;
         if (i == 5) {
            if (tall) item(g, new ItemStack(Items.DIAMOND), tx + 9, ty + 9, 18);
            this.fit(g, "Best drop", tx + 10, ty + ch - 46, cw - 20, DIM);
            this.fit(g, this.bestDrop == null ? "None yet" : this.bestDrop, tx + 10, ty + ch - 32, cw - 20, this.bestDrop == null ? DIM : TEXT);
            this.fit(g, this.bestWorth > 0.0 ? "worth " + num(this.bestWorth) : "", tx + 10, ty + ch - 16, cw - 20, DIM);
            continue;
         }
         Tile t = this.tiles.get(i + 1);
         if (tall) item(g, new ItemStack(t.icon), tx + 9, ty + 9, 18);
         this.fit(g, t.label, tx + 10, ty + ch - 46, cw - 20, DIM);
         Fonts.title(g, this.font, t.value, tx + 10, ty + ch - 34, 1.9F, t.color);
         this.fit(g, t.note, tx + 10, ty + ch - 16, cw - 20, t.noteColor);
      }
   }

   /** How long each day was played. */
   private void dayBars(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      this.card(g, x, y, w, h);
      int bd = best(this.m.days), n = this.ym.lengthOfMonth(), in = w - 20, base = y + h - 18, room = h - 46;
      this.head(g, "Hours a day", this.mostDay > 0L ? "Most on " + this.day(bd) + ", " + time(this.mostDay) : "", x, y, w);
      LocalDate today = LocalDate.now();
      for (int d = 0; d < n; d++) {
         int bx = x + 10 + d * in / n, bw = Math.max(2, (d + 1) * in / n - d * in / n - 2);
         int tall = this.mostDay <= 0L ? 0 : Math.round((float)room * this.m.days[d] / this.mostDay);
         Draw.roundFill(g, bx, base - Math.max(2, tall), bw, Math.max(2, tall), 1, this.m.days[d] <= 0L ? Theme.raised() : d == bd ? GOLD : Theme.accent());
         if (d == 0 || (d + 1) % 10 == 0) this.text(g, Integer.toString(d + 1), bx, base + 5, DIM);
         if (this.over(bx, y + 26, bw + 2, h - 26)) this.tip(this.day(d) + ": " + this.played(d, today));
      }
   }

   private String played(int d, LocalDate today) {
      return this.m.days[d] > 0L ? time(this.m.days[d]) : d + 1 >= this.m.since && !this.ym.atDay(d + 1).isAfter(today) ? "not played" : "not counted";
   }

   private void timePage(GuiGraphicsExtractor g) {
      int x = this.left(), y = this.top() + 2, w = this.right() - x, h = this.bottom() - y;
      int hh = Math.min(84, h * 32 / 100), uh = h - hh - GAP, lw = (w - GAP) / 2;
      // Calendar
      this.card(g, x, y, lw, uh);
      int first = this.ym.atDay(1).getDayOfWeek().getValue() - DayOfWeek.MONDAY.getValue();
      int weeks = (first + this.ym.lengthOfMonth() + 6) / 7, cw = (lw - 18) / 7, ch = Math.min(26, (uh - 28) / weeks);
      for (int i = 0; i < 7; i++) this.centerText(g, WEEK[i], x + 10 + i * cw, y + 9, cw - 2, DIM);
      LocalDate today = LocalDate.now();
      for (int d = 0; d < this.ym.lengthOfMonth(); d++) {
         int cx = x + 10 + (first + d) % 7 * cw, cy = y + 22 + (first + d) / 7 * ch;
         boolean known = d + 1 >= this.m.since && !this.ym.atDay(d + 1).isAfter(today);
         float f = this.mostDay <= 0L ? 0.0F : (float)this.m.days[d] / this.mostDay;
         int color = this.m.days[d] <= 0L ? known ? Theme.cardHover() : Theme.sunken() : Theme.mix(Theme.cardHover(), Theme.accent(), 0.2F + 0.8F * f);
         Draw.roundFill(g, cx, cy, cw - 2, ch - 2, Math.min(4, Theme.radius()), color);
         this.centerText(g, Integer.toString(d + 1), cx, cy + (ch - 9) / 2, cw - 1, this.m.days[d] > 0L ? f > 0.5F ? Theme.onAccent() : TEXT : MUTED);
         if (this.over(cx, cy, cw, ch)) this.tip(this.day(d) + ": " + this.played(d, today));
      }
      // Islands
      int rx = x + lw + GAP, rw = w - lw - GAP;
      this.card(g, rx, y, rw, uh);
      this.head(g, "Where you were", "", rx, y, rw);
      int is = Math.max(18, Math.min(24, (uh - 30) / 6));
      this.list(g, this.islands.subList(0, Math.min(this.islands.size(), (uh - 28) / is)), rx + 10, y + 28, rw - 20, is);
      // Hours of the day
      int hy = y + uh + GAP, base = hy + hh - 17, room = hh - 44, in = w - 20;
      this.card(g, x, hy, w, hh);
      int top = best(this.m.hours);
      this.head(g, "Hours of the day", this.mostHour > 0L ? "Most often at " + hour(top) : "", x, hy, w);
      for (int i = 0; i < 24; i++) {
         int bx = x + 10 + i * in / 24, bw = in / 24 - 3;
         int tall = this.mostHour <= 0L ? 0 : Math.round((float)room * this.m.hours[i] / this.mostHour);
         Draw.roundFill(g, bx, base - Math.max(2, tall), bw, Math.max(2, tall), 1, this.m.hours[i] <= 0L ? Theme.raised() : i == top ? GOLD : Theme.accent());
         if (i % 6 == 0) this.text(g, hour(i), bx, base + 5, DIM);
         if (this.over(bx, hy + 24, bw + 3, hh - 24)) this.tip(hour(i) + " to " + hour((i + 1) % 24) + ": " + time(this.m.hours[i]));
      }
   }

   private void coinPage(GuiGraphicsExtractor g) {
      int x = this.left(), y = this.top() + 2, w = this.right() - x, h = this.bottom() - y, lw = (w - GAP) * 58 / 100;
      this.card(g, x, y, lw, h);
      this.head(g, "Rare drops", this.drops.isEmpty() ? "" : "worth " + num(this.m.dropValue()), x, y, lw);
      if (this.drops.isEmpty()) this.text(g, "No rare drops this month", x + 10, y + 29, DIM);
      int fits = Math.min(this.drops.size(), (h - 32) / 16);
      this.list(g, this.drops.subList(0, fits), x + 10, y + 29, lw - 20, 16);
      int rx = x + lw + GAP, rw = w - lw - GAP;
      this.card(g, rx, y, rw, 34 + this.coins.size() * 16);
      this.head(g, "Coins", "", rx, y, rw);
      this.list(g, this.coins, rx + 10, y + 29, rw - 20, 16);
   }

   private void fightPage(GuiGraphicsExtractor g) {
      int x = this.left(), y = this.top() + 2, w = this.right() - x, h = this.bottom() - y, lw = (w - GAP) / 2, uh = h - 28 - GAP;
      int step = Math.max(18, Math.min(26, (uh - 32) / 6)), fits = (uh - 28) / step;
      this.card(g, x, y, lw, uh);
      this.head(g, "Slayer bosses", this.tiles.get(3).value + " slain", x, y, lw);
      if (this.slayers.isEmpty()) this.text(g, "No bosses this month", x + 10, y + 29, DIM);
      this.list(g, this.slayers.subList(0, Math.min(fits, this.slayers.size())), x + 10, y + 29, lw - 20, step);
      int rx = x + lw + GAP, rw = w - lw - GAP;
      this.card(g, rx, y, rw, uh);
      this.head(g, "Dungeons and Kuudra", "", rx, y, rw);
      if (this.runs.isEmpty()) this.text(g, "No runs this month", rx + 10, y + 29, DIM);
      this.list(g, this.runs.subList(0, Math.min(fits, this.runs.size())), rx + 10, y + 29, rw - 20, step);
      this.card(g, x, y + uh + GAP, w, 28);
      this.pair(g, x + 10, y + uh + GAP + 10, lw - 20, "Runs with S+", String.format(Locale.ROOT, "%,d", this.m.sPlus), GOLD);
      this.pair(g, rx + 10, y + uh + GAP + 10, rw - 20, "Deaths", String.format(Locale.ROOT, "%,d", this.m.deaths), TEXT);
   }

   /** Label left, value right, and a thin bar under lines that have one. */
   private void list(GuiGraphicsExtractor g, List<Line> lines, int x, int y, int w, int step) {
      for (Line l : lines) {
         this.fit(g, l.label, x, y, w - Fonts.width(this.font, l.value) - 8, TEXT);
         this.rightText(g, l.value, x + w, y, l.color);
         if (l.bar >= 0.0F) progress(g, x, y + 11, w, l.bar, Theme.accent());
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
}
