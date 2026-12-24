package com.fluffyaddons.features.storageoverlay;

import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.Keys;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.FeatureConfig;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.TypeBox;
import com.fluffyaddons.core.ui.Ui;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.storagevalue.StorageValue;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

/**
 * Storage Overlay: remembers every Ender Chest page and backpack as you open them, then shows them all in one
 * scrollable panel over the Storage menu (/storage), ender chests first. Hover for tooltips, click a page to open it,
 * click the pencil to rename it, or search them all. With "keep open", an opened page stays inside the overlay and its items are usable.
 */
public final class StorageOverlay extends Feature {
   public static final StorageOverlay INSTANCE = new StorageOverlay();
   private static final Pattern ENDER = Pattern.compile("^Ender Chest \\((\\d+)/\\d+\\)");
   private static final Pattern BACKPACK = Pattern.compile("Backpack.*\\(Slot #(\\d+)\\)");
   private static final int SLOT = 18;
   private static final int HEADER = 14;
   /** Space around the items of a page. */
   private static final int EDGE = 5;
   private static final int PAGE_GAP = 6;
   private static final int PAD = Ui.PAD;
   private static final Gson GSON = new Gson();

   /** Key "E01"/"B03" → 9-wide rows of items. Ender chests first, then backpacks, each by number. */
   private final Map<String, List<ItemStack>> pages = new TreeMap<>(StorageOverlay::compareKeys);
   /** Pages as they are written to the file; a page that changed is taken out. */
   private final Map<String, JsonArray> encoded = new java.util.HashMap<>();
   private java.util.concurrent.CompletableFuture<Void> writing = java.util.concurrent.CompletableFuture.completedFuture(null);
   /** Saved when the menu closes, not after every item you move. */
   private boolean dirty;
   private boolean loaded;
   private double scroll;
   private int contentH;
   /** Page whose name is being edited, and the text typed so far. */
   private String editing;
   private final TypeBox editBox = new TypeBox(24);
   private final TypeBox search = new TypeBox(40);
   /** Whether an item has the searched text, worked out once per search. */
   private final Map<ItemStack, Boolean> matches = new java.util.IdentityHashMap<>();
   private String matchesFor = "";

   private StorageOverlay() {
      super("storageoverlay", "Storage Overlay", "Replaces /storage with a full-screen view of every ender chest page and backpack", Category.INVENTORY, false);
   }

   private static int compareKeys(String a, String b) {
      if (a.charAt(0) != b.charAt(0)) {
         return a.charAt(0) == 'E' ? -1 : (b.charAt(0) == 'E' ? 1 : a.compareTo(b));
      }
      return a.compareTo(b);
   }

   @Override
   public String icon() {
      return "▣";
   }

