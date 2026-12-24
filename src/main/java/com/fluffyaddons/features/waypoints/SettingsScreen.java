package com.fluffyaddons.features.waypoints;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.QuadBatch;
import com.fluffyaddons.core.ui.Scenery;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.Thumbs;
import com.fluffyaddons.core.ui.TypeBox;
import com.fluffyaddons.core.ui.Ui;
import com.fluffyaddons.core.ui.WindowScreen;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

/** All settings, or the look of one zone, route or point. */
final class SettingsScreen extends Menu {
   private static final int NAV = 106;
   private static final int SCENE = 74;
   private static final String RECENT = "Recent";
   private static final String CHANGED = "Changed";
   private static final String ADDING = "Adding points";
   /** What the pages and the sections of the look are called here. */
   private static final Map<String, String> NAMES = Map.of("Waypoints", ADDING, "Routes & progression", "Routes", "Waypoint", "Boxes",
      "Previous & next", "Before and after", "Beacon beams", "Beams", "Route lines", "Lines");
   private static final LinkedHashSet<String> recent = new LinkedHashSet<>();
   private static String lastPage = "Boxes";

   /** @param look whether it's about how things look, which every zone, route and point can have its own of */
   private record Page(String name, boolean look, List<Options.Option> options) {
   }

   /** @param page where a found setting is from, or "" */
   private record Row(Options.Option option, String page, boolean child) {
   }

   /** null: the settings that count everywhere. */
   private final Scope scope;
   private Look look;
   private final List<Page> pages = new ArrayList<>();
   private List<Row> rows = List.of();
   private String page = "";
   private String search = "";
   private EditBox searchBox;
   private final Scroll scroll = new Scroll();
   private boolean peek;
   private String jump = "";
   private long jumpUntil;

   SettingsScreen(Screen parent, Scope scope) {
      super(scope == null ? "Waypoint settings" : "Look", parent, 500, 322);
      this.scope = scope;
      this.page = scope == null ? lastPage : scope.count() > 0 ? CHANGED : "";
   }

   static SettingsScreen appearance(Screen parent) {
      SettingsScreen s = new SettingsScreen(parent, null);
      s.page = lastPage = "Boxes";
      return s;
   }

   private Look now() {
      return this.scope == null ? this.prefs.all : this.scope.look();
   }

   // ----- pages -----

   private void pages() {
      this.pages.clear();
      List<Page> after = new ArrayList<>();
      List<Options.Option> changed = new ArrayList<>();
      List<Options.Option> other = new ArrayList<>();
      for (Options.Page p : Options.PAGES) {
         boolean looks = p.name.equals("Appearance");
         List<Options.Option> into = null;
         for (Options.Option o : p.options) {
            if (o.kind() == Options.Kind.CAPTION && looks) {
               into = new ArrayList<>();
               this.pages.add(new Page(NAMES.getOrDefault(o.label(), o.label()), true, into));
            } else if (this.scope == null) {
               if (looks) {
                  into.add(o);
               }
            } else if (o.kind() != Options.Kind.CAPTION && o.own() && this.scope.has(o.key())) {
               (looks ? into : other).add(o);
               if (this.scope.set(o.key())) {
                  changed.add(o);
               }
            }
         }
         if (this.scope == null && !looks) {
            after.add(new Page(NAMES.getOrDefault(p.name, p.name), false, p.options));
         }
      }
      this.pages.removeIf(p -> p.options.isEmpty());
      if (this.scope == null) {
         this.pages.addAll(after);
         if (!recent.isEmpty()) {
            List<Options.Option> list = new ArrayList<>();
            recent.forEach(k -> list.addFirst(Options.get(k)));
            this.pages.add(new Page(RECENT, false, list));
         }
         return;
      }
      if (!other.isEmpty()) {
         this.pages.add(new Page("When it shows", true, other));
      }
      if (!changed.isEmpty()) {
         this.pages.addFirst(new Page(CHANGED, true, changed));
      }
   }

   private Page page() {
      return this.pages.stream().filter(p -> p.name.equals(this.page)).findFirst().orElse(this.pages.getFirst());
   }

   private void open(String page) {
      this.page = page;
      if (this.scope == null && !page.equals(RECENT)) {
         lastPage = page;
      }
      this.search = "";
      this.searchBox.setValue("");
      this.scroll.top();
      this.build();
   }

