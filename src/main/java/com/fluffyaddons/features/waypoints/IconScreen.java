package com.fluffyaddons.features.waypoints;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;

/** Picks the item shown in front of a route. */
final class IconScreen extends Menu {
   private static final int CELL = 20;
   private static final List<String> FIRST = List.of("diamond_pickaxe", "iron_pickaxe", "prismarine_shard", "amethyst_shard", "red_stained_glass",
      "orange_stained_glass", "lime_stained_glass", "light_blue_stained_glass", "yellow_stained_glass", "packed_ice", "clay_ball", "emerald", "diamond",
      "gold_ingot", "wither_skeleton_skull", "bone", "ender_eye", "blaze_rod", "fishing_rod", "nether_wart", "wheat", "oak_sapling", "chest", "compass");

   private record Entry(String id, String name, String search) {
   }

   private final String zone;
   private final Consumer<String> picked;
   private List<Entry> all = List.of();
   private List<Entry> shown = List.of();
   /** The suggested ones come first, with a line after them. */
   private int first;
   private String chosen;
   private boolean shimmer;
   private String search = "";
   private final Scroll scroll = new Scroll();
   private int gx;
   private int gy;
   private int gw;
   private int gh;
   private int columns = 1;

   IconScreen(Screen parent, String now, String zone, Consumer<String> picked) {
      super("Route icon", parent);
      this.zone = zone;
      this.picked = picked;
      this.chosen = ItemIcons.item(now) == null ? "" : ItemIcons.id(now);
      this.shimmer = now.endsWith("*");
   }

   @Override
   protected void init() {
      if (this.all.isEmpty()) {
         this.all = new ArrayList<>();
         for (Item item : ItemIcons.all()) {
            String id = ItemIcons.id(item);
            String name = ItemIcons.stack(id).getHoverName().getString();
            this.all.add(new Entry(id, name, (name + " " + id.substring(id.indexOf(':') + 1).replace('_', ' ') + " " + id).toLowerCase(Locale.ROOT)));
         }
      }
      this.dialog(Math.min(372, this.width - EDGE * 2), Math.min(320, this.height - EDGE * 2));
      int x = this.px + EDGE;
      this.gw = this.pw - EDGE * 2;
      int sy = this.py + EDGE + 36 + GAP;
      EditBox box = this.field(x, sy, this.gw, this.search, "Search items", 64);
      box.setResponder(s -> {
         this.search = s;
         this.scroll.to(0);
         this.filter();
      });
      this.setInitialFocus(box);
      int y = this.py + this.ph - EDGE - BUTTON;
      this.gx = x;
      this.gy = sy + BUTTON + GAP;
      this.gh = Math.max(CELL, y - GAP - this.gy);
      this.columns = Math.max(1, (this.gw - 14) / CELL);
      this.add(new Knob(x, y, BUTTON, "Enchanted", () -> this.shimmer = !this.shimmer).tick(() -> this.shimmer));
      int right = x + this.gw;
      int zoneW = this.font.width("Use zone icon") + 16;
      this.add(new Knob(right - 132 - 4 - zoneW, y, zoneW, "Use zone icon", () -> this.done("")));
      this.add(new Knob(right - 132, y, 64, "Cancel", this::onClose));
      this.add(new Knob(right - 64, y, 64, "Save", () -> this.done(this.spec())));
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
      this.scroll.size(this.gh, out.isEmpty() ? 0 : this.rowY(this.cell(out.size() - 1) / this.columns) + CELL + 3);
   }

   private int firstRows() {
      return (this.first + this.columns - 1) / this.columns;
   }

   /** The place in the grid: the row of the last suggested one isn't filled up. */
   private int cell(int i) {
      return i < this.first ? i : i - this.first + this.firstRows() * this.columns;
   }

   private int rowY(int row) {
      return 3 + row * CELL + (this.first > 0 && row >= this.firstRows() ? GAP : 0);
   }

   private int at(double mx, double my) {
      if (!in(mx, my, this.gx, this.gy, this.gw, this.gh) || mx < this.gx + 3) {
         return -1;
      }
      int column = (int)(mx - this.gx - 3) / CELL;
      int y = (int)my - this.gy + this.scroll.at;
      int split = this.rowY(this.firstRows());
      int row = this.first > 0 && y >= split ? this.firstRows() + (y - split) / CELL : Math.floorDiv(y - 3, CELL);
      if (column >= this.columns || row < 0 || this.first > 0 && y < split && row >= this.firstRows()) {
         return -1;
      }
      int cell = row * this.columns + column;
      int i = row < this.firstRows() ? cell < this.first ? cell : -1 : cell - this.firstRows() * this.columns + this.first;
      return i < this.shown.size() ? i : -1;
   }

