package com.fluffyaddons.core.ui;

import com.fluffyaddons.core.util.Keys;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.FeatureManager;
import com.fluffyaddons.core.update.Updater;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Main menu (/fluffy). A rounded window in the theme from the Settings tab (accent, background, opacity). The sidebar lists every
 * category with an on/total count; the content shows the selected category's modules as cards. A card is a
 * button: click it to turn the module on or off (switch on the right), click its gear (or right-click) for settings.
 * Search looks across all categories and matches module names, descriptions and setting names. A module found by
 * one of its settings shows that setting on its card; clicking the card opens the settings with it highlighted.
 */
public class FluffyMenuScreen extends FluffyBaseScreen {
   private static final int SIDEBAR_W = 140;
   private static final int HEADER_H = 40;
   private static final int FOOTER_H = 16;
   private static final int CARD_MIN_W = 180;
   private static final int CARD_H = 48;
   private int cardH = CARD_H;
   private static final int GAP = 8;
   private static final int CAT_TOP = 42;
   /** Default and smallest window size; drag an edge or corner to resize (saved in menu.json). */
   private static final int DEFAULT_W = 720;
   private static final int DEFAULT_H = 420;
   private static final int MIN_W = 460;
   private static final int MIN_H = 280;
   private static final int LABEL = FluffyScreen.TEXT_MUTED;
   /** Buttons under the category list: Edit GUI, then Settings + Changelog, then the update line. */
   private static final int BTN_H = 18;
   private static final int BOTTOM_H = 3 * BTN_H + 2 * 4 + 8;
   /** Width of the gear's click area on a card, left of the switch. */
   private static final int GEAR_W = 17;
   private static final int SEARCH_Y = 11;
   private static final int SEARCH_H = 18;

   /** Remembered between openings. */
   private static Category selected;

   private final Screen parent;
   private int wx;
   private int wy;
   private int ww;
   private int wh;
   private int cx;
   private int cy;
   private int cw;
   private int ch;
   private int rowH;
   private EditBox search;
   private String query = "";
   private double scroll;
   private int contentH;
   private long lastFrame = System.nanoTime();
   private float dt;
   private final List<Card> cards = new ArrayList<>();
   /** Setting labels per module, read once per menu opening on the first search. */
   private final Map<Feature, List<String>> settingLabels = new HashMap<>();
   private final float[] catHover = new float[Category.values().length];
   /** Edges being dragged to resize: 1 left, 2 right, 4 top, 8 bottom. */
   private int resizing;
   private double catScroll;
   private boolean catDrag;
   private double catDragY;
   private double catDragStart;
   private double resizeX;
   private double resizeY;
   private int resizeW;
   private int resizeH;

   /** Opens the main menu. */
   public static Screen open(Screen parent) {
      return new FluffyMenuScreen(parent);
   }

   public FluffyMenuScreen(Screen parent) {
      super(Component.literal(FluffyAddons.NAME), parent);
      this.parent = parent;
      if (selected == null) {
         selected = Category.values()[0];
         for (Category c : Category.values()) {
            if (!FeatureManager.in(c).isEmpty()) {
               selected = c;
               break;
            }
         }
      }
   }

   @Override
   protected void init() {
      this.search = new EditBox(this.font, 0, 0, 100, 12, Component.literal("Search"));
      this.search.setHint(Component.literal("Search modules & settings...").withStyle(st -> st.withColor(LABEL & 0xFFFFFF)));
      this.search.setBordered(false);
      this.search.setValue(this.query);
      this.search.setResponder(v -> {
         this.query = v;
         this.scroll = 0.0;
         this.layout();
      });
      this.addRenderableWidget(this.search);
      this.place();
   }

   /** Window size and position: the saved size, centred, clamped to the screen. */
   private void place() {
      Theme.Config t = Theme.get();
      this.ww = Math.max(Math.min(MIN_W, this.width - 16), Math.min(this.width - 16, t.menuW > 0 ? t.menuW : DEFAULT_W));
      this.wh = Math.max(Math.min(MIN_H, this.height - 16), Math.min(this.height - 16, t.menuH > 0 ? t.menuH : DEFAULT_H));
      this.wx = (this.width - this.ww) / 2;
      this.wy = (this.height - this.wh) / 2;
      this.cx = this.wx + SIDEBAR_W + 12;
      this.cy = this.wy + HEADER_H + 10;
      this.cw = this.ww - SIDEBAR_W - 24;
      this.ch = this.wh - HEADER_H - 18 - FOOTER_H;
      // Category rows shrink on small windows so the buttons at the bottom never overlap them.
      // Category rows keep a readable size; if they don't fit, the list scrolls with a scroll bar.
      this.rowH = Math.max(15, Math.min(18, this.catAreaH() / Category.values().length));
      this.clampCatScroll();
      int sw = Math.min(170, this.cw / 2 - 10);
      this.search.setX(this.wx + this.ww - sw - 14);
      this.search.setY(this.wy + SEARCH_Y + 5);
      this.search.setWidth(sw);
      this.layout();
   }

