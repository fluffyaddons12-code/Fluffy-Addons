package com.fluffyaddons.features.storagevalue;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.Ui;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.features.itemvalue.ItemValue;
import com.fluffyaddons.features.profileviewer.SkyNetworth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

/**
 * Storage Value: beside chests, ender chest pages and backpacks, lists the items inside grouped and sorted by value,
 * with the total. Items count with everything on them (enchants, gems, stars...), hover one for its parts; the setting switches
 * back to plain lowest BIN prices.
 * The list is rebuilt at most twice a second and only when the contents or prices change. The Storage Overlay draws in place of
 * the chest screen, so it leaves room beside its panel and calls {@link #drawSide} itself.
 */
public final class StorageValue extends Feature {
   public static final StorageValue INSTANCE = new StorageValue();
   private static final int ROW = 12;

   private static final class Entry {
      final ItemStack stack;
      final String name;
      int count;
      double value;
      LinkedHashMap<String, Double> parts;

      Entry(ItemStack st, String name) {
         this.stack = st;
         this.name = name;
      }
   }

   private Object lastScreen;
   private long lastAt;
   private int lastHash;
   private int lastVersion;
   private boolean lastTrade;
   private List<Entry> entries = List.of();
   private double total;

   private StorageValue() {
      super("storagevalue", "Storage Value", "Shows the value of the items in chests, ender chests and backpacks, sorted by value", Category.TRADING, false);
   }