   private static boolean mixed(Page p) {
      return p.name.equals(RECENT) || p.name.equals(CHANGED);
   }

   @Override
   protected void init() {
      super.init();
      this.searchBox = this.searchBox("Search settings", this.search, s -> {
         this.search = s;
         this.scroll.top();
         this.build();
      });
      this.build();
   }

   @Override
   protected String heading() {
      return this.scope == null ? this.title.getString() : "Look of " + plain(this.scope.name);
   }

   private static String plain(String s) {
      return Texts.styled(s).getString();
   }

   /** What shows, worked out again after every change: settings fold others away. */
   private void build() {
      this.look = this.now();
      this.pages();
      List<Row> out = new ArrayList<>();
      if (!this.search.isBlank()) {
         this.found().forEach(f -> out.add(new Row(f.option, f.page, false)));
      } else {
         Page p = this.page();
         this.page = p.name;
         boolean mixed = mixed(p);
         for (Options.Option o : p.options) {
            boolean folded = !mixed && o.parent() != null && p.options.contains(o.parent());
            if (!folded || o.parent().unfolds(this.look)) {
               out.add(new Row(o, "", folded && !o.under().equals("enabled")));
            }
         }
      }
      this.rows = out;
   }

   private String home(Options.Option o) {
      return this.pages.stream().filter(p -> !mixed(p) && p.options.contains(o)).map(Page::name).findFirst().orElse("");
   }

   private List<Line> zones() {
      Items items = new Items();
      items.add("Everywhere", "", this.scope == null ? Icon.CHECK : null, () -> {
         if (this.scope != null) {
            this.go(this.parent instanceof SettingsScreen s && s.scope == null ? s : appearance(this.parent));
         }
      });
      String here = this.library.hereOrUnknown();
      LinkedHashSet<String> keys = new LinkedHashSet<>();
      if (!here.equals(Zones.UNKNOWN) && !here.equals(Zones.ALONE)) {
         Prefs.zonesOf(here).stream().filter(z -> !Scope.WIDE.contains(z)).forEach(keys::add);
      }
      keys.addAll(Scope.WIDE);
      Map<String, String> others = new TreeMap<>();
      List<String> all = new ArrayList<>(this.prefs.styledZones());
      this.library.all().forEach(r -> all.add(r.zone()));
      for (String z : all) {
         if (Prefs.zonesOf(z).size() == 1 && !z.equals(Zones.UNKNOWN) && !z.equals(Zones.ALONE) && !RoomRoutes.isRoom(z)) {
            others.put(Scope.zoneName(z).toLowerCase(Locale.ROOT) + "|" + z, z);
         }
      }
      keys.addAll(others.values());
      for (String z : keys) {
         boolean current = this.scope != null && this.scope.zone.equals(z);
         int n = Scope.zone(z).count();
         items.add(Scope.zoneName(z), n > 0 ? n + " set" : "", current ? Icon.CHECK : null, () -> {
            if (!current) {
               this.go(new SettingsScreen(this.scope == null ? this : this.parent, Scope.zone(z)));
            }
         });
      }
      return items;
   }

   // ----- values -----

   private static String choice(Options.Option o, Look l) {
      for (int i = 0; i < o.values().length; i++) {
         if (o.values()[i].equals(l.get(o.key()))) {
            return o.choices()[i];
         }
      }
      return String.valueOf(l.get(o.key()));
   }

   private static String value(Options.Option o, Look l) {
      Object v = l.get(o.key());
      return switch (o.kind()) {
         case SWITCH -> (Boolean)v ? "on" : "off";
         case CHOICE -> choice(o, l);
         case COLOR -> Texts.code((Integer)v);
         default -> number(o, ((Number)v).doubleValue());
      };
   }

   private static boolean counts(Options.Option o) {
      return o.key().endsWith("WaypointCount");
   }

   private static boolean part(Options.Option o) {
      return o.min() >= 0 && o.max() == 1;
   }

   /** Labels hold the range and unit in brackets; those show at the value instead. */
   private static String name(Options.Option o) {
      return o.label().replaceFirst("\\s*\\([^)]*\\)$", "");
   }

