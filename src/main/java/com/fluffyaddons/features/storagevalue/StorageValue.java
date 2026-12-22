package com.fluffyaddons.features.storagevalue;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.features.itemvalue.ItemValue;
import com.fluffyaddons.features.profileviewer.SkyNetworth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

/**
 * Storage Value: beside chests, ender chest pages and backpacks, lists the items inside grouped and sorted by value,
 * with the total. Items count with everything on them (enchants, gems, stars...), hover one for its parts; the setting switches
 * back to plain lowest BIN prices.
 * The list is rebuilt at most twice a second and only when the contents change.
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
      super("storagevalue", "Storage Value", "Shows the value of the items in chests, ender chests and backpacks, sorted by value", Category.MISC, false);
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
         .toggle("left", "Show on the left side", false));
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
         update(s, chest, trade);
         if (entries.isEmpty()) return;
         draw(s, g, mx, my, trade);
      });
   }

   private void update(AbstractContainerScreen<?> s, int chest, boolean trade) {
      long now = System.currentTimeMillis();
      if (s == lastScreen && trade == lastTrade && now - lastAt < 500) return;
      int hash = 1;
      for (int i = 0; i < chest; i++) {
         ItemStack st = s.getMenu().getSlot(i).getItem();
         hash = hash * 31 + (st.isEmpty() ? 0 : System.identityHashCode(st) * 7 + st.getCount());
      }
      boolean ready = SkyNetworth.ready();
      int version = SkyNetworth.priceVersion();
      if (s == lastScreen && trade == lastTrade && hash == lastHash && version == lastVersion) {
         lastAt = now;
         return;
      }
      lastScreen = s;
      lastTrade = trade;
      lastHash = hash;
      lastVersion = version;
      lastAt = now;
      Map<String, Entry> map = new HashMap<>();
      double sum = 0;
      for (int i = 0; i < chest; i++) {
         ItemStack st = s.getMenu().getSlot(i).getItem();
         if (st.isEmpty()) continue;
         String key = ItemValue.priceKey(st);
         if (key == null) continue; // menu glass, buttons
         double v;
         LinkedHashMap<String, Double> parts = null;
         if (ready) parts = SkyNetworth.breakdown(st);
         if (trade && parts != null) {
            v = SkyNetworth.item(st);
         } else {
            v = ItemValue.unitPrice(key, false) * st.getCount();
         }
         if (v <= 0) continue;
         sum += v;
         // Upgraded items stay separate in trade mode; plain items group by id.
         String group = trade && parts != null && parts.size() > 2 ? key + "#" + i : key;
         Entry e = map.computeIfAbsent(group, k -> new Entry(st, st.getHoverName().getString()));
         e.count += st.getCount();
         e.value += v;
         if (parts != null && e.parts == null) e.parts = parts;
      }
      List<Entry> list = new ArrayList<>(map.values());
      list.sort((a, b) -> Double.compare(b.value, a.value));
      entries = list;
      total = sum;
   }

   private void draw(AbstractContainerScreen<?> s, net.minecraft.client.gui.GuiGraphicsExtractor g, int mx, int my, boolean trade) {
      var font = Minecraft.getInstance().font;
      int rows = Math.min(entries.size(), Opts.i(this.id, "rows", 15));
      int w = 0;
      for (int i = 0; i < rows; i++) {
         Entry e = entries.get(i);
         w = Math.max(w, font.width(label(e)) + font.width(fmt(e.value)) + 30);
      }
      String head = "§6Total: §e" + fmt(total);
      w = Math.max(w, font.width(head) + 8);
      int h = rows * ROW + 18;
      int x = Opts.b(this.id, "left", false) ? s.leftPos - w - 4 : s.leftPos + s.imageWidth + 4;
      int y = s.topPos;
      Theme.panel(g, x, y, w, h);
      g.text(font, head, x + 4, y + 4, 0xFFFFFFFF, true);
      Entry hover = null;
      for (int i = 0; i < rows; i++) {
         Entry e = entries.get(i);
         int ry = y + 15 + i * ROW;
         g.pose().pushMatrix();
         g.pose().translate(x + 3, ry);
         g.pose().scale(0.625f, 0.625f);
         g.item(e.stack, 0, 0);
         g.pose().popMatrix();
         g.text(font, label(e), x + 15, ry + 2, 0xFFFFFFFF, true);
         String v = fmt(e.value);
         g.text(font, v, x + w - 4 - font.width(v), ry + 2, 0xFFFFAA00, true);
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
      String tot = "§6Total: §e" + fmt(e.value);
      int w = Math.max(font.width(title), font.width(tot));
      for (String[] l : lines) w = Math.max(w, font.width(l[0]) + font.width(l[1]) + 12);
      w += 8;
      int h = (lines.size() + 2) * 10 + 8;
      int x = mx + 12, y = my - 4;
      var win = Minecraft.getInstance().getWindow();
      if (x + w > win.getGuiScaledWidth()) x = mx - w - 12;
      if (y + h > win.getGuiScaledHeight()) y = win.getGuiScaledHeight() - h;
      g.nextStratum();
      Theme.panel(g, x, y, w, h);
      g.text(font, title, x + 4, y + 4, 0xFFFFFFFF, true);
      int ly = y + 16;
      for (String[] l : lines) {
         g.text(font, l[0], x + 4, ly, 0xFFFFAA00, true);
         g.text(font, l[1], x + w - 4 - font.width(l[1]), ly, 0xFFFFFFFF, true);
         ly += 10;
      }
      g.text(font, tot, x + 4, ly, 0xFFFFFFFF, true);
   }

   private static String label(Entry e) {
      String n = e.name.length() > 22 ? e.name.substring(0, 21) + "…" : e.name;
      return e.count > 1 ? n + " §7x" + e.count : n;
   }

   private static String fmt(double v) {
      return ItemValue.shortNum(v);
   }
}
