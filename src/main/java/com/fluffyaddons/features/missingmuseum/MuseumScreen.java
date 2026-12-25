package com.fluffyaddons.features.missingmuseum;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.Ui;
import com.fluffyaddons.core.ui.WindowScreen;
import com.fluffyaddons.core.util.Ticks;
import com.fluffyaddons.features.itemlist.ItemRepo;
import com.fluffyaddons.features.profileviewer.SkyNetworth;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The list. Click a row to look for it on the Auction House. */
final class MuseumScreen extends WindowScreen {
   private static final int ROW = 33;
   private static final String[] ORDER = {"Best value", "Cheapest", "Most XP"};
   private static final String[] CATEGORIES = {"", "combat", "farming", "mining", "fishing", "foraging", "dungeoneering", "hunting", MuseumMath.SPECIAL};
   private static final String[] LABELS = {"All", "Combat", "Farming", "Mining", "Fishing", "Foraging", "Dungeons", "Hunting", "Special"};
   /** The item repo's museum data; read once a game. */
   private static MuseumMath.Data data;
   private static CompletableFuture<Void> reading;
   private static int order;
   private static int category;

   private List<MuseumMath.Missing> list = List.of();
   private List<MuseumMath.Missing> shown = List.of();
   private final int[] left = new int[CATEGORIES.length];
   private int allXp, bestXp;
   private double bestCost;
   private boolean ready, known;
   private long builtAt = -1000L;
   private int builtFor = -1;
   private final Scroll scroll = new Scroll();

   MuseumScreen() {
      super("Missing Museum", null, 490, 300);
   }

   @Override
   protected String sub() {
      return this.ready && this.w >= 440 ? this.left[0] + " left" : "";
   }

   @Override
   protected void init() {
      super.init();
      MissingMuseum.INSTANCE.fetch();
      SkyNetworth.loadItems();
      this.builtFor = -1;
   }

   private static void readData() {
      if (data != null || reading != null && !reading.isDone()) return;
      reading = CompletableFuture.runAsync(() -> {
         String s = ItemRepo.constant("museum.json");
         if (s != null) data = new MuseumMath.Data(JsonParser.parseString(s).getAsJsonObject());
      });
   }

   /** Again when the profile arrives, and every few seconds for new items and prices. */
   private void build() {
      int version = MissingMuseum.INSTANCE.version;
      long now = Ticks.now();
      if (version == this.builtFor && now - this.builtAt < (this.ready ? 100 : 20)) return;
      this.builtFor = version;
      this.builtAt = now;
      readData();
      boolean prices = SkyNetworth.ready();
      if (data == null || !prices) return;
      Set<String> names = new HashSet<>(), given = new HashSet<>(), owned = new HashSet<>();
      this.known = MissingMuseum.INSTANCE.read(names, given, owned);
      Set<String> plain = new HashSet<>();
      owned.forEach(id -> plain.add(data.plain(id)));
      this.list = MuseumMath.find(data, data.donated(names, given), plain, MuseumScreen::price);
      this.ready = true;
      this.filter();
   }

   /** Coins on the market, 0 for what can't be traded. */
   private static double price(String id) {
      JsonObject o = SkyNetworth.itemList().get(id);
      if (o != null && (o.has("soulbound") || o.has("can_trade") && !o.get("can_trade").getAsBoolean())) return 0;
      return SkyNetworth.price(id);
   }

   /** Special items give no XP and don't count towards completion, so "All" leaves them out. */
   private static boolean in(MuseumMath.Missing m, int category) {
      return category == 0 ? !m.category().equals(MuseumMath.SPECIAL) : m.category().equals(CATEGORIES[category]);
   }

   private void filter() {
      this.shown = new ArrayList<>();
      java.util.Arrays.fill(this.left, 0);
      this.allXp = this.bestXp = 0;
      this.bestCost = 0.0;
      for (MuseumMath.Missing m : this.list) {
         for (int i = 0; i < CATEGORIES.length; i++) if (in(m, i)) this.left[i]++;
         if (in(m, category)) this.shown.add(m);
      }
      // The list comes with what you have first, then the best value. A tier counted by one already picked is skipped.
      Set<String> counted = new HashSet<>();
      int picked = 0;
      // Each missing entry's XP once, though a lower tier can have a row and be counted by a higher one too.
      Set<String> all = new HashSet<>();
      for (MuseumMath.Missing m : this.shown) {
         all.add(m.id());
         all.addAll(m.also());
      }
      for (String id : all) this.allXp += data.xp(id);
      for (MuseumMath.Missing m : this.shown) {
         if (picked < 5 && !m.have() && m.price() > 0 && m.xp() > 0 && !counted.contains(m.id()) && m.also().stream().noneMatch(counted::contains)) {
            counted.add(m.id());
            counted.addAll(m.also());
            this.bestXp += m.xp();
            this.bestCost += m.price();
            picked++;
         }
      }
      Comparator<MuseumMath.Missing> first = Comparator.<MuseumMath.Missing, Boolean>comparing(m -> !m.have()).thenComparing(m -> m.price() <= 0);
      if (order == 1) {
         this.shown.sort(first.thenComparingDouble(MuseumMath.Missing::price));
      } else if (order == 2) {
         this.shown.sort(first.thenComparingInt(m -> -m.xp()));
      }
   }