   private static String number(Options.Option o, double v) {
      String label = o.label();
      if (counts(o) && v >= 33) {
         return "All";
      }
      if (v == 0 && (label.contains("0 = unlimited") || o.key().equals("routeMaxRenderDistance"))) {
         return "No limit";
      }
      if (part(o)) {
         return Math.round(v * 100) + "%";
      }
      String n = Texts.number(v);
      return n + (label.contains("(blocks") ? n.equals("1") ? " block" : " blocks" : label.contains("(px") ? " px" : label.contains("(sec") ? "s" : label.contains("(ms") ? " ms"
         : label.contains("%)") ? "%" : "");
   }

   /** The step of a slider, or 0 when the range is too wide for one. */
   private static double step(Options.Option o) {
      double wide = o.max() - o.min();
      return wide > 5000 ? 0 : wide == 5000 ? 50 : o.kind() == Options.Kind.WHOLE ? 1 : wide <= 1 ? 0.05 : wide < 5 ? 0.05 : wide < 20 ? 0.5 : 0.5;
   }

   private void put(Options.Option o, double v) {
      double fine = Math.round(Math.clamp(v, o.min(), o.max()) * 1000) / 1000.0;
      if (fine != ((Number)this.look.get(o.key())).doubleValue()) {
         this.set(o, o.kind() == Options.Kind.WHOLE ? new JsonPrimitive((int)fine) : new JsonPrimitive(fine));
      }
   }

   /** A small box to type a number in. */
   private void type(Options.Option o, int right, int y) {
      TypeBox box = new TypeBox(12);
      double v = ((Number)this.look.get(o.key())).doubleValue();
      box.value = Texts.number(part(o) ? v * 100 : v);
      Popup p = new Popup() {
         private boolean fresh = true;

         @Override
         protected void draw(WindowScreen s, GuiGraphicsExtractor g, int mx, int my) {
            Theme.popup(g, this.x, this.y, this.w, this.h);
            box.draw(g, SettingsScreen.this.font, this.x + 5, this.y + 5, this.w - 10, 18, "Number", false);
            boolean fine = this.read() != null;
            SettingsScreen.this.centerText(g, fine ? "Enter to use it" : "Out of range", this.x, this.y + 28, this.w, fine ? DIM : Ui.BAD);
         }

         private Double read() {
            String s = box.value.strip().replace(',', '.').replace("%", "");
            if (counts(o) && s.equalsIgnoreCase("all")) {
               return 33.0;
            }
            try {
               double d = Double.parseDouble(s) / (part(o) ? 100 : 1);
               return Double.isFinite(d) && d >= o.min() && d <= o.max() && (o.kind() != Options.Kind.WHOLE || d == Math.rint(d)) ? d : null;
            } catch (NumberFormatException e) {
               return null;
            }
         }

         @Override
         protected boolean typing() {
            return true;
         }

         @Override
         protected void type(CharacterEvent e) {
            if (this.fresh) {
               // Like a selected text: the first letter replaces it.
               box.value = "";
               this.fresh = false;
            }
            box.type(e);
         }

         @Override
         protected void key(KeyEvent e) {
            if (e.key() == InputConstants.KEY_ESCAPE || enter(e)) {
               Double d = this.read();
               box.focus(false);
               SettingsScreen.this.closePopup();
               if (d != null && enter(e)) {
                  SettingsScreen.this.put(o, d);
               }
            } else if (box.erase(e)) {
               this.fresh = false;
            }
         }

         @Override
         protected void release() {
         }
      };
      this.putPopup(p, right - 96, y, 96, 42);
      box.focus(true);
   }

   // ----- changing -----

   private void set(Options.Option o, JsonElement value) {
      if (this.scope != null) {
         this.scope.set(o.key(), value);
      } else {
         Look l = this.prefs.all;
         double radius = l.defaultReachRadius;
         l.set(o.key(), value);
         // Skipping ahead and stepping back would push you back and forth.
         if (o.key().equals("allowBackwardProgress") && l.allowBackwardProgress) {
            l.skipAheadMechanicEnabled = false;
         } else if (o.key().equals("skipAheadMechanicEnabled") && l.skipAheadMechanicEnabled) {
            l.allowBackwardProgress = false;
         }
         this.prefs.save();
         if (o.key().equals("defaultReachRadius") || o.key().equals("routesFollowDefaultReachRadius")) {
            this.library.followRadius(radius);
         }
         this.library.refresh();
         recent.remove(o.key());
         recent.add(o.key());
         if (recent.size() > 8) {
            recent.removeFirst();
         }
      }
      this.look = this.now();
      this.build();
   }

