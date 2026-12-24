package com.fluffyaddons.features.itemlist;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.Ui;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.Keys;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.storageoverlay.StorageOverlay;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.util.Util;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

/** The item panel beside container screens, the favorites panel on the other side and the shared search bar. */
final class ItemListOverlay {
   private static final java.util.regex.Pattern RX_FMT = java.util.regex.Pattern.compile("§.");
   private static final java.util.regex.Pattern RX_WS = java.util.regex.Pattern.compile("\\s+");
   private static final java.util.regex.Pattern RX_CALC = java.util.regex.Pattern.compile("(?i)=?.*\\b(bz|lb|npc|bin)\\(.*");
   static String search = "";
   /** Text cursor position in the search bar. */
   private static int cursor = -1;
   /** Inventory highlight, toggled by double-clicking the search bar. */
   static boolean invHighlight = false;
   private static long lastBarClick;
   static boolean focused;
   private static int page;
   private static int favPage;
   private static List<ItemRepo.Entry> filtered = List.of();
   private static String filteredFor;
   private static int filteredFilter = -1;
   private static boolean filteredDescriptions;
   private static int filteredSize = -1;
   private static ItemRepo.Entry hovered;
   private static long lastToggle;

   private ItemListOverlay() {
   }

   static void register() {
      search = ItemListConfig.get().lastSearch;
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (!(screen instanceof AbstractContainerScreen<?> acs)) {
            return;
         }
         ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> com.fluffyaddons.features.partyfinder.PartyFinderHelper.INSTANCE.takesOver(s) || com.fluffyaddons.features.petsmenu.PetsMenu.INSTANCE.takesOver(s) || !com.fluffyaddons.features.invbuttons.InventoryButtons.click(s, e.x(), e.y(), com.fluffyaddons.core.util.Keys.button(e)) && (!active() || !click(acs, e)));
         ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, sx, sy) -> !active() || !scroll(acs, mx, my, sy));
         ScreenKeyboardEvents.allowKeyPress(screen).register((s, e) -> !ItemList.INSTANCE.isEnabled() || !key(acs, e));
         ScreenKeyboardEvents.allowCharType(screen).register((s, e) -> !active() || !type(e));
         ScreenEvents.remove(screen).register(s -> {
            setFocused(false);
            MATCHES.clear();
            ItemListConfig c = ItemListConfig.get();
            if (!c.lastSearch.equals(search)) {
               c.lastSearch = search;
               c.save();
            }
         });
      });
      com.fluffyaddons.core.util.ScreenLayer.LAYERS.add((s, g, mx, my) -> {
         if (s instanceof AbstractContainerScreen<?> acs && active()) draw(acs, g, mx, my);
      });
      ContainerHooks.SLOT_POST.add(ItemListOverlay::slotHighlight);
   }

   /** Minecraft 26.3 only sends typed characters while text input is started, so start/stop it with the focus. */
   static void setFocused(boolean f) {
      if (focused == f) return;
      focused = f;
      try {
         if (f) Minecraft.getInstance().textInputManager().startTextInput(ItemListOverlay.class);
         else Minecraft.getInstance().textInputManager().stopTextInput(ItemListOverlay.class);
      } catch (Throwable ignored) {
      }
   }

   static boolean active() {
      ItemListConfig c = ItemListConfig.get();
      return ItemList.INSTANCE.isEnabled() && !c.hidden && (c.showOutsideSkyblock || Skyblock.inSkyblock())
         && !com.fluffyaddons.features.partyfinder.PartyFinderHelper.INSTANCE.takesOver(Minecraft.getInstance().gui.screen()) // these overlays fill the space beside the chest
         && !com.fluffyaddons.features.petsmenu.PetsMenu.INSTANCE.takesOver(Minecraft.getInstance().gui.screen())
         && !com.fluffyaddons.features.dungeons.LeapMenu.INSTANCE.takesOver(Minecraft.getInstance().gui.screen());
   }

   // ----- layout -----
   private record Box(int x, int y, int w, int h) {
      boolean in(double mx, double my) {
         return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
      }
   }

   private static boolean right() {
      return ItemListConfig.get().listSide == 0;
   }

   private static final int IN = 7;
   private static final int FOOT = 25;

   /** Free width beside the menu, on the right or the left. */
   private static int room(AbstractContainerScreen<?> s, boolean right) {
      StorageOverlay storage = StorageOverlay.INSTANCE;
      if (storage.takesOver(s)) {
         return (right ? s.width - storage.rightEdge() : storage.leftEdge()) - 8;
      }
      return ContainerHooks.left(s) - 8;
   }

   private static Box mainBox(AbstractContainerScreen<?> s) {
      int avail = room(s, right());
      int w = Math.max(0, (int) (avail * Math.max(0.25F, Math.min(1F, ItemListConfig.get().maxWidth))));
      int x = right() ? s.width - 4 - w : 4;
      return new Box(x, 4, w, s.height - 8);
   }

   private static Box favBox(AbstractContainerScreen<?> s) {
      int avail = room(s, !right());
      int x = right() ? 4 : s.width - 4 - avail;
      return new Box(x, 4, Math.max(0, avail), s.height - 8);
   }

   /** Above the items, unless it is set to stay in the middle under the menu. */
   private static Box searchBox(AbstractContainerScreen<?> s) {
      Box m = mainBox(s);
      if (ItemListConfig.get().centeredSearchBar) {
         int w = Math.min(150, Math.max(80, m.w() - 20)); // no wider than the menu above it
         return new Box((s.width - w - 21) / 2, s.height - 22, w, 18);
      }
      return new Box(m.x() + IN, m.y() + 26, Math.max(0, m.w() - IN * 2), 18);
   }

   private static Box gearBox(AbstractContainerScreen<?> s) {
      if (ItemListConfig.get().centeredSearchBar) {
         Box sb = searchBox(s);
         return new Box(sb.x() + sb.w() + 3, sb.y(), 18, 18);
      }
      Box m = mainBox(s);
      return m.w() < 30 ? new Box(0, 0, 0, 0) : new Box(m.x() + m.w() - IN - 17, m.y() + 5, 17, 17);
   }

   /** The kinds of items: side by side when there is room, else one button that goes through them. */
   private static Box filterBox(AbstractContainerScreen<?> s) {
      Box m = mainBox(s);
      return new Box(m.x() + IN, m.y() + (ItemListConfig.get().centeredSearchBar ? 26 : 48), m.w() - IN * 2, 17);
   }

   private static boolean filterFits(Box f) {
      return Ui.segWidth(Minecraft.getInstance().font, ItemListConfig.FILTERS) <= f.w();
   }

   private static boolean listHidden() {
      return autoHidden() || ItemListConfig.get().hideListWhen == 0 && search.isBlank();
   }

   /** Where the items go. */
   private static Box gridBox(AbstractContainerScreen<?> s, boolean fav) {
      Box b = fav ? favBox(s) : mainBox(s);
      int top = fav ? b.y() + 27 : filterBox(s).y() + 21;
      return new Box(b.x() + IN, top, b.w() - IN * 2, b.y() + b.h() - FOOT - top);
   }

   private static Box pageButton(Box b, boolean next) {
      return new Box(next ? b.x() + b.w() - IN - 17 : b.x() + IN, b.y() + b.h() - 22, 17, 17);
   }

   private static int cell(boolean fav) {
      ItemListConfig c = ItemListConfig.get();
      return Math.max(8, Math.min(48, fav ? c.favoritesItemSize : c.itemSize)) + 2;
   }

   // ----- auto-hide -----
   private static final long IDLE_MS = 10_000L;
   private static final int ARROW_W = 34, ARROW_H = 22;
   private static boolean revealed;
   private static long lastUse;
   private static int lastMx, lastMy;

   /** Shows an auto-hidden list, or restarts its idle time. */
   private static void touch() {
      revealed = true;
      lastUse = Util.getMillis();
   }

   private static boolean autoHidden() {
      return ItemListConfig.get().autoHide && !revealed;
   }

   /** The list's side of the screen, from the menu to the screen edge. */
   private static boolean inListArea(AbstractContainerScreen<?> s, double mx, double my) {
      Box m = mainBox(s);
      int w = Math.max(m.w() + 4, 12);
      return right() ? mx >= s.width - w : mx < w;
   }

   private static Box arrowBox(AbstractContainerScreen<?> s) {
      return new Box(right() ? s.width - ARROW_W - 2 : 2, (s.height - ARROW_H) / 2, ARROW_W, ARROW_H);
   }

   /** While hidden only the arrow counts; once out, the whole side with the search bar and gear does. */
   private static boolean overList(AbstractContainerScreen<?> s, double mx, double my) {
      if (!revealed) return arrowBox(s).in(mx, my);
      return inListArea(s, mx, my) || searchBox(s).in(mx, my) || gearBox(s).in(mx, my);
   }

   /** Moving the mouse over the arrow shows the list; {@link #IDLE_MS} without any use hides it again. */
   private static void updateAutoHide(AbstractContainerScreen<?> s, int mx, int my) {
      boolean moved = mx != lastMx || my != lastMy;
      lastMx = mx;
      lastMy = my;
      if (!ItemListConfig.get().autoHide) return;
      if (moved && overList(s, mx, my)) {
         touch();
      } else if (revealed && Util.getMillis() - lastUse >= IDLE_MS) {
         revealed = false;
         setFocused(false);
      }
   }

   /** Small tab on the screen edge, pointing to where the hidden list comes out. */
   private static void drawArrow(AbstractContainerScreen<?> s, GuiGraphicsExtractor g) {
      boolean r = right();
      Box b = arrowBox(s);
      int x = b.x(), y = b.y();
      Draw.roundFill(g, x, y, ARROW_W, ARROW_H, Math.min(Theme.radius(), 7), Theme.bg());
      int ax = r ? x + 6 : x + ARROW_W - 6 - PixelIcons.LEFT.w;
      (r ? PixelIcons.LEFT : PixelIcons.RIGHT).centered(g, ax, y, PixelIcons.LEFT.w, ARROW_H, FluffyScreen.ACCENT);
      PixelIcons.LIST.centered(g, r ? x + 13 : x + 3, y, 18, ARROW_H, FluffyScreen.TEXT_DIM);
   }

   // ----- data -----
   private static List<ItemRepo.Entry> filtered() {
      ItemListConfig c = ItemListConfig.get();
      List<ItemRepo.Entry> all = ItemRepo.all();
      if (search.equals(filteredFor) && c.filter == filteredFilter && c.searchDescriptions == filteredDescriptions && all.size() == filteredSize) {
         return filtered;
      }
      filteredFor = search;
      filteredFilter = c.filter;
      filteredDescriptions = c.searchDescriptions;
      filteredSize = all.size();
      String[] words = calc() != null ? new String[0] : ItemSearch.words(search);
      List<List<ItemRepo.Entry>> ranked = new ArrayList<>();
      for (int i = 0; i < ItemSearch.RANKS; i++) ranked.add(new ArrayList<>());
      for (ItemRepo.Entry e : all) {
         if (!kindMatches(e, c.filter)) {
            continue;
         }
         int rank = ItemSearch.rank(e.plainName, e.id, e.searchText, words, c.searchDescriptions, c.fuzzySearch);
         if (rank == ItemSearch.NONE) {
            continue;
         }
         ranked.get(rank == ItemSearch.NAME_START && !c.prioritizePrefixMatches ? ItemSearch.NAME : rank).add(e);
      }
      List<ItemRepo.Entry> result = new ArrayList<>();
      ranked.forEach(result::addAll);
      filtered = result;
      page = 0;
      return filtered;
   }

   private static boolean kindMatches(ItemRepo.Entry e, int filter) {
      return switch (filter) {
         case 1 -> e.kind == ItemRepo.Kind.ITEM || e.kind == ItemRepo.Kind.RUNE;
         case 2 -> e.kind == ItemRepo.Kind.PET;
         case 3 -> e.kind == ItemRepo.Kind.MOB;
         case 4 -> e.kind == ItemRepo.Kind.NPC;
         case 5 -> e.kind == ItemRepo.Kind.ENCHANT;
         default -> true;
      };
   }

   private static boolean loreContains(List<String> lore, String w) {
      for (String l : lore) {
         if (RX_FMT.matcher(l).replaceAll("").toLowerCase(Locale.ROOT).contains(w)) return true;
      }
      return false;
   }

   /** Does a stack in a menu match the search bar (inventory search)? */
   static boolean stackMatches(ItemStack s) {
      String q = search.trim().toLowerCase(Locale.ROOT);
      if (s.isEmpty()) return false;
      String name = s.getHoverName().getString().toLowerCase(Locale.ROOT);
      for (String word : RX_WS.split(q)) {
         if (word.isEmpty()) continue;
         if (name.contains(word)) continue;
         if (word.startsWith("#") && ItemData.id(s).toLowerCase(Locale.ROOT).contains(word.substring(1))) continue;
         if (loreContains(ItemData.lore(s), word.startsWith("$") ? word.substring(1) : word)) continue;
         return false;
      }
      return true;
   }

   private static String calcFor;
   private static Double calcValue;
   private static final java.util.Map<ItemStack, Boolean> MATCHES = new java.util.IdentityHashMap<>();
   private static String matchesFor = "";

   /** Calculator result for the current search, worked out once per change of the text. */
   static Double calc() {
      if (!ItemListConfig.get().calculator) return null;
      if (!search.equals(calcFor)) {
         calcFor = search;
         calcValue = ItemListCalc.eval(search);
      }
      return calcValue;
   }

   private static boolean searchingInventory() {
      ItemListConfig c = ItemListConfig.get();
      return c.inventorySearch && invHighlight && !search.isBlank() && calc() == null;
   }

   /** Inventory search result per stack, kept until the search text changes. */
   private static boolean cachedMatch(ItemStack s) {
      if (!search.equals(matchesFor) || MATCHES.size() > 4000) {
         MATCHES.clear();
         matchesFor = search;
      }
      return MATCHES.computeIfAbsent(s, ItemListOverlay::stackMatches);
   }

   private static void slotHighlight(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, Slot slot) {
      if (!active() || !searchingInventory()) return;
      if (cachedMatch(slot.getItem())) {
         Draw.roundOutline(g, slot.x - 1, slot.y - 1, 18, 18, 3, Theme.accentLight() | 0xFF000000);
      } else {
         g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0xA0101016);
      }
   }

   // ----- drawing -----
   private static void draw(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, int mx, int my) {
      Font font = Minecraft.getInstance().font;
      ItemListConfig c = ItemListConfig.get();
      hovered = null;
      updateAutoHide(s, mx, my);
      boolean away = autoHidden();
      Box m = mainBox(s);
      if (away && m.w() >= 30) drawArrow(s, g);
      boolean list = !listHidden() && m.w() >= 30;
      if (list) {
         window(g, m);
      } else if (!away && !c.centeredSearchBar && m.w() >= 30) {
         window(g, new Box(m.x(), m.y(), m.w(), 51)); // only the title and the search
      }
      if (list || !away && !c.centeredSearchBar) {
         String title = "Item List";
         int room = m.w() - IN * 2 - 20;
         if (Fonts.titleWidth(font, title, 1.0F) <= room) {
            Fonts.title(g, font, title, m.x() + IN + 1, m.y() + 10, 1.0F, FluffyScreen.TEXT);
            room -= Fonts.titleWidth(font, title, 1.0F) + 8;
            String n = list && ItemRepo.ready() ? String.format(Locale.ROOT, "%,d items", filtered().size()) : "";
            if (Fonts.width(font, n) <= room) Fonts.text(g, font, n, m.x() + m.w() - IN - 20 - room, m.y() + 11, FluffyScreen.TEXT_DIM, false);
         }
      }
      // a centred search bar is not on the list's side, so it stays
      if (!away || c.centeredSearchBar) drawSearchBar(s, g, font, c, mx, my);

      if (!ItemRepo.ready()) {
         if (list) Fonts.text(g, font, FluffyScreen.fit(font, ItemRepo.status(), m.w() - IN * 2), m.x() + IN + 1, filterBox(s).y() + 5, FluffyScreen.TEXT_DIM, false);
         return;
      }
      if (list) {
         Box f = filterBox(s);
         if (filterFits(f)) {
            Ui.seg(g, font, f.x(), f.y(), f.w(), f.h(), ItemListConfig.FILTERS, c.filter, mx, my);
         } else {
            Theme.button(g, f.x(), f.y(), f.w(), f.h(), f.in(mx, my) ? 1.0F : 0.0F, false);
            Fonts.text(g, font, FluffyScreen.fit(font, ItemListConfig.FILTERS[c.filter], f.w() - 20), f.x() + 7, f.y() + 5, FluffyScreen.TEXT, false);
            PixelIcons.RIGHT.centered(g, f.x() + f.w() - 14, f.y(), 8, f.h(), FluffyScreen.TEXT_DIM);
         }
         ItemStack h = drawPanel(s, g, font, m, filtered(), false, mx, my);
         if (h != null) {
            itemTooltip(g, font, h, mx, my);
         }
      }
      if (!away || c.centeredSearchBar) drawSum(s, g, font);
      if (c.enableFavorites && !c.favorites.isEmpty() && favBox(s).w() >= 30) {
         List<ItemRepo.Entry> favs = new ArrayList<>();
         for (String id : c.favorites) {
            ItemRepo.Entry e = ItemRepo.get(id);
            if (e != null) favs.add(e);
         }
         Box fb = favPanel(s, favs.size());
         window(g, fb);
         PixelIcons.STAR.centered(g, fb.x() + IN, fb.y(), 9, 27, Ui.GOLD);
         if (fb.w() > 80) Fonts.title(g, font, "Favorites", fb.x() + IN + 14, fb.y() + 10, 1.0F, FluffyScreen.TEXT);
         ItemStack h = drawPanel(s, g, font, fb, favs, true, mx, my);
         if (h != null) {
            itemTooltip(g, font, h, mx, my);
         }
      }
   }

   /** The result of a sum, just under (or over) the search bar. */
   private static void drawSum(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, Font font) {
      Double calc = calc();
      if (calc == null) return;
      Box sb = searchBox(s);
      String r = "= " + ItemListCalc.format(calc);
      int y = ItemListConfig.get().centeredSearchBar ? sb.y() - 24 : sb.y() + sb.h() + 3;
      g.nextStratum();
      Theme.popup(g, sb.x(), y, Fonts.width(font, r) + 14, 18);
      Fonts.text(g, font, r, sb.x() + 7, y + 6, Ui.OK, false);
   }

   private static void window(GuiGraphicsExtractor g, Box b) {
      Draw.roundFill(g, b.x(), b.y(), b.w(), b.h(), Math.min(Theme.radius() + 1, 10), Theme.bg());
   }

   /** Only as high as the favorites need. */
   private static Box favPanel(AbstractContainerScreen<?> s, int count) {
      Box b = favBox(s);
      Box grid = gridBox(s, true);
      int cell = cell(true);
      int cols = Math.max(1, grid.w() / cell);
      int need = (count + cols - 1) / cols * cell;
      return need > grid.h() ? b : new Box(b.x(), b.y(), b.w(), 27 + need + IN);
   }

   private static void drawSearchBar(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, Font font, ItemListConfig c, int mx, int my) {
      Box sb = searchBox(s);
      if (sb.w() < 30) return;
      if (c.centeredSearchBar) window(g, new Box(sb.x() - 4, sb.y() - 4, sb.w() + 29, sb.h() + 8));
      Ui.search(g, sb.x(), sb.y(), sb.w(), sb.h(), focused);
      if (invHighlight) Draw.roundOutline(g, sb.x(), sb.y(), sb.w(), sb.h(), Math.min(Theme.radius(), 7), Ui.GOLD);
      clampCursor();
      int tx = sb.x() + TEXT_X, avail = sb.w() - TEXT_X - 6;
      int cx = tx;
      if (search.isEmpty()) {
         if (!focused) Fonts.text(g, font, FluffyScreen.fit(font, c.calculator ? "Search or type a sum, like 5*64" : "Search", avail), tx, sb.y() + 6, FluffyScreen.TEXT_DIM, false);
      } else {
         scrollFrom = Math.min(scrollFrom, cursor);
         while (scrollFrom < cursor && Fonts.width(font, search.substring(scrollFrom, cursor)) > avail) scrollFrom++;
         String text = search.substring(scrollFrom);
         while (Fonts.width(font, text) > avail) text = text.substring(0, text.length() - 1);
         Fonts.text(g, font, text, tx, sb.y() + 6, FluffyScreen.TEXT, false);
         cx += Fonts.width(font, search.substring(scrollFrom, cursor));
      }
      if (focused && (Util.getMillis() / 500) % 2 == 0) {
         g.fill(cx, sb.y() + 4, cx + 1, sb.y() + 14, FluffyScreen.TEXT);
      }
      if (calc() == null && c.calculator && RX_CALC.matcher(search.trim()).matches()) {
         ItemListCalc.refresh();
      }
      Box gear = gearBox(s);
      Ui.iconButton(g, gear.x(), gear.y(), gear.w(), PixelIcons.GEAR, gear.in(mx, my), false);
   }

   /** Where the text starts in the search bar, after the magnifier. */
   private static final int TEXT_X = 20;
   private static int scrollFrom;

   private static void clampCursor() {
      if (cursor < 0 || cursor > search.length()) cursor = search.length();
      scrollFrom = Math.max(0, Math.min(scrollFrom, search.length()));
   }

   /** Draws the item's name and lore right away (a deferred tooltip set this late in the frame never shows). */
   private static void itemTooltip(GuiGraphicsExtractor g, Font font, ItemStack h, int mx, int my) {
      List<net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent> lines = new ArrayList<>();
      for (net.minecraft.network.chat.Component line : net.minecraft.client.gui.screens.Screen.getTooltipFromItem(Minecraft.getInstance(), h)) {
         lines.add(net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent.create(line.getVisualOrderText()));
      }
      g.nextStratum();
      g.tooltip(font, lines, mx, my, net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner.INSTANCE, null, true);
   }

   private static int wordLeft(int i) {
      while (i > 0 && search.charAt(i - 1) == ' ') i--;
      while (i > 0 && search.charAt(i - 1) != ' ') i--;
      return i;
   }

   private static int wordRight(int i) {
      int n = search.length();
      while (i < n && search.charAt(i) == ' ') i++;
      while (i < n && search.charAt(i) != ' ') i++;
      return i;
   }

   private static void insert(String t) {
      clampCursor();
      t = t.substring(0, Math.min(t.length(), Math.max(0, 256 - search.length())));
      search = search.substring(0, cursor) + t + search.substring(cursor);
      cursor += t.length();
   }

   private static ItemStack drawPanel(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, Font font, Box b, List<ItemRepo.Entry> list, boolean fav, int mx, int my) {
      Box grid = gridBox(s, fav);
      int cell = cell(fav);
      int cols = Math.max(1, grid.w() / cell);
      int rows = Math.max(1, grid.h() / cell);
      int per = cols * rows;
      if (!fav) mainPer = per;
      int pages = Math.max(1, (list.size() + per - 1) / per);
      int p = Math.min(fav ? favPage : page, pages - 1);
      if (fav) favPage = p; else page = p;
      if (!fav || pages > 1) {
         String label = (b.w() > 130 ? "Page " : "") + (p + 1) + " of " + pages;
         Fonts.text(g, font, label, b.x() + (b.w() - Fonts.width(font, label)) / 2, b.y() + b.h() - 17, FluffyScreen.TEXT_DIM, false);
         Box l = pageButton(b, false), r = pageButton(b, true);
         Ui.iconButton(g, l.x(), l.y(), l.w(), PixelIcons.LEFT, l.in(mx, my), true);
         Ui.iconButton(g, r.x(), r.y(), r.w(), PixelIcons.RIGHT, r.in(mx, my), true);
      }
      if (!fav && list.isEmpty()) {
         Fonts.text(g, font, FluffyScreen.fit(font, "Nothing is called that", grid.w()), grid.x() + 1, grid.y() + 5, FluffyScreen.TEXT_DIM, false);
      }
      int gx = grid.x() + (grid.w() - cols * cell) / 2;
      int gy = grid.y();
      float scale = (cell - 2) / 16F;
      ItemStack hov = null;
      for (int i = 0; i < per && p * per + i < list.size(); i++) {
         ItemRepo.Entry e = list.get(p * per + i);
         int x = gx + (i % cols) * cell;
         int y = gy + (i / cols) * cell;
         boolean over = mx >= x && mx < x + cell && my >= y && my < y + cell;
         if (over) {
            Draw.roundFill(g, x, y, cell, cell, Math.min(Theme.radius(), 4), Theme.raised());
            hov = e.stack();
            hovered = e;
         }
         if (scale == 1F) {
            g.item(e.stack(), x + 1, y + 1);
         } else {
            g.pose().pushMatrix();
            g.pose().translate(x + 1, y + 1);
            g.pose().scale(scale, scale);
            g.item(e.stack(), 0, 0);
            g.pose().popMatrix();
         }
      }
      return hov;
   }

   // ----- input -----
   private static boolean click(AbstractContainerScreen<?> s, MouseButtonEvent e) {
      double mx = e.x(), my = e.y();
      ItemListConfig c = ItemListConfig.get();
      Box sb = searchBox(s);
      if (c.autoHide) {
         boolean bar = sb.in(mx, my) || gearBox(s).in(mx, my);
         boolean wasHidden = !revealed;
         boolean shownBar = bar && c.centeredSearchBar;
         if (shownBar || overList(s, mx, my)) {
            touch();
            // a click on the arrow only brings the list out
            if (wasHidden && !shownBar) return true;
         } else if (wasHidden && !favBox(s).in(mx, my)) {
            setFocused(false);
            return false;
         }
      }
      if (sb.in(mx, my)) {
         setFocused(true);
         if (e.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            search = "";
            cursor = 0;
            return true;
         }
         long now = Util.getMillis();
         if (now - lastBarClick < 300) {
            invHighlight = !invHighlight;
            lastBarClick = 0;
         } else {
            lastBarClick = now;
         }
         // place the cursor where the bar was clicked
         clampCursor();
         Font font = Minecraft.getInstance().font;
         int rel = (int) mx - (sb.x() + TEXT_X);
         int pos = scrollFrom;
         while (pos < search.length() && Fonts.width(font, search.substring(scrollFrom, pos + 1)) - Fonts.width(font, String.valueOf(search.charAt(pos))) / 2 <= rel) pos++;
         cursor = pos;
         return true;
      }
      setFocused(false);
      if (gearBox(s).in(mx, my)) {
         Minecraft.getInstance().gui.setScreen(new ItemListScreen(s));
         return true;
      }
      if (!ItemRepo.ready()) return false;
      for (boolean fav : new boolean[]{false, true}) {
         Box b = fav ? favBox(s) : mainBox(s);
         if (fav && (!c.enableFavorites || c.favorites.isEmpty())) continue;
         if (!fav && listHidden()) continue;
         if (fav) b = favPanel(s, c.favorites.size());
         if (!b.in(mx, my) || b.w() < 30) continue;
         if (my >= b.y() + b.h() - FOOT && (!fav || b.h() == favBox(s).h())) {
            if (pageButton(b, false).in(mx, my)) { turn(fav, -1); return true; }
            if (pageButton(b, true).in(mx, my)) { turn(fav, 1); return true; }
         }
         Box f = filterBox(s);
         if (!fav && f.in(mx, my)) {
            int n = ItemListConfig.FILTERS.length;
            c.filter = filterFits(f) ? Ui.segAt(Minecraft.getInstance().font, f.x(), f.y(), f.w(), f.h(), ItemListConfig.FILTERS, mx, my)
               : (c.filter + (Keys.button(e) == 1 ? n - 1 : 1)) % n;
            c.save();
            return true;
         }
         ItemRepo.Entry hit = hovered;
         if (hit != null) {
            int action = switch (Keys.button(e)) {
               case 0 -> c.leftClickAction;
               case 1 -> c.rightClickAction;
               case 2 -> c.middleClickAction;
               default -> 4;
            };
            act(s, hit, action);
         }
         return true;
      }
      return false;
   }

   static void act(Screen s, ItemRepo.Entry e, int action) {
      switch (action) {
         case 0 -> RecipeScreen.open(s, e.id, false);
         case 1 -> RecipeScreen.open(s, e.id, true);
         case 2 -> {
            if (e.wiki != null) net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(s, java.net.URI.create(e.wiki));
         }
         case 3 -> toggleFavorite(e.id);
         default -> {
         }
      }
   }

   static void toggleFavorite(String id) {
      ItemListConfig c = ItemListConfig.get();
      if (!c.favorites.remove(id)) c.favorites.add(id);
      c.save();
   }

   private static void turn(boolean fav, int d) {
      if (fav) favPage = Math.max(0, favPage + d);
      else page = Math.max(0, page + d);
      if (!fav) {
         int max = Math.max(0, (filtered().size() - 1) / Math.max(1, mainPer));
         if (page > max) page = 0;
      }
   }

   /** How many items the main list showed on a page when it was last drawn. */
   private static int mainPer = 1;

   private static boolean scroll(AbstractContainerScreen<?> s, double mx, double my, double amount) {
      if (ItemListConfig.get().autoHide && overList(s, mx, my)) {
         boolean wasHidden = !revealed;
         touch();
         if (wasHidden) return true;
      }
      ItemListConfig c = ItemListConfig.get();
      for (boolean fav : new boolean[]{false, true}) {
         Box b = fav ? favBox(s) : mainBox(s);
         if (!b.in(mx, my)) continue;

         boolean ctrl = InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)
            || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL)
            || InputConstants.isKeyDown(InputConstants.KEY_LGUI);
         if (ctrl) {
            if (fav) c.favoritesItemSize = Math.max(8, Math.min(48, c.favoritesItemSize + (amount > 0 ? 2 : -2)));
            else c.itemSize = Math.max(8, Math.min(48, c.itemSize + (amount > 0 ? 2 : -2)));
            c.save();
            return true;
         }
         if (c.scrollToNavigate) {
            turn(fav, amount > 0 ? -1 : 1);
            return true;
         }
      }
      return false;
   }

   private static boolean key(AbstractContainerScreen<?> s, KeyEvent e) {
      ItemListConfig c = ItemListConfig.get();
      boolean ctrl = (e.modifiers() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0;
      if (ctrl && e.key() == c.keyToggle) {
         if (Util.getMillis() - lastToggle > 150) {
            c.hidden = !c.hidden;
            c.save();
            lastToggle = Util.getMillis();
         }
         return true;
      }
      if (!active()) return false;
      if (focused) {
         touch();
         switch (e.key()) {
            case GLFW.GLFW_KEY_ESCAPE -> {
               setFocused(false);
               return true;
            }
            case GLFW.GLFW_KEY_BACKSPACE -> {
               clampCursor();
               int from = ctrl ? wordLeft(cursor) : Math.max(0, cursor - 1);
               search = search.substring(0, from) + search.substring(cursor);
               cursor = from;
               return true;
            }
            case GLFW.GLFW_KEY_DELETE -> {
               clampCursor();
               int to = ctrl ? wordRight(cursor) : Math.min(search.length(), cursor + 1);
               search = search.substring(0, cursor) + search.substring(to);
               return true;
            }
            case GLFW.GLFW_KEY_LEFT -> {
               clampCursor();
               cursor = ctrl ? wordLeft(cursor) : Math.max(0, cursor - 1);
               return true;
            }
            case GLFW.GLFW_KEY_RIGHT -> {
               clampCursor();
               cursor = ctrl ? wordRight(cursor) : Math.min(search.length(), cursor + 1);
               return true;
            }
            case GLFW.GLFW_KEY_HOME -> {
               cursor = 0;
               return true;
            }
            case GLFW.GLFW_KEY_END -> {
               cursor = search.length();
               return true;
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
               Double v = calc();
               if (v != null && c.replaceWithEnter) {
                  search = (search.trim().startsWith("=") ? "=" : "") + stripZeros(v);
                  cursor = search.length();
               }
               else setFocused(false);
               return true;
            }
            default -> {
               if (ctrl && e.key() == GLFW.GLFW_KEY_A) {
                  search = "";
                  cursor = 0;
                  return true;
               }
               if (ctrl && e.key() == GLFW.GLFW_KEY_V) {
                  insert(Minecraft.getInstance().keyboardHandler.getClipboard().replace("\n", " "));
                  return true;
               }
               return true; // swallow every other key while typing (no closing the menu with E)
            }
         }
      }
      if (ctrl && e.key() == GLFW.GLFW_KEY_F) {
         touch();
         setFocused(true);
         return true;
      }
      ItemRepo.Entry target = hovered;
      if (target == null) {
         Slot slot = ContainerHooks.hovered(s);
         if (slot != null && slot.hasItem()) {
            String id = ItemRepo.idOf(slot.getItem());
            target = id == null ? null : ItemRepo.get(id);
         }
      }
      if (target != null) {
         if (e.key() == c.keyRecipe) { RecipeScreen.open(s, target.id, false); return true; }
         if (e.key() == c.keyUsage) { RecipeScreen.open(s, target.id, true); return true; }
         if (e.key() == c.keyFavorite) { toggleFavorite(target.id); return true; }
      }
      return false;
   }

   private static String stripZeros(double v) {
      return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
   }

   private static boolean type(CharacterEvent e) {
      if (!focused) return false;
      touch();
      if (e.isAllowedChatCharacter() && search.length() < 256) {
         insert(e.codepointAsString());
      }
      return true;
   }
}
