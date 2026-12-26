package com.fluffyaddons.features.missingaccessories;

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
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The list. Click a row to look for it on the Auction House (recombobulator rows: the Bazaar). */
final class MissingScreen extends WindowScreen {
   private static final int ROW = 33;
   /** The item repo's upgrade families; read once a game. */
   private static JsonObject misc;
   private static CompletableFuture<Void> reading;

   private static final String[] ORDER = {"Best value", "Cheapest", "Most power"};

   private List<AccessoryMath.Missing> list = List.of();
   private List<AccessoryMath.Missing> shown = List.of();
   private static int order;
   private int allMp, buyMp, bestMp, buyable;
   private double buyCost, bestCost;
   private boolean ready;
   private long builtAt = -1000L;
   private int builtFor = -1;
   private final Scroll scroll = new Scroll();
   /** Accessories that have a row of their own. */
   private final Set<String> ids = new HashSet<>();

   /** The bag page this was opened from, still open on the server; null from anywhere else. */
   private final AbstractContainerScreen<?> bag;

   MissingScreen(AbstractContainerScreen<?> bag) {
      super("Missing MP", null, 490, 300);
      this.bag = bag;
   }

   @Override
   protected boolean back() {
      return this.bag != null;
   }

   /** Back and Esc return to the bag page, unless it has closed in the meantime. */
   @Override
   public void onClose() {
      if (this.bag != null && this.minecraft.player.containerMenu == this.bag.getMenu()) this.minecraft.gui.setScreen(this.bag);
      else this.leave();
   }

   /** Closes this, and the bag underneath if there is one. */
   private void leave() {
      if (this.bag != null) this.minecraft.player.closeContainer();
      this.minecraft.gui.setScreen(null);
   }

   @Override
   protected String sub() {
      return this.ready && this.w >= 440 ? this.list.size() + " left" : "";
   }

   @Override
   protected void init() {
      super.init();
      MissingAccessories.INSTANCE.fetch();
      SkyNetworth.loadItems();
      this.builtFor = -1;
   }

   private static void readMisc() {
      if (misc != null || reading != null && !reading.isDone()) return;
      reading = CompletableFuture.runAsync(() -> {
         String s = ItemRepo.constant("misc.json");
         if (s != null) misc = JsonParser.parseString(s).getAsJsonObject();
      });
   }

   /** Again when what you own changes, and every few seconds for prices that have just arrived. */
   private void build() {
      int version = MissingAccessories.INSTANCE.version;
      long now = Ticks.now();
      boolean waiting = this.list.isEmpty();
      if (version == this.builtFor && now - this.builtAt < (waiting ? 20 : 100)) return;
      this.builtFor = version;
      this.builtAt = now;
      readMisc();
      boolean prices = SkyNetworth.ready();
      if (misc == null || !prices) return;
      this.list = AccessoryMath.find(SkyNetworth.itemList(), misc, MissingAccessories.INSTANCE.owned(), SkyNetworth::price);
      this.allMp = this.buyMp = this.bestMp = this.buyable = 0;
      this.buyCost = this.bestCost = 0.0;
      // A step that a later one upgrades isn't paid for twice.
      Set<String> upgraded = new HashSet<>();
      this.ids.clear();
      for (AccessoryMath.Missing m : this.list) {
         if (m.owned().isEmpty()) this.ids.add(m.id());
         if (m.price() > 0 && m.from() != null) upgraded.add(m.from());
      }
      for (AccessoryMath.Missing m : this.list) {
         this.allMp += m.gain();
         if (m.price() > 0) {
            this.buyMp += m.gain();
            if (!upgraded.contains(m.id())) this.buyCost += m.price();
            // The list comes with the best value first.
            if (this.buyable++ < 5) {
               this.bestMp += m.gain();
               this.bestCost += m.price();
            }
         }
      }
      this.ready = true;
      this.sort();
   }