   /** Window edges under the mouse: 1 left, 2 right, 4 top, 8 bottom (corners combine two). */
   private int edgeAt(double mx, double my) {
      int e = 0;
      boolean inY = my >= this.wy - 4 && my <= this.wy + this.wh + 4;
      boolean inX = mx >= this.wx - 4 && mx <= this.wx + this.ww + 4;
      if (inY && Math.abs(mx - this.wx) <= 4) {
         e |= 1;
      }
      if (inY && Math.abs(mx - (this.wx + this.ww)) <= 4) {
         e |= 2;
      }
      if (inX && Math.abs(my - this.wy) <= 3) {
         e |= 4;
      }
      if (inX && Math.abs(my - (this.wy + this.wh)) <= 4) {
         e |= 8;
      }
      return e;
   }

   private boolean searching() {
      return !this.query.isBlank();
   }

   private boolean nameMatches(Feature f) {
      String q = this.query.toLowerCase(Locale.ROOT).trim();
      return f.name.toLowerCase(Locale.ROOT).contains(q) || f.description.toLowerCase(Locale.ROOT).contains(q)
         || f.category.displayName.toLowerCase(Locale.ROOT).contains(q);
   }

   private List<String> settingsOf(Feature f) {
      return this.settingLabels.computeIfAbsent(f, k -> {
         try {
            Screen screen = k.createSettingsScreen(null);
            if (screen instanceof WardrobeScreen w) {
               screen = w.settings();
            }
            return screen instanceof FluffyScreen vs ? vs.rowLabels() : List.of();
         } catch (Throwable t) {
            return List.of();
         }
      });
   }

   /** First setting of this module whose name contains the query, or null. */
   private String settingMatch(Feature f) {
      String q = this.query.toLowerCase(Locale.ROOT).trim();
      if (q.isEmpty()) {
         return null;
      }
      for (String l : this.settingsOf(f)) {
         if (l.toLowerCase(Locale.ROOT).contains(q) || Draw.title(l).toLowerCase(Locale.ROOT).contains(q)) {
            return l;
         }
      }
      return null;
   }

   private List<Feature> shown() {
      if (!this.searching()) {
         return FeatureManager.in(selected);
      }
      // Name matches first, then modules found only through a setting.
      List<Feature> out = new ArrayList<>();
      List<Feature> bySetting = new ArrayList<>();
      for (Category c : Category.values()) {
         if (c == Category.ALL) {
            continue;
         }
         for (Feature f : FeatureManager.in(c)) {
            if (this.nameMatches(f)) {
               out.add(f);
            } else if (this.settingMatch(f) != null) {
               bySetting.add(f);
            }
         }
      }
      out.addAll(bySetting);
      return out;
   }

   /** Positions in content space (0,0 = top-left of the scroll area). Keeps each card's animation state. */
   private void layout() {
      List<Card> old = new ArrayList<>(this.cards);
      this.cards.clear();
      this.cardH = Theme.get().descriptions ? CARD_H : 27;
      int cols = Math.max(1, (this.cw + GAP) / (CARD_MIN_W + GAP));
      int cardW = (this.cw - (cols - 1) * GAP) / cols;
      List<Feature> fs = this.shown();
      for (int i = 0; i < fs.size(); i++) {
         Feature f = fs.get(i);
         Card c = new Card(f, i % cols * (cardW + GAP), i / cols * (this.cardH + GAP), cardW);
         if (this.searching()) {
            c.setting = this.settingMatch(f);
            c.settingOnly = c.setting != null && !this.nameMatches(f);
         }
         for (Card o : old) {
            if (o.feature == f) {
               c.lit = o.lit;
               c.hover = o.hover;
            }
         }
         this.cards.add(c);
      }
      int rows = (fs.size() + cols - 1) / cols;
      this.contentH = Math.max(0, rows * (this.cardH + GAP) - GAP);
      this.clampScroll();
   }

   private void clampScroll() {
      this.scroll = Math.max(0.0, Math.min(this.scroll, Math.max(0, this.contentH - this.ch)));
   }

   private int sy(int contentY) {
      return this.cy + contentY - (int)Math.round(this.scroll);
   }

   private boolean inContent(double mx, double my) {
      return mx >= this.cx && mx < this.cx + this.cw && my >= this.cy && my < this.cy + this.ch;
   }

   private int catY(int i) {
      return this.wy + CAT_TOP + i * this.rowH - (int)Math.round(this.catScroll);
   }

   /** Height available to the category list, above CONFIGURATION and the bottom buttons. */
   private int catAreaH() {
      return Math.max(20, this.wh - CAT_TOP - BOTTOM_H - 8);
   }

   private int catContentH() {
      return Category.values().length * this.rowH;
   }