   @Override
   void paint(GuiGraphicsExtractor g, int mx, int my) {
      int x = this.px + EDGE;
      int y = this.py + EDGE;
      g.fill(x, y, x + 36, y + 36, 0x50000000);
      g.outline(x, y, 36, 36, 0x70000000);
      String spec = this.chosen.isEmpty() ? ItemIcons.of(this.zone) : this.spec();
      g.pose().pushMatrix();
      g.pose().translate(x + 2, y + 2);
      g.pose().scale(2, 2);
      ItemIcons.draw(g, spec, 0, 0);
      g.pose().popMatrix();
      g.text(this.font, this.title, x + 44, y + 5, TEXT, false);
      this.clip(g, this.chosen.isEmpty() ? "Zone icon" : ItemIcons.stack(spec).getHoverName().getString(), x + 44, y + 19, this.gw - 44, DIM);
      g.text(this.font, "Enchanted", x + BUTTON + 4, this.py + this.ph - EDGE - 14, TEXT, false);
      int over = this.at(mx, my);
      g.fill(this.gx, this.gy, this.gx + this.gw, this.gy + this.gh, 0x28000000);
      g.enableScissor(this.gx, this.gy, this.gx + this.gw, this.gy + this.gh);
      if (this.first > 0) {
         int line = this.gy + this.rowY(this.firstRows()) - this.scroll.at - 5;
         g.fill(this.gx + 3, line, this.gx + this.gw - 11, line + 1, BORDER);
      }
      for (int i = 0; i < this.shown.size(); i++) {
         int cell = this.cell(i);
         int cy = this.gy + this.rowY(cell / this.columns) - this.scroll.at;
         if (cy + CELL <= this.gy) {
            continue;
         }
         if (cy >= this.gy + this.gh) {
            break;
         }
         int cx = this.gx + 3 + cell % this.columns * CELL;
         Entry e = this.shown.get(i);
         boolean on = e.id.equals(this.chosen);
         if (on) {
            g.fill(cx, cy, cx + CELL, cy + CELL, accent() & 0xFFFFFF | 0x40000000);
            g.outline(cx, cy, CELL, CELL, accent());
         } else if (i == over) {
            g.fill(cx, cy, cx + CELL, cy + CELL, HOVER);
         }
         ItemIcons.draw(g, on && this.shimmer ? e.id + "*" : e.id, cx + 2, cy + 2);
      }
      g.disableScissor();
      if (this.shown.isEmpty()) {
         g.text(this.font, "No items match", this.gx + (this.gw - this.font.width("No items match")) / 2, this.gy + this.gh / 2 - 4, MUTED, false);
      }
      this.scroll.draw(g, this.gx + this.gw - 1, this.gy, mx, my);
      if (over >= 0) {
         g.requestCursor(CursorTypes.POINTING_HAND);
         g.setTooltipForNextFrame(this.font, List.of(Component.literal(this.shown.get(over).name).getVisualOrderText(),
            Component.literal(this.shown.get(over).id).withStyle(ChatFormatting.DARK_GRAY).getVisualOrderText()), mx, my);
      }
   }

   @Override
   boolean press(MouseButtonEvent e, boolean twice) {
      if (this.scroll.press(e.x(), e.y())) {
         return true;
      }
      int i = this.at(e.x(), e.y());
      if (i < 0) {
         return false;
      }
      boolean same = this.shown.get(i).id.equals(this.chosen);
      this.chosen = this.shown.get(i).id;
      if (twice && same) {
         this.done(this.spec());
      }
      return true;
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      return this.scroll.drag(e.y()) || super.mouseDragged(e, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      this.scroll.release();
      return super.mouseReleased(e);
   }

   @Override
   boolean wheel(double mx, double my, double by) {
      this.scroll.wheel(by, CELL * 2);
      return true;
   }

   @Override
   boolean key(KeyEvent e, boolean typing) {
      if (e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER) {
         if (this.chosen.isEmpty() && !this.shown.isEmpty() && !this.search.isBlank()) {
            this.chosen = this.shown.getFirst().id;
         }
         this.done(this.spec());
         return true;
      }
      return false;
   }
}