   private void sort() {
      this.shown = new ArrayList<>(this.list);
      Comparator<AccessoryMath.Missing> sold = Comparator.comparing(m -> m.price() <= 0);
      if (order == 1) {
         this.shown.sort(sold.thenComparingDouble(AccessoryMath.Missing::price));
      } else if (order == 2) {
         this.shown.sort(sold.thenComparingInt(m -> -m.gain()));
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

   private void search(AccessoryMath.Missing m) {
      this.leave();
      this.minecraft.player.connection.sendCommand(m.owned().isEmpty() ? "ahs " + m.name() : "bz Recombobulator 3000");
   }

   /** One command for one click; turning the pages is left to you. */
   private void openBag() {
      this.leave();
      this.minecraft.player.connection.sendCommand("accessories");
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      this.build();
      int sw = Ui.segWidth(this.font, ORDER);
      this.seg(g, this.right() - sw, this.y + 9, sw, 19, ORDER, order, i -> {
         order = i;
         this.sort();
         this.scroll.top();
      });
      int aw = this.w >= 440 ? 122 : 0;
      int top = this.top(), h = this.bottom() - top;
      int lx = this.left() - 4, lw = this.right() - lx - (aw == 0 ? 4 : aw + 14);
      ItemStack tip = ItemStack.EMPTY;
      List<String> names = null;
      int y0 = this.beginScroll(g, this.scroll, lx, top, lw, h);
      for (int i = this.scroll.offset() / ROW; i < this.shown.size() && i * ROW - this.scroll.offset() < h; i++) {
         AccessoryMath.Missing m = this.shown.get(i);
         int y = y0 + i * ROW;
         boolean sold = m.price() > 0;
         if (sold && this.over(lx, y, lw, ROW - 2)) Draw.roundFill(g, lx, y, lw, ROW - 2, Math.min(Theme.radius(), 6), Theme.card());
         ItemRepo.Entry entry = ItemRepo.get(m.id());
         // Hypixel's item list covers what the item repo lacks.
         ItemStack icon = entry != null ? entry.stack() : SkyNetworth.look(m.id());
         if (icon != null) {
            item(g, icon, lx + 6, y + 7, 16);
            if (this.over(lx + 4, y + 5, 20, 20)) tip = icon;
         }
         String price = sold ? coins(m.price()) : "Not sold";
         String gain = "+" + m.gain() + " MP";
         this.rightText(g, price, lx + lw - 7, y + 11, sold ? Ui.GOLD : FluffyScreen.TEXT_MUTED);
         this.rightText(g, gain, lx + lw - 56, y + 11, FluffyScreen.ACCENT);
         int room = lw - 29 - 62 - Fonts.width(this.font, gain);
         this.fit(g, color(m.tier()) + m.name(), lx + 29, y + 5, room, FluffyScreen.TEXT);
         String line = sold ? coins(m.perMp()) + " coins per power" : "";
         if (m.from() != null) {
            ItemRepo.Entry from = ItemRepo.get(m.from());
            line = (this.ids.contains(m.from()) ? "After the " : "Upgrades your ") + (from != null ? from.name.replaceAll("§.", "") : m.from()) + (line.isEmpty() ? "" : ", " + line);
         }
         if (!m.owned().isEmpty()) line += ", hover to see which";
         this.fit(g, line.isEmpty() ? "Earned, not bought" : line, lx + 29, y + 16, room, FluffyScreen.TEXT_DIM);
         if (!m.owned().isEmpty() && this.over(lx, y, lw, ROW - 2)) names = m.owned();
         if (sold) this.hit(lx, y, lw, ROW - 2, () -> this.search(m));
      }
      this.endScroll(g, this.scroll, this.shown.size() * ROW - 2);
      if (this.shown.isEmpty()) this.centerText(g, this.ready ? "Nothing missing" : "Loading items and prices...", lx, top + h / 2 - 4, lw, FluffyScreen.TEXT_DIM);
      if (aw > 0) {
         int ax = this.right() - aw;
         this.card(g, ax, top, aw, 116);
         this.text(g, "You can still get", ax + 10, top + 10, FluffyScreen.TEXT_DIM);
         Fonts.title(g, this.font, "+" + this.allMp + " MP", ax + 10, top + 23, 1.5F, FluffyScreen.TEXT);
         this.pair(g, ax + 10, top + 48, aw - 20, "Buyable", "+" + this.buyMp + " MP", Ui.OK);
         this.pair(g, ax + 10, top + 63, aw - 20, "Cost", coins(this.buyCost), Ui.GOLD);
         this.pair(g, ax + 10, top + 82, aw - 20, "Best 5", "+" + this.bestMp + " MP", FluffyScreen.ACCENT);
         this.pair(g, ax + 10, top + 97, aw - 20, "Cost", coins(this.bestCost), Ui.GOLD);
         String foot = MissingAccessories.INSTANCE.apiState;
         String unread = MissingAccessories.INSTANCE.unread();
         if (!unread.isEmpty()) foot = "Not opened yet: bag page " + unread + ".";
         else if (foot.isEmpty()) foot = MissingAccessories.INSTANCE.knowsBag() ? "Click a row to search the Auction House or Bazaar."
            : "Open your bag and click through every page, so it knows what you have.";
         int fy = top + 126, by = this.bottom() - 19;
         for (String l : Ui.wrap(this.font, foot, aw - 4, Math.max(1, Math.min(5, (by - fy) / 11)))) {
            this.text(g, l, ax + 2, fy, FluffyScreen.TEXT_DIM);
            fy += 11;
         }
         this.button(g, ax, by, aw, 19, "Open my bag", null, false, this::openBag);
      }
      if (names != null) {
         int fits = Math.min(names.size(), Math.max(3, this.height / 10 - 4));
         List<Component> lines = new ArrayList<>();
         names.subList(0, fits).forEach(n -> lines.add(Component.literal(n)));
         if (fits < names.size()) lines.add(Component.literal("§7and " + (names.size() - fits) + " more"));
         g.setComponentTooltipForNextFrame(this.font, lines, this.mx, this.my);
      } else if (!tip.isEmpty()) {
         g.setTooltipForNextFrame(this.font, tip, this.mx, this.my);
      }
   }
}