   private int catViewH() {
      return Math.min(this.catContentH(), this.catAreaH());
   }

   private boolean catOverflow() {
      return this.catContentH() > this.catAreaH();
   }

   private void clampCatScroll() {
      this.catScroll = Math.max(0.0, Math.min(this.catScroll, Math.max(0, this.catContentH() - this.catAreaH())));
   }

   /** Scroll bar thumb: {y, height}. */
   private int[] catThumb() {
      int view = this.catAreaH();
      int th = Math.max(12, view * view / this.catContentH());
      int max = this.catContentH() - view;
      int ty = this.wy + CAT_TOP + (int)Math.round((view - th) * (max <= 0 ? 0 : this.catScroll / max));
      return new int[]{ty, th};
   }

   private boolean overCatBar(double mx, double my) {
      return this.catOverflow() && mx >= this.wx + SIDEBAR_W - 6 && mx < this.wx + SIDEBAR_W && my >= this.wy + CAT_TOP && my < this.wy + CAT_TOP + this.catAreaH();
   }

   private int catAt(double mx, double my) {
      if (mx < this.wx + 5 || mx >= this.wx + SIDEBAR_W - (this.catOverflow() ? 7 : 5) || my < this.wy + CAT_TOP || my >= this.wy + CAT_TOP + this.catViewH()) {
         return -1;
      }
      for (int i = 0; i < Category.values().length; i++) {
         int y = this.catY(i);
         if (my >= y && my < y + this.rowH) {
            return i;
         }
      }
      return -1;
   }

   private static int onCount(List<Feature> fs) {
      int n = 0;
      for (Feature f : fs) {
         if (f.isEnabled()) {
            n++;
         }
      }
      return n;
   }

   // ---------------------------------------------------------------- drawing

