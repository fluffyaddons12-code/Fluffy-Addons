package com.fluffyaddons.features.trading;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.Ticks;
import com.fluffyaddons.features.itemvalue.ItemValue;
import com.fluffyaddons.features.profileviewer.SkyNetworth;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

/**
 * Auction Price Guard: blocks listing a BIN far below, or buying one far above, the lowest BIN unless Ctrl is held. Normal
 * auctions are left alone, since a low starting bid is usual there.
 */
public final class AuctionGuard extends Feature {
   static final AuctionGuard INSTANCE = new AuctionGuard();
   private static final String ID = "auctionguard";
   private static final Pattern PRICE = Pattern.compile("(?:Item price|Price|Cost|Buy it now): ([\\d,]+)(?:\\.\\d+)? coins", Pattern.CASE_INSENSITIVE);
   /** One id for many different things, so the lowest BIN of the id says nothing about this one. */
   private static final Set<String> MIXED = Set.of("POTION", "RUNE", "UNIQUE_RUNE", "PET", "ENCHANTED_BOOK", "NEW_YEAR_CAKE");
   private static final int ITEM = 13, PRICE_SLOT = 31, CREATE = 29, CONFIRM = 11;

   private enum Menu {
      CREATE_BIN(CREATE, false), CONFIRM_BIN(CONFIRM, false), VIEW(PRICE_SLOT, true), CONFIRM_BUY(CONFIRM, true);

      final int button;
      final boolean buy;

      Menu(int button, boolean buy) {
         this.button = button;
         this.buy = buy;
      }

      static Menu of(String title) {
         return switch (title) {
            case "Create BIN Auction" -> CREATE_BIN;
            case "Confirm BIN Auction" -> CONFIRM_BIN;
            case "BIN Auction View" -> VIEW;
            case "Confirm Purchase" -> CONFIRM_BUY;
            default -> null;
         };
      }
   }

   private record Deal(ItemStack stack, long price, boolean buy) {
   }

   /** A deal next to what the item goes for. {@code off} is how far the price is from it, in percent. */
   private record Check(Deal deal, double market, boolean lowestBin, boolean bad) {
      int off() {
         return (int) Math.round(Math.abs(this.deal.price - this.market) / this.market * 100);
      }

      String against() {
         return this.lowestBin ? "lowest BIN" : "item value";
      }
   }

   private Screen seen;
   private Menu menu;
   private long tick = -1;
   private String line = "";
   /** What the confirm menu is about: it doesn't hold the item itself. */
   private Deal pending;
   /** The player held Ctrl for the pending deal, so the confirm menu doesn't ask again. */
   private boolean accepted;
   private long warnedAt;

   private AuctionGuard() {
      super(ID, "Auction Price Guard", "Stops you listing a BIN far below, or buying one far above, the lowest BIN (hold Ctrl to do it anyway)", Category.TRADING, false);
   }

   @Override
   public String icon() {
      return "⚖";
   }

   private Menu menu(AbstractContainerScreen<?> s) {
      if (s != this.seen) {
         this.seen = s;
         this.menu = Menu.of(Skyblock.strip(s.getTitle().getString()).trim());
         this.tick = -1;
         if (this.menu == null) {
            this.pending = null;
         }
      }
      return this.menu;
   }

   private static long price(ItemStack st) {
      Matcher m = PRICE.matcher(Skyblock.strip(st.getHoverName().getString()));
      if (m.find()) {
         return Long.parseLong(m.group(1).replace(",", ""));
      }
      for (String l : ItemData.lore(st)) {
         if (m.reset(Skyblock.strip(l)).find()) {
            return Long.parseLong(m.group(1).replace(",", ""));
         }
      }
      return 0;
   }

   private Deal deal(AbstractContainerScreen<?> s, Menu m) {
      if (m.button == CONFIRM) {
         return this.pending != null && this.pending.buy == m.buy ? this.pending : null;
      }
      if (s.getMenu().slots.size() <= PRICE_SLOT) {
         return null;
      }
      ItemStack st = s.getMenu().getSlot(ITEM).getItem();
      ItemStack at = s.getMenu().getSlot(PRICE_SLOT).getItem();
      // your own auction has Collect or Cancel here
      if (ItemData.id(st).isEmpty() || m == Menu.VIEW && !Skyblock.strip(at.getHoverName().getString()).startsWith("Buy Item")) {
         return null;
      }
      long price = price(at);
      if (price <= 0 && m == Menu.VIEW) {
         price = price(st);
      }
      return price <= 0 ? null : new Deal(st, price, m.buy);
   }

   /** Lowest BIN of the whole stack, ignoring upgrades, or 0 when unknown. */
   public static double lowestBin(ItemStack st) {
      String key = ItemValue.priceKey(st);
      Double bin = key == null || MIXED.contains(key) ? null : ItemValue.lowestBin(key);
      return bin == null ? 0 : bin * st.getCount();
   }

