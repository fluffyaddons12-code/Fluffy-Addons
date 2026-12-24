package com.fluffyaddons.features.dungeons;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.Ui;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.Keys;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

/**
 * Leap Menu: replaces the Spirit Leap / Infinileap menu with a themed menu of teammate cards (head, name, class, dead),
 * with sorting, number-key leaps, a party leap message and hiding players after a leap.
 * Based on NoammAddons' LeapMenu (https://github.com/Noamm9/NoammAddons, CC0).
 */
public final class LeapMenu extends Feature {
   public static final LeapMenu INSTANCE = new LeapMenu();
   static final String[] LAYOUTS = {"Grid (2x2)", "List", "Dungeon map"};
   static final String[] SORTS = {"Class, then name", "Name", "Custom order", "Menu order"};
   static final String[] CLASS_ORDER = {"Archer", "Berserk", "Healer", "Mage", "Tank"};
   private static final Pattern NAME = Pattern.compile("^(?:\\[.+?] )?(\\w{1,16})");

   record Entry(int slot, String name, String clazz, boolean dead, ItemStack head) {
   }

   private final List<Entry> entries = new ArrayList<>();
   /** Card rects: x, y, w, h per entry. */
   private final List<int[]> cards = new ArrayList<>();
   /** Map layout: where the map is drawn (x, y, scale) for head clicks. */
   private float mapX;
   private float mapY;
   private float mapScale;
   private boolean mapShown;
   private long hideUntil;