   @Override
   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      long now = System.nanoTime();
      this.dt = Math.min(0.1F, (now - this.lastFrame) / 1.0E9F);
      this.lastFrame = now;
      Theme.refresh();
      Theme.dim(g, this.width, this.height);
      // Window in the chosen background, a slightly darker sidebar, thin separators.
      Theme.panel(g, this.wx, this.wy, this.ww, this.wh);
      // Sidebar: rounded on the left with the window, straight where it meets the content.
      int r = Theme.radius() + 1;
      int side = Theme.fade(Theme.sunken(), 0.62F);
      g.enableScissor(this.wx + 1, this.wy + 1, this.wx + SIDEBAR_W, this.wy + this.wh - 1);
      Draw.roundFill(g, this.wx + 1, this.wy + 1, SIDEBAR_W + r + 2, this.wh - 2, r, side);
      g.disableScissor();
      g.fill(this.wx + SIDEBAR_W, this.wy + 1, this.wx + SIDEBAR_W + 1, this.wy + this.wh - 1, Theme.line());
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      this.drawSidebar(g, mx, my);
      this.drawHeader(g);
      super.extractRenderState(g, mx, my, partialTick);
      this.drawContent(g, mx, my);
      this.drawResize(g, mx, my);
   }

   /** Accent marks on the edges you can drag to resize, and a grip in the bottom-right corner. */
   private void drawResize(GuiGraphicsExtractor g, int mx, int my) {
      int e = this.resizing != 0 ? this.resizing : this.edgeAt(mx, my);
      int col = Theme.accent(0.85F);
      int r = Theme.radius() + 4;
      if ((e & 1) != 0) {
         g.fill(this.wx, this.wy + r, this.wx + 1, this.wy + this.wh - r, col);
      }
      if ((e & 2) != 0) {
         g.fill(this.wx + this.ww - 1, this.wy + r, this.wx + this.ww, this.wy + this.wh - r, col);
      }
      if ((e & 4) != 0) {
         g.fill(this.wx + r, this.wy, this.wx + this.ww - r, this.wy + 1, col);
      }
      if ((e & 8) != 0) {
         g.fill(this.wx + r, this.wy + this.wh - 1, this.wx + this.ww - r, this.wy + this.wh, col);
      }
      int gx = this.wx + this.ww - 5;
      int gy = this.wy + this.wh - 5;
      int gc = e != 0 ? col : 0x40FFFFFF;
      for (int i = 0; i < 3; i++) {
         for (int j = 0; j <= i; j++) {
            g.fill(gx - j * 3, gy - (i - j) * 3, gx - j * 3 + 1, gy - (i - j) * 3 + 1, gc);
         }
      }
   }

   private void drawSidebar(GuiGraphicsExtractor g, int mx, int my) {
      Font f = this.font;
      int x = this.wx + 12;
      PixelIcons.CAT.draw(g, x, this.wy + 14, Theme.accent());
      Fonts.text(g, f, "Fluffy-Addons", x + 19, this.wy + 11, FluffyScreen.TEXT, false);
      Fonts.text(g, f, "V" + FluffyAddons.version(), x + 19, this.wy + 22, LABEL, false);
      int hovered = this.catAt(mx, my);
      Category[] cats = Category.values();
      boolean over = this.catOverflow();
      g.enableScissor(this.wx, this.wy + CAT_TOP, this.wx + SIDEBAR_W, this.wy + CAT_TOP + this.catViewH());
      for (int i = 0; i < cats.length; i++) {
         Category c = cats[i];
         int y = this.catY(i);
         boolean sel = c == selected && !this.searching();
         this.catHover[i] += ((i == hovered ? 1.0F : 0.0F) - this.catHover[i]) * Theme.lerp(this.dt, 18.0F);
         int rx = this.wx + 6;
         int rw = SIDEBAR_W - (over ? 15 : 12);
         if (sel) {
            Draw.roundFill(g, rx, y, rw, this.rowH - 1, Theme.radius(), Theme.accent(0.30F));
         } else if (this.catHover[i] > 0.01F) {
            Draw.roundFill(g, rx, y, rw, this.rowH - 1, Theme.radius(), FluffyScreen.alpha(0x14E4DCFF, this.catHover[i]));
         }
         List<Feature> fs = FeatureManager.in(c);
         int ty = y + (this.rowH - 1 - 7) / 2;
         boolean icons = Theme.get().categoryIcons;
         if (icons) {
            Fonts.text(g, f, c.icon, x, ty, fs.isEmpty() && !sel ? FluffyScreen.alpha(c.color, 0.45F) : c.color, false);
         }
         Fonts.text(g, f, c.displayName, icons ? x + 14 : x + 1, ty, sel || i == hovered ? FluffyScreen.TEXT : (fs.isEmpty() ? LABEL : FluffyScreen.TEXT_DIM), false);
         if (Theme.get().categoryCounts) {
            String count = onCount(fs) + "/" + fs.size();
            Fonts.text(g, f, count, this.wx + SIDEBAR_W - (over ? 15 : 12) - Fonts.width(f, count), ty, sel ? FluffyScreen.ACCENT : LABEL, false);
         }
      }
      g.disableScissor();
      if (over) {
         int[] t = this.catThumb();
         Draw.roundFill(g, this.wx + SIDEBAR_W - 5, this.wy + CAT_TOP, 3, this.catAreaH(), 1, 0x14FFFFFF);
         boolean hb = this.catDrag || this.overCatBar(mx, my);
         Draw.roundFill(g, this.wx + SIDEBAR_W - 5, t[0], 3, t[1], 1, Theme.accent(hb ? 0.9F : 0.6F));
      }
      // Edit GUI, Settings and Changelog, then the update line.
      int[] eb = this.editBox();
      boolean he = this.overEditGui(mx, my);
      Theme.button(g, eb[0], eb[1], eb[2], BTN_H, he ? 1.0F : 0.0F, false);
      String edit = "Edit GUI";
      int ex = eb[0] + (eb[2] - Fonts.width(f, edit) - 14) / 2;
      PixelIcons.LAYOUT.draw(g, ex, eb[1] + 5, he ? FluffyScreen.ACCENT : FluffyScreen.TEXT_DIM);
      Fonts.text(g, f, edit, ex + 14, eb[1] + 6, FluffyScreen.TEXT, false);
      this.smallButton(g, f, this.settingsBox(), "Settings", this.overSettings(mx, my));
      this.smallButton(g, f, this.changelogBox(), "Changelog", this.overChangelog(mx, my));
      drawUpdateButton(g, f, this.wx + 8, this.wy + this.wh - 7 - BTN_H, SIDEBAR_W - 16, BTN_H, this.overUpdate(mx, my));
   }

   private void smallButton(GuiGraphicsExtractor g, Font f, int[] b, String label, boolean hover) {
      Theme.button(g, b[0], b[1], b[2], BTN_H, hover ? 1.0F : 0.0F, false);
      String s = Fonts.width(f, label) <= b[2] - 4 ? label : FluffyScreen.fit(f, label, b[2] - 4);
      Fonts.text(g, f, s, b[0] + (b[2] - Fonts.width(f, s)) / 2, b[1] + 6, hover ? FluffyScreen.TEXT : FluffyScreen.TEXT_DIM, false);
   }

   /** Button spots in the sidebar: {x, y, w}. */
   private int[] editBox() {
      return new int[]{this.wx + 8, this.wy + this.wh - 7 - 3 * BTN_H - 8, SIDEBAR_W - 16};
   }

   private int[] settingsBox() {
      return new int[]{this.wx + 8, this.wy + this.wh - 7 - 2 * BTN_H - 4, 58};
   }

   private int[] changelogBox() {
      return new int[]{this.wx + 70, this.wy + this.wh - 7 - 2 * BTN_H - 4, SIDEBAR_W - 78};
   }

   private static boolean over(int[] b, double mx, double my) {
      return mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + BTN_H;
   }

   private boolean overUpdate(double mx, double my) {
      return over(new int[]{this.wx + 8, this.wy + this.wh - 7 - BTN_H, SIDEBAR_W - 16}, mx, my);
   }

   /** Update status as a button, shared by every menu layout. */
   static void drawUpdateButton(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, boolean hover) {
      boolean attention = Updater.state() == Updater.State.AVAILABLE || Updater.state() == Updater.State.READY;
      String upd = switch (Updater.state()) {
         case AVAILABLE -> "Update to V" + Updater.latestVersion();
         case DOWNLOADING -> "Downloading...";
         case READY -> "Restart to update";
         case CHECKING -> "Checking...";
         case UP_TO_DATE -> "Up to date";
         case FAILED -> "Check failed, retry";
         default -> "Check for updates";
      };
      int col;
      if (attention) {
         Theme.button(g, x, y, w, h, hover ? 1.0F : 0.0F, true);
         col = Theme.onAccent();
      } else {
         if (hover) {
            Draw.roundFill(g, x, y, w, h, Math.min(Theme.radius(), h / 2), 0x14E4DCFF);
         }
         col = Updater.state() == Updater.State.FAILED ? 0xFFFF8A8A : hover ? FluffyScreen.TEXT : LABEL;
      }
      String label = FluffyScreen.fit(f, upd, w - 24);
      int lx = x + (w - Fonts.width(f, label) - 14) / 2;
      PixelIcons.REFRESH.draw(g, lx, y + (h - 9) / 2, col);
      Fonts.text(g, f, label, lx + 14, y + (h - 7) / 2 + 1, col, false);
   }

   static void clickUpdate() {
      switch (Updater.state()) {
         case AVAILABLE -> Updater.downloadAndInstallAsync();
         case READY -> Updater.restartNow();
         case CHECKING, DOWNLOADING -> {
         }
         default -> Updater.checkAsync();
      }
   }

   private boolean overChangelog(double mx, double my) {
      return over(this.changelogBox(), mx, my);
   }

   private boolean overSettings(double mx, double my) {
      return over(this.settingsBox(), mx, my);
   }

   private boolean overEditGui(double mx, double my) {
      return over(this.editBox(), mx, my);
   }

   /** Text about one and a half times as big, on whole screen pixels so it stays sharp. */
   private static void bigText(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color) {
      float gs = Math.max(1.0F, (float)net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale());
      float k = Math.max(1.0F, Math.round(1.5F * gs) / gs);
      g.pose().pushMatrix();
      g.pose().translate(x, y);
      g.pose().scale(k, k);
      Fonts.text(g, f, s, 0, 0, color, false);
      g.pose().popMatrix();
   }

   private void drawHeader(GuiGraphicsExtractor g) {
      int x = this.wx + SIDEBAR_W + 12;
      bigText(g, this.font, this.searching() ? "Search" : selected.displayName, x, this.wy + 10, FluffyScreen.TEXT);
      int on = 0;
      for (Card c : this.cards) {
         if (c.feature.isEnabled()) {
            on++;
         }
      }
      String sub = this.cards.size() + (this.cards.size() == 1 ? " module" : " modules") + ", " + on + " on";
      Fonts.text(g, this.font, sub, x, this.wy + 26, LABEL, false);
      int bx = this.search.getX() - 18;
      FluffyScreen.field(g, bx, this.wy + SEARCH_Y, this.search.getWidth() + 22, SEARCH_H, this.search.isFocused());
      PixelIcons.SEARCH.draw(g, bx + 5, this.wy + SEARCH_Y + 5, this.search.isFocused() ? FluffyScreen.ACCENT : LABEL);
   }

   private static int mix(int a, int b, float t) {
      return Theme.mix(a, b, t);
   }

   private void drawContent(GuiGraphicsExtractor g, int mx, int my) {
      Font f = this.font;
      g.enableScissor(this.cx - 3, this.cy - 2, this.cx + this.cw + 3, this.cy + this.ch + 2);
      boolean inside = this.inContent(mx, my);
      float k = Theme.lerp(this.dt, 14.0F);
      Card tipCard = null;
      for (Card c : this.cards) {
         int x = this.cx + c.x;
         int y = this.sy(c.y);
         boolean on = c.feature.isEnabled();
         c.lit += ((on ? 1.0F : 0.0F) - c.lit) * k;
         if (y + this.cardH < this.cy - 2 || y > this.cy + this.ch + 2) {
            continue;
         }
         boolean hover = inside && mx >= x && mx < x + c.w && my >= y && my < y + this.cardH;
         boolean gearHover = hover && c.hasSettings && overGear(c, x, y, mx, my);
         c.hover += ((hover ? 1.0F : 0.0F) - c.hover) * Theme.lerp(this.dt, 18.0F);
         if (hover) {
            if (c.hoverSince == 0L) {
               c.hoverSince = System.currentTimeMillis();
            }
            tipCard = c;
         } else {
            c.hoverSince = 0L;
         }
         float l = c.lit;
         drawCard(g, x, y, c.w, this.cardH, l, c.hover);
         int sx = x + c.w - 9 - Theme.SWITCH_W;
         Theme.toggle(g, sx, y + 8, l);
         int nx = x + 10;
         if (selected == Category.ALL && !this.searching()) {
            // Everything in one list: the category's symbol says where a module belongs.
            Fonts.text(g, f, c.feature.category.icon, nx, y + 9, c.feature.category.color, false);
            nx += 13;
         }
         int nameCol = mix(0xFFB7AFC8, FluffyScreen.TEXT, Math.max(l, c.hover));
         int nameW = sx - 6 - nx - (c.hasSettings ? GEAR_W : 0);
         String name = Draw.title(c.feature.name);
         // While searching, the category sits on the title line: "Name || Category".
         String catTag = this.searching() ? " || " + c.feature.category.displayName : "";
         int catW = catTag.isEmpty() ? 0 : Fonts.width(f, catTag);
         if (catW > 0 && nameW - catW >= 30) {
            nameW -= catW;
         } else {
            catTag = "";
            catW = 0;
         }
         if (Fonts.width(f, name) > nameW) {
            while (name.length() > 1 && Fonts.width(f, name + "...") > nameW) {
               name = name.substring(0, name.length() - 1);
            }
            name = name.trim() + "...";
         }
         Fonts.text(g, f, name, nx, y + 9, nameCol, false);
         if (catW > 0) {
            Fonts.text(g, f, catTag, nx + Fonts.width(f, name), y + 9, FluffyScreen.alpha(c.feature.category.color, 0.7F + 0.3F * Math.max(l, c.hover)), false);
         }
         if (c.hasSettings) {
            int gx = sx - GEAR_W + 3;
            PixelIcons.GEAR.draw(g, gx, y + 8, gearHover ? FluffyScreen.ACCENT : mix(0xFF6F6783, FluffyScreen.TEXT_DIM, Math.max(l, c.hover)));
         }
         if (c.setting != null && this.cardH >= CARD_H) {
            String line = "Setting: " + Draw.title(c.setting);
            int maxW = c.w - 20;
            while (line.length() > 3 && Fonts.width(f, line) > maxW) {
               line = line.substring(0, line.length() - 1);
            }
            Fonts.text(g, f, line, x + 10, y + 23, Theme.accentLight(), false);
         } else if (c.setting != null) {
            String line = "Setting: " + Draw.title(c.setting);
            int lx = nx + Fonts.width(f, name) + catW + 10;
            int maxW = sx - (c.hasSettings ? 17 : 2) - 8 - lx;
            while (line.length() > 3 && Fonts.width(f, line) > maxW) {
               line = line.substring(0, line.length() - 1);
            }
            if (maxW > 20) {
               Fonts.text(g, f, line, lx, y + 9, Theme.accentLight(), false);
            }
         } else if (Theme.get().descriptions && this.cardH >= CARD_H) {
            int descCol = mix(LABEL, FluffyScreen.TEXT_DIM, Math.max(l, c.hover));
            if (c.desc == null) {
               c.desc = wrap(Draw.title(c.feature.description), c.w - 20, 2);
            }
            List<String> desc = c.desc;
            for (int i = 0; i < desc.size(); i++) {
               Fonts.text(g, f, desc.get(i), x + 10, y + 23 + i * 10, descCol, false);
            }
         }
      }
      if (this.cards.isEmpty()) {
         String none = this.searching() ? "No modules or settings match \"" + this.query + "\"" : "No " + selected.displayName + " modules yet";
         Fonts.text(g, f, none, this.cx + (this.cw - Fonts.width(f, none)) / 2, this.cy + 24, FluffyScreen.TEXT_DIM, false);
      }
      g.disableScissor();
      // Full description after hovering any card for a second.
      if (tipCard != null && System.currentTimeMillis() - tipCard.hoverSince >= 1000L) {
         String full = Draw.title(tipCard.feature.description);
         if (!full.isBlank()) {
            List<String> lines = this.wrap(full, 180, 8);
            int tw = 0;
            for (String ln : lines) {
               tw = Math.max(tw, Fonts.width(f, ln));
            }
            int th = lines.size() * 10 + 8;
            int tx = Math.min(mx + 10, this.width - tw - 14);
            int ty = Math.min(my + 10, this.height - th - 4);
            g.nextStratum();
            Theme.popup(g, tx, ty, tw + 12, th);
            for (int i = 0; i < lines.size(); i++) {
               Fonts.text(g, f, lines.get(i), tx + 6, ty + 5 + i * 10, FluffyScreen.TEXT, false);
            }
         }
      }
      if (this.contentH > this.ch) {
         int thumbH = Math.max(14, this.ch * this.ch / this.contentH);
         int thumbY = this.cy + (int)Math.round((this.ch - thumbH) * (this.scroll / (this.contentH - this.ch)));
         Draw.roundFill(g, this.wx + this.ww - 5, thumbY, 2, thumbH, 1, Theme.accent(0.6F));
      }
      String hint = "Click to turn on or off  ·  Right-click for settings  ·  Drag the edges to resize";
      if (Fonts.width(f, hint) > this.cw) {
         hint = "Click to toggle  ·  Right-click for settings";
      }
      Fonts.text(g, f, hint, this.cx, this.wy + this.wh - FOOTER_H + 1, LABEL, false);
   }

   /** The gear and a little space around it, left of the switch. */
   private static boolean overGear(Card c, int x, int y, double mx, double my) {
      int sx = x + c.w - 9 - Theme.SWITCH_W;
      return mx >= sx - GEAR_W && mx < sx - 2 && my >= y + 3 && my < y + 22;
   }

   /** A module card's body in the menu's style: a flat surface, tinted and outlined in the accent when on (lit 0-1). */
   static void drawCard(GuiGraphicsExtractor g, int x, int y, int w, int h, float lit, float hover) {
      int r = Theme.radius() + 1;
      Theme.StyleDef st = Theme.styleDef();
      int body = mix(mix(st.body(), Theme.accent(st.onAlpha()), st.onMix() * lit), st.bodyHover(), hover * (1.0F - 0.6F * lit));
      Draw.roundFill(g, x, y, w, h, r, body);
      if (st.glow() && (lit > 0.02F || hover > 0.02F)) {
         Draw.roundOutline(g, x - 1, y - 1, w + 2, h + 2, r + 1, FluffyScreen.alpha(lit > 0.5F ? Theme.accent(0.30F) : 0x18FFFFFF, Math.max(lit, hover)));
      }
      int off = mix(st.outline(), st.outlineHover(), hover);
      int on = mix(Theme.accent(Math.max(0.5F, st.outlineOn())), Theme.accentLight(), hover * 0.5F);
      int outline = mix(off, on, lit);
      if ((outline >>> 24) != 0) {
         Draw.roundOutline(g, x, y, w, h, r, outline);
      }
      if (st.bar() && lit > 0.02F) {
         int in = Math.min(r, 3) + 1;
         g.fill(x + 1, y + in, x + 3, y + h - in, Theme.accent(lit));
      }
   }

   /** Word-wraps to at most maxLines, ending with "..." if cut. */
   private List<String> wrap(String text, int width, int maxLines) {
      List<String> out = new ArrayList<>();
      StringBuilder line = new StringBuilder();
      String[] words = text.split(" ");
      for (int i = 0; i < words.length; i++) {
         String next = line.isEmpty() ? words[i] : line + " " + words[i];
         if (Fonts.width(this.font, next) <= width) {
            line.setLength(0);
            line.append(next);
            continue;
         }
         if (out.size() == maxLines - 1) {
            String cut = line + " " + words[i];
            while (!cut.isEmpty() && Fonts.width(this.font, cut + "...") > width) {
               cut = cut.substring(0, cut.length() - 1);
            }
            out.add(cut.trim() + "...");
            return out;
         }
         out.add(line.toString());
         line.setLength(0);
         line.append(words[i]);
      }
      if (!line.isEmpty() && out.size() < maxLines) {
         out.add(line.toString());
      }
      return out;
   }

   // ---------------------------------------------------------------- input

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
      double mx = e.x();
      double my = e.y();
      int edge = Keys.button(e) == 0 ? this.edgeAt(mx, my) : 0;
      if (edge != 0) {
         this.resizing = edge;
         this.resizeX = mx;
         this.resizeY = my;
         this.resizeW = this.ww;
         this.resizeH = this.wh;
         return true;
      }
      // The whole drawn pill is the search bar, not just the (smaller) text box inside it.
      int bx = this.search.getX() - 18;
      if (mx >= bx && mx <= bx + this.search.getWidth() + 22 && my >= this.wy + SEARCH_Y && my <= this.wy + SEARCH_Y + SEARCH_H) {
         this.setFocused(this.search);
         this.search.setFocused(true);
         if (mx >= this.search.getX()) {
            this.search.mouseClicked(e, doubleClick);
         }
         return true;
      }
      if (super.mouseClicked(e, doubleClick)) {
         return true;
      }
      this.search.setFocused(false);
      this.setFocused(null);
      if (this.overChangelog(mx, my)) {
         this.minecraft.gui.setScreen(new ChangelogScreen(this));
         return true;
      }
      if (this.overSettings(mx, my)) {
         this.minecraft.gui.setScreen(new MenuSettingsScreen(this));
         return true;
      }
      if (this.overEditGui(mx, my)) {
         this.minecraft.gui.setScreen(new com.fluffyaddons.core.hud.HudEditorScreen(this));
         return true;
      }
      if (Keys.button(e) == 0 && this.overCatBar(mx, my)) {
         int[] t = this.catThumb();
         if (my < t[0] || my >= t[0] + t[1]) {
            // Click on the track: jump so the thumb centres on the mouse.
            int view = this.catAreaH();
            this.catScroll = (my - this.wy - CAT_TOP - t[1] / 2.0) / Math.max(1, view - t[1]) * (this.catContentH() - view);
            this.clampCatScroll();
         }
         this.catDrag = true;
         this.catDragY = my;
         this.catDragStart = this.catScroll;
         return true;
      }
      int cat = this.catAt(mx, my);
      if (cat >= 0) {
         selected = Category.values()[cat];
         this.scroll = 0.0;
         if (this.searching()) {
            this.search.setValue("");
         } else {
            this.layout();
         }
         return true;
      }
      if (this.overUpdate(mx, my)) {
         clickUpdate();
         return true;
      }
      if (this.inContent(mx, my)) {
         for (Card c : this.cards) {
            int x = this.cx + c.x;
            int y = this.sy(c.y);
            if (mx >= x && mx < x + c.w && my >= y && my < y + this.cardH) {
               Screen settings = c.hasSettings ? c.feature.createSettingsScreen(this) : null;
               if (settings instanceof WardrobeScreen w && c.setting != null) {
                  settings = w.settings();
               }
               if (settings instanceof FluffyScreen vs && c.setting != null) {
                  vs.highlight(c.setting);
               }
               boolean gear = settings != null && overGear(c, x, y, mx, my);
               // Found only through a setting: clicking the card (not its switch) goes straight to that setting.
               boolean toSetting = c.settingOnly && settings != null && mx < x + c.w - 9 - Theme.SWITCH_W - 2;
               if (gear || toSetting || (Keys.button(e) == 1 && settings != null)) {
                  this.minecraft.gui.setScreen(settings);
               } else if (Keys.button(e) == 0) {
                  c.feature.setEnabled(!c.feature.isEnabled());
               }
               return true;
            }
         }
      }
      return false;
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      if (this.resizing != 0) {
         // The window stays centred, so it grows by twice the drag to keep the edge under the mouse.
         Theme.Config t = Theme.get();
         int ddx = (int)Math.round((e.x() - this.resizeX) * 2);
         int ddy = (int)Math.round((e.y() - this.resizeY) * 2);
         if ((this.resizing & 1) != 0) {
            t.menuW = this.resizeW - ddx;
         } else if ((this.resizing & 2) != 0) {
            t.menuW = this.resizeW + ddx;
         }
         if ((this.resizing & 4) != 0) {
            t.menuH = this.resizeH - ddy;
         } else if ((this.resizing & 8) != 0) {
            t.menuH = this.resizeH + ddy;
         }
         t.menuW = Math.max(MIN_W, Math.min(this.width - 16, t.menuW));
         t.menuH = Math.max(MIN_H, Math.min(this.height - 16, t.menuH));
         this.place();
         return true;
      }
      if (this.catDrag) {
         int view = this.catAreaH();
         int th = this.catThumb()[1];
         this.catScroll = this.catDragStart + (e.y() - this.catDragY) * (this.catContentH() - view) / Math.max(1, view - th);
         this.clampCatScroll();
         return true;
      }
      return super.mouseDragged(e, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      this.catDrag = false;
      if (this.resizing != 0) {
         this.resizing = 0;
         Theme.save();
         return true;
      }
      return super.mouseReleased(e);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      if (this.inContent(mx, my)) {
         this.scroll -= sy * 24.0;
         this.clampScroll();
         return true;
      }
      if (this.catOverflow() && mx >= this.wx && mx < this.wx + SIDEBAR_W && my >= this.wy + CAT_TOP && my < this.wy + CAT_TOP + this.catAreaH()) {
         this.catScroll -= sy * this.rowH;
         this.clampCatScroll();
         return true;
      }
      return super.mouseScrolled(mx, my, sx, sy);
   }

   @Override
   public void onClose() {
      this.minecraft.gui.setScreen(this.parent);
   }

   private static final class Card {
      final Feature feature;
      final int x;
      final int y;
      final int w;
      final boolean hasSettings;
      float hover;
      float lit;
      /** Wrapped description, worked out once instead of every frame. */
      List<String> desc;
      /** Setting that matched the search, or null. */
      String setting;
      /** True when the module was found only through {@link #setting}. */
      boolean settingOnly;
      /** When the mouse started hovering this card (0 = not hovered). */
      long hoverSince;

      Card(Feature feature, int x, int y, int w) {
         this.feature = feature;
         this.hasSettings = feature.createSettingsScreen(null) != null;
         this.x = x;
         this.y = y;
         this.w = w;
         this.lit = feature.isEnabled() ? 1.0F : 0.0F;
      }
   }
}
