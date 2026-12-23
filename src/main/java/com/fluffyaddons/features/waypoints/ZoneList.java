package com.fluffyaddons.features.waypoints;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The list of islands under the route list's selector. */
final class ZoneList {
   static final int WIDTH = 210;
   /** Views that aren't islands. */
   static final String TEMPORARY = "__temporary__";
   static final String ROOMS = "__dungeon_rooms__";
   private static final int ROW = 22;
   private static final int TAB = 20;
   private static final int DUNGEON = 0xFFFF8A8A;

   /** A zone, a family of zones that folds, or the more/less line. */
   private record Row(String zone, String family, boolean inside, int count) {
   }

   private final ListScreen screen;
   private final Library library;
   private final Set<String> unfolded = new HashSet<>();
   private final Scroll scroll = new Scroll();
   private List<Row> rows = List.of();
   private boolean open;
   private boolean dungeons;
   private boolean more;
   private String search = "";
   /** Picks where a route moves to, instead of what the list shows. */
   private Consumer<String> move;
   private int x;
   private int y;

   ZoneList(ListScreen screen) {
      this.screen = screen;
      this.library = screen.library;
   }

   static String label(String zone) {
      return zone.equals(TEMPORARY) ? "Temporary" : zone.equals(ROOMS) ? "Dungeon Rooms" : Zones.name(zone);
   }

   static int count(Library library, String zone) {
      if (zone.equals(TEMPORARY)) {
         return library.temporaries().stream().mapToInt(r -> r.size() > 0 ? 1 : 0).sum();
      }
      return (int)library.all().stream().filter(r -> zone.equals(ROOMS) ? RoomRoutes.isRoom(r.zone()) : r.zone().equals(zone)).count();
   }

   boolean isOpen() {
      return this.open;
   }

   boolean moving() {
      return this.open && this.move != null;
   }

   String search() {
      return this.search;
   }

   void search(String s) {
      this.search = s;
      this.scroll.to(0);
      this.build();
   }

   void open(int x, int y, Consumer<String> move) {
      this.x = x;
      this.y = y;
      this.move = move;
      this.open = true;
      this.more = move != null;
      this.dungeons = move == null && this.screen.zone().equals(ROOMS);
      this.search = "";
      String family = family(move == null ? this.screen.zone() : this.library.hereOrUnknown());
      if (family != null) {
         this.unfolded.add(family);
      }
      this.scroll.to(0);
      this.build();
   }

   /** The screen was laid out again. */
   void place(int x, int y) {
      this.x = x;
      this.y = y;
      this.build();
   }

   void close() {
      this.open = false;
      this.search = "";
   }

   private static String family(String zone) {
      return zone.startsWith("mineshaft_") ? "Mineshafts" : zone.startsWith("dungeon_f") ? "Catacombs" : zone.startsWith("dungeon_m") ? "Master Mode" : null;
   }

   private String here() {
      String here = this.library.hereOrUnknown();
      return RoomRoutes.isRoom(here) ? ROOMS : here;
   }

   private boolean tabs() {
      return this.move == null && this.search.isBlank();
   }

   private int top() {
      return this.y + (this.tabs() ? TAB + 1 : this.move != null ? TAB : 1);
   }

   private int view() {
      return Math.min(Math.max(1, this.rows.size()) * ROW, this.screen.height - Menu.FOOTER - 8 - this.top());
   }