   private LeapMenu() {
      super("leapmenu", "Leap Menu", "A cleaner Spirit Leap menu with sorting, leap keys and a party leap message", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "➹";
   }

   @Override
   public int iconColor() {
      return 0xFFB197FC;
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
      ContainerHooks.CLICKS.add(this::click);
      ContainerHooks.KEYS.add(this::key);
      com.fluffyaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (overlay || !this.isEnabled()) {
            return;
         }
         String s = PlainText.trimmed(message);
         if (!s.startsWith("You have teleported to ") || !s.endsWith("!")) {
            return;
         }
         String name = s.substring("You have teleported to ".length(), s.length() - 1);
         Config c = c();
         if (c.announce && !c.message.isBlank()) {
            Chat.command("pc " + c.message.replace("{name}", name));
         }
         if (c.hidePlayers) {
            this.hideUntil = System.currentTimeMillis() + Math.round(c.hideSeconds * 1000.0);
         }
      });
   }

   /** Players to hide right after a leap: teammates standing on you. Called from the render mixin. */
   public static boolean hidePlayer(Entity e) {
      if (INSTANCE.hideUntil == 0L || System.currentTimeMillis() > INSTANCE.hideUntil || !(e instanceof Player)) {
         return false;
      }
      Minecraft mc = Minecraft.getInstance();
      return e != mc.player && mc.player != null && e.distanceToSqr(mc.player) < 9.0 && Dungeon.teammate(e.getName().getString()) != null;
   }

   public boolean takesOver(Screen screen) {
      if (!this.isEnabled() || !c().customMenu || !(screen instanceof AbstractContainerScreen<?> s)) {
         return false;
      }
      String t = Skyblock.strip(s.getTitle().getString()).toLowerCase(Locale.ROOT);
      return (t.contains("spirit leap") || t.contains("teleport to player")) && Dungeon.inDungeon();
   }

   // ---------------------------------------------------------------- entries

   private void collect(AbstractContainerScreen<?> s) {
      this.entries.clear();
      var slots = s.getMenu().slots;
      int top = Math.max(0, slots.size() - 36);
      for (int i = 0; i < top; i++) {
         ItemStack st = slots.get(i).getItem();
         if (st.isEmpty() || !st.is(Items.PLAYER_HEAD)) {
            continue;
         }
         Matcher m = NAME.matcher(Skyblock.strip(st.getHoverName().getString()).trim());
         if (!m.find()) {
            continue;
         }
         String name = m.group(1);
         Dungeon.Teammate t = Dungeon.teammate(name);
         this.entries.add(new Entry(i, name, t == null ? "" : t.clazz(), t != null && t.dead(), st));
      }
      Config c = c();
      Comparator<Entry> byName = Comparator.comparing(e -> e.name().toLowerCase(Locale.ROOT));
      switch (c.sort) {
         case 0 -> this.entries.sort(Comparator.<Entry>comparingInt(e -> classIndex(e.clazz())).thenComparing(byName));
         case 1 -> this.entries.sort(byName);
         case 2 -> this.entries.sort(Comparator.<Entry>comparingInt(e -> customIndex(c.customOrder, e)).thenComparing(byName));
         default -> {
         }
      }
   }

   /** Slot that holds this player's head right now (the server can reorder or refresh the menu after we cached it). */
   private int currentSlot(AbstractContainerScreen<?> s, String name) {
      var slots = s.getMenu().slots;
      int top = Math.max(0, slots.size() - 36);
      for (int i = 0; i < top; i++) {
         ItemStack st = slots.get(i).getItem();
         if (st.isEmpty() || !st.is(Items.PLAYER_HEAD)) {
            continue;
         }
         Matcher m = NAME.matcher(Skyblock.strip(st.getHoverName().getString()).trim());
         if (m.find() && m.group(1).equalsIgnoreCase(name)) {
            return i;
         }
      }
      return -1;
   }

   private static int classIndex(String clazz) {
      for (int i = 0; i < CLASS_ORDER.length; i++) {
         if (CLASS_ORDER[i].equalsIgnoreCase(clazz)) {
            return i;
         }
      }
      return CLASS_ORDER.length;
   }

   /** Position in the custom order list (names or classes, comma separated). */
   static int customIndex(String order, Entry e) {
      String[] parts = order.toLowerCase(Locale.ROOT).split("[,\\s]+");
      for (int i = 0; i < parts.length; i++) {
         String p = parts[i];
         if (!p.isEmpty() && (p.equals(e.name().toLowerCase(Locale.ROOT)) || p.equals(e.clazz().toLowerCase(Locale.ROOT)))) {
            return i;
         }
      }
      return Integer.MAX_VALUE;
   }

   // ---------------------------------------------------------------- drawing

   public void renderFull(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, int mx, int my) {
      this.collect(s);
      Config c = c();
      Minecraft mc = Minecraft.getInstance();
      Font font = mc.font;
      int sw = s.width;
      int sh = s.height;
      Theme.dim(g, sw, sh);
      this.mapShown = c.layout == 2 && DungeonMap.ready() && !com.fluffyaddons.core.util.Dungeon.inBoss();
      if (this.mapShown) {
         this.renderMap(g, font, sw, sh, mx, my);
         return;
      }
      float scale = c.scale;
      int cardW = Math.round(150 * scale);
      int cardH = Math.round(44 * scale);
      int gap = Math.round(8 * scale);
      int n = Math.max(1, this.entries.size());
      boolean grid = c.layout == 0 || c.layout == 2; // map layout falls back to the grid in boss fights
      int cols = grid ? Math.min(2, n) : 1;
      int rows = grid ? (n + 1) / 2 : n;
      int gridW = cols * cardW + (cols - 1) * gap;
      int gridH = rows * cardH + (rows - 1) * gap;
      int pad = 10;
      int headerH = 22;
      int pw = Math.max(gridW, 160) + pad * 2;
      int ph = gridH + pad * 2 + headerH;
      int px = (sw - pw) / 2;
      int py = (sh - ph) / 2;
      if (c.panel) {
         Theme.panel(g, px, py, pw, ph);
      }
      String title = "Spirit Leap";
      Fonts.title(g, font, title, px + (pw - Fonts.titleWidth(font, title, 1.0F)) / 2, py + 9, 1.0F, FluffyScreen.TEXT);
      this.cards.clear();
      if (this.entries.isEmpty()) {
         String none = "No teammates to leap to";
         Fonts.text(g, font, none, px + (pw - Fonts.width(font, none)) / 2, py + headerH + pad + 4, FluffyScreen.TEXT_DIM, false);
         return;
      }
      int gx = px + (pw - gridW) / 2;
      int gy = py + headerH + pad - 2;
      int r = Theme.radius();
      for (int i = 0; i < this.entries.size(); i++) {
         Entry e = this.entries.get(i);
         int x = gx + (grid ? i % 2 : 0) * (cardW + gap);
         int y = gy + (grid ? i / 2 : i) * (cardH + gap);
         this.cards.add(new int[]{x, y, cardW, cardH});
         boolean hover = mx >= x && mx < x + cardW && my >= y && my < y + cardH;
         int bg = hover ? Theme.raised() : c.panel ? Theme.card() : Theme.bg();
         if (e.dead() && c.tintDead) {
            bg = Theme.mix(bg, Ui.BAD, hover ? 0.35F : 0.2F);
         }
         Draw.roundFill(g, x, y, cardW, cardH, r, bg);
         if (hover) Draw.roundOutline(g, x, y, cardW, cardH, r, Theme.accent());
         int classCol = c.classColors ? Dungeon.classColor(e.clazz()) : FluffyScreen.TEXT;
         // Head, scaled to the card.
         float hs = (cardH - 12) / 16.0F;
         g.pose().pushMatrix();
         g.pose().translate(x + 6, y + 6);
         g.pose().scale(hs, hs);
         g.item(e.head(), 0, 0);
         g.pose().popMatrix();
         int tx = x + 12 + Math.round(16 * hs);
         int ty = y + cardH / 2 - 9;
         Fonts.text(g, font, e.name(), tx, ty, classCol, false);
         String sub = e.dead() ? "Dead" : e.clazz().isEmpty() ? "Unknown" : e.clazz();
         Fonts.text(g, font, sub, tx, ty + 11, e.dead() ? Ui.BAD : FluffyScreen.TEXT_DIM, false);
         if (c.keybinds && i < 4) {
            String k = keyName(c.keys[i]);
            if (!k.isEmpty()) {
               int kw = Math.max(13, Fonts.width(font, k) + 7);
               Draw.roundFill(g, x + cardW - kw - 5, y + 5, kw, 13, Math.min(r, 4), Theme.sunken());
               Fonts.text(g, font, k, x + cardW - kw - 5 + (kw - Fonts.width(font, k)) / 2, y + 8, FluffyScreen.TEXT_DIM, false);
            }
         }
      }
   }

   /** Map layout: the dungeon map, big, with every teammate's head; click a head to leap to them. */
   private void renderMap(GuiGraphicsExtractor g, Font font, int sw, int sh, int mx, int my) {
      Config c = c();
      float scale = Math.max(1.0F, Math.min(sw, sh - 40) / 128.0F * c.mapScale);
      float size = 128 * scale;
      this.mapX = (sw - size) / 2.0F;
      this.mapY = (sh - size) / 2.0F + 6;
      this.mapScale = scale;
      String title = "Click a head to leap";
      Fonts.text(g, font, title, (sw - Fonts.width(font, title)) / 2, Math.round(this.mapY) - 14, FluffyScreen.TEXT, true);
      g.pose().pushMatrix();
      g.pose().translate(this.mapX, this.mapY);
      g.pose().scale(scale, scale);
      DungeonMap.draw(g, false, true);
      g.pose().popMatrix();
      int hovered = this.mapHover(mx, my);
      for (int i = 0; i < this.entries.size(); i++) {
         float[] p = this.headScreen(this.entries.get(i).name());
         if (p == null) {
            continue;
         }
         int r = Math.max(3, Math.round(DungeonMap.headRadius() * scale));
         int x = Math.round(p[0]);
         int y = Math.round(p[1]);
         Entry e = this.entries.get(i);
         int col = e.dead() ? 0xFFFF5555 : i == hovered ? Theme.accent() : 0x00000000;
         if (col != 0) {
            g.fill(x - r - 1, y - r - 1, x + r + 1, y - r + 1, col);
            g.fill(x - r - 1, y + r - 1, x + r + 1, y + r + 1, col);
            g.fill(x - r - 1, y - r - 1, x - r + 1, y + r + 1, col);
            g.fill(x + r - 1, y - r - 1, x + r + 1, y + r + 1, col);
         }
         if (c.keybinds && i < 4) {
            String k = keyName(c.keys[i]);
            if (!k.isEmpty()) {
               Fonts.text(g, font, k, x + r + 2, y - r, 0xFFFFFFFF, true);
            }
         }
      }
      // Teammates the map can't place (not on it yet): listed under it, still clickable.
      this.cards.clear();
      int ly = Math.round(this.mapY + 128 * scale) + 4;
      int lx = (sw - this.entries.size() * 84) / 2;
      for (int i = 0; i < this.entries.size(); i++) {
         Entry e = this.entries.get(i);
         int x = lx + i * 84;
         this.cards.add(new int[]{x, ly, 80, 14});
         boolean hover = mx >= x && mx < x + 80 && my >= ly && my < ly + 14;
         Draw.roundFill(g, x, ly, 80, 14, 4, hover || i == hovered ? Theme.raised() : Theme.fade(Theme.bg(), 0.9F));
         int col = e.dead() ? 0xFFFF6B6B : c.classColors ? Dungeon.classColor(e.clazz()) : 0xFFFFFFFF;
         Fonts.text(g, font, e.name(), x + 40 - Fonts.width(font, e.name()) / 2, ly + 3, col, false);
      }
   }

   private float[] headScreen(String name) {
      float[] m = DungeonMap.headAt(name);
      return m == null ? null : new float[]{this.mapX + m[0] * this.mapScale, this.mapY + m[1] * this.mapScale};
   }

   /** Entry index of the head under the mouse in the map layout, or -1. */
   private int mapHover(double mx, double my) {
      int best = -1;
      double bestD = Double.MAX_VALUE;
      float r = Math.max(3.0F, DungeonMap.headRadius() * this.mapScale);
      for (int i = 0; i < this.entries.size(); i++) {
         float[] p = this.headScreen(this.entries.get(i).name());
         if (p == null) {
            continue;
         }
         double d = (mx - p[0]) * (mx - p[0]) + (my - p[1]) * (my - p[1]);
         if (d <= r * r * 1.4 && d < bestD) {
            bestD = d;
            best = i;
         }
      }
      return best;
   }

   private static String keyName(int code) {
      if (code < 0) {
         return "";
      }
      try {
         return com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(code).getDisplayName().getString();
      } catch (Throwable t) {
         return "";
      }
   }

   // ---------------------------------------------------------------- input

   private boolean click(AbstractContainerScreen<?> s, net.minecraft.client.input.MouseButtonEvent e) {
      if (!this.takesOver(s)) {
         return false;
      }
      if (c().leftClickOnly && Keys.button(e) != 0) {
         return true;
      }
      if (this.mapShown) {
         int h = this.mapHover(e.x(), e.y());
         if (h >= 0) {
            this.leap(s, h);
            return true;
         }
      }
      for (int i = 0; i < this.cards.size() && i < this.entries.size(); i++) {
         int[] r = this.cards.get(i);
         if (e.x() >= r[0] && e.x() < r[0] + r[2] && e.y() >= r[1] && e.y() < r[1] + r[3]) {
            this.leap(s, i);
            break;
         }
      }
      return true;
   }

   private boolean key(AbstractContainerScreen<?> s, net.minecraft.client.input.KeyEvent e) {
      if (!this.takesOver(s) || !c().keybinds) {
         return false;
      }
      int[] keys = c().keys;
      for (int i = 0; i < keys.length; i++) {
         if (keys[i] >= 0 && keys[i] == e.key()) {
            this.collect(s);
            this.leap(s, i);
            return true;
         }
      }
      return false;
   }

   private void leap(AbstractContainerScreen<?> s, int i) {
      if (i < 0 || i >= this.entries.size()) {
         return;
      }
      Entry e = this.entries.get(i);
      if (e.dead()) {
         Chat.mod("§c" + e.name() + " is dead!");
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc.gameMode == null || mc.player == null) {
         return;
      }
      mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
      int slot = this.currentSlot(s, e.name());
      if (slot < 0) {
         Chat.mod("§c" + e.name() + " is not in the leap menu anymore.");
         this.collect(s);
         return;
      }
      mc.gameMode.handleContainerInput(s.getMenu().containerId, slot, 0, ContainerInput.PICKUP, mc.player);
   }

   public static final class Config {
      private static Config instance;
      public boolean customMenu = true;
      /** The themed (gradient) panel behind the cards; off = cards float over the dimmed game. */
      public boolean panel = false;
      /** Size of the map in the map layout (1 = fill the screen height). */
      public float mapScale = 0.8F;
      public int layout = 0;
      public float scale = 1.0F;
      public int sort = 0;
      public String customOrder = "";
      public boolean classColors = true;
      public boolean tintDead = true;
      public boolean leftClickOnly = false;
      public boolean keybinds = true;
      public int[] keys = {GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_2, GLFW.GLFW_KEY_3, GLFW.GLFW_KEY_4};
      public boolean announce = false;
      public String message = "Leaping to {name}";
      public boolean hidePlayers = false;
      public float hideSeconds = 3.0F;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("leapmenu", Config.class, Config::new);
            if (instance.keys == null || instance.keys.length != 4) {
               instance.keys = new Config().keys;
            }
            if (instance.message == null) {
               instance.message = "";
            }
            if (instance.customOrder == null) {
               instance.customOrder = "";
            }
            if (instance.scale <= 0.0F) {
               instance.scale = 1.0F;
            }
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("leapmenu", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Leap Menu", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Menu"));
         this.rows.add(new Toggle("Custom leap menu", () -> c.customMenu, v -> c.customMenu = v));
         this.rows.add(new Toggle("Background panel", () -> c.panel, v -> c.panel = v));
         this.rows.add(new Dropdown("Layout", LAYOUTS, () -> c.layout, v -> c.layout = v));
         this.rows.add(new Slider("Map size (map layout)", 0.4, 1.0, 0.05, () -> c.mapScale, v -> c.mapScale = (float)v, v -> Math.round(v * 100) + "%"));
         this.rows.add(new Slider("Scale", 0.6, 2.0, 0.1, () -> c.scale, v -> c.scale = (float)v, v -> String.format(Locale.ROOT, "%.1fx", v)));
         this.rows.add(new Dropdown("Sorting", SORTS, () -> c.sort, v -> c.sort = v));
         this.rows.add(new TextInput("Custom order", "mage, archer, Name...", 120, () -> c.customOrder, v -> c.customOrder = v));
         this.rows.add(new Toggle("Class colors on names", () -> c.classColors, v -> c.classColors = v));
         this.rows.add(new Toggle("Tint dead players", () -> c.tintDead, v -> c.tintDead = v));
         this.rows.add(new Toggle("Left click only", () -> c.leftClickOnly, v -> c.leftClickOnly = v));
         this.rows.add(new Header("Leap keys"));
         this.rows.add(new Toggle("Leap with keys", () -> c.keybinds, v -> c.keybinds = v));
         for (int i = 0; i < 4; i++) {
            int idx = i;
            this.rows.add(new KeyCapture("Card " + (i + 1), () -> c.keys[idx], v -> c.keys[idx] = v));
         }
         this.rows.add(new Header("After leaping"));
         this.rows.add(new Toggle("Announce in party chat", () -> c.announce, v -> c.announce = v));
         this.rows.add(new TextInput("Message ({name})", "Leaping to {name}", 100, () -> c.message, v -> c.message = v));
         this.rows.add(new Toggle("Hide teammates on you", () -> c.hidePlayers, v -> c.hidePlayers = v));
         this.rows.add(new Slider("Hide time", 0.5, 5.0, 0.5, () -> c.hideSeconds, v -> c.hideSeconds = (float)v, v -> String.format(Locale.ROOT, "%.1fs", v)));
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