   /** What the price box shows for a BIN price far below the market, or "" when it is fine. Also while this module is off. */
   public static String listWarning(ItemStack st, long price) {
      Check c = check(new Deal(st, price, false));
      return c == null || !c.bad ? "" : "§6" + TradingHelpers.compact(price) + "§c is " + c.off() + "% below " + (c.lowestBin ? "the lowest BIN" : "its real value");
   }

   private static String badLine(Check c) {
      return "§c" + c.off() + "% " + (c.deal.buy ? "above" : "below") + " " + c.against() + " §6" + TradingHelpers.compact(c.market);
   }

   /** Null while no price is known for the item. */
   private static Check check(Deal d) {
      double low = lowestBin(d.stack);
      // Upgrades are worth more than the plain item. When selling, only similar sales count, as added-up parts rarely sell in full.
      double market = Math.max(low, ItemValue.worth(d.stack) * (double) d.stack.getCount());
      if (d.buy && SkyNetworth.ready()) {
         market = Math.max(market, SkyNetworth.item(d.stack));
      }
      if (market <= 0) {
         return null;
      }
      double off = d.buy ? d.price - market : market - d.price;
      double limit = market * Opts.n(ID, d.buy ? "over" : "under", d.buy ? 30 : 20) / 100;
      return new Check(d, market, low >= market, off > limit && off >= Opts.n(ID, "min", 100_000));
   }

   @Override
   public void init() {
      ContainerHooks.SLOT_INPUTS.add((s, slot, button, input) -> this.isEnabled() && this.click(s, slot));
      ContainerHooks.OVERLAYS.add((s, g, mx, my) -> {
         if (this.isEnabled()) {
            this.draw(s, g);
         }
      });
   }

   private boolean click(AbstractContainerScreen<?> s, int slot) {
      Menu m = this.menu(s);
      if (m == null || slot != m.button) {
         return false;
      }
      Deal d = this.deal(s, m);
      if (m.button != CONFIRM) {
         this.pending = d == null ? null : new Deal(d.stack.copy(), d.price, d.buy);
         this.accepted = false;
      }
      if (d == null || this.accepted || !Opts.b(ID, d.buy ? "buy" : "list", true)) {
         return false;
      }
      Check c = check(d);
      if (c == null || !c.bad) {
         return false;
      }
      if (TradingHelpers.ctrl()) {
         this.accepted = true;
         return false;
      }
      if (System.currentTimeMillis() - this.warnedAt > 1500) {
         this.warnedAt = System.currentTimeMillis();
         Chat.mod("§cBlocked " + (d.buy ? "buying" : "listing") + " §r" + ItemData.formatted(d.stack.getHoverName()) + "§c for §6" + TradingHelpers.compact(d.price)
            + "§c: that is " + c.off() + "% " + (d.buy ? "above" : "below") + " the " + c.against() + " (§6" + TradingHelpers.compact(c.market) + "§c). Hold Ctrl and click to "
            + (d.buy ? "buy" : "list") + " it anyway.");
      }
      return true;
   }

   private void draw(AbstractContainerScreen<?> s, GuiGraphicsExtractor g) {
      Menu m = this.menu(s);
      if (m == null) {
         return;
      }
      if (this.tick < 0 || Ticks.now() - this.tick >= 5) {
         this.tick = Ticks.now();
         this.line = this.text(this.deal(s, m));
      }
      if (!this.line.isEmpty()) {
         var font = Minecraft.getInstance().font;
         g.text(font, this.line, ContainerHooks.left(s) + 88 - font.width(this.line) / 2, Math.max(1, ContainerHooks.top(s) - 11), 0xFFFFFFFF, true);
      }
   }

   private String text(Deal d) {
      if (d == null || !Opts.b(ID, d.buy ? "buy" : "list", true)) {
         return "";
      }
      Check c = check(d);
      if (c != null && c.bad) {
         return badLine(c) + (this.accepted && this.pending != null ? "" : "§c, Ctrl to " + (d.buy ? "buy" : "list"));
      }
      if (!Opts.b(ID, "show", true)) {
         return "";
      }
      return c == null ? "§7Lowest BIN: unknown" : "§7" + (c.lowestBin ? "Lowest BIN" : "Item value") + ": §6" + TradingHelpers.compact(c.market);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .toggle("list", "Guard listing", true)
         .slider("under", "Block when below by more than", 5, 90, 5, 20, v -> (int) v + "%")
         .toggle("buy", "Guard buying", true)
         .slider("over", "Block when above by more than", 5, 300, 5, 30, v -> (int) v + "%")
         .slider("min", "Ignore differences under", 0, 5_000_000, 50_000, 100_000, v -> TradingHelpers.compact(v))
         .toggle("show", "Show lowest BIN in auction menus", true));
   }
}