   /** How many zones, routes and waypoints have a look of their own, in one zone (and what it counts for) or everywhere. */
   private int[] owned(String zone) {
      int[] n = new int[3];
      for (String z : this.prefs.styledZones()) {
         n[0] += zone == null || Prefs.zonesOf(z).contains(zone) ? 1 : 0;
      }
      for (Route r : this.library.all()) {
         if (zone == null || Prefs.zonesOf(r.zone()).contains(zone)) {
            n[1] += r.style != null ? 1 : 0;
            n[2] += (int)r.points().stream().filter(p -> p.style != null).count();
         }
      }
      return n;
   }

   private void clearOwned(String zone) {
      List.copyOf(this.prefs.styledZones()).stream().filter(z -> zone == null || Prefs.zonesOf(z).contains(zone)).forEach(z -> this.prefs.zoneStyle(z, null));
      for (Route r : this.library.all()) {
         if (zone == null || Prefs.zonesOf(r.zone()).contains(zone)) {
            r.style = null;
            r.points().forEach(p -> p.style = null);
            r.version++;
         }
      }
      this.prefs.save();
      this.library.changed();
      this.library.refresh();
      this.build();
   }

   private void reset() {
      if (this.scope != null && this.scope.level != Scope.Level.ZONE) {
         this.confirm("Reset this look?", "Clears the " + Texts.count(this.scope.count(), "setting") + " set here. It follows " + this.scope.parent() + " again.", "Reset", () -> {
            this.scope.clear();
            this.build();
         });
         return;
      }
      String zone = this.scope == null ? null : this.scope.zone;
      int[] n = this.owned(zone);
      this.confirm(zone == null ? "Reset every own look?" : "Reset the look here?", "Clears the own look of " + Texts.count(n[0], "island") + ", " + Texts.count(n[1], "route") + " and "
         + Texts.count(n[2], "point") + ", so they look like everywhere else. This can't be undone.", "Reset", () -> this.clearOwned(zone));
   }

   // ----- searching -----

   private record Found(Options.Option option, String page, int rank) {
   }

   private List<Found> found() {
      String[] words = this.search.strip().toLowerCase(Locale.ROOT).split("\\s+");
      List<Found> out = new ArrayList<>();
      for (Page p : this.pages) {
         if (p.name.equals(RECENT) || p.name.equals("Changed")) {
            continue;
         }
         String caption = "";
         for (Options.Option o : p.options) {
            if (o.kind() == Options.Kind.CAPTION) {
               caption = o.label();
               continue;
            }
            int rank = 0;
            for (String w : words) {
               String more = String.join(" ", o.choices() == null ? new String[0] : o.choices()) + " " + o.key();
               int here = has(o.label(), w) ? 0 : has(more, w) ? 1 : has(p.name + " " + caption, w) ? 2 : has(o.hint(), w) ? 3 : 9;
               rank = Math.max(rank, here);
            }
            if (rank < 9) {
               out.add(new Found(o, p.name, rank));
            }
         }
      }
      out.sort(java.util.Comparator.comparingInt(Found::rank));
      return out;
   }

   private static boolean has(String text, String word) {
      return text.toLowerCase(Locale.ROOT).contains(word);
   }

   private void jumpTo(Options.Option o) {
      this.open(this.home(o));
      this.jump = o.key();
      this.jumpUntil = System.currentTimeMillis() + 1500;
      int y = 0;
      for (Row r : this.rows) {
         if (r.option.key().equals(o.key())) {
            this.scroll.show(y, high(r) + 60);
         }
         y += high(r);
      }
   }

   // ----- drawing -----

   /** The look can be seen in the world behind the menu. */
   private boolean preview() {
      if (this.scope == null || this.minecraft.level == null) {
         return false;
      }
      List<String> here = new ArrayList<>(Prefs.zonesOf(this.library.hereOrUnknown()));
      here.addAll(Prefs.zonesOf(this.library.island()));
      return here.contains(this.scope.zone) || Zones.same(this.scope.zone, this.library.hereOrUnknown());
   }

   @Override
   protected void drawBehind(GuiGraphicsExtractor g) {
      if (!this.peek && !this.preview()) {
         super.drawBehind(g);
      }
   }