   @Override
   public String icon() {
      return "$";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD700;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .toggle("worth", "Actual item value (off = lowest BIN of the plain item)", true)
         .slider("rows", "Max rows", 5, 30, 1, 15, v -> String.valueOf((int) v))
         .toggle("left", "Show on the left side", false)
         .toggle("overlay", "Show beside the Storage Overlay, for the open page", true));
   }

   private static boolean storageTitle(String t) {
      return t.contains("Chest") || t.contains("Backpack") || t.startsWith("Storage");
   }

   @Override
   public void init() {
      ContainerHooks.OVERLAYS.add((s, g, mx, my) -> {
         if (!this.isEnabled() || !Skyblock.inSkyblock()) return;
         String title = Skyblock.strip(s.getTitle().getString());
         if (!storageTitle(title)) return;
         int chest = s.getMenu().slots.size() - 36;
         if (chest <= 0) return;
         boolean trade = Opts.b(this.id, "worth", true);
         update(s, () -> chest(s, chest), trade);
         if (entries.isEmpty()) return;
         draw(s, g, mx, my);
      });
   }

   /** Pricing a full storage takes a while, so a rebuild works through its stacks a little per frame. */
   private static final long BUDGET_NANOS = 1_500_000L;
   private List<ItemStack> work;
   private int workAt;
   private Map<String, Entry> workMap;
   private double workSum;

   private static List<ItemStack> chest(AbstractContainerScreen<?> s, int chest) {
      List<ItemStack> out = new ArrayList<>(chest);
      for (int i = 0; i < chest; i++) out.add(s.getMenu().getSlot(i).getItem());
      return out;
   }

   private void update(Object screen, Supplier<List<ItemStack>> source, boolean trade) {
      if (screen != lastScreen || trade != lastTrade) {
         lastScreen = screen;
         lastTrade = trade;
         lastAt = 0;
         lastHash = 0;
         work = null;
         entries = List.of();
      }
      long now = System.currentTimeMillis();
      if (work == null && now - lastAt >= 500) {
         lastAt = now;
         List<ItemStack> stacks = source.get();
         int hash = 1;
         for (ItemStack st : stacks) hash = hash * 31 + (st.isEmpty() ? 0 : System.identityHashCode(st) * 7 + st.getCount());
         SkyNetworth.ready();
         int version = SkyNetworth.priceVersion();
         if (hash != lastHash || version != lastVersion) {
            lastHash = hash;
            lastVersion = version;
            work = stacks;
            workAt = 0;
            workMap = new HashMap<>();
            workSum = 0;
         }
      }
      if (work == null) return;
      boolean ready = SkyNetworth.ready();
      long end = System.nanoTime() + (entries.isEmpty() ? 3 : 1) * BUDGET_NANOS; // sooner while there is nothing to show yet
      while (workAt < work.size() && System.nanoTime() < end) {
         count(work.get(workAt), workAt, ready, trade);
         workAt++;
      }
      if (workAt < work.size()) return;
      List<Entry> list = new ArrayList<>(workMap.values());
      list.sort((a, b) -> Double.compare(b.value, a.value));
      entries = list;
      total = workSum;
      work = null;
   }

   private void count(ItemStack st, int i, boolean ready, boolean trade) {
      if (st.isEmpty()) return;
      String key = ItemValue.priceKey(st);
      if (key == null) return; // menu glass, buttons
      LinkedHashMap<String, Double> parts = ready ? SkyNetworth.breakdown(st) : null;
      double v = trade && parts != null ? SkyNetworth.item(st) : ItemValue.unitPrice(key, false) * st.getCount();
      if (v <= 0) return;
      workSum += v;
      // Upgraded items stay separate in trade mode; plain items group by id.
      String group = trade && parts != null && parts.size() > 2 ? key + "#" + i : key;
      Entry e = workMap.computeIfAbsent(group, k -> new Entry(st, st.getHoverName().getString()));
      e.count += st.getCount();
      e.value += v;
      if (parts != null && e.parts == null) e.parts = parts;
   }

   /** Width of the list beside the Storage Overlay. */
   private static final int SIDE_W = 170;

   /** Room the Storage Overlay should leave beside its panel for the list, 0 when it isn't shown there. */
   public int sideWidth() {
      return this.isEnabled() && Skyblock.inSkyblock() && Opts.b(this.id, "overlay", true) ? SIDE_W : 0;
   }

   public boolean leftSide() {
      return Opts.b(this.id, "left", false);
   }

   /** The list for the page open in the Storage Overlay, in the room it left at (x, y), at most maxH tall. */
   public void drawSide(AbstractContainerScreen<?> s, Supplier<List<ItemStack>> page, net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, int maxH, int mx, int my) {
      update(s, page, Opts.b(this.id, "worth", true));
      if (!entries.isEmpty()) draw(g, x, y, SIDE_W, Math.min(rows(), (maxH - 24) / ROW), mx, my);
   }

   private int rows() {
      return Math.min(entries.size(), Opts.i(this.id, "rows", 15));
   }

   private void draw(AbstractContainerScreen<?> s, net.minecraft.client.gui.GuiGraphicsExtractor g, int mx, int my) {
      var font = Minecraft.getInstance().font;
      int rows = rows();
      int w = Fonts.width(font, head()) + 16;
      for (int i = 0; i < rows; i++) {
         Entry e = entries.get(i);
         w = Math.max(w, Fonts.width(font, label(e)) + Fonts.width(font, fmt(e.value)) + 40);
      }
      draw(g, leftSide() ? s.leftPos - w - 4 : s.leftPos + s.imageWidth + 4, s.topPos, w, rows, mx, my);
   }

   private String head() {
      return "Worth " + fmt(total);
   }

   private void draw(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, int w, int rows, int mx, int my) {
      var font = Minecraft.getInstance().font;
      int h = rows * ROW + 24;
      Theme.panel(g, x, y, w, h);
      String head = head();
      Fonts.text(g, font, head, x + 8, y + 7, 0xFFF2EEF9, false);
      Entry hover = null;
      for (int i = 0; i < rows; i++) {
         Entry e = entries.get(i);
         int ry = y + 20 + i * ROW;
         g.pose().pushMatrix();
         g.pose().translate(x + 7, ry);
         g.pose().scale(0.625f, 0.625f);
         g.item(e.stack, 0, 0);
         g.pose().popMatrix();
         String v = fmt(e.value);
         Fonts.text(g, font, fit(font, e, w - 33 - Fonts.width(font, v)), x + 20, ry + 2, 0xFFA9A1BA, false);
         Fonts.text(g, font, v, x + w - 8 - Fonts.width(font, v), ry + 2, Ui.GOLD, false);
         if (mx >= x && mx < x + w && my >= ry && my < ry + ROW) hover = e;
      }
      if (hover != null && hover.parts != null) breakdown(g, font, hover, mx, my);
   }

   private static void breakdown(net.minecraft.client.gui.GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, Entry e, int mx, int my) {
      List<String[]> lines = new ArrayList<>();
      for (Map.Entry<String, Double> p : e.parts.entrySet()) {
         if (!p.getKey().equals("Total")) lines.add(new String[]{p.getKey(), fmt(p.getValue())});
      }
      String title = e.name;
      double sum = e.parts.getOrDefault("Total", 0.0);
      // One upgraded item: its market value next to what its parts add up to, when they differ.
      if (e.parts.size() > 2 && Math.abs(sum - e.value) > 0.01 * e.value) lines.add(new String[]{"Parts added up", fmt(sum)});
      String tot = "Worth " + fmt(e.value);
      int w = Math.max(Fonts.width(font, title), Fonts.width(font, tot));
      for (String[] l : lines) w = Math.max(w, Fonts.width(font, l[0]) + Fonts.width(font, l[1]) + 12);
      w += 16;
      int h = (lines.size() + 2) * 11 + 14;
      int x = mx + 12, y = my - 4;
      var win = Minecraft.getInstance().getWindow();
      if (x + w > win.getGuiScaledWidth()) x = mx - w - 12;
      if (y + h > win.getGuiScaledHeight()) y = win.getGuiScaledHeight() - h;
      g.nextStratum();
      Theme.popup(g, x, y, w, h);
      Fonts.text(g, font, title, x + 8, y + 7, 0xFFF2EEF9, false);
      int ly = y + 19;
      for (String[] l : lines) {
         Fonts.text(g, font, l[0], x + 8, ly, 0xFFA9A1BA, false);
         Fonts.text(g, font, l[1], x + w - 8 - Fonts.width(font, l[1]), ly, 0xFFF2EEF9, false);
         ly += 11;
      }
      Fonts.text(g, font, tot, x + 8, ly + 1, Ui.GOLD, false);
   }

   /** The label, with the name cut shorter when it is wider than w. */
   private static String fit(net.minecraft.client.gui.Font font, Entry e, int w) {
      String l = label(e);
      if (Fonts.width(font, l) <= w) return l;
      String n = e.count > 1 ? " §7x" + e.count : "";
      return FluffyScreen.fit(font, e.name, w - Fonts.width(font, n)) + n;
   }

   private static String label(Entry e) {
      String n = e.name.length() > 22 ? e.name.substring(0, 21) + "…" : e.name;
      return e.count > 1 ? n + " §7x" + e.count : n;
   }

   private static String fmt(double v) {
      return ItemValue.shortNum(v);
   }
}
