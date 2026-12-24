package com.fluffyaddons.features.waypoints;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.item.Item;

/** Picks the item shown in front of a route. */
final class IconScreen extends Menu {
   private static final int CELL = 24;
   private static final List<String> FIRST = List.of("diamond_pickaxe", "iron_pickaxe", "prismarine_shard", "amethyst_shard", "red_stained_glass",
      "orange_stained_glass", "lime_stained_glass", "light_blue_stained_glass", "yellow_stained_glass", "packed_ice", "clay_ball", "emerald", "diamond",
      "gold_ingot", "wither_skeleton_skull", "bone", "ender_eye", "blaze_rod", "fishing_rod", "nether_wart", "wheat", "oak_sapling", "chest", "compass");

   private record Entry(String id, String name, String search) {
   }

   private final String zone;
   private final Consumer<String> picked;
   private List<Entry> all = List.of();
   private List<Entry> shown = List.of();
   /** How many suggested ones come first. */
   private int first;
   private String chosen;
   private boolean shimmer;
   private String search = "";
   private final Scroll scroll = new Scroll();

   IconScreen(Screen parent, String now, String zone, Consumer<String> picked) {
      super("Route icon", parent, 344, 300);
      this.zone = zone;
      this.picked = picked;
      this.chosen = ItemIcons.item(now) == null ? "" : ItemIcons.id(now);
      this.shimmer = now.endsWith("*");
   }

   @Override
   protected void init() {
      super.init();
      if (this.all.isEmpty()) {
         this.all = new ArrayList<>();
         for (Item item : ItemIcons.all()) {
            String id = ItemIcons.id(item);
            String name = ItemIcons.stack(id).getHoverName().getString();
            this.all.add(new Entry(id, name, (name + " " + id.substring(id.indexOf(':') + 1).replace('_', ' ') + " " + id).toLowerCase(Locale.ROOT)));
         }
      }
      this.setInitialFocus(this.searchBox("Search items", this.search, s -> {
         this.search = s;
         this.scroll.top();
         this.filter();
      }));
      this.filter();
   }

   private String spec() {
      return this.chosen.isEmpty() ? "" : this.chosen + (this.shimmer ? "*" : "");
   }

   private void done(String spec) {
      this.picked.accept(spec);
      this.onClose();
   }

   private void filter() {
      String[] words = this.search.strip().toLowerCase(Locale.ROOT).split("\\s+");
      List<Entry> out = new ArrayList<>();
      this.first = 0;
      if (this.search.isBlank()) {
         for (String id : FIRST) {
            this.all.stream().filter(e -> e.id.equals("minecraft:" + id)).findFirst().ifPresent(out::add);
         }
         this.first = out.size();
         this.all.stream().filter(e -> !out.subList(0, this.first).contains(e)).forEach(out::add);
      } else {
         this.all.stream().filter(e -> java.util.Arrays.stream(words).allMatch(e.search::contains)).forEach(out::add);
      }
      this.shown = out;
   }

   @Override
   protected String sub() {
      return this.chosen.isEmpty() ? "" : ItemIcons.stack(this.chosen).getHoverName().getString();
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      int x = this.left();
      int w = this.right() - x;
      int y = this.top();
      int foot = this.bottom() - 19;
      int h = foot - 8 - y;
      int columns = Math.max(1, w / CELL);
      int size = w / columns;
      int top = this.beginScroll(g, this.scroll, x, y, w, h);
      int at = top;
      if (this.first > 0) {
         this.label(g, "Often used", x, at + 1);
         at = this.grid(g, x, at + 12, size, columns, 0, this.first, y, h) + 5;
         this.label(g, "All items", x, at + 1);
         at += 12;
      }
      at = this.grid(g, x, at, size, columns, this.first, this.shown.size(), y, h);
      this.endScroll(g, this.scroll, at - top);
      if (this.shown.isEmpty()) {
         this.centerText(g, "Nothing found", x, y + h / 2 - 4, w, DIM);
      }
      this.toggle(g, x, foot - 1, 74, "Shiny", this.shimmer, v -> this.shimmer = v);
      int zw = this.buttonW("Island's icon", null);
      int sw = 62;
      this.button(g, x + w - sw, foot, sw, 19, "Use it", null, true, () -> this.done(this.spec()));
      this.button(g, x + w - sw - 6 - zw, foot, zw, 19, "Island's icon", null, false, () -> this.done(""));
      if (this.over(x + w - sw - 6 - zw, foot, zw, 19)) {
         this.tip("Uses the usual one of " + Scope.zoneName(this.zone));
      }
   }

   /** Returns where it ends. */
   private int grid(GuiGraphicsExtractor g, int x, int y, int size, int columns, int from, int to, int boxY, int boxH) {
      for (int i = from; i < to; i++) {
         int cx = x + (i - from) % columns * size;
         int cy = y + (i - from) / columns * size;
         if (cy + size <= boxY) {
            continue;
         }
         if (cy >= boxY + boxH) {
            break;
         }
         Entry e = this.shown.get(i);
         boolean on = e.id.equals(this.chosen);
         boolean over = this.over(cx, cy, size, size);
         if (on || over) {
            Draw.roundFill(g, cx, cy, size - 1, size - 1, Math.min(Theme.radius(), 6), Theme.raised());
         }
         if (on) {
            Draw.roundOutline(g, cx, cy, size - 1, size - 1, Math.min(Theme.radius(), 6), Theme.accent());
         }
         ItemIcons.draw(g, on && this.shimmer ? e.id + "*" : e.id, cx + (size - 17) / 2, cy + (size - 17) / 2);
         if (over) {
            this.tip(e.name);
         }
         this.hit(cx, cy, size, size, () -> {
            if (this.doubleClick() && e.id.equals(this.chosen)) {
               this.done(this.spec());
            }
            this.chosen = e.id;
         });
      }
      return y + (to - from + columns - 1) / columns * size;
   }

   @Override
   boolean key(KeyEvent e, boolean typing) {
      if (!enter(e)) {
         return false;
      }
      if (this.chosen.isEmpty() && !this.shown.isEmpty() && !this.search.isBlank()) {
         this.chosen = this.shown.getFirst().id;
      }
      this.done(this.spec());
      return true;
   }
}