   private static String coins(double v) {
      if (v >= 1e9) return String.format(Locale.ROOT, "%.2fB", v / 1e9);
      if (v >= 1e6) return String.format(Locale.ROOT, "%.1fM", v / 1e6);
      return v >= 1e3 ? String.format(Locale.ROOT, "%.0fk", v / 1e3) : String.format(Locale.ROOT, "%.0f", v);
   }

   private static String color(String tier) {
      return switch (tier) {
         case "UNCOMMON" -> "§a";
         case "RARE" -> "§9";
         case "EPIC" -> "§5";
         case "LEGENDARY" -> "§6";
         case "MYTHIC" -> "§d";
         case "SPECIAL", "VERY_SPECIAL" -> "§c";
         default -> "§f";
      };
   }

   private static String text(String id, String field, String def) {
      JsonObject o = SkyNetworth.itemList().get(id);
      return o != null && o.has(field) ? o.get(field).getAsString() : def;
   }

   private static String itemName(String id) {
      return text(id, "name", words(id)).replaceAll("§.", "");
   }

   private static String words(String id) {
      StringBuilder out = new StringBuilder();
      for (String w : id.toLowerCase(Locale.ROOT).split("_")) {
         if (!w.isEmpty()) out.append(out.isEmpty() ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
      }
      return out.toString();
   }

   /** A set goes by the words its pieces' names start with ("Necron's Set"). */
   private static String name(String id, List<String> pieces) {
      if (pieces.size() == 1) return itemName(pieces.get(0));
      String[] shared = itemName(pieces.get(0)).split(" ");
      int n = shared.length;
      for (String p : pieces) {
         String[] w = itemName(p).split(" ");
         int i = 0;
         while (i < n && i < w.length && w[i].equals(shared[i])) i++;
         n = i;
      }
      return (n == 0 ? words(id) : String.join(" ", java.util.Arrays.copyOf(shared, n))) + " Set";
   }

   private void search(MuseumMath.Missing m) {
      this.minecraft.gui.setScreen(null);
      this.minecraft.player.connection.sendCommand("ahs " + itemName(m.item()));
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      this.build();
      int sw = Ui.segWidth(this.font, ORDER);
      this.seg(g, this.right() - sw, this.y + 9, sw, 19, ORDER, order, i -> {
         order = i;
         this.filter();
         this.scroll.top();
      });
      int aw = this.w >= 440 ? 122 : 0;
      // A narrow window has no room for the side panel: the category becomes one line that steps through them.
      int top = this.top() + (aw == 0 ? 16 : 0), h = this.bottom() - top;
      int lx = this.left() - 4, lw = this.right() - lx - (aw == 0 ? 4 : aw + 14);
      ItemStack tip = ItemStack.EMPTY;
      if (aw == 0) {
         String label = LABELS[category] + (this.ready ? " (" + this.left[category] + ")" : "") + " >";
         int cw = Fonts.width(this.font, label);
         this.text(g, label, lx + 6, top - 14, this.over(lx, top - 17, cw + 12, 14) ? FluffyScreen.TEXT : FluffyScreen.ACCENT);
         this.hit(lx, top - 17, cw + 12, 14, () -> {
            category = (category + 1) % CATEGORIES.length;
            this.filter();
            this.scroll.top();
         });
         this.fit(g, MissingMuseum.INSTANCE.apiState, lx + cw + 20, top - 14, lw - cw - 24, FluffyScreen.TEXT_DIM);
      }
      List<String> more = null;
      int y0 = this.beginScroll(g, this.scroll, lx, top, lw, h);
      for (int i = this.scroll.offset() / ROW; i < this.shown.size() && i * ROW - this.scroll.offset() < h; i++) {
         MuseumMath.Missing m = this.shown.get(i);
         int y = y0 + i * ROW;
         boolean sold = m.price() > 0 && !m.have();
         boolean set = m.pieces().size() > 1;
         if (sold && this.over(lx, y, lw, ROW - 2)) Draw.roundFill(g, lx, y, lw, ROW - 2, Math.min(Theme.radius(), 6), Theme.card());
         ItemRepo.Entry entry = ItemRepo.get(m.item());
         // Hypixel's item list covers what the item repo lacks.
         ItemStack icon = entry != null ? entry.stack() : SkyNetworth.look(m.item());
         if (icon != null) {
            item(g, icon, lx + 6, y + 7, 16);
            if (!set && this.over(lx + 4, y + 5, 20, 20)) tip = icon;
         }
         String price = m.have() ? "You have it" : m.price() > 0 ? coins(m.price()) : "Not sold";
         String gain = m.xp() > 0 ? "+" + m.xp() + " XP" : "";
         int pw = Math.max(46, Fonts.width(this.font, price));
         this.rightText(g, price, lx + lw - 7, y + 11, m.have() ? Ui.OK : sold ? Ui.GOLD : FluffyScreen.TEXT_MUTED);
         this.rightText(g, gain, lx + lw - 17 - pw, y + 11, FluffyScreen.ACCENT);
         int room = lw - 29 - 23 - pw - Fonts.width(this.font, gain);
         this.fit(g, color(text(m.item(), "tier", "COMMON")) + name(m.id(), m.pieces()), lx + 29, y + 5, room, FluffyScreen.TEXT);
         String line;
         if (m.have()) line = "Donate it, it's already yours";
         else if (!m.also().isEmpty()) line = "Also counts " + m.also().size() + " lower tier" + (m.also().size() == 1 ? "" : "s");
         else line = sold && m.xp() > 0 ? coins(m.perXp()) + " coins per XP" : m.price() > 0 ? "" : "Earned, not bought";
         if (set) line += (line.isEmpty() ? "" : ", ") + m.pieces().size() + " pieces";
         this.fit(g, line, lx + 29, y + 16, room, FluffyScreen.TEXT_DIM);
         if ((set || !m.also().isEmpty()) && this.over(lx, y, lw, ROW - 2)) {
            more = new ArrayList<>();
            if (set) for (String p : m.pieces()) more.add(itemName(p));
            for (String a : m.also()) more.add("§7Counts " + name(a, data.pieces(a)));
         }
         if (sold) this.hit(lx, y, lw, ROW - 2, () -> this.search(m));
      }
      this.endScroll(g, this.scroll, this.shown.size() * ROW - 2);
      if (this.shown.isEmpty()) this.centerText(g, this.ready ? "Nothing missing" : "Loading items and prices...", lx, top + h / 2 - 4, lw, FluffyScreen.TEXT_DIM);
      if (aw > 0) {
         int ax = this.right() - aw;
         this.card(g, ax, top, aw, CATEGORIES.length * 12 + 10);
         for (int i = 0; i < CATEGORIES.length; i++) {
            int y = top + 6 + i * 12, at = i;
            boolean on = i == category, hot = this.over(ax + 3, y - 2, aw - 6, 12);
            if (on) Draw.roundFill(g, ax + 3, y - 2, aw - 6, 12, 3, Theme.card());
            int c = on ? FluffyScreen.ACCENT : hot ? FluffyScreen.TEXT : FluffyScreen.TEXT_DIM;
            this.text(g, LABELS[i], ax + 10, y, c);
            this.rightText(g, this.ready ? Integer.toString(this.left[i]) : "", ax + aw - 10, y, c);
            this.hit(ax + 3, y - 2, aw - 6, 12, () -> {
               category = at;
               this.filter();
               this.scroll.top();
            });
         }
         int by = top + CATEGORIES.length * 12 + 18;
         this.pair(g, ax + 10, by, aw - 20, "Left", "+" + this.allXp + " XP", FluffyScreen.TEXT);
         this.pair(g, ax + 10, by + 14, aw - 20, "Best 5", "+" + this.bestXp + " XP", FluffyScreen.ACCENT);
         this.pair(g, ax + 10, by + 28, aw - 20, "Cost", coins(this.bestCost), Ui.GOLD);
         String foot = MissingMuseum.INSTANCE.apiState;
         if (foot.isEmpty()) foot = this.known ? "Click a row to search the Auction House." : "Loading your profile...";
         int fy = by + 45;
         for (String l : Ui.wrap(this.font, foot, aw - 4, Math.max(1, (this.bottom() - fy) / 11))) {
            this.text(g, l, ax + 2, fy, FluffyScreen.TEXT_DIM);
            fy += 11;
         }
      }
      if (more != null) {
         List<Component> lines = new ArrayList<>();
         more.forEach(n -> lines.add(Component.literal(n)));
         g.setComponentTooltipForNextFrame(this.font, lines, this.mx, this.my);
      } else if (!tip.isEmpty()) {
         g.setTooltipForNextFrame(this.font, tip, this.mx, this.my);
      }
   }
}