   private void build() {
      List<Row> out = new ArrayList<>();
      String here = this.here();
      Set<String> zones = new HashSet<>(Zones.all());
      Map<String, Integer> counts = new HashMap<>();
      for (Route r : this.library.all()) {
         if (!RoomRoutes.isRoom(r.zone())) {
            zones.add(r.zone());
            counts.merge(r.zone(), 1, Integer::sum);
         }
      }
      zones.add(here);
      zones.remove("dungeon");
      zones.remove(ROOMS);
      List<String> order = new ArrayList<>(zones);
      Comparator<String> byName = Comparator.comparing(z -> label(z).toLowerCase(Locale.ROOT));
      order.sort(Comparator.<String, Boolean>comparing(z -> !z.equals(here)).thenComparing(z -> !counts.containsKey(z)).thenComparing(byName));
      String word = this.search.strip().toLowerCase(Locale.ROOT);
      if (this.move != null) {
         order.removeIf(z -> z.equals(Zones.UNKNOWN) || z.equals(Zones.ALONE) || Zones.isCatacombs(z));
      } else if (count(this.library, TEMPORARY) > 0) {
         order.addFirst(TEMPORARY);
         counts.put(TEMPORARY, count(this.library, TEMPORARY));
      }
      if (!word.isEmpty()) {
         if (this.move == null) {
            order.add(ROOMS);
            counts.put(ROOMS, count(this.library, ROOMS));
         }
         for (String z : order) {
            String family = family(z);
            if ((label(z) + " " + z + " " + (family == null ? "" : family)).toLowerCase(Locale.ROOT).contains(word)) {
               out.add(new Row(z, null, false, counts.getOrDefault(z, 0)));
            }
         }
      } else if (this.dungeons) {
         this.rows = List.of(new Row(ROOMS, null, false, 0));
         this.scroll.size(ROW, 0);
         return;
      } else {
         boolean hidden = false;
         Set<String> done = new HashSet<>();
         for (String z : order) {
            boolean shown = this.more || counts.containsKey(z) || z.equals(here);
            hidden |= !shown;
            if (!shown) {
               continue;
            }
            String family = family(z);
            if (family == null) {
               out.add(new Row(z, null, false, counts.getOrDefault(z, 0)));
            } else if (done.add(family)) {
               List<String> members = order.stream().filter(o -> family.equals(family(o)) && (this.more || counts.containsKey(o) || o.equals(here))).toList();
               out.add(new Row(null, family, false, members.stream().mapToInt(m -> counts.getOrDefault(m, 0)).sum()));
               if (this.unfolded.contains(family)) {
                  members.forEach(m -> out.add(new Row(m, null, true, counts.getOrDefault(m, 0))));
               }
            }
         }
         if (this.move == null && (hidden || this.more)) {
            out.add(new Row(null, null, false, 0));
         }
      }
      this.rows = out;
      this.scroll.size(this.view(), out.size() * ROW);
   }

   private int at(double mx, double my) {
      int i = (int)Math.floor((my - this.top() + this.scroll.at) / ROW);
      return Menu.in(mx, my, this.x, this.top(), WIDTH, this.view()) && i < this.rows.size() ? i : -1;
   }

   void draw(GuiGraphicsExtractor g, Font font, int mx, int my) {
      int right = this.x + WIDTH;
      int top = this.top();
      Menu.box(g, this.x, this.y, WIDTH, top - this.y + this.view() + 1);
      if (this.tabs()) {
         int split = this.x + WIDTH / 2;
         this.tab(g, font, "Islands", this.x + 1, split, !this.dungeons, mx, my);
         this.tab(g, font, "Dungeons", split, right - 1, this.dungeons, mx, my);
         g.fill(split, this.y, split + 1, this.y + TAB, Menu.BORDER);
         g.fill(this.x + 1, this.y + TAB, right - 1, this.y + TAB + 1, Menu.BORDER);
         g.fill(this.dungeons ? split : this.x + 1, this.y + TAB - 1, this.dungeons ? right - 1 : split, this.y + TAB, Menu.accent());
      } else if (this.move != null) {
         g.fill(this.x + 1, this.y + 1, right - 1, this.y + TAB, Menu.SELECTED);
         g.centeredText(font, "Move route to...", this.x + WIDTH / 2, this.y + 6, Menu.TEXT);
      }
      if (this.rows.isEmpty()) {
         g.centeredText(font, "No zones match", this.x + WIDTH / 2, top + 7, Menu.MUTED);
         return;
      }
      int over = this.at(mx, my);
      g.enableScissor(this.x, top, right, top + this.view());
      for (int i = this.scroll.at / ROW; i < this.rows.size() && i * ROW - this.scroll.at < this.view(); i++) {
         this.row(g, font, this.rows.get(i), top + i * ROW - this.scroll.at, i == over, i + 1 < this.rows.size());
      }
      g.disableScissor();
      if (over >= 0) {
         g.requestCursor(CursorTypes.POINTING_HAND);
      }
      this.scroll.draw(g, right - 1, top, mx, my);
   }