   @Override
   public int iconColor() {
      return 0xFFAA55FF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      Guard.endTick(mc -> {
         if ((this.isEnabled() || com.fluffyaddons.features.lore.LoreModifications.storagePreviewOn()) && mc.player != null && mc.player.tickCount % 5 == 0 && mc.gui.screen() instanceof AbstractContainerScreen<?> s) {
            this.capture(s);
         } else if (this.dirty && (mc.player == null || !(mc.gui.screen() instanceof AbstractContainerScreen<?>))) {
            this.flush();
         }
      });
      ContainerHooks.SCROLLS.add((s, mx, my, amount) -> {
         if (!this.takesOver(s)) {
            return false;
         }
         this.scroll = this.clampScroll(this.scroll - amount * 30);
         return true;
      });
      ContainerHooks.CLICKS.add(this::click);
      ContainerHooks.CLICKS.add(this::clickCustomView);
      ContainerHooks.OVERLAYS.add(this::drawCustomView);
      ContainerHooks.KEYS.add(this::key);
      ContainerHooks.CLOSE.add(() -> {
         this.stopEdit();
         this.search.focus(false);
         this.matches.clear();
      });
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (screen instanceof AbstractContainerScreen<?> s && storageMenu(s)) {
            ScreenKeyboardEvents.allowCharType(screen).register((x, e) -> !this.type(x, e));
         } else {
            this.search.value = "";
         }
      });
      ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
         this.flush();
         this.writing.join();
      });
   }

   /** "Normal view" button bounds: x, y, w, h. */
   private final int[] vanillaBtn = new int[4];
   /** "Custom view" button on the vanilla storage menus: x, y, w, h. */
   private final int[] customBtn = new int[4];

   private static String title(AbstractContainerScreen<?> s) {
      return Skyblock.strip(s.getTitle().getString()).trim();
   }

   /** Saved items of a page ("E01" / "B03"), or null if that page was never opened. Recorded while the overlay or Storage Preview is on. */
   public static List<ItemStack> savedPage(String key) {
      INSTANCE.load();
      return INSTANCE.pages.get(key);
   }

   /** "E01"/"B03" for an Ender Chest page or backpack title, else null. */
   private static String pageKey(String t) {
      Matcher m = ENDER.matcher(t);
      if (m.find()) {
         return String.format("E%02d", Integer.parseInt(m.group(1)));
      }
      m = BACKPACK.matcher(t);
      return m.find() ? String.format("B%02d", Integer.parseInt(m.group(1))) : null;
   }

   /** The Storage menu (and, with "keep open", every page) is replaced by the full-screen storage GUI. */
   public boolean takesOver(net.minecraft.client.gui.screens.Screen screen) {
      if (!this.isEnabled() || c().normalView || !(screen instanceof AbstractContainerScreen<?> s)) {
         return false;
      }
      String t = title(s);
      return t.equals("Storage") || c().keepOpen && pageKey(t) != null;
   }

   /** Storage, Ender Chest and Backpack menus: where the Normal / Custom view toggle applies. */
   private static boolean storageMenu(AbstractContainerScreen<?> s) {
      String t = title(s);
      return t.equals("Storage") || pageKey(t) != null;
   }

   /** Normal view: a "Custom view" button above the vanilla menu turns the overlay back on. */
   private void drawCustomView(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, int mx, int my) {
      this.customBtn[2] = 0;
      if (!this.isEnabled() || !c().normalView || !storageMenu(s)) {
         return;
      }
      Font font = Minecraft.getInstance().font;
      String label = "Custom view";
      int w = Fonts.width(font, label) + 16;
      int x = ContainerHooks.left(s) + s.imageWidth - w;
      int y = ContainerHooks.top(s) - 20;
      Draw.roundFill(g, x, y, w, 17, Math.min(Theme.radius(), 7), Theme.bg());
      Ui.button(g, font, x, y, w, 17, label, null, Ui.in(mx, my, x, y, w, 17), false);
      this.customBtn[0] = x;
      this.customBtn[1] = y;
      this.customBtn[2] = w;
      this.customBtn[3] = 17;
   }

   private boolean clickCustomView(AbstractContainerScreen<?> s, net.minecraft.client.input.MouseButtonEvent e) {
      int[] b = this.customBtn;
      if (!this.isEnabled() || !c().normalView || b[2] == 0 || !storageMenu(s)) {
         return false;
      }
      if (e.x() >= b[0] && e.x() < b[0] + b[2] && e.y() >= b[1] && e.y() < b[1] + b[3]) {
         c().normalView = false;
         c().save();
         return true;
      }
      return false;
   }

   private void capture(AbstractContainerScreen<?> s) {
      String key = pageKey(title(s));
      if (key == null) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      List<ItemStack> items = new ArrayList<>();
      boolean any = false;
      for (Slot slot : s.getMenu().slots) {
         if (slot.container == mc.player.getInventory()) {
            continue;
         }
         ItemStack st = slot.getItem().copy();
         items.add(st);
         any |= !st.isEmpty();
      }
      if (!any) {
         return; // contents not arrived yet
      }
      // The top row of every page is navigation (close, back, page arrows): never show it.
      if (items.size() > 9) {
         items = new ArrayList<>(items.subList(9, items.size()));
      }
      items.replaceAll(st -> filler(st) ? ItemStack.EMPTY : st);
      this.load();
      List<ItemStack> old = this.pages.get(key);
      if (old == null || !same(old, items)) {
         this.pages.put(key, items);
         this.encoded.remove(key);
         this.dirty = true;
      }
   }

   private static boolean same(List<ItemStack> a, List<ItemStack> b) {
      if (a.size() != b.size()) {
         return false;
      }
      for (int i = 0; i < a.size(); i++) {
         if (!ItemStack.matches(a.get(i), b.get(i))) {
            return false;
         }
      }
      return true;
   }

   private static boolean filler(ItemStack st) {
      if (st.isEmpty()) {
         return true;
      }
      String name = Skyblock.strip(st.getHoverName().getString()).trim();
      if (name.isEmpty() && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath().endsWith("glass_pane")) {
         return true;
      }
      return st.is(Items.ARROW) && (name.equals("Go Back") || name.equals("Next Page") || name.equals("Previous Page"))
         || st.is(Items.BARRIER) && name.equals("Close");
   }

   // ---------- live page (keep open) ----------

   /** Slots of the open page (navigation row dropped) and the player's inventory, with where they are drawn. */
   private record LiveSlot(int menuIndex, Slot slot, int x, int y) {
      boolean in(double mx, double my) {
         return mx >= this.x && mx < this.x + SLOT && my >= this.y && my < this.y + SLOT;
      }
   }

   private final List<LiveSlot> liveSlots = new ArrayList<>();
   private int liveInvCount;
   private String liveKey;

   /** Menu indices of the open page's storage slots, top navigation row dropped. */
   private static List<Integer> pageSlots(AbstractContainerScreen<?> s) {
      Minecraft mc = Minecraft.getInstance();
      List<Integer> out = new ArrayList<>();
      List<Slot> slots = s.getMenu().slots;
      for (int i = 0; i < slots.size(); i++) {
         if (slots.get(i).container != mc.player.getInventory()) {
            out.add(i);
         }
      }
      return out.size() > 9 ? new ArrayList<>(out.subList(9, out.size())) : out;
   }

   private static List<Integer> inventorySlots(AbstractContainerScreen<?> s) {
      Minecraft mc = Minecraft.getInstance();
      List<Integer> out = new ArrayList<>();
      List<Slot> slots = s.getMenu().slots;
      for (int i = 0; i < slots.size(); i++) {
         if (slots.get(i).container == mc.player.getInventory()) {
            out.add(i);
         }
      }
      return out;
   }

   private LiveSlot liveAt(double mx, double my) {
      for (int i = 0; i < this.liveSlots.size(); i++) {
         LiveSlot ls = this.liveSlots.get(i);
         boolean inView = i < this.liveInvCount || my >= this.viewTop && my <= this.viewBottom;
         if (inView && ls.in(mx, my)) {
            return ls;
         }
      }
      return null;
   }

   private static void input(AbstractContainerScreen<?> s, int menuIndex, int button, ContainerInput type) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.gameMode != null && mc.player != null) {
         mc.gameMode.handleContainerInput(s.getMenu().containerId, menuIndex, button, type, mc.player);
      }
   }

   // ---------- input ----------

   private boolean click(AbstractContainerScreen<?> s, net.minecraft.client.input.MouseButtonEvent e) {
      if (!this.takesOver(s)) {
         return false;
      }
      if (this.editing != null) {
         this.commitEdit();
      }
      this.search.focus(false);
      if (over(this.searchBtn, e.x(), e.y())) {
         if (Keys.button(e) == 1) {
            this.search.value = "";
         }
         this.search.focus(true);
         return true;
      }
      if (over(this.settingsBtn, e.x(), e.y())) {
         Minecraft.getInstance().gui.setScreen(this.createSettingsScreen(s));
         return true;
      }
      if (over(this.vanillaBtn, e.x(), e.y())) {
         // Stays on the vanilla menus (every page) until "Custom view" is pressed there.
         c().normalView = true;
         c().save();
         return true;
      }
      LiveSlot ls = this.liveAt(e.x(), e.y());
      if (ls != null) {
         if (Keys.button(e) == 0 || Keys.button(e) == 1) {
            input(s, ls.menuIndex, Keys.button(e), ContainerHooks.shift(e) ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP);
         }
         return true;
      }
      Tile t = this.tileAt(e.x(), e.y());
      if (t != null) {
         if (t.pencil(e.x(), e.y())) {
            this.editing = t.key;
            this.editBox.value = label(t.key);
            this.editBox.focus(true);
         } else if (!t.key.equals(this.liveKey)) {
            int n = Integer.parseInt(t.key.substring(1));
            Chat.command(t.key.charAt(0) == 'E' ? "enderchest " + n : "backpack " + n);
         }
      }
      return true;
   }

   private static boolean over(int[] b, double mx, double my) {
      return b[2] > 0 && Ui.in(mx, my, b[0], b[1], b[2], b[3]);
   }

   private boolean type(Screen s, net.minecraft.client.input.CharacterEvent e) {
      if (!this.takesOver(s)) {
         return false;
      }
      if (this.editing != null) {
         this.editBox.type(e);
         return true;
      }
      if (this.search.focused()) {
         this.search.type(e);
         this.scroll = 0.0;
         return true;
      }
      return false;
   }

   private boolean key(AbstractContainerScreen<?> s, net.minecraft.client.input.KeyEvent e) {
      if (!this.takesOver(s)) {
         return false;
      }
      int k = e.key();
      if (this.editing != null) {
         if (k == GLFW.GLFW_KEY_ENTER || k == GLFW.GLFW_KEY_KP_ENTER) {
            this.commitEdit();
         } else if (k == GLFW.GLFW_KEY_ESCAPE) {
            this.stopEdit();
         } else {
            this.editBox.erase(e);
         }
         return true; // typing never reaches the menu (no closing on E, no hotbar swaps)
      }
      if (k == GLFW.GLFW_KEY_F && (e.modifiers() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0) {
         this.search.focus(true);
         return true;
      }
      if (this.search.focused()) {
         if (k == GLFW.GLFW_KEY_ESCAPE || k == GLFW.GLFW_KEY_ENTER || k == GLFW.GLFW_KEY_KP_ENTER) {
            this.search.focus(false);
         } else if (this.search.erase(e)) {
            this.scroll = 0.0;
         }
         return true;
      }
      // Vanilla would act on its own (hidden) hovered slot: handle hotbar swap / drop on the overlay's slot instead.
      boolean hotbar = k >= GLFW.GLFW_KEY_1 && k <= GLFW.GLFW_KEY_9;
      if (hotbar || k == GLFW.GLFW_KEY_Q) {
         Minecraft mc = Minecraft.getInstance();
         double scale = mc.getWindow().getGuiScale();
         LiveSlot ls = this.liveAt(mc.mouseHandler.xpos() / scale, mc.mouseHandler.ypos() / scale);
         if (ls != null) {
            if (hotbar) {
               input(s, ls.menuIndex, k - GLFW.GLFW_KEY_1, ContainerInput.SWAP);
            } else {
               input(s, ls.menuIndex, (e.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0 ? 1 : 0, ContainerInput.THROW);
            }
         }
         return true;
      }
      return false;
   }

   /** A page's name or a search is being typed. */
   public boolean renaming() {
      return this.editing != null || this.search.focused();
   }

   private void stopEdit() {
      this.editing = null;
      this.editBox.focus(false);
   }

   private boolean searching() {
      return !this.search.value.isBlank();
   }

   private boolean matches(ItemStack st) {
      if (st.isEmpty()) {
         return false;
      }
      if (!this.search.value.equals(this.matchesFor) || this.matches.size() > 6000) {
         this.matchesFor = this.search.value;
         this.matches.clear();
      }
      return this.matches.computeIfAbsent(st, x -> {
         String name = PlainText.of(x.getHoverName()).toLowerCase(Locale.ROOT);
         String lore = null;
         for (String w : this.matchesFor.toLowerCase(Locale.ROOT).trim().split(" +")) {
            if (name.contains(w)) {
               continue;
            }
            if (lore == null) {
               lore = Skyblock.strip(String.join(" ", ItemData.lore(x))).toLowerCase(Locale.ROOT);
            }
            if (!lore.contains(w)) {
               return false;
            }
         }
         return true;
      });
   }

   private void commitEdit() {
      String key = this.editing;
      this.stopEdit();
      if (key == null) {
         return;
      }
      String name = this.editBox.value.trim();
      if (name.isEmpty() || name.equals(defaultLabel(key))) {
         c().names.remove(key);
      } else {
         c().names.put(key, name);
      }
      c().save();
   }

   // ---------- drawing ----------

   private static String defaultLabel(String key) {
      int n = Integer.parseInt(key.substring(1));
      return key.charAt(0) == 'E' ? "Ender Chest " + n : "Backpack " + n;
   }

   private static String label(String key) {
      String custom = c().names.get(key);
      return custom != null && !custom.isBlank() ? custom : defaultLabel(key);
   }

   private static int pageHeight(int itemCount) {
      return HEADER + Math.max(1, (itemCount + 8) / 9) * SLOT;
   }

   private record Tile(String key, int x, int y, int w, int h) {
      boolean in(double mx, double my) {
         return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
      }

      boolean pencil(double mx, double my) {
         return mx >= this.x + this.w - 13 && mx < this.x + this.w + 3 && my >= this.y - 2 && my < this.y + HEADER;
      }
   }

   private final List<Tile> tiles = new ArrayList<>();
   private int viewTop;
   private int viewBottom;

   private double clampScroll(double v) {
      int max = Math.max(0, this.contentH - (this.viewBottom - this.viewTop));
      return Math.max(0, Math.min(max, v));
   }

   private Tile tileAt(double mx, double my) {
      if (my < this.viewTop || my > this.viewBottom) {
         return null;
      }
      for (Tile t : this.tiles) {
         if (t.in(mx, my)) {
            return t;
         }
      }
      return null;
   }

   private void slotBox(GuiGraphicsExtractor g, Font font, ItemStack st, int sx, int sy, int bg, boolean over) {
      Draw.roundFill(g, sx + 1, sy + 1, SLOT - 2, SLOT - 2, 3, over ? Theme.raised() : bg);
      if (!st.isEmpty()) {
         g.item(st, sx + 1, sy + 1);
         g.itemDecorations(font, st, sx + 1, sy + 1);
         if (com.fluffyaddons.features.itemfinder.ItemFinder.marked(st)) {
            com.fluffyaddons.features.itemfinder.ItemFinder.box(g, sx + 1, sy + 1);
         }
         if (this.searching()) {
            if (this.matches(st)) {
               Draw.roundOutline(g, sx, sy, SLOT, SLOT, 3, Theme.accentLight() | 0xFF000000);
            } else {
               g.fill(sx + 1, sy + 1, sx + SLOT - 1, sy + SLOT - 1, 0xB0100D19);
            }
         }
      }
   }

   private int leftEdge;
   private int rightEdge;

   /** Where the storage panel starts and ends, for what is drawn beside it. */
   public int leftEdge() {
      return this.leftEdge;
   }

   public int rightEdge() {
      return this.rightEdge;
   }

   /** Space between the panel, Storage Value's list and the screen edges. */
   private static final int SIDE_GAP = 4;

   private static int panelWidth(int cols, int gap) {
      return cols * (9 * SLOT + EDGE * 2) + (cols - 1) * gap + PAD * 2;
   }

   /** Draws the whole storage GUI: every page, {@code cols} per row (3 when they fit). On an open page (keep open), that page is live and the inventory shows below. */
   public void renderFull(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, int mx, int my) {
      this.load();
      Minecraft mc = Minecraft.getInstance();
      Font font = mc.font;
      int slotBg = Theme.sunken();
      this.liveKey = pageKey(title(s));
      boolean live = this.liveKey != null;
      this.liveSlots.clear();
      this.liveInvCount = 0;
      List<Integer> pageIdx = live ? pageSlots(s) : List.of();
      int sw = s.width;
      int sh = s.height;
      Theme.dim(g, sw, sh);
      int tileW = 9 * SLOT;
      int step = tileW + EDGE * 2 + PAGE_GAP;
      int gap = PAGE_GAP;
      int cols = Math.max(1, Math.min(c().columns, (sw - 12 - PAD * 2 + gap) / step));
      // With a page open, Storage Value's list for it goes beside the panel; without enough room there, the panel gives up columns.
      int side = live ? StorageValue.INSTANCE.sideWidth() : 0;
      while (side > 0 && cols > 1 && panelWidth(cols, gap) + side + SIDE_GAP * 3 > sw) {
         cols--;
      }
      int panelW = panelWidth(cols, gap);
      if (panelW + side + SIDE_GAP * 3 > sw) {
         side = 0;
      }
      int px = (sw - panelW) / 2;
      int valueX = 0;
      if (side > 0) {
         // Centred while the list fits next to it, else moved just enough.
         boolean onLeft = StorageValue.INSTANCE.leftSide();
         int room = side + SIDE_GAP * 2;
         px = onLeft ? Math.max(px, room) : Math.min(px, sw - room - panelW);
         valueX = onLeft ? px - SIDE_GAP - side : px + panelW + SIDE_GAP;
      }
      int py = 6;
      int ph = sh - 12;
      Theme.panel(g, px, py, panelW, ph);
      this.leftEdge = side > 0 ? Math.min(px, valueX) : px;
      this.rightEdge = side > 0 ? Math.max(px + panelW, valueX + side) : px + panelW;
      this.head(g, font, px, py, panelW, mx, my);
      int invH = live ? 4 * SLOT + 4 + 16 : 0;
      this.viewTop = py + Ui.HEAD;
      this.viewBottom = py + ph - (live ? invH + 6 : PAD);
      this.tiles.clear();
      ItemStack hovered = ItemStack.EMPTY;
      LiveSlot hoveredLive = null;
      int invCount = 0;
      if (live) {
         // Inventory, fixed under the pages.
         List<Integer> inv = inventorySlots(s);
         int ix = px + (panelW - 9 * SLOT) / 2;
         int iy = this.viewBottom + 14;
         Draw.roundFill(g, px, iy - 8, panelW, invH, Theme.radius(), Theme.sunken());
         for (int i = 0; i < inv.size() && i < 36; i++) {
            int sx = ix + i % 9 * SLOT;
            int sy = iy + i / 9 * SLOT + (i >= 27 ? 4 : 0);
            this.liveSlots.add(new LiveSlot(inv.get(i), s.getMenu().slots.get(inv.get(i)), sx, sy));
         }
         invCount = this.liveSlots.size();
         this.liveInvCount = invCount;
      }
      // Pages: saved ones, plus the open one if it hasn't been saved yet.
      List<String> keys = new ArrayList<>(this.pages.keySet());
      if (live && !keys.contains(this.liveKey)) {
         keys.add(this.liveKey);
         keys.sort(StorageOverlay::compareKeys);
      }
      boolean searching = this.searching();
      if (searching) {
         keys.removeIf(k -> !k.equals(this.liveKey) && this.pages.get(k).stream().noneMatch(this::matches));
      }
      if (keys.isEmpty()) {
         String a = searching ? "Nothing in your storage has that name" : "Open each Ender Chest page and backpack once";
         String b2 = searching ? "" : "from this menu, and they show up here.";
         Fonts.text(g, font, a, px + (panelW - Fonts.width(font, a)) / 2, this.viewTop + 30, FluffyScreen.TEXT_DIM, false);
         Fonts.text(g, font, b2, px + (panelW - Fonts.width(font, b2)) / 2, this.viewTop + 42, FluffyScreen.TEXT_DIM, false);
      }
      // Lay out rows of `cols` pages; a row is as tall as its tallest page.
      int left = px + PAD + EDGE;
      int y = EDGE;
      for (int i = 0; i < keys.size(); i += cols) {
         int rowH = 0;
         for (int j = i; j < Math.min(keys.size(), i + cols); j++) {
            String key = keys.get(j);
            int count = key.equals(this.liveKey) ? pageIdx.size() : this.pages.get(key).size();
            int h = pageHeight(count);
            this.tiles.add(new Tile(key, left + (j - i) * step, y, tileW, h));
            rowH = Math.max(rowH, h);
         }
         y += rowH + PAGE_GAP + EDGE * 2;
      }
      this.contentH = keys.isEmpty() ? 0 : y - PAGE_GAP - EDGE;
      this.scroll = this.clampScroll(this.scroll);
      int off = this.viewTop - (int)this.scroll;
      List<Tile> placed = new ArrayList<>();
      for (Tile t : this.tiles) {
         placed.add(new Tile(t.key, t.x, t.y + off, t.w, t.h));
      }
      this.tiles.clear();
      this.tiles.addAll(placed);
      g.enableScissor(px + 1, this.viewTop, px + panelW - 1, this.viewBottom);
      String hoveredPage = null;
      boolean inView = my >= this.viewTop && my <= this.viewBottom;
      for (Tile t : this.tiles) {
         boolean isLive = t.key.equals(this.liveKey);
         if (isLive) {
            for (int i = 0; i < pageIdx.size(); i++) {
               int idx = pageIdx.get(i);
               this.liveSlots.add(new LiveSlot(idx, s.getMenu().slots.get(idx), t.x + i % 9 * SLOT, t.y + HEADER + i / 9 * SLOT));
            }
         }
         if (t.y + t.h < this.viewTop || t.y > this.viewBottom) {
            continue;
         }
         boolean over = inView && t.in(mx, my);
         Draw.roundFill(g, t.x - EDGE, t.y - EDGE, t.w + EDGE * 2, t.h + EDGE * 2, Theme.radius(), isLive || over ? Theme.cardHover() : Theme.card());
         if (isLive) {
            Draw.roundOutline(g, t.x - EDGE, t.y - EDGE, t.w + EDGE * 2, t.h + EDGE * 2, Theme.radius(), Theme.accent());
         }
         boolean pencilOver = over && t.pencil(mx, my);
         if (over && !isLive && !pencilOver) {
            hoveredPage = t.key;
         }
         // Header: name (or the rename field) and the pencil.
         if (t.key.equals(this.editing)) {
            this.editBox.draw(g, font, t.x - 2, t.y - 3, t.w - 12, HEADER, "Name", false);
         } else {
            int ow = isLive ? Fonts.width(font, "Open") + 8 : 0;
            Fonts.text(g, font, FluffyScreen.fit(font, label(t.key), t.w - 18 - ow), t.x + 1, t.y + 1, FluffyScreen.TEXT, false);
            if (isLive) {
               Fonts.text(g, font, "Open", t.x + t.w - 10 - ow, t.y + 1, FluffyScreen.ACCENT, false);
            }
         }
         if (over || t.key.equals(this.editing)) {
            (t.key.equals(this.editing) ? PixelIcons.CHECK : PixelIcons.EDIT).draw(g, t.x + t.w - 10, t.y + 1, pencilOver ? FluffyScreen.TEXT : FluffyScreen.TEXT_DIM);
         }
         if (isLive) {
            continue; // slots drawn with the live ones below
         }
         List<ItemStack> items = this.pages.get(t.key);
         for (int i = 0; i < items.size(); i++) {
            int sx = t.x + i % 9 * SLOT;
            int sy = t.y + HEADER + i / 9 * SLOT;
            ItemStack st = items.get(i);
            boolean on = !st.isEmpty() && over && mx >= sx && mx < sx + SLOT && my >= sy && my < sy + SLOT;
            this.slotBox(g, font, st, sx, sy, slotBg, on);
            if (on) {
               hovered = st;
            }
         }
      }
      // Live page slots (inside the scroll view).
      for (int i = invCount; i < this.liveSlots.size(); i++) {
         LiveSlot ls = this.liveSlots.get(i);
         if (ls.y + SLOT < this.viewTop || ls.y > this.viewBottom) {
            continue;
         }
         boolean on = inView && ls.in(mx, my);
         this.slotBox(g, font, ls.slot.getItem(), ls.x, ls.y, slotBg, on);
         if (on) {
            hoveredLive = ls;
         }
      }
      g.disableScissor();
      Ui.scrollbar(g, px + panelW - 7, this.viewTop, this.viewBottom - this.viewTop, this.contentH, this.scroll);
      // Inventory slots.
      for (int i = 0; i < invCount; i++) {
         LiveSlot ls = this.liveSlots.get(i);
         boolean on = ls.in(mx, my);
         this.slotBox(g, font, ls.slot.getItem(), ls.x, ls.y, Theme.card(), on);
         if (on) {
            hoveredLive = ls;
         }
      }
      if (side > 0) {
         StorageValue.INSTANCE.drawSide(s, () -> pageIdx.stream().map(i -> s.getMenu().slots.get(i).getItem()).toList(), g, valueX, py, ph, mx, my);
      }
      ItemStack carried = live ? s.getMenu().getCarried() : ItemStack.EMPTY;
      if (!carried.isEmpty()) {
         g.nextStratum();
         g.item(carried, mx - 8, my - 8);
         g.itemDecorations(font, carried, mx - 8, my - 8);
      } else if (hoveredLive != null && !hoveredLive.slot.getItem().isEmpty()) {
         g.setTooltipForNextFrame(font, hoveredLive.slot.getItem(), mx, my);
      } else if (!hovered.isEmpty()) {
         g.setTooltipForNextFrame(font, hovered, mx, my);
      } else if (hoveredPage != null) {
         g.setTooltipForNextFrame(font, net.minecraft.network.chat.Component.literal("Click to open " + label(hoveredPage)), mx, my);
      }
   }

   private final int[] searchBtn = new int[4];
   private final int[] settingsBtn = new int[4];

   private static void place(int[] b, int x, int y, int w, int h) {
      b[0] = x;
      b[1] = y;
      b[2] = w;
      b[3] = h;
   }

   /** The title bar: how much is stored, the search, the settings and the way back to the normal menus. */
   private void head(GuiGraphicsExtractor g, Font font, int px, int py, int w, int mx, int my) {
      int ender = 0;
      for (String k : this.pages.keySet()) {
         ender += k.charAt(0) == 'E' ? 1 : 0;
      }
      int packs = this.pages.size() - ender;
      String sub = w < 400 || this.pages.isEmpty() ? "" : ender + (ender == 1 ? " page, " : " pages, ") + packs + (packs == 1 ? " backpack" : " backpacks");
      int x = Ui.head(g, font, px, py, "Storage", sub, false, mx, my) + 10;
      int y = py + 9;
      int right = px + w - PAD;
      String normal = w < 260 ? "Normal" : "Normal view";
      int bw = Fonts.width(font, normal) + 16;
      place(this.vanillaBtn, right - bw, y, bw, 19);
      Ui.button(g, font, right - bw, y, bw, 19, normal, null, over(this.vanillaBtn, mx, my), false);
      right -= bw + 4;
      place(this.settingsBtn, right - 19, y, 19, 19);
      Ui.iconButton(g, right - 19, y, 19, PixelIcons.GEAR, over(this.settingsBtn, mx, my), true);
      right -= 25;
      int sw = Math.min(130, right - x);
      place(this.searchBtn, right - sw, y, sw < 34 ? 0 : sw, 19);
      if (sw >= 34) {
         this.search.draw(g, font, right - sw, y, sw, 19, "Search", true);
      }
   }

   // ---------- saving ----------

   private static Path file() {
      return FeatureConfig.dir().resolve("storage_cache.json");
   }

   private static RegistryOps<JsonElement> ops() {
      Minecraft mc = Minecraft.getInstance();
      HolderLookup.Provider reg = mc.level != null ? mc.level.registryAccess() : null;
      return reg == null ? null : RegistryOps.create(JsonOps.INSTANCE, reg);
   }

   private void load() {
      if (this.loaded) {
         return;
      }
      RegistryOps<JsonElement> ops = ops();
      if (ops == null) {
         return;
      }
      this.loaded = true;
      try {
         Path f = file();
         if (!Files.exists(f)) {
            return;
         }
         JsonObject root = GSON.fromJson(Files.readString(f), JsonObject.class);
         boolean old = !root.has("_v");
         for (Map.Entry<String, JsonElement> e : root.entrySet()) {
            if (!e.getValue().isJsonArray()) {
               continue;
            }
            List<ItemStack> items = new ArrayList<>();
            for (JsonElement el : e.getValue().getAsJsonArray()) {
               items.add(ItemStack.OPTIONAL_CODEC.parse(ops, el).result().orElse(ItemStack.EMPTY));
            }
            // Older caches kept the navigation row when it held page arrows / heads.
            if (old && items.size() > 9 && items.subList(0, 9).stream().anyMatch(st -> st.is(Items.BARRIER) || st.is(Items.ARROW) || st.is(Items.PLAYER_HEAD))) {
               items = new ArrayList<>(items.subList(9, items.size()));
            }
            this.pages.putIfAbsent(e.getKey(), items);
         }
      } catch (Exception ignored) {
      }
   }

   private void flush() {
      if (this.dirty && ops() != null) {
         this.dirty = false;
         this.save();
      }
   }

   private void save() {
      RegistryOps<JsonElement> ops = ops();
      if (ops == null) {
         return;
      }
      JsonObject root = new JsonObject();
      root.addProperty("_v", 2);
      for (Map.Entry<String, List<ItemStack>> e : this.pages.entrySet()) {
         JsonArray done = this.encoded.get(e.getKey());
         if (done != null) {
            root.add(e.getKey(), done);
            continue;
         }
         JsonArray arr = new JsonArray();
         for (ItemStack st : e.getValue()) {
            arr.add(ItemStack.OPTIONAL_CODEC.encodeStart(ops, st).result().orElse(new JsonObject()));
         }
         root.add(e.getKey(), arr);
         this.encoded.put(e.getKey(), arr);
      }
      // The text of a full storage runs into megabytes, so it is put together and written off the game thread, in order.
      this.writing = this.writing.thenRunAsync(() -> {
         try {
            Files.createDirectories(FeatureConfig.dir());
            Path tmp = file().resolveSibling("storage_cache.json.tmp");
            Files.writeString(tmp, GSON.toJson(root));
            Files.move(tmp, file(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
         } catch (Exception ignored) {
         }
      });
   }

   void clear() {
      this.pages.clear();
      this.encoded.clear();
      this.dirty = false;
      this.writing.join();
      this.loaded = true;
      try {
         Files.deleteIfExists(file());
      } catch (Exception ignored) {
      }
   }

   public static final class Config {
      private static Config instance;
      /** Pages per row (fewer when the screen is too narrow). */
      public int columns = 3;
      /** Opening a page keeps the whole overlay up, with that page's items usable. */
      public boolean keepOpen = true;
      /** "Normal view" pressed: storage menus stay vanilla until "Custom view" is pressed. */
      public boolean normalView = false;
      /** Custom page names, by key ("E01", "B03"). */
      public Map<String, String> names = new java.util.HashMap<>();

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("storageoverlay", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("storageoverlay", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Storage Overlay", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Keep overlay open on pages", () -> c.keepOpen, v -> c.keepOpen = v));
         this.rows.add(new Slider("Pages per row", 1.0, 5.0, 1.0, () -> c.columns, v -> c.columns = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         this.rows.add(new Link("Reset page names", () -> "Reset", () -> {
            c.names.clear();
            c.save();
            return null;
         }));
         this.rows.add(new Link("Forget saved pages", () -> "Clear", () -> {
            INSTANCE.clear();
            return null;
         }));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
