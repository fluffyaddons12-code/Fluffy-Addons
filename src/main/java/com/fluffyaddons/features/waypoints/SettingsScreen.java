package com.fluffyaddons.features.waypoints;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** All settings, or the look of one zone, route or waypoint. */
final class SettingsScreen extends Menu {
   private static final int ROW = 24;
   private static final int LINE = 22;
   private static final int CAPTION = 18;
   private static final int CONTROL = 140;
   private static final int TOP = EDGE + 9 + GAP;
   private static final int ROWS_TOP = TOP + 4 + BUTTON + GAP;
   private static final String RECENT = "Recent";
   private static final LinkedHashSet<String> recent = new LinkedHashSet<>();
   private static String lastPage = "";

   private record Page(String name, Icon icon, List<Options.Option> options) {
   }

   private record Row(Options.Option option, String page, int y, int height, boolean head, boolean child, boolean lastChild, AbstractWidget control, Dot dot) {
   }

   /** The small square that puts a setting back. */
   private static final class Dot extends net.minecraft.client.gui.components.Button {
      Dot(int x, Runnable run) {
         super(x, 0, 12, BUTTON, Component.literal("Reset"), b -> run.run(), DEFAULT_NARRATION);
      }

      @Override
      protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float dt) {
         int x = this.getX() + 4;
         int y = this.getY() + 8;
         g.fill(x, y, x + 4, y + 4, this.isHoveredOrFocused() ? TEXT : accent());
         if (this.isHovered()) {
            g.requestCursor(CursorTypes.POINTING_HAND);
         }
      }
   }

   /** null: the settings that count everywhere. */
   private final Scope scope;
   private Look look;
   private final List<Page> pages = new ArrayList<>();
   private final List<Row> rows = new ArrayList<>();
   private String page = "";
   private String search = "";
   private EditBox searchBox;
   private Knob switcher;
   private final Scroll scroll = new Scroll();
   private int bottom;
   private int sideRight;
   private boolean peek;
   private String jump = "";
   private long jumpUntil;
   private boolean rebuild;

   SettingsScreen(Screen parent, Scope scope) {
      super(scope == null ? "Waypoints Settings" : "Appearance", parent);
      this.scope = scope;
      this.page = scope == null ? lastPage : scope.count() > 0 ? "Changed" : "";
   }

   static SettingsScreen appearance(Screen parent) {
      SettingsScreen s = new SettingsScreen(parent, null);
      s.page = lastPage = "Appearance";
      return s;
   }

   private Look now() {
      return this.scope == null ? this.prefs.all : this.look;
   }

   // ----- pages -----

   private void pages() {
      this.pages.clear();
      if (this.scope == null) {
         if (!recent.isEmpty()) {
            List<Options.Option> list = new ArrayList<>();
            recent.forEach(k -> list.addFirst(Options.get(k)));
            this.pages.add(new Page(RECENT, Icon.CLOCK, list));
         }
         Options.PAGES.forEach(p -> this.pages.add(new Page(p.name, Icon.of(p.icon), p.options)));
         return;
      }
      Map<String, Icon> icons = Map.of("Waypoint", Icon.MARKER, "Previous & next", Icon.PREV_NEXT, "Labels", Icon.TAG, "Tracers", Icon.TRACER,
         "Beacon beams", Icon.BEACON, "Route lines", Icon.ROUTE);
      List<Options.Option> changed = new ArrayList<>();
      List<Options.Option> other = new ArrayList<>();
      for (Options.Page p : Options.PAGES) {
         List<Options.Option> into = other;
         for (Options.Option o : p.options) {
            if (o.kind() == Options.Kind.CAPTION && p.name.equals("Appearance")) {
               into = new ArrayList<>();
               this.pages.add(new Page(o.label(), icons.get(o.label()), into));
            } else if (o.own() && this.scope.has(o.key())) {
               into.add(o);
               if (this.scope.set(o.key())) {
                  changed.add(o);
               }
            }
         }
      }
      this.pages.removeIf(p -> p.options.isEmpty());
      if (!other.isEmpty()) {
         this.pages.add(new Page("Visibility", Icon.EYE, other));
      }
      if (!changed.isEmpty()) {
         this.pages.addFirst(new Page("Changed", Icon.BRUSH, changed));
      }
   }

   private Page page() {
      return this.pages.stream().filter(p -> p.name.equals(this.page)).findFirst().orElse(this.pages.getFirst().name.equals(RECENT) ? this.pages.get(1) : this.pages.getFirst());
   }

   private void open(String page) {
      if (page.equals(this.page) && this.search.isEmpty()) {
         return;
      }
      this.page = page;
      if (this.scope == null && !page.equals(RECENT)) {
         lastPage = page;
      }
      this.search = "";
      this.scroll.to(0);
      this.rebuildWidgets();
   }

   private boolean appearance() {
      return this.scope == null && this.page.equals("Appearance") && this.search.isEmpty();
   }

   // ----- building -----

   private int mainX() {
      return this.sideRight + GAP;
   }

   private int mainRight() {
      return this.width - EDGE;
   }

   @Override
   protected void init() {
      this.look = this.scope == null ? null : this.scope.look();
      this.pages();
      this.page = this.page().name;
      this.sideRight = EDGE + (this.width - EDGE * 2 - 156 - GAP >= 340 ? 156 : 36);
      List<Foot> feet = new ArrayList<>();
      if (!this.peek && (this.scope != null || this.appearance())) {
         if (this.scope != null) {
            Foot reset = foot("Reset look", Icon.RESET, this::reset);
            reset.knob().hint("Clear what is set at this level. It will follow " + this.scope.parent() + " again.").on(this.scope.count() > 0 || this.scope.level == Scope.Level.ZONE && this.owned(this.scope.zone)[1] + this.owned(this.scope.zone)[2] > 0);
            feet.add(reset);
         } else {
            int[] n = this.owned(null);
            Foot reset = foot("Reset look everywhere", Icon.RESET, this::resetAll);
            boolean any = n[0] + n[1] + n[2] > 0;
            reset.knob().on(any).hint(any ? "Clear the appearance set on every zone, route, and waypoint." : "There are no customized waypoints.");
            feet.add(reset);
         }
         String name = this.scope == null ? "Everywhere" : this.scope.name;
         Foot copy = foot("Copy look", Icon.SHARE, () -> {
            this.say(this.scope == null ? Scope.copyAll() : this.scope.copy(), TEXT, 3000);
            this.rebuild = true;
         });
         copy.knob().hint("Copy the settings " + name + " changes, to paste on any other level.");
         feet.add(copy);
         if (Scope.copied() != null) {
            Foot paste = foot("Paste look (" + Scope.copied().size() + ")", Icon.DOWNLOAD, () -> {
               this.say(this.scope == null ? Scope.pasteAll() : this.scope.paste(), TEXT, 3000);
               this.rebuild = true;
            });
            paste.knob().hint("Set the " + Scope.copied().size() + " settings copied from " + Scope.copiedFrom() + " on " + name + ". Its other settings stay as they are.");
            feet.add(paste);
         }
      }
      if (this.minecraft.level != null && (this.scope != null || this.appearance())) {
         feet.add(foot(this.peek ? "Show settings" : "Peek", this.peek ? Icon.EYE_OFF : Icon.EYE, () -> {
            this.peek = !this.peek;
            this.rebuildWidgets();
         }));
      }
      this.bottom = this.height - this.footer(feet, foot("Done", null, this::onClose)) - EDGE;
      this.rows.clear();
      if (this.peek) {
         return;
      }
      int right = this.mainRight();
      this.switcher = null;
      if (this.appearance() || this.scope != null && this.scope.level == Scope.Level.ZONE) {
         String label = "Editing: " + (this.scope == null ? "Everywhere" : this.scope.name);
         int w = Math.min(Math.max(this.font.width(label) + 34, Popup.width(this.font, this.zones())), (right - this.mainX()) / 2);
         this.switcher = this.add(new Knob(right - GAP - w, TOP + 4, w, label, () -> this.popup.open(this.font, this.zones(), this.switcher.getX(),
            TOP + 28, w, this.mainX(), TOP, this.mainRight(), this.height - FOOTER)).select());
         right = this.switcher.getX();
      }
      int searchW = Math.clamp(right - this.mainX() - GAP * 2 - 56 - (this.switcher == null ? 90 : 0), 60, 240);
      boolean typing = this.searchBox != null && this.searchBox.isFocused();
      this.searchBox = this.field(this.mainX() + GAP, TOP + 4, searchW, this.search, "Search settings", 64);
      this.searchBox.setTooltip(Tooltip.create(Component.literal("Ctrl+F")));
      this.searchBox.moveCursorToEnd(false);
      this.searchBox.setResponder(s -> {
         this.search = s;
         this.scroll.to(0);
         this.rebuild = true;
      });
      this.add(new Knob(this.mainX() + GAP + searchW + 4, TOP + 4, 52, "Clear", () -> {
         this.search = "";
         this.rebuildWidgets();
      }).on(!this.search.isEmpty()));
      if (typing) {
         this.setFocused(this.searchBox);
      }
      this.rows();
      this.placeRows();
   }

   private List<Popup.Item> zones() {
      Popup.Items items = new Popup.Items();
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

   private void rows() {
      Look l = this.now();
      int y = 0;
      if (!this.search.isBlank()) {
         for (Found f : this.found()) {
            this.rows.add(this.row(f.option, f.page, y, false, false, false));
            y += ROW;
         }
      } else {
         Page p = this.page();
         boolean mixed = p.name.equals(RECENT) || p.name.equals("Changed");
         List<Options.Option> shown = p.options.stream().filter(o -> mixed || o.parent() == null || !p.options.contains(o.parent()) || o.parent().unfolds(l)).toList();
         for (int i = 0; i < shown.size(); i++) {
            Options.Option o = shown.get(i);
            if (o.kind() == Options.Kind.CAPTION) {
               y += i > 0 ? EDGE : 0;
               this.rows.add(new Row(o, "", y, CAPTION, false, false, false, null, null));
               y += CAPTION;
               continue;
            }
            // (The dungeon switch heads the whole page, so what is under it isn't indented.)
            boolean child = !mixed && !o.under().isEmpty() && !o.under().equals("enabled") && p.options.contains(o.parent());
            boolean head = !mixed && o.heads();
            if (i > 0 && shown.get(i - 1).kind() != Options.Kind.CAPTION && !child && (head || !shown.get(i - 1).under().isEmpty() && o.under().isEmpty()) && !mixed) {
               y += EDGE;
            }
            boolean last = child && (i + 1 == shown.size() || !shown.get(i + 1).under().equals(o.under()));
            this.rows.add(this.row(o, mixed ? this.home(o) : "", y, head, child, last));
            y += ROW;
         }
      }
      this.scroll.size(this.bottom - ROWS_TOP, y + 8);
   }

   private String home(Options.Option o) {
      for (Page p : this.pages) {
         if (!p.name.equals(RECENT) && !p.name.equals("Changed") && p.options.contains(o)) {
            return p.name;
         }
      }
      return "";
   }

   private int wide() {
      int main = this.mainRight() - 10 - this.mainX() - GAP;
      return Math.min(CONTROL, Math.max(60, main - 18 - Math.max(40, main / 2)));
   }

   private Row row(Options.Option o, String page, int y, boolean head, boolean child, boolean last) {
      Look l = this.now();
      int w = this.wide();
      int right = this.mainRight() - 10;
      AbstractWidget control = switch (o.kind()) {
         case SWITCH -> new Knob(right - 20, 0, 20, o.label(), () -> this.set(o, new JsonPrimitive(!(Boolean)this.now().get(o.key()))))
            .tick(() -> (Boolean)this.now().get(o.key()));
         case CHOICE -> new Knob(right - w, 0, w, choice(o, l), () -> {
            int i = 0;
            while (i < o.values().length && !o.values()[i].equals(this.now().get(o.key()))) {
               i++;
            }
            Object next = o.values()[(i + 1) % o.values().length];
            this.set(o, next instanceof Number n ? new JsonPrimitive(n) : new JsonPrimitive(next.toString()));
            this.rebuild = true;
         });
         case COLOR -> new Knob(right - w, 0, w, "", () -> this.go(new ColorScreen(this, o.label(), (Integer)this.now().get(o.key()),
            c -> this.set(o, new JsonPrimitive(c))))).chip(() -> (Integer)this.now().get(o.key()));
         default -> new NumberBox(o, right - w, w);
      };
      control.active = o.when().test(l);
      if (!o.hint().isEmpty()) {
         control.setTooltip(Tooltip.create(Component.literal(o.hint())));
      }
      this.addWidget(control);
      boolean changed = this.scope != null ? this.scope.set(o.key()) : !l.isDefault(o.key());
      Dot dot = new Dot(control.getX() - 14, () -> {
         this.set(o, this.scope != null ? null : Look.DEFAULTS.json(o.key()));
         this.rebuild = true;
      });
      dot.visible = changed;
      Look back = this.scope != null ? this.scope.inherited() : Look.DEFAULTS;
      String from = this.scope == null ? "" : this.scope.source(o.key());
      dot.setTooltip(Tooltip.create(Component.literal(this.scope != null ? "Set here. Click to use " + value(o, back) + " from " + (from.isEmpty() ? "Global" : from) + "."
         : "Modified (default: " + value(o, back) + ")\nClick to reset this setting.")));
      this.addWidget(dot);
      return new Row(o, page, y, ROW, head, child, last, control, dot);
   }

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
         case COLOR -> ColorScreen.code((Integer)v);
         default -> counts(o) && ((Number)v).intValue() >= 33 ? "All" : Texts.number(((Number)v).doubleValue());
      };
   }

   private static boolean counts(Options.Option o) {
      return o.key().endsWith("WaypointCount");
   }

   /** Takes what is typed as soon as it is a number in range; leaving it shows the value in use again. */
   private final class NumberBox extends EditBox {
      private boolean showing = true;

      NumberBox(Options.Option o, int x, int w) {
         super(SettingsScreen.this.font, x, 0, w, BUTTON, Component.literal(o.label()));
         this.setMaxLength(24);
         this.option = o;
         this.show();
         this.setResponder(s -> {
            if (this.showing) {
               return;
            }
            Double v = this.read(s);
            if (v != null && v != ((Number)now().get(o.key())).doubleValue()) {
               set(o, o.kind() == Options.Kind.WHOLE ? new JsonPrimitive(v.intValue()) : new JsonPrimitive(v));
            }
         });
      }

      private final Options.Option option;

      private Double read(String s) {
         if (counts(this.option) && s.strip().equalsIgnoreCase("all")) {
            return 33.0;
         }
         try {
            double v = Double.parseDouble(s.strip().replace(',', '.'));
            boolean fine = Double.isFinite(v) && v >= this.option.min() && v <= this.option.max() && (this.option.kind() != Options.Kind.WHOLE || v == Math.rint(v));
            return fine ? v : null;
         } catch (NumberFormatException e) {
            return null;
         }
      }

      private void show() {
         this.showing = true;
         this.setValue(value(this.option, now()));
         this.moveCursorToStart(false);
         this.showing = false;
      }

      @Override
      public void setFocused(boolean focused) {
         boolean was = this.isFocused();
         super.setFocused(focused);
         if (was && !focused) {
            this.show();
         }
      }
   }

   // ----- changing -----

   private void set(Options.Option o, JsonElement value) {
      if (this.scope != null) {
         this.scope.set(o.key(), value);
         this.look = this.scope.look();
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
      // Boxes you type in stay; everything else can change what else shows.
      if (o.kind() != Options.Kind.NUMBER && o.kind() != Options.Kind.WHOLE) {
         this.rebuild = true;
      }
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
      this.rebuild = true;
   }

   private void reset() {
      String title = "Reset the look of " + this.scope.name + "?";
      if (this.scope.level != Scope.Level.ZONE) {
         this.go(new AskScreen(this, title, "Clears " + this.scope.count() + " settings set here. The look will follow " + this.scope.parent() + " again.", "Reset", () -> {
            this.scope.clear();
            this.rebuild = true;
         }));
         return;
      }
      int[] n = this.owned(this.scope.zone);
      this.go(new AskScreen(this, title, "This clears the custom appearance set on " + n[0] + " zones, " + n[1] + " routes, and " + n[2]
         + " waypoints here. They will inherit global appearance. This cannot be undone.", "Reset", () -> this.clearOwned(this.scope.zone)));
   }

   private void resetAll() {
      int[] n = this.owned(null);
      this.go(new AskScreen(this, "Reset all appearances?", "This clears the custom appearance set on " + n[0] + " zones, " + n[1] + " routes, and " + n[2]
         + " waypoints. They will inherit global appearance. This cannot be undone.", "Reset", () -> this.clearOwned(null)));
   }

   @Override
   public void tick() {
      super.tick();
      if (this.rebuild) {
         this.rebuild = false;
         this.rebuildWidgets();
      }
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
      this.search = "";
      this.page = this.home(o);
      lastPage = this.scope == null ? this.page : lastPage;
      this.jump = o.key();
      this.jumpUntil = System.currentTimeMillis() + 1500;
      this.rebuildWidgets();
      for (Row r : this.rows) {
         if (r.option.key().equals(o.key())) {
            this.scroll.to(r.y - Math.max(0, (this.bottom - ROWS_TOP - r.height) / 3));
         }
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
   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float dt) {
      if (!this.peek && !this.preview()) {
         super.extractBackground(g, mx, my, dt);
      }
   }

   private void placeRows() {
      for (Row r : this.rows) {
         if (r.control != null) {
            int y = ROWS_TOP + r.y - this.scroll.at;
            r.control.setY(y + 2);
            r.dot.setY(y + 2);
            r.control.visible = y + r.height > ROWS_TOP && y < this.bottom;
            r.dot.visible = r.control.visible && (this.scope != null ? this.scope.set(r.option.key()) : !this.prefs.all.isDefault(r.option.key()));
         }
      }
   }

   @Override
   void paint(GuiGraphicsExtractor g, int mx, int my) {
      if (this.peek) {
         return;
      }
      boolean preview = this.preview();
      g.fill(0, 0, this.width, this.height, faded(preview ? 0x20000000 : SURFACE));
      if (preview) {
         g.fill(0, 0, this.width, TOP, faded(0x800E1014));
         g.fill(0, this.bottom, this.width, this.height, faded(0x800E1014));
      }
      int titleW = this.scope == null ? this.clip(g, this.title.getString(), EDGE, EDGE, this.width / 2 - EDGE, TEXT) : this.scopeTitle(g);
      String hint = !this.status().isEmpty() ? this.status() : this.scope == null ? "" : String.join(" › ", this.scope.path()) + " › " + plain(this.scope.name);
      int room = this.width - EDGE * 3 - titleW;
      if (this.font.width(hint) > room) {
         hint = this.font.plainSubstrByWidth(hint, Math.max(0, room));
      }
      g.text(this.font, hint, this.width - EDGE - this.font.width(hint), EDGE, this.status().isEmpty() ? DIM : TEXT, false);
      this.side(g, mx, my, preview);
      int x = this.mainX();
      int right = this.mainRight();
      g.fill(x, TOP, right, this.bottom, faded(preview ? 0x800E1014 : SUBTLE));
      if (!this.search.isBlank()) {
         String n = this.rows.isEmpty() ? "No matches" : this.rows.size() + (this.rows.size() == 1 ? " match" : " matches");
         int end = (this.switcher == null ? right : this.switcher.getX()) - GAP;
         g.text(this.font, n, end - this.font.width(n), TOP + 10, DIM, false);
         if (this.rows.isEmpty()) {
            g.text(this.font, "No matching settings.", x + GAP, ROWS_TOP + 8, TEXT, false);
         }
      }
   }

   private static String plain(String s) {
      return Texts.styled(s).getString();
   }

   private int scopeTitle(GuiGraphicsExtractor g) {
      g.text(this.font, "Appearance", EDGE, EDGE, TEXT, false);
      int x = EDGE + this.font.width("Appearance") + GAP;
      int color = this.scope.color < 0 ? accent() : 0xFF000000 | readable(this.scope.color);
      Icon icon = this.scope.level == Scope.Level.ZONE ? Icon.GLOBE : this.scope.level == Scope.Level.POINT ? Icon.MARKER : Icon.ROUTE;
      String name = (this.scope.level != Scope.Level.ZONE && RoomRoutes.isRoom(this.scope.zone) ? RoomRoutes.name(this.scope.zone) + " · " : "") + plain(this.scope.name);
      int textX = x + 20;
      name = this.font.plainSubstrByWidth(name, Math.max(20, this.width / 2 - textX - 6));
      int right = textX + this.font.width(name) + 5;
      g.fill(x, EDGE - 4, right, EDGE + 12, color & 0xFFFFFF | 0x2E000000);
      g.outline(x, EDGE - 4, right - x, 16, color & 0xFFFFFF | 0xA0000000);
      icon.draw(g, x + 2, EDGE - 4, color);
      g.text(this.font, name, textX, EDGE, color, false);
      return right - EDGE;
   }

   /** Dark colours are lifted so their name can be read. */
   static int readable(int rgb) {
      double light = (0.2126 * (rgb >> 16 & 255) + 0.7152 * (rgb >> 8 & 255) + 0.0722 * (rgb & 255)) / 255;
      return light >= 0.45 ? rgb & 0xFFFFFF : com.fluffyaddons.core.ui.Theme.mix(0xFF000000 | rgb, 0xFFFFFFFF, (float)((0.45 - light) / (1 - light))) & 0xFFFFFF;
   }

   private int sideAt(double mx, double my) {
      int i = (int)Math.floor((my - ROWS_TOP) / LINE);
      return mx >= EDGE && mx < this.sideRight && my >= ROWS_TOP && my < this.bottom - 4 && i < this.pages.size() ? i : -1;
   }

   private void side(GuiGraphicsExtractor g, int mx, int my, boolean preview) {
      boolean slim = this.sideRight - EDGE < 156;
      g.fill(EDGE, TOP, this.sideRight, this.bottom, faded(preview ? 0x800E1014 : SURFACE));
      g.fill(this.sideRight, TOP, this.sideRight + 1, this.bottom, BORDER);
      if (!slim) {
         g.text(this.font, this.scope == null ? "Categories" : "Sections", EDGE + GAP, TOP + 10, DIM, false);
      }
      Map<String, Integer> counts = new HashMap<>();
      if (!this.search.isBlank()) {
         this.rows.forEach(r -> counts.merge(r.page, 1, Integer::sum));
      }
      int over = this.sideAt(mx, my);
      g.enableScissor(EDGE, ROWS_TOP, this.sideRight, this.bottom - 4);
      for (int i = 0; i < this.pages.size(); i++) {
         Page p = this.pages.get(i);
         int y = ROWS_TOP + i * LINE;
         boolean chosen = this.search.isBlank() && p.name.equals(this.page);
         boolean hot = i == over;
         if (chosen || hot) {
            g.fill(EDGE, y, this.sideRight, y + LINE, chosen ? SELECTED : HOVER);
         }
         if (chosen) {
            g.fill(EDGE, y, EDGE + 2, y + LINE, accent());
         }
         int ink = chosen ? accent() : hot ? TEXT : MUTED;
         String name = p.name.equals("Changed") ? "Changed here (" + p.options.size() + ")" : p.name;
         if (slim) {
            p.icon.draw(g, EDGE + 2, y, this.sideRight - EDGE - 2, LINE, ink);
         } else {
            p.icon.draw(g, EDGE + 10, y + 3, ink);
            Integer n = counts.get(p.name);
            int room = this.sideRight - GAP - EDGE - 30;
            if (n != null) {
               String s = String.valueOf(n);
               room -= this.font.width(s) + 4;
               g.text(this.font, s, this.sideRight - GAP - this.font.width(s), y + 7, MUTED, false);
            }
            this.clip(g, name, EDGE + 30, y + 7, room, chosen ? TEXT : DIM);
         }
         if (hot) {
            g.requestCursor(CursorTypes.POINTING_HAND);
            if (slim) {
               g.setTooltipForNextFrame(this.font, Component.literal(name), mx, my);
            }
         }
      }
      g.disableScissor();
   }

   /** Up to where a row's name may go. */
   private static int nameEnd(Row r) {
      return r.control.getX() - 18;
   }

   @Override
   void over(GuiGraphicsExtractor g, int mx, int my) {
      if (this.peek) {
         return;
      }
      this.placeRows();
      boolean inside = my >= ROWS_TOP && my < this.bottom;
      int hx = inside ? mx : -1;
      int hy = inside ? my : -1;
      Look l = this.now();
      g.enableScissor(this.mainX(), ROWS_TOP, this.mainRight(), this.bottom);
      for (Row r : this.rows) {
         int y = ROWS_TOP + r.y - this.scroll.at;
         if (y + r.height > ROWS_TOP && y < this.bottom) {
            this.draw(g, r, y, l, hx, hy);
         }
      }
      g.disableScissor();
      this.scroll.draw(g, this.mainRight() - 2, ROWS_TOP, mx, my);
   }

   private void draw(GuiGraphicsExtractor g, Row r, int y, Look l, int mx, int my) {
      int left = this.mainX();
      int x = left + GAP + (r.child ? 28 : 0);
      if (r.control == null) {
         g.text(this.font, Component.literal(r.option.label()).withStyle(ChatFormatting.BOLD), x, y + 5, MUTED, false);
         return;
      }
      boolean on = r.option.when().test(l);
      r.control.active = on;
      if (r.option.key().equals(this.jump) && System.currentTimeMillis() < this.jumpUntil) {
         g.fill(left + 1, y, this.mainRight() - 8, y + r.height, SELECTED);
         g.fill(left + 1, y, left + 3, y + r.height, accent());
      }
      if (this.scope != null && this.scope.set(r.option.key())) {
         g.fill(left + 1, y + 3, left + 3, y + r.height - 3, accent());
      }
      int end = nameEnd(r);
      if (!r.page.isEmpty()) {
         if (in(mx, my, x, y, end - x, r.height)) {
            g.requestCursor(CursorTypes.POINTING_HAND);
         }
         String chip = r.page + " >";
         g.text(this.font, chip, x, y + 8, MUTED, false);
         x += this.font.width(chip) + 6;
      }
      if (r.head) {
         arrow(g, x + 4, y + 12, r.option.unfolds(l) ? 2 : 1, DIM);
         x += 14;
      }
      if (r.child) {
         int guide = left + GAP + 14;
         g.fill(guide, y, guide + 1, y + (r.lastChild ? 13 : r.height), BORDER);
         g.fill(guide, y + 12, x - 6, y + 13, BORDER);
      }
      String tag = r.page.isEmpty() ? this.tag(r.option.key()) : "";
      if (!tag.isEmpty()) {
         tag = this.font.plainSubstrByWidth(tag, Math.max(0, (end - x) / 2));
         end -= this.font.width(tag);
         g.text(this.font, tag, end, y + 8, MUTED, false);
         end -= 4;
      }
      Component label = Component.literal(r.option.label());
      clip(g, this.font, r.head ? label.copy().withStyle(ChatFormatting.BOLD) : label, x, y + 8, Math.max(12, end - x), r.head ? TEXT : !on ? MUTED : r.child ? DIM : TEXT);
      r.control.extractRenderState(g, mx, my, 0);
      r.dot.extractRenderState(g, mx, my, 0);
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
   boolean press(MouseButtonEvent e, boolean twice) {
      if (this.peek) {
         return false;
      }
      if (this.scroll.press(e.x(), e.y())) {
         return true;
      }
      int i = this.sideAt(e.x(), e.y());
      if (i >= 0) {
         click();
         this.open(this.pages.get(i).name);
         return true;
      }
      if (e.y() >= ROWS_TOP && e.y() < this.bottom) {
         for (Row r : this.rows) {
            int y = ROWS_TOP + r.y - this.scroll.at;
            if (!r.page.isEmpty() && in(e.x(), e.y(), this.mainX(), y, nameEnd(r) - this.mainX(), r.height)) {
               this.jumpTo(r.option);
               return true;
            }
         }
      }
      return false;
   }

   /** Rows that are scrolled out of sight can't be clicked. */
   @Override
   public java.util.Optional<GuiEventListener> getChildAt(double mx, double my) {
      boolean inside = my >= ROWS_TOP && my < this.bottom;
      for (GuiEventListener c : this.children()) {
         if (c.isMouseOver(mx, my) && (inside || this.rows.stream().noneMatch(r -> r.control == c || r.dot == c))) {
            return java.util.Optional.of(c);
         }
      }
      return java.util.Optional.empty();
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
      if (!this.peek && mx >= this.mainX()) {
         this.scroll.wheel(by, ROW);
      }
      return true;
   }

   @Override
   boolean key(KeyEvent e, boolean typing) {
      if (this.peek) {
         return false;
      }
      if (e.key() == InputConstants.KEY_F && e.hasControlDown()) {
         this.setFocused(this.searchBox);
         return true;
      }
      if (typing) {
         return false;
      }
      int page = this.bottom - ROWS_TOP - ROW;
      switch (e.key()) {
         case InputConstants.KEY_PAGEUP -> this.scroll.to(this.scroll.at - page);
         case InputConstants.KEY_PAGEDOWN -> this.scroll.to(this.scroll.at + page);
         case InputConstants.KEY_HOME -> this.scroll.to(0);
         case InputConstants.KEY_END -> this.scroll.to(Integer.MAX_VALUE);
         default -> {
            return false;
         }
      }
      return true;
   }
}
