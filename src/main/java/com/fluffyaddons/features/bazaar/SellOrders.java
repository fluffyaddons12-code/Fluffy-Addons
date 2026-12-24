package com.fluffyaddons.features.bazaar;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.Ticks;
import com.fluffyaddons.features.itemvalue.ItemValue;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Bazaar Sell Orders: in the Bazaar's Manage Orders menu, green on sell orders nobody undercuts and red on the others with
 * how many items are offered cheaper, plus the coins all sell orders bring in once they are filled.
 */
public final class SellOrders extends Feature {
   public static final SellOrders INSTANCE = new SellOrders();
   private static final String ID = "bazaarorders";
   private static final int GREEN = 0xA03E8E5A;
   private static final int RED = 0xA0B03A3A;
   private static final String NUM = "([\\d,.]+[kKmMbB]?)";
   private static final Pattern NAME = Pattern.compile("^SELL:? (.+)$");
   private static final Pattern AMOUNT = Pattern.compile("^(?:Offer|Order) amount: " + NUM + "x?");
   private static final Pattern FILLED = Pattern.compile("^Filled: " + NUM + "/" + NUM);
   private static final Pattern PRICE = Pattern.compile("^Price per unit: " + NUM + " coins?");
   private static final Pattern CLAIM = Pattern.compile("^You have " + NUM + " coins? to claim");

   private static final class Order {
      final int slot;
      final ItemStack stack;
      final String id;
      final double price;
      /** Items not sold yet. */
      final double left;
      final double claim;
      final boolean expired;
      boolean known;
      double cheaper;
      /** More are cheaper than Hypixel lists. */
      boolean more;
      double best;
      int sharing;

      Order(int slot, ItemStack stack, String id, double price, double left, double claim, boolean expired) {
         this.slot = slot;
         this.stack = stack;
         this.id = id;
         this.price = price;
         this.left = left;
         this.claim = claim;
         this.expired = expired;
      }

      /** Still up for sale. */
      boolean open() {
         return !this.expired && this.left > 0;
      }
   }

   private Screen screen;
   private long readAt;
   private List<Order> orders = List.of();
   private List<String> panel = List.of();
   private int panelWidth;

   private SellOrders() {
      super(ID, "Bazaar Sell Orders", "In your Bazaar orders: green when your sell order is the best, red when it isn't with how many items are cheaper, and the total coins all sell orders will give you", Category.TRADING, false);
   }

   @Override
   public String icon() {
      return "$";
   }

   @Override
   public int iconColor() {
      return 0xFF6FCF97;
   }

