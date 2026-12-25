package com.fluffyaddons.features.croesus;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.features.itemlist.ItemListCalc;
import com.fluffyaddons.features.itemlist.ItemRepo;
import com.fluffyaddons.features.itemvalue.ItemValue;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Chest Profit: value, cost and profit of each dungeon reward chest, in Croesus and in the chests at the end of a run.
 * Prices: Bazaar instant-sell, else lowest BIN.
 */
public final class ChestProfit extends Feature {
   public static final ChestProfit INSTANCE = new ChestProfit();
   private static final Pattern CHEST = Pattern.compile("^(Wood|Gold|Diamond|Emerald|Obsidian|Bedrock)(?: Chest)*$");
   private static final Pattern ROMAN = Pattern.compile("^(.+) ([IVX]+)$");
   private static final Pattern AMOUNT = Pattern.compile("^(.+?) x([0-9,]+)$");
   private static final Pattern COINS = Pattern.compile("([0-9,]+) Coins");
   private static Map<String, String> byName;
   private static int byNameSize = -1;

   private ChestProfit() {
      super("chestprofit", "Chest Profit", "Value, cost and profit of every dungeon reward chest, in Croesus and at the end of a run. Profitable chests are framed in green", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "⛃";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD36B;
   }

   @Override
   public void init() {
      ContainerHooks.SLOT_POST.add(this::slotLabel);
      ContainerHooks.OVERLAYS.add(this::chestPanel);
   }

   private record Cached(Value value, long at) {
   }

   private static final Map<List<String>, Cached> CACHE = new HashMap<>();

   private record Value(double value, double cost, int unknown) {
      double profit() {
         return this.value - this.cost;
      }
   }

   // ----- Croesus: a run's chest list, one label per chest -----
   private void slotLabel(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, Slot slot) {
      if (!this.isEnabled() || !slot.hasItem() || slot.container == Minecraft.getInstance().player.getInventory()) return;
      ItemStack st = slot.getItem();
      String name = strip(st.getHoverName().getString());
      // Inside a reward chest, the open button lights up when the chest is worth buying.
      if (s.getMenu().containerId == this.profitableMenu && name.equals("Open Reward Chest")) highlight(g, slot.x, slot.y);
      if (!CHEST.matcher(name).matches()) return;
      List<String> lore = ItemData.lore(st);
      long now = System.currentTimeMillis();
      Cached hit = CACHE.get(lore);
      Value v;
      if (hit != null && now - hit.at() < 2000L) {
         v = hit.value();
      } else {
         v = fromLore(lore);
         if (CACHE.size() > 200) CACHE.clear();
         CACHE.put(lore, new Cached(v, now));
      }
      if (v == null) return;
      if (v.profit() > 0) highlight(g, slot.x, slot.y);
      Font font = Minecraft.getInstance().font;
      String t = short_(v.profit());
      int color = v.profit() >= 0 ? 0xFF6BFF8A : 0xFFFF6B6B;
      g.pose().pushMatrix();
      g.pose().translate(slot.x + 8, slot.y + 17);
      g.pose().scale(0.6F, 0.6F);
      int w = font.width(t);
      g.fill(-w / 2 - 2, -1, w / 2 + 2, 9, 0xD0100D19);
      g.text(font, t, -w / 2, 0, color, false);
      g.pose().popMatrix();
   }

   /** A green frame around the slot of a chest that makes a profit. */
   private static void highlight(GuiGraphicsExtractor g, int x, int y) {
      g.fill(x, y, x + 16, y + 16, 0x4040FF6A);
      g.fill(x - 1, y - 1, x + 17, y, 0xFF40FF6A);
      g.fill(x - 1, y + 16, x + 17, y + 17, 0xFF40FF6A);
      g.fill(x - 1, y, x, y + 16, 0xFF40FF6A);
      g.fill(x + 16, y, x + 17, y + 16, 0xFF40FF6A);
   }

   static Value fromLore(List<String> lore) {
      int contents = -1, cost = -1;
      for (int i = 0; i < lore.size(); i++) {
         String l = strip(lore.get(i));
         if (l.equals("Contents")) contents = i;
         if (l.equals("Cost")) cost = i;
      }
      if (contents < 0 || cost < 0) return null;
      double value = 0;
      int unknown = 0;
      for (int i = contents + 1; i < cost; i++) {
         String l = strip(lore.get(i));
         if (l.isEmpty()) continue;
         Double p = price(l);
         if (p == null) unknown++;
         else value += p;
      }
      double c = 0;
      for (int i = cost + 1; i < lore.size(); i++) {
         String l = strip(lore.get(i));
         if (l.isEmpty()) break;
         Matcher m = COINS.matcher(l);
         if (m.find()) c += Double.parseDouble(m.group(1).replace(",", ""));
         else if (!l.equalsIgnoreCase("FREE")) {
            Double p = price(l);
            if (p != null) c += p;
         }
      }
      return new Value(value, c, unknown);
   }

   /** The open reward chest screen that makes a profit, worked out while drawing its price list. */
   private int profitableMenu = -1;

   // ----- an opened reward chest: list what's inside with prices -----
   private void chestPanel(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, int mx, int my) {
      if (!this.isEnabled() || !CHEST.matcher(strip(s.getTitle().getString())).matches()) return;
      Font font = Minecraft.getInstance().font;
      List<String> lines = new ArrayList<>();
      double value = 0, cost = 0;
      for (Slot slot : s.getMenu().slots) {
         if (slot.container == Minecraft.getInstance().player.getInventory() || !slot.hasItem()) continue;
         ItemStack st = slot.getItem();
         String name = strip(st.getHoverName().getString());
         if (name.isEmpty() || name.equals(" ") || st.getItem().toString().contains("glass_pane")) continue;
         if (name.equals("Open Reward Chest")) {
            Value v = fromLore(prependContents(ItemData.lore(st)));
            if (v != null) cost = v.cost();
            continue;
         }
         if (name.equals("Close") || name.equals("Go Back")) continue;
         if (name.equals("Enchanted Book")) name = book(st);
         String line = name + (st.getCount() > 1 ? " x" + st.getCount() : "");
         Double p = price(line);
         if (p == null) { // the item's own id, for names the item list doesn't know
            double u = ItemValue.unitPrice(ItemValue.priceKey(st), false);
            if (u > 0) p = u * st.getCount();
         }
         if (p != null) value += p;
         lines.add("§f" + name + (st.getCount() > 1 ? " §8x" + st.getCount() : "") + " §6" + (p == null ? "§8?" : short_(p)));
      }
      if (lines.isEmpty()) return;
      double profit = value - cost;
      this.profitableMenu = profit > 0 ? s.getMenu().containerId : -1;
      lines.add("");
      lines.add("§7Value §6" + short_(value));
      lines.add("§7Cost §c" + short_(cost));
      lines.add("§7Profit " + (profit >= 0 ? "§a" : "§c") + short_(profit));
      int w = 0;
      for (String l : lines) w = Math.max(w, font.width(l));
      int x = ContainerHooks.left(s) - w - 18, y = ContainerHooks.top(s);
      if (x < 4) x = 4;
      Theme.popup(g, x, y, w + 12, lines.size() * 10 + 10);
      int ly = y + 6;
      for (String l : lines) {
         g.text(font, l, x + 6, ly, 0xFFFFFFFF, false);
         ly += 10;
      }
   }

   /** "Enchanted Book" holds its enchant in the item data: "Legion V". */
   private static String book(ItemStack st) {
      String[] key = String.valueOf(ItemValue.priceKey(st)).split(";");
      if (key.length != 2 || !key[1].matches("\\d{1,2}")) return "Enchanted Book";
      StringBuilder b = new StringBuilder();
      for (String w : key[0].split("_")) {
         if (w.isEmpty() || w.equals("ULTIMATE") && !key[0].matches("ULTIMATE_(WISE|JERRY)")) continue;
         b.append(w.charAt(0)).append(w.substring(1).toLowerCase(Locale.ROOT)).append(' ');
      }
      return b + ROMANS[Integer.parseInt(key[1]) % ROMANS.length];
   }

   private static final String[] ROMANS = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

   private static List<String> prependContents(List<String> lore) {
      List<String> l = new ArrayList<>();
      l.add("Contents");
      l.addAll(lore);
      return l;
   }

   // ----- prices -----
   static Double price(String line) {
      String l = line.trim();
      double qty = 1;
      Matcher am = AMOUNT.matcher(l);
      if (am.matches()) {
         l = am.group(1).trim();
         qty = Double.parseDouble(am.group(2).replace(",", ""));
      }
      if (l.endsWith(" Essence")) {
         String type = l.substring(0, l.length() - 8).toUpperCase(Locale.ROOT);
         Double p = ItemListCalc.priceOrNull("bzs", "ESSENCE_" + type);
         return p == null ? null : p * qty;
      }
      if (l.startsWith("Enchanted Book (") && l.endsWith(")")) {
         l = l.substring(16, l.length() - 1);
      }
      Matcher rm = ROMAN.matcher(l);
      if (rm.matches()) {
         String ench = rm.group(1).toUpperCase(Locale.ROOT).replace(' ', '_').replace("'", "");
         int lvl = roman(rm.group(2));
         Double p = ItemListCalc.priceOrNull("bzs", "ENCHANTMENT_" + ench + "_" + lvl);
         // Legion, Wisdom, One For All... are ultimate enchants without saying so
         if (p == null) p = ItemListCalc.priceOrNull("bzs", "ENCHANTMENT_ULTIMATE_" + ench + "_" + lvl);
         if (p != null) return p * qty;
      }
      String id = idFor(l);
      if (id == null) return null;
      Double p = ItemListCalc.priceOrNull("bzs", id);
      if (p == null) p = ItemListCalc.priceOrNull("lb", id);
      return p == null ? null : p * qty;
   }

   private static String idFor(String name) {
      List<ItemRepo.Entry> all = ItemRepo.all();
      if (all.isEmpty()) {
         ItemRepo.load(false);
         return null;
      }
      if (byName == null || byNameSize != all.size()) {
         Map<String, String> m = new HashMap<>();
         for (ItemRepo.Entry e : all) {
            if (e.kind == ItemRepo.Kind.ITEM) m.putIfAbsent(e.plainName, e.id);
         }
         byName = m;
         byNameSize = all.size();
      }
      return byName.get(name.toLowerCase(Locale.ROOT));
   }

   private static int roman(String r) {
      int total = 0, prev = 0;
      for (int i = r.length() - 1; i >= 0; i--) {
         int v = switch (r.charAt(i)) {
            case 'I' -> 1;
            case 'V' -> 5;
            case 'X' -> 10;
            default -> 0;
         };
         total += v < prev ? -v : v;
         prev = Math.max(prev, v);
      }
      return total;
   }

   private static String strip(String s) {
      return s.replaceAll("§.", "").trim();
   }

   private static String short_(double v) {
      double a = Math.abs(v);
      String s;
      if (a >= 1e9) s = String.format(Locale.ROOT, "%.2fb", a / 1e9);
      else if (a >= 1e6) s = String.format(Locale.ROOT, "%.2fm", a / 1e6);
      else if (a >= 1e3) s = String.format(Locale.ROOT, "%.1fk", a / 1e3);
      else s = String.valueOf((long) a);
      return (v < 0 ? "-" : "") + s;
   }
}
