package com.fluffyaddons.features.itemfinder;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.WindowScreen;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

/** The search: matching items on the left, the places the picked one is in on the right, each with a button to go there. */
final class FinderScreen extends WindowScreen {
   private static final Pattern SPACES = Pattern.compile("\\s+");
   private static final int ROW = 31;
   private static final int SPOT = 32;

   /** Where some of an item is. */
   private static final class Spot {
      final String place;
      final long at;
      final ItemStack stack;
      long count;

      Spot(String place, long at, ItemStack stack) {
         this.place = place;
         this.at = at;
         this.stack = stack;
      }
   }

   private static final class Found {
      final String key;
      final String name;
      final ItemStack stack;
      final List<Spot> spots = new ArrayList<>();
      long count;
      private String lore;

      Found(String key, ItemStack stack) {
         this.key = key;
         this.name = ItemMemory.name(stack);
         this.stack = stack;
      }

      /** Put together the first time a search needs it. */
      String lore() {
         if (this.lore == null) this.lore = Skyblock.strip(String.join(" ", ItemData.lore(this.stack))).toLowerCase(Locale.ROOT);
         return this.lore;
      }
   }

   private String query;
   private List<Found> all = List.of();
   private List<Found> shown = List.of();
   private String missing = "";
   private int builtFor = -1;
   private Found picked;
   private final Scroll scroll = new Scroll();
   private final Scroll spots = new Scroll();

   FinderScreen(String text) {
      super("Item Finder", null, 530, 310);
      this.query = text;
   }

   @Override
   protected void init() {
      super.init();
      this.setInitialFocus(this.searchBox("Name, lore or #ID", this.query, t -> {
         this.query = t;
         this.scroll.top();
         this.picked = null; // the best match of the new text
         this.filter();
      }));
      ItemMemory.load();
      ItemFinder.dropBrokenChests();
      ItemMemory.fetch();
      this.builtFor = -1;
   }

   @Override
   protected String sub() {
      if (this.w < 400) return "";
      String profile = ItemMemory.profileName();
      return (profile.isEmpty() ? "" : profile + ", ") + String.format(Locale.ROOT, "%,d items", this.shown.size());
   }

   private void build() {
      this.builtFor = ItemMemory.version;
      Map<String, ItemMemory.Place> places = ItemMemory.all();
      Map<String, Found> items = new LinkedHashMap<>();
      // An item can have been moved since a place was seen. The newest place comes first, so it wins.
      Set<String> once = new HashSet<>();
      places.forEach((place, p) -> {
         for (ItemMemory.Item i : p.items()) {
            String id = ItemData.uuid(i.stack());
            if (!id.isEmpty() && !once.add(id)) continue;
            String key = ItemMemory.key(i.stack());
            Found f = items.computeIfAbsent(key, k -> new Found(k, i.stack()));
            Spot last = f.spots.isEmpty() ? null : f.spots.get(f.spots.size() - 1);
            if (last == null || !last.place.equals(place)) f.spots.add(last = new Spot(place, p.at(), i.stack()));
            last.count += i.count();
            f.count += i.count();
         }
      });
      this.all = new ArrayList<>(items.values());
      this.all.sort(java.util.Comparator.comparing(f -> f.key));
      List<String> gone = new ArrayList<>();
      for (String need : new String[]{"Ender Chest", "Backpack", "Sacks", "Wardrobe", "Accessory Bag"}) {
         if (places.keySet().stream().noneMatch(k -> k.startsWith(need + "|"))) gone.add(need);
      }
      if (places.keySet().stream().noneMatch(k -> k.startsWith("@"))) gone.add("Island chests");
      this.missing = gone.isEmpty() ? "" : "Not opened yet: " + String.join(", ", gone);
      this.filter();
   }

   private static int rank(Found f, String[] words) {
      boolean lore = false;
      for (String w : words) {
         if (w.isEmpty() || f.key.contains(w)) continue;
         if (w.startsWith("#")) {
            if (ItemData.id(f.stack).toLowerCase(Locale.ROOT).contains(w.substring(1))) continue;
            return -1;
         }
         if (!f.lore().contains(w)) return -1;
         lore = true;
      }
      return lore ? 2 : f.key.startsWith(words[0]) ? 0 : 1;
   }

   /** Names that start with the text, then names that hold it, then lore. */
   private void filter() {
      String q = this.query.trim().toLowerCase(Locale.ROOT);
      if (q.isEmpty()) {
         this.shown = this.all;
      } else {
         String[] words = SPACES.split(q);
         List<List<Found>> by = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
         for (Found f : this.all) {
            int r = rank(f, words);
            if (r >= 0) by.get(r).add(f);
         }
         List<Found> out = by.get(0);
         out.addAll(by.get(1));
         out.addAll(by.get(2));
         this.shown = out;
      }
      String old = this.picked == null ? "" : this.picked.key;
      this.pick(this.shown.stream().filter(f -> f.key.equals(old)).findFirst().orElse(this.shown.isEmpty() ? null : this.shown.get(0)));
   }

   private void pick(Found f) {
      if (this.picked == null || f == null || !this.picked.key.equals(f.key)) this.spots.top();
      this.picked = f;
   }

