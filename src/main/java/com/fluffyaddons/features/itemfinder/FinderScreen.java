package com.fluffyaddons.features.itemfinder;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyBaseScreen;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Keys;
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
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The search: matching items on the left, the places the picked one is in on the right. Click a place to go there. */
final class FinderScreen extends FluffyBaseScreen {
   private static final Pattern SPACES = Pattern.compile("\\s+");
   private static final int ROW = 20;
   private static final int SPOT = 24;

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

   private final String start;
   private EditBox search;
   private List<Found> all = List.of();
   private List<Found> shown = List.of();
   private String missing = "";
   private int builtFor = -1;
   private Found picked;
   private int scroll, spotScroll;
   private int px, py, pw, ph, split;

   FinderScreen(String text) {
      super(Component.literal("Item Finder"), null);
      this.start = text;
   }

   @Override
   protected void init() {
      this.pw = Math.min(this.width - 16, 440);
      this.ph = Math.min(this.height - 16, 300);
      this.px = (this.width - this.pw) / 2;
      this.py = (this.height - this.ph) / 2;
      this.split = this.px + this.pw * 54 / 100;
      String text = this.search == null ? this.start : this.search.getValue();
      this.search = new EditBox(this.font, this.px + 8, this.py + 20, this.pw - 16, 14, Component.literal("Search"));
      this.search.setMaxLength(80);
      this.search.setHint(Component.literal("§8Search by name, lore or #ID..."));
      this.search.setValue(text);
      this.search.setResponder(t -> {
         this.scroll = 0;
         this.picked = null; // the best match of the new text
         this.filter();
      });
      this.addRenderableWidget(this.search);
      this.setInitialFocus(this.search);
      ItemMemory.load();
      ItemFinder.dropBrokenChests();
      ItemMemory.fetch();
      this.builtFor = -1;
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
      String q = this.search.getValue().trim().toLowerCase(Locale.ROOT);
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
      this.scroll = clamp(this.scroll, this.shown.size() * ROW);
   }

   private void pick(Found f) {
      if (this.picked == null || f == null || !this.picked.key.equals(f.key)) this.spotScroll = 0;
      this.picked = f;
   }

   // ----- layout -----

   private int top() {
      return this.py + 40;
   }

   private int listH() {
      return this.ph - 40 - 18;
   }

   private int clamp(int v, int content) {
      return Math.max(0, Math.min(Math.max(0, content - this.listH()), v));
   }

   private boolean inList(double my) {
      return my >= this.top() && my < this.top() + this.listH();
   }

   private int rowAt(double mx, double my) {
      if (!this.inList(my) || mx < this.px + 6 || mx >= this.split - 4) return -1;
      int i = (int)(my - this.top() + this.scroll) / ROW;
      return i < this.shown.size() ? i : -1;
   }

   private int spotAt(double mx, double my) {
      if (this.picked == null || !this.inList(my) || mx < this.split + 2 || mx >= this.px + this.pw - 6) return -1;
      int i = (int)(my - this.top() + this.spotScroll) / SPOT;
      return i < this.picked.spots.size() ? i : -1;
   }

   private static String ago(long at) {
      if (at == 0L) return "from your profile";
      long s = Math.max(0L, System.currentTimeMillis() - at) / 1000L;
      if (s < 60) return "seen just now";
      if (s < 3600) return "seen " + s / 60 + "m ago";
      return s < 86400 ? "seen " + s / 3600 + "h ago" : "seen " + s / 86400 + "d ago";
   }

   private static String count(long n) {
      return "x" + String.format(Locale.ROOT, "%,d", n);
   }