   @Override
   protected void drawFrame(GuiGraphicsExtractor g) {
      if (!this.peek) {
         super.drawFrame(g);
      }
   }

   @Override
   public void onClose() {
      if (this.peek) {
         this.peek = false;
      } else {
         super.onClose();
      }
   }

   /** Dark colours are lifted so their name can be read. */
   static int readable(int rgb) {
      double light = (0.2126 * (rgb >> 16 & 255) + 0.7152 * (rgb >> 8 & 255) + 0.0722 * (rgb & 255)) / 255;
      return light >= 0.45 ? rgb & 0xFFFFFF : Theme.mix(0xFF000000 | rgb, 0xFFFFFFFF, (float)((0.45 - light) / (1 - light))) & 0xFFFFFF;
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      if (this.peek) {
         int bw = this.buttonW("Show the settings", PixelIcons.EYE);
         this.button(g, (this.width - bw) / 2, 8, bw, 19, "Show the settings", PixelIcons.EYE, true, () -> this.peek = false);
         return;
      }
      int nav = this.w < 420 ? 84 : NAV;
      this.side(g, this.left() - 4, this.top(), nav);
      Page page = this.page();
      boolean looks = this.search.isBlank() && (page.look || this.scope != null);
      int x = this.left() + nav + 10;
      int w = this.right() - 6 - x;
      int y = this.top();
      int bottom = this.bottom();
      if (looks) {
         this.lookBar(g, x, bottom - 19, w);
         bottom -= 26;
      }
      if (this.search.isBlank() && page.look && !page.name.equals(CHANGED) && this.h > 280) {
         this.scene(g, x, y, w, SCENE);
         y += SCENE + 7;
      }
      if (this.rows.isEmpty()) {
         this.centerText(g, "Nothing found", x, y + 30, w, DIM);
      }
      int top = this.beginScroll(g, this.scroll, x - 9, y, w + 9, bottom - y);
      int ry = top;
      for (Row r : this.rows) {
         int h = high(r);
         if (ry + h > y && ry < bottom) {
            this.row(g, r, x, ry, w);
         }
         ry += h;
      }
      this.endScroll(g, this.scroll, ry - top);
      this.drawSaid(g);
   }

   private void side(GuiGraphicsExtractor g, int x, int y, int w) {
      boolean labels = this.scope == null && this.h > 300;
      if (labels) {
         this.text(g, "Look", x + 8, y + 4, DIM);
         y += 15;
      }
      boolean looks = true;
      int line = Math.min(18, (this.bottom() - y - (labels ? 20 : 5)) / this.pages.size());
      for (Page p : this.pages) {
         if (looks && !p.look) {
            looks = false;
            y += 5;
            if (labels) {
               this.text(g, "Rules", x + 8, y + 4, DIM);
               y += 15;
            }
         }
         String name = p.name.equals(CHANGED) ? "Changed (" + p.options.size() + ")" : line < 18 && p.name.equals("Before and after") ? "Before, after" : p.name;
         this.nav(g, x, y, w, line - 1, name, this.search.isBlank() && p.name.equals(this.page), () -> this.open(p.name));
         y += line;
      }
   }

   /** Whose look it is, and what can be done with the whole of it. */
   private void lookBar(GuiGraphicsExtractor g, int x, int y, int w) {
      int right = x + w;
      boolean any = this.scope != null && this.scope.level != Scope.Level.ZONE ? this.scope.count() > 0 : java.util.Arrays.stream(this.ownedNow()).sum() > 0;
      this.small(g, right -= 19, y, 19, Icon.RESET, this.scope == null ? "Reset every island's, route's and point's own look" : "Reset this look", any, false, this::reset);
      if (Scope.copied() != null) {
         this.small(g, right -= 22, y, 19, Icon.DOWNLOAD, "Paste the " + Scope.copied().size() + " settings copied from " + plain(Scope.copiedFrom()), true, false, () -> {
            this.say(this.scope == null ? Scope.pasteAll() : this.scope.paste(), TEXT, SHORT);
            this.build();
         });
      }
      this.small(g, right -= 22, y, 19, Icon.SHARE, "Copy this look, to paste it on another island, route or point", true, false,
         () -> this.say(this.scope == null ? Scope.copyAll() : this.scope.copy(), TEXT, SHORT));
      if (this.minecraft.level != null) {
         this.small(g, right -= 22, y, 19, Icon.EYE, "Hide the menu to see it", true, false, () -> this.peek = true);
      }
      if (this.scope == null || this.scope.level == Scope.Level.ZONE) {
         String label = this.scope == null ? "Everywhere" : this.scope.name;
         int bw = Math.min(right - 8 - x, Fonts.width(this.font, label) + 26);
         Theme.button(g, x, y, bw, 19, this.over(x, y, bw, 19) ? 1.0F : 0.0F, false);
         this.fit(g, label, x + 8, y + 6, bw - 24, TEXT);
         PixelIcons.DOWN.draw(g, x + bw - 13, y + 8, DIM);
         if (this.over(x, y, bw, 19)) {
            this.tip("An island can have its own look");
         }
         this.hit(x, y, bw, 19, () -> this.openActions(this.zones(), x, y - 60));
      } else {
         this.fit(g, "Otherwise like " + this.scope.parent(), x, y + 6, right - 8 - x, DIM);
      }
   }