   private static String ago(long at) {
      if (at == 0L) return "From your profile";
      long s = Math.max(0L, System.currentTimeMillis() - at) / 1000L;
      if (s < 60) return "Seen just now";
      if (s < 3600) return "Seen " + s / 60 + "m ago";
      return s < 86400 ? "Seen " + s / 3600 + "h ago" : "Seen " + s / 86400 + "d ago";
   }

   private static String count(long n) {
      return String.format(Locale.ROOT, "%,d", n);
   }

   private static String places(Found f) {
      String first = ItemMemory.label(f.spots.get(0).place);
      return f.spots.size() == 1 ? first : first + " and " + (f.spots.size() - 1) + " more";
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      if (this.builtFor != ItemMemory.version) this.build();
      int top = this.top(), foot = this.bottom() - 9, h = foot - 6 - top;
      int lx = this.left() - 4, lw = (this.w - 24) / 2;
      int cx = lx + lw + 12, cw = this.right() - cx;
      ItemStack tip = ItemStack.EMPTY;
      int y0 = this.beginScroll(g, this.scroll, lx, top, lw, h);
      for (int i = this.scroll.offset() / ROW; i < this.shown.size() && i * ROW - this.scroll.offset() < h; i++) {
         Found f = this.shown.get(i);
         int y = y0 + i * ROW;
         boolean over = this.over(lx, y, lw, ROW - 2);
         if (f == this.picked || over) Draw.roundFill(g, lx, y, lw, ROW - 2, Math.min(Theme.radius(), 6), f == this.picked ? Theme.raised() : Theme.card());
         item(g, f.stack, lx + 6, y + 6, 16);
         String n = count(f.count);
         int room = lw - 36 - Fonts.width(this.font, n) - 10;
         this.fit(g, f.name, lx + 29, y + 5, room, FluffyScreen.TEXT);
         this.fit(g, places(f), lx + 29, y + 16, room, FluffyScreen.TEXT_DIM);
         this.rightText(g, n, lx + lw - 7, y + 10, FluffyScreen.ACCENT);
         if (this.over(lx + 4, y + 4, 20, 20)) tip = f.stack;
         this.hit(lx, y, lw, ROW - 2, () -> this.pick(f));
      }
      this.endScroll(g, this.scroll, this.shown.size() * ROW - 2);
      if (this.shown.isEmpty()) {
         String s = ItemMemory.loading() ? "Loading..." : this.all.isEmpty() ? "Nothing remembered yet" : "Not found in any place";
         this.centerText(g, s, lx, top + h / 2 - 4, lw, FluffyScreen.TEXT_DIM);
      }
      this.card(g, cx, top, cw, h);
      if (this.picked != null) {
         Found f = this.picked;
         Draw.roundFill(g, cx + 10, top + 10, 34, 34, Math.min(Theme.radius(), 6), Theme.sunken());
         item(g, f.stack, cx + 15, top + 15, 24);
         if (this.over(cx + 10, top + 10, 34, 34)) tip = f.stack;
         this.fit(g, f.name, cx + 52, top + 16, cw - 60, FluffyScreen.TEXT);
         this.fit(g, count(f.count) + " in " + f.spots.size() + (f.spots.size() == 1 ? " place" : " places"), cx + 52, top + 29, cw - 60, FluffyScreen.TEXT_DIM);
         int sy = top + 52, sh = h - 58, sx = cx + 10, sw = cw - 20;
         int s0 = this.beginScroll(g, this.spots, sx, sy, sw, sh);
         for (int i = this.spots.offset() / SPOT; i < f.spots.size() && i * SPOT - this.spots.offset() < sh; i++) {
            Spot s = f.spots.get(i);
            int y = s0 + i * SPOT;
            if (i > 0) g.fill(sx, y, sx + sw, y + 1, Theme.line());
            String go = go(s);
            int bw = go == null ? 0 : this.buttonW(go, null);
            if (go != null) this.button(g, sx + sw - bw, y + 7, bw, 17, go, null, i == 0, () -> ItemFinder.INSTANCE.show(s.place, f.key));
            this.fit(g, ItemMemory.label(s.place), sx, y + 7, sw - bw - 6, FluffyScreen.TEXT);
            this.fit(g, count(s.count) + ", " + (s.place.equals(ItemMemory.INVENTORY) ? "on you now" : ago(s.at).toLowerCase(Locale.ROOT)), sx, y + 18, sw - bw - 6, FluffyScreen.TEXT_DIM);
         }
         this.endScroll(g, this.spots, f.spots.size() * SPOT);
      }
      String note = ItemMemory.apiState.isEmpty() ? this.missing : ItemMemory.apiState + (this.missing.isEmpty() ? "" : ". " + this.missing);
      this.fit(g, note, this.left(), foot, this.w - 24, FluffyScreen.TEXT_MUTED);
      if (!tip.isEmpty()) g.setTooltipForNextFrame(this.font, tip, this.mx, this.my);
   }

   /** What the button of a place says, or null when nothing can open it. */
   private static String go(Spot s) {
      if (s.place.equals(ItemMemory.INVENTORY)) return "Open";
      if (s.place.startsWith("@")) return ItemFinder.onIsland() ? "Show" : "Warp there";
      return ItemMemory.command(s.place) == null ? null : "Open";
   }
}