   // ----- input -----

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
      if (Keys.button(e) == 0) {
         int i = this.rowAt(e.x(), e.y());
         if (i >= 0) {
            this.pick(this.shown.get(i));
            return true;
         }
         i = this.spotAt(e.x(), e.y());
         if (i >= 0) {
            ItemFinder.INSTANCE.show(this.picked.spots.get(i).place, this.picked.key);
            return true;
         }
      }
      return super.mouseClicked(e, doubled);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      if (mx < this.split) this.scroll = this.clamp(this.scroll - (int)(sy * ROW * 2), this.shown.size() * ROW);
      else if (this.picked != null) this.spotScroll = this.clamp(this.spotScroll - (int)(sy * SPOT), this.picked.spots.size() * SPOT);
      return true;
   }

   // ----- drawing -----

   private void bar(GuiGraphicsExtractor g, int x, int scroll, int content) {
      int h = this.listH();
      if (content <= h) return;
      int size = Math.max(12, h * h / content);
      Draw.roundFill(g, x, this.top() + (h - size) * scroll / (content - h), 2, size, 1, Theme.accent(0.6F));
   }

   private void right(GuiGraphicsExtractor g, String s, int x, int y, int color) {
      g.text(this.font, s, x - this.font.width(s), y, color, false);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
      if (this.builtFor != ItemMemory.version) this.build();
      Theme.panel(g, this.px, this.py, this.pw, this.ph);
      g.text(this.font, "Item Finder", this.px + 8, this.py + 7, 0xFFFFFFFF, true);
      String profile = ItemMemory.profileName();
      this.right(g, profile.isEmpty() ? "Profile not known yet" : profile + ", " + this.shown.size() + " items", this.px + this.pw - 8, this.py + 7, FluffyScreen.TEXT_DIM);
      int top = this.top(), h = this.listH();
      Draw.roundFill(g, this.px + 6, top, this.split - this.px - 10, h, 4, Theme.sunken());
      Draw.roundFill(g, this.split + 2, top, this.px + this.pw - 8 - this.split, h, 4, Theme.sunken());
      ItemStack tip = ItemStack.EMPTY;
      g.enableScissor(this.px, top, this.px + this.pw, top + h);
      int over = this.rowAt(mx, my);
      int rowW = this.split - this.px - 12;
      for (int i = this.scroll / ROW; i < this.shown.size() && i * ROW - this.scroll < h; i++) {
         Found f = this.shown.get(i);
         int y = top + i * ROW - this.scroll;
         if (f == this.picked) Draw.roundFill(g, this.px + 7, y + 1, rowW, ROW - 2, 3, Theme.accent(0.35F));
         else if (i == over) Draw.roundFill(g, this.px + 7, y + 1, rowW, ROW - 2, 3, Theme.cardHover());
         g.item(f.stack, this.px + 9, y + 2);
         String n = count(f.count);
         g.text(this.font, this.font.plainSubstrByWidth(f.name, rowW - 32 - this.font.width(n)), this.px + 29, y + 6, FluffyScreen.TEXT, false);
         this.right(g, n, this.split - 9, y + 6, FluffyScreen.TEXT_DIM);
         if (i == over && mx < this.px + 27) tip = f.stack;
      }
      if (this.picked != null) {
         int spot = this.spotAt(mx, my);
         int x = this.split + 3, w = this.px + this.pw - 10 - this.split;
         for (int i = this.spotScroll / SPOT; i < this.picked.spots.size() && i * SPOT - this.spotScroll < h; i++) {
            Spot s = this.picked.spots.get(i);
            int y = top + i * SPOT - this.spotScroll;
            boolean hover = i == spot;
            Draw.roundFill(g, x, y + 1, w, SPOT - 2, 3, hover ? Theme.cardHover() : Theme.card());
            String n = count(s.count);
            int nw = this.font.width(n);
            g.text(this.font, this.font.plainSubstrByWidth(ItemMemory.label(s.place), w - nw - 14), x + 5, y + 4, hover ? 0xFFFFFFFF : FluffyScreen.TEXT, false);
            this.right(g, n, x + w - 5, y + 4, FluffyScreen.TEXT_DIM);
            g.text(this.font, this.hint(s, hover), x + 5, y + 14, hover ? Theme.accentLight() : FluffyScreen.TEXT_MUTED, false);
            if (hover && mx >= x + w - nw - 8) tip = s.stack;
         }
      }
      g.disableScissor();
      this.bar(g, this.split - 7, this.scroll, this.shown.size() * ROW);
      if (this.picked != null) this.bar(g, this.px + this.pw - 8, this.spotScroll, this.picked.spots.size() * SPOT);
      if (this.shown.isEmpty()) {
         String s = ItemMemory.loading() ? "Loading..." : this.all.isEmpty() ? "Nothing remembered yet" : "Not found in any place";
         g.text(this.font, s, this.px + 12, top + 6, FluffyScreen.TEXT_DIM, false);
      }
      String foot = ItemMemory.apiState.isEmpty() ? this.missing : ItemMemory.apiState + (this.missing.isEmpty() ? "" : ". " + this.missing);
      g.text(this.font, FluffyScreen.fit(this.font, foot.isEmpty() ? "Click a place to go there" : foot, this.pw - 16), this.px + 8, this.py + this.ph - 13, FluffyScreen.TEXT_MUTED, false);
      super.extractRenderState(g, mx, my, dt);
      if (!tip.isEmpty()) g.setTooltipForNextFrame(this.font, tip, mx, my);
   }

   private String hint(Spot s, boolean hover) {
      if (s.place.equals(ItemMemory.INVENTORY)) return hover ? "Click to open" : "on you now";
      if (!hover) return ago(s.at);
      if (s.place.startsWith("@")) return ItemFinder.onIsland() ? "Click to show the chest" : "Click to warp and show it";
      return ItemMemory.command(s.place) == null ? ago(s.at) : "Click to open";
   }
}