   @Override
   public void init() {
      ContainerHooks.SLOT_PRE.add((s, g, slot) -> {
         Order o = this.at(s, slot);
         if (o != null && o.known && Opts.b(ID, "highlight", true)) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, o.cheaper > 0 ? RED : GREEN);
      });
      ContainerHooks.SLOT_POST.add((s, g, slot) -> {
         Order o = this.at(s, slot);
         if (o == null || !o.known || o.cheaper <= 0 || !Opts.b(ID, "count", true)) return;
         Font font = Minecraft.getInstance().font;
         String t = ItemValue.shortNum(o.cheaper) + (o.more ? "+" : "");
         int w = font.width(t);
         float scale = Math.min(0.6F, 16F / (w + 2));
         g.pose().pushMatrix();
         g.pose().translate(slot.x + 8, slot.y + 16 - 9 * scale);
         g.pose().scale(scale, scale);
         g.fill(-w / 2 - 1, -1, w / 2 + 2, 9, 0xD0100D19);
         g.text(font, t, -w / 2, 0, 0xFFFF8A8A, false);
         g.pose().popMatrix();
      });
      ContainerHooks.OVERLAYS.add((s, g, mx, my) -> this.drawPanel(s, g));
      ContainerHooks.CLOSE.add(this::forget);
      ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
         if (this.screen == null || !this.isEnabled()) return;
         for (Order o : this.orders) {
            if (o.stack == stack) {
               tooltip(o, lines);
               return;
            }
         }
      });
   }

   private void forget() {
      this.screen = null;
      this.orders = List.of();
      this.panel = List.of();
   }

   /** The order in a slot, or null. Reads the menu again four times a second. */
   private Order at(AbstractContainerScreen<?> s, Slot slot) {
      if (!this.update(s)) return null;
      for (Order o : this.orders) {
         if (o.slot == slot.index) return o.stack == slot.getItem() ? o : null;
      }
      return null;
   }

   private boolean update(AbstractContainerScreen<?> s) {
      long now = Ticks.now();
      if (s == this.screen && now >= this.readAt && now - this.readAt < 5) return !this.orders.isEmpty();
      if (!this.isEnabled() || !Skyblock.inSkyblock() || !s.getTitle().getString().contains("Bazaar Orders")) {
         if (this.screen != null) this.forget();
         return false;
      }
      this.screen = s;
      this.readAt = now;
      List<Order> found = new ArrayList<>();
      for (Slot slot : s.getMenu().slots) {
         if (slot.container instanceof Inventory || !slot.hasItem()) continue;
         Order o = read(slot);
         if (o != null) found.add(o);
      }
      if (!found.isEmpty()) BazaarBook.refresh();
      for (Order o : found) compare(o, found);
      this.orders = found;
      this.buildPanel();
      return !found.isEmpty();
   }

   private static Order read(Slot slot) {
      ItemStack st = slot.getItem();
      Matcher m = NAME.matcher(Skyblock.strip(st.getHoverName().getString()).trim());
      if (!m.matches()) return null;
      String name = m.group(1);
      double amount = 0, filled = 0, price = 0, claim = 0;
      boolean expired = false;
      for (String line : ItemData.lore(st)) {
         String l = Skyblock.strip(line).trim();
         if ((m = AMOUNT.matcher(l)).find()) amount = number(m.group(1));
         else if ((m = FILLED.matcher(l)).find()) {
            filled = number(m.group(1));
            if (l.contains("100%")) filled = Double.MAX_VALUE;
         } else if ((m = PRICE.matcher(l)).find()) price = number(m.group(1));
         else if ((m = CLAIM.matcher(l)).find()) claim = number(m.group(1));
         else if (l.startsWith("Expired")) expired = true;
      }
      if (price <= 0 || amount <= 0) return null;
      String id = BazaarBook.offers.containsKey(ItemData.id(st)) ? ItemData.id(st) : BazaarBook.product(name);
      return new Order(slot.index, st, id, price, Math.max(0, amount - filled), claim, expired);
   }

   /** Counts what others offer below this order's price; your own orders for the same item don't count against you. */
   private static void compare(Order o, List<Order> all) {
      if (!o.open() || o.id == null) return;
      List<BazaarBook.Level> levels = BazaarBook.offers.get(o.id);
      if (levels == null) return;
      o.known = true;
      for (BazaarBook.Level l : levels) {
         if (l.price() > o.price + 0.01) break;
         double amount = l.amount();
         int count = l.orders();
         for (Order mine : all) {
            if (mine.open() && o.id.equals(mine.id) && Math.abs(mine.price - l.price()) < 0.01) {
               amount -= mine.left;
               count--;
            }
         }
         if (count <= 0) continue;
         if (l.price() < o.price - 0.01) {
            if (o.best <= 0) o.best = l.price();
            o.cheaper += Math.max(1, amount);
         } else {
            o.sharing = count;
         }
      }
      o.more = o.cheaper > 0 && levels.size() >= BazaarBook.MAX_LEVELS && levels.get(levels.size() - 1).price() < o.price - 0.01;
   }

   private static void tooltip(Order o, List<Component> lines) {
      if (!o.open()) return;
      lines.add(Component.empty());
      if (!o.known) {
         lines.add(Component.literal(BazaarBook.offers.isEmpty() ? "§7Loading Bazaar offers..." : "§7This item's Bazaar offers aren't known"));
         return;
      }
      if (o.cheaper > 0) {
         lines.add(Component.literal("§cNot the best sell order"));
         lines.add(Component.literal("§7Items sold cheaper: §c" + String.format(Locale.ROOT, "%,.0f", o.cheaper) + (o.more ? "+" : "")));
         lines.add(Component.literal("§7Best price: §6" + String.format(Locale.ROOT, "%,.1f", o.best) + " coins"));
      } else {
         lines.add(Component.literal("§aBest sell order"));
         if (o.sharing > 0) lines.add(Component.literal("§7Same price as §e" + o.sharing + "§7 other order" + (o.sharing == 1 ? "" : "s")));
      }
      lines.add(Component.literal("§8Bazaar list from " + Math.max(0, (System.currentTimeMillis() - BazaarBook.updatedAt) / 1000) + "s ago"));
   }

   private void buildPanel() {
      if (this.orders.isEmpty() || !Opts.b(ID, "total", true)) {
         this.panel = List.of();
         return;
      }
      double keep = 1.0 - Opts.n(ID, "tax", 1.25) / 100.0;
      double total = 0, claim = 0;
      int best = 0, beaten = 0;
      for (Order o : this.orders) {
         claim += o.claim;
         total += o.claim + o.left * o.price * keep;
         if (o.known && o.cheaper > 0) beaten++;
         else if (o.known) best++;
      }
      List<String> l = new ArrayList<>();
      l.add("§6Sell orders §8(" + this.orders.size() + ")");
      l.add("§7Total §6" + ItemValue.shortNum(total));
      if (claim > 0) l.add("§7To claim §e" + ItemValue.shortNum(claim));
      if (best > 0) l.add("§7Best §a" + best);
      if (beaten > 0) l.add("§7Not best §c" + beaten);
      Font font = Minecraft.getInstance().font;
      int w = 0;
      for (String s : l) w = Math.max(w, font.width(s));
      this.panel = l;
      this.panelWidth = w + 12;
   }

   private void drawPanel(AbstractContainerScreen<?> s, GuiGraphicsExtractor g) {
      if (!this.update(s) || this.panel.isEmpty()) return;
      Font font = Minecraft.getInstance().font;
      int x = ContainerHooks.left(s) - this.panelWidth - 6;
      if (x < 2) { // no room beside the menu: only the total, above it
         String t = this.panel.get(0) + " " + this.panel.get(1);
         int w = font.width(t) + 12;
         int left = (s.width - w) / 2, top = Math.max(1, ContainerHooks.top(s) - 18);
         Theme.panel(g, left, top, w, 16);
         g.text(font, t, left + 6, top + 4, 0xFFFFFFFF, false);
         return;
      }
      int y = ContainerHooks.top(s);
      Theme.popup(g, x, y, this.panelWidth, this.panel.size() * 10 + 10);
      y += 6;
      for (String t : this.panel) {
         g.text(font, t, x + 6, y, 0xFFFFFFFF, false);
         y += 10;
      }
   }

   /** 71,680, 1,261.8 or 71.6k. */
   private static double number(String s) {
      double times = switch (Character.toLowerCase(s.charAt(s.length() - 1))) {
         case 'k' -> 1e3;
         case 'm' -> 1e6;
         case 'b' -> 1e9;
         default -> 1;
      };
      try {
         return Double.parseDouble((times > 1 ? s.substring(0, s.length() - 1) : s).replace(",", "")) * times;
      } catch (NumberFormatException e) {
         return 0;
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .toggle("highlight", "Green / red behind each sell order", true)
         .toggle("count", "Show how many items are cheaper", true)
         .toggle("total", "Total coins of all sell orders", true)
         .slider("tax", "Bazaar tax taken off the total", 0, 5, 0.125, 1.25, v -> String.format(Locale.ROOT, "%.3f", v).replaceAll("\\.?0+$", "") + "%"));
   }
}