   private int[] ownedAt;
   private int ownedVersion = -1;

   /** Counted again only when the routes changed; it is asked for every frame. */
   private int[] ownedNow() {
      if (this.ownedAt == null || this.ownedVersion != this.library.version) {
         this.ownedVersion = this.library.version;
         this.ownedAt = this.owned(this.scope == null ? null : this.scope.zone);
      }
      return this.ownedAt;
   }

   private static int high(Row r) {
      return r.option.kind() == Options.Kind.CAPTION ? 22 : slides(r.option) ? 27 : 20;
   }

   private static boolean slides(Options.Option o) {
      return (o.kind() == Options.Kind.NUMBER || o.kind() == Options.Kind.WHOLE) && step(o) > 0;
   }

   private void row(GuiGraphicsExtractor g, Row r, int x, int y, int w) {
      Options.Option o = r.option;
      if (o.kind() == Options.Kind.CAPTION) {
         this.label(g, name(o), x, y + 11);
         return;
      }
      int h = high(r);
      if (o.key().equals(this.jump) && System.currentTimeMillis() < this.jumpUntil) {
         Draw.roundFill(g, x - 5, y, w + 8, h, Math.min(Theme.radius(), 6), Theme.raised());
      }
      if (r.child) {
         x += 10;
         w -= 10;
      }
      boolean on = o.when().test(this.look);
      boolean own = this.scope != null ? this.scope.set(o.key()) : !this.look.isDefault(o.key());
      boolean over = this.over(x - 9, y, w + 9, h);
      String name = name(o);
      Object v = this.look.get(o.key());
      if (!on) {
         // Nothing to change right now: another setting switches it off.
         this.fit(g, name, x, y + 7, w - 60, Theme.fade(DIM, 0.55F));
         this.rightText(g, value(o, this.look), x + w, y + 7, Theme.fade(DIM, 0.55F));
      } else {
         switch (o.kind()) {
            case SWITCH -> this.toggle(g, x, y, w, name, (Boolean)v, b -> this.set(o, new JsonPrimitive(b)));
            case CHOICE -> this.choice(g, x, y, w, name, o.choices(), List.of(o.values()).indexOf(v), i -> {
               Object to = o.values()[i];
               this.set(o, to instanceof Number n ? new JsonPrimitive(n) : new JsonPrimitive(to.toString()));
            });
            case COLOR -> {
               this.fit(g, name, x, y + 7, w - 40, TEXT);
               this.color(g, x + w - 28, y + 3, 28, 14, false, () -> 0xFF000000 | (Integer)this.look.get(o.key()), c -> this.set(o, new JsonPrimitive(c & 0xFFFFFF)));
            }
            default -> {
               String shown = value(o, this.look);
               int vw = Fonts.width(this.font, shown);
               if (slides(o)) {
                  this.slider(g, x, y, w, name, shown, o.min(), o.max(), step(o), () -> ((Number)this.look.get(o.key())).doubleValue(), d -> this.put(o, d));
                  int vx = x + w - vw;
                  if (this.over(vx - 3, y, vw + 6, 12)) {
                     this.tip("Click to type it");
                  }
                  this.hit(vx - 3, y, vw + 6, 12, () -> this.type(o, vx + vw, y + 14));
               } else {
                  int bw = Math.max(54, vw + 16);
                  int bx = x + w - bw;
                  this.fit(g, name, x, y + 7, w - bw - 8, TEXT);
                  Draw.roundFill(g, bx, y + 2, bw, 16, Math.min(Theme.radius(), 6), this.over(bx, y + 2, bw, 16) ? Theme.raised() : Theme.sunken());
                  this.centerText(g, shown, bx, y + 6, bw, LIGHT);
                  this.hit(bx, y + 2, bw, 16, () -> this.type(o, bx + bw, y + 20));
               }
            }
         }
      }
      int nw = Math.min(Fonts.width(this.font, name), w - 60);
      if (!r.page.isEmpty()) {
         int px = x + nw + 7;
         String page = "in " + r.page;
         if (px + Fonts.width(this.font, page) < x + w - 95) {
            this.text(g, page, px, y + (slides(o) && on ? 3 : 7), DIM);
            if (this.over(px, y, 80, 16)) {
               this.tip("Go there");
            }
            this.hit(px, y, Fonts.width(this.font, page), 16, () -> this.jumpTo(o));
         }
      }
      if (own) {
         Draw.roundFill(g, x - 8, y + (slides(o) && on ? 5 : 9), 4, 4, 2, Theme.accent());
         Look back = this.scope != null ? this.scope.inherited() : Look.DEFAULTS;
         if (this.over(x - 9, y, 8, h)) {
            this.tip((this.scope != null ? "Set here. Click for " : "Changed. Click for ") + value(o, back) + " again");
         }
         this.hit(x - 9, y, 8, h, () -> this.set(o, this.scope != null ? null : Look.DEFAULTS.json(o.key())));
      }
      if (over && this.over(x, y, nw, slides(o) ? 13 : h)) {
         String tag = this.tag(o.key());
         String tip = o.hint() + (tag.isEmpty() ? "" : (o.hint().isEmpty() ? "" : " ") + (this.scope != null ? "From " + plain(tag) + "." : tag + "."));
         if (!tip.isEmpty()) {
            this.tip(tip);
         }
      }
   }