   private void tab(GuiGraphicsExtractor g, Font font, String name, int x0, int x1, boolean on, int mx, int my) {
      boolean hot = Menu.in(mx, my, x0, this.y, x1 - x0, TAB);
      if (on || hot) {
         g.fill(x0, this.y + 1, x1, this.y + TAB, on ? Menu.SELECTED : Menu.HOVER);
      }
      g.text(font, name, x0 + (x1 - x0 - font.width(name)) / 2, this.y + 6, on ? Menu.TEXT : Menu.DIM, false);
   }

   private void row(GuiGraphicsExtractor g, Font font, Row r, int y, boolean hot, boolean line) {
      int x0 = this.x + 1;
      int x1 = this.x + WIDTH - 1;
      boolean chosen = r.zone != null && this.move == null && r.zone.equals(this.screen.zone());
      if (hot || chosen) {
         g.fill(x0, y, x1, y + ROW, chosen ? Menu.SELECTED : Menu.HOVER);
      }
      if (r.zone == null && r.family == null) {
         String s = this.more ? "Show Less" : "Show More";
         g.text(font, s, x0 + (x1 - x0 - font.width(s)) / 2, y + 7, hot ? Menu.TEXT : Menu.DIM, false);
         return;
      }
      if (this.dungeons && this.search.isBlank() && this.move == null) {
         String s = "All rooms shown in route list";
         g.text(font, s, x0 + (x1 - x0 - font.width(s)) / 2, y + 7, DUNGEON, false);
         return;
      }
      int accent = ROOMS.equals(r.zone) ? DUNGEON : Menu.accent();
      if (chosen) {
         g.fill(x0, y, x0 + 2, y + ROW, accent);
      }
      int x = this.x + 8 + (r.inside ? 10 : 0);
      String count = String.valueOf(r.count);
      int end = x1 - 10 - font.width(count);
      g.text(font, count, end, y + 7, Menu.MUTED, false);
      if (r.family != null) {
         Menu.arrow(g, x + 4, y + 11, this.unfolded.contains(r.family) ? 2 : 1, Menu.DIM);
         x += 14;
      } else if (r.zone.equals(this.here())) {
         g.fill(end - 10, y + 9, end - 6, y + 13, Menu.accent());
      }
      this.screen.clip(g, r.family != null ? r.family : label(r.zone), x, y + 7, end - 14 - x, chosen ? accent : r.family != null || r.count > 0 ? Menu.TEXT : Menu.DIM);
      if (line) {
         g.fill(x0, y + ROW - 1, x1, y + ROW, Menu.BORDER);
      }
   }

   /** Whether the click was in the list. */
   boolean click(double mx, double my) {
      if (this.scroll.press(mx, my)) {
         return true;
      }
      if (this.tabs() && Menu.in(mx, my, this.x, this.y, WIDTH, TAB)) {
         this.dungeons = mx >= this.x + WIDTH / 2.0;
         this.scroll.to(0);
         this.build();
         Menu.click();
         return true;
      }
      int i = this.at(mx, my);
      if (i < 0) {
         return Menu.in(mx, my, this.x, this.y, WIDTH, this.top() - this.y + this.view());
      }
      Menu.click();
      this.pick(this.rows.get(i));
      return true;
   }

   private void pick(Row r) {
      if (r.family != null) {
         if (!this.unfolded.remove(r.family)) {
            this.unfolded.add(r.family);
         }
         this.build();
      } else if (r.zone == null) {
         this.more = !this.more;
         this.build();
      } else {
         Consumer<String> to = this.move;
         this.close();
         if (to != null) {
            to.accept(r.zone);
         } else {
            this.screen.show(r.zone);
         }
      }
   }

   /** Enter takes the first match. */
   void first() {
      this.rows.stream().filter(r -> r.zone != null).findFirst().ifPresent(this::pick);
   }

   void wheel(double by) {
      this.scroll.wheel(by, ROW);
   }

   boolean drag(double my) {
      return this.scroll.drag(my);
   }

   void release() {
      this.scroll.release();
   }
}