   /** Two points as they look with these settings. */
   private void scene(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      Look l = this.look;
      if (!Thumbs.draw(g, "scenery", x, y, w, h, () -> new Thumbs.Pixels(Scenery.day(192, 108), 192, 108))) {
         Draw.roundFill(g, x, y, w, h, 0, Theme.card());
      }
      g.enableScissor(x, y, x + w, y + h);
      int base = this.scope != null && this.scope.color >= 0 ? this.scope.color : l.defaultWaypointColor;
      int first = l.colorSequenceWaypointsByRole ? l.sequenceCurrentWaypointColor : base;
      int second = l.colorSequenceWaypointsByRole ? l.sequenceNextWaypointColor : base;
      double dim = l.dimSequenceContextWaypoints ? l.sequenceContextOpacity : 1;
      int ax = x + w * 3 / 10;
      int ay = y + h - 15;
      int bx = x + w * 7 / 10;
      int by = y + h - 25;
      QuadBatch b = QuadBatch.begin();
      if (l.showRouteLines) {
         slope(b, ax, ay, bx, by, 2, Theme.fade(0xFF000000 | l.routeLineColor, (float)l.routeLineOpacity));
      }
      if (l.showTracer) {
         int c = l.matchTracerToWaypointColor ? first : l.tracerColor;
         slope(b, x + w / 2, y + h / 2, ax, ay, Math.max(1, (int)Math.round(l.tracerThickness / 2)), Theme.fade(0xFF000000 | c, (float)l.tracerOpacity));
      }
      if (l.beaconBeamMode != Look.Beam.OFF) {
         beam(b, ax, y, ay, first, 1);
         if (l.beaconBeamMode == Look.Beam.ALL_VISIBLE) {
            beam(b, bx, y, by, second, dim);
         }
      }
      box(b, l, ax, ay, (int)Math.round(9 * l.waypointMarkerScale), first, 1);
      box(b, l, bx, by, (int)Math.round(6 * l.waypointMarkerScale), second, dim);
      b.submit(g);
      this.tag(g, l, ax, ay - 8 - (int)Math.round(9 * l.waypointMarkerScale), "Bridge", "24m", first);
      this.tag(g, l, bx, by - 8 - (int)Math.round(6 * l.waypointMarkerScale), "Lava springs", "51m", second);
      g.disableScissor();
      Draw.roundOutline(g, x - 1, y - 1, w + 2, h + 2, Math.min(Theme.radius(), 6), Theme.bg());
   }

   private static void beam(QuadBatch b, int x, int top, int bottom, int rgb, double part) {
      b.fill(x - 3, top, x + 4, bottom, Theme.fade(0xFF000000 | rgb, (float)(0.3 * part)));
      b.fill(x - 1, top, x + 2, bottom, Theme.fade(0xFF000000 | rgb, (float)(0.75 * part)));
   }

   private static void box(QuadBatch b, Look l, int cx, int cy, int r, int rgb, double part) {
      if (l.boxStyle.fill()) {
         b.fill(cx - r, cy - r, cx + r, cy + r, Theme.fade(0xFF000000 | rgb, (float)(l.beaconOpacity * part)));
      }
      if (l.boxStyle.lines()) {
         int c = Theme.fade(0xFF000000 | (l.matchWaypointOutlineToWaypointColor ? rgb : l.waypointOutlineColor), (float)(l.waypointOutlineOpacity * part));
         int t = Math.clamp((int)Math.round(l.waypointOutlineThickness / 2), 1, Math.max(1, r));
         b.fill(cx - r, cy - r, cx + r, cy - r + t, c);
         b.fill(cx - r, cy + r - t, cx + r, cy + r, c);
         b.fill(cx - r, cy - r + t, cx - r + t, cy + r - t, c);
         b.fill(cx + r - t, cy - r + t, cx + r, cy + r - t, c);
      }
   }

   private static void slope(QuadBatch b, int x0, int y0, int x1, int y1, int t, int color) {
      int n = Math.max(1, Math.min(Math.abs(x1 - x0), Math.abs(y1 - y0)));
      for (int i = 0; i < n; i++) {
         int ax = x0 + (x1 - x0) * i / n, cx = x0 + (x1 - x0) * (i + 1) / n;
         int ay = y0 + (y1 - y0) * i / n, cy = y0 + (y1 - y0) * (i + 1) / n;
         b.fill(Math.min(ax, cx), Math.min(ay, cy), Math.max(Math.max(ax, cx), Math.min(ax, cx) + t), Math.max(Math.max(ay, cy), Math.min(ay, cy) + t), color);
      }
   }

   private void tag(GuiGraphicsExtractor g, Look l, int cx, int bottom, String name, String distance, int rgb) {
      if (!l.anyLabel()) {
         return;
      }
      String text = (l.showWaypointNames ? name : "") + (l.showWaypointNames && l.showWaypointDistances ? " " : "") + (l.showWaypointDistances ? distance : "");
      if (text.isEmpty()) {
         return;
      }
      float size = (float)Math.clamp(l.labelScale, 0.5, 2);
      int tw = this.font.width(text);
      int color = Theme.fade(0xFF000000 | (l.matchWaypointTextToWaypointColor ? rgb : l.labelTextColor), (float)Math.max(0.05, l.labelOpacity));
      g.pose().pushMatrix();
      g.pose().translate(cx, bottom);
      g.pose().scale(size, size);
      if (l.showLabelBackdrop) {
         g.fill(-tw / 2 - 3, -11, tw / 2 + 3, 1, 0x80000000);
      }
      g.text(this.font, text, -tw / 2, -9, color, l.showLabelTextShadow);
      g.pose().popMatrix();
   }

   /** Who else decides about a setting. */
   private String tag(String key) {
      if (this.scope != null) {
         return this.scope.set(key) ? "" : this.scope.source(key);
      }
      List<String> zones = this.prefs.styledZones().stream().filter(z -> this.prefs.zoneStyle(z).has(key)).toList();
      return zones.isEmpty() ? "" : zones.size() == 1 ? Scope.zoneName(zones.getFirst()) + " changes this" : zones.size() + " zones change this";
   }

   // ----- input -----

   @Override
   boolean key(KeyEvent e, boolean typing) {
      if (this.peek) {
         return false;
      }
      if (e.key() == InputConstants.KEY_F && e.hasControlDown()) {
         this.setFocused(this.searchBox);
         this.searchBox.setFocused(true);
         return true;
      }
      return false;
   }
}
