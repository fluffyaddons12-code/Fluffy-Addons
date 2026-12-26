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
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * Main menu (/fluffy). The sidebar lists every category with how many of its modules are on; the content shows the
 * category's modules as rows. Click a row to turn the module on or off, click its gear (or right-click) for its
 * settings, which slide in beside the list. Search looks across all categories and matches module names, descriptions
 * and setting names; a module found by one of its settings shows that setting, and clicking it opens the settings with
 * the setting pointed out.
 */
public class FluffyMenuScreen extends FluffyBaseScreen {
   private static final int SIDEBAR_W = 126;
   private static final int HEAD = 40;
   private static final int EDGE = 13;
   private static final int CARD_MIN_W = 168;
   private static final int CARD_H = 32;
   private static final int CARD_H_SMALL = 22;
   private static final int GAP = 4;
   private static final int CAT_TOP = 40;
   /** Default and smallest window size; drag an edge or corner to resize (saved in menu.json). */
   private static final int DEFAULT_W = 720;
   private static final int DEFAULT_H = 420;
   private static final int MIN_W = 480;
   private static final int MIN_H = 280;
   private static final int LABEL = FluffyScreen.TEXT_DIM;
   private static final int BTN_H = 19;
   /** Width of the gear's click area on a row, left of the switch. */
   private static final int GEAR_W = 20;
   private static final int SEARCH_H = 20;
   private static final String[] FILTER = {"All", "On"};

   /** Remembered between openings. */
   private static Category selected;
   private static boolean onlyOn;

   private final Screen parent;
   private int wx;
   private int wy;
   private int ww;
   private int wh;
   private int cx;
   private int cy;
   private int cw;
   private int ch;
   private int cardH = CARD_H;
   private int rowH;
   private EditBox search;
   private String query = "";
   private double scroll;
   private double scrollTo;
   private int contentH;
   private long lastFrame = System.nanoTime();
   private float dt;
   private final List<Card> cards = new ArrayList<>();
   /** Every card made so far, so a module keeps its animation while lists change. */
   private final Map<Feature, Card> known = new HashMap<>();
   /** Setting labels per module, read once per menu opening on the first search. */
   private final Map<Feature, List<String>> settingLabels = new HashMap<>();
   private final float[] catHover = new float[Category.values().length];
   /** Edges being dragged to resize: 1 left, 2 right, 4 top, 8 bottom, 16 the settings' edge. */
   private int resizing;
   private double catScroll;
   private double resizeX;
   private double resizeY;
   private int resizeW;
   private int resizeH;

   /** The settings shown beside the list, their module, and how far they have slid in (0-1). */
   private FluffyScreen panel;
   private Feature panelOf;
   private boolean panelOpen;
   private float slide;
   private int panelW;
   private int headTitleW;

   /** Opens the main menu. */
   public static Screen open(Screen parent) {
      return new FluffyMenuScreen(parent);
   }

   public FluffyMenuScreen(Screen parent) {
      super(Component.literal(FluffyAddons.NAME), parent);
      this.parent = parent;
      if (selected == null) {
         onlyOn = Theme.get().lastOnlyOn;
         for (Category c : Category.values()) {
            if (!FeatureManager.in(c).isEmpty() && (selected == null || c.name().equals(Theme.get().lastCategory))) {
               selected = c;
            }
         }
         if (selected == null) {
            selected = Category.values()[0];
         }
      }
   }

   private boolean restored;

   /** Opens the menu where it was closed: the same list and settings, scrolled to the same place. */
   private void restore() {
      this.restored = true;
      Theme.Config t = Theme.get();
      this.scroll = this.scrollTo = t.lastScroll;
      this.clampScroll();
      for (Feature f : FeatureManager.all()) {
         if (f.id.equals(t.lastModule) && !f.searchOnly() && f.createSettingsScreen(this) instanceof FluffyScreen s && s.embeddable()) {
            this.show(f, s);
            this.slide = 1.0F;
            this.place();
            s.scrollTo(t.lastModuleScroll);
            // The list got narrower, so its place may have moved with it.
            this.scroll = this.scrollTo = t.lastScroll;
            this.clampScroll();
            return;
         }
      }
   }

   private void remember() {
      Theme.Config t = Theme.get();
      t.lastCategory = selected.name();
      t.lastOnlyOn = onlyOn;
      t.lastScroll = this.searching() ? 0 : (int)Math.round(this.scrollTo);
      boolean open = this.panel != null && this.panelOpen;
      t.lastModule = open ? this.panelOf.id : "";
      t.lastModuleScroll = open ? this.panel.scrolled() : 0;
      Theme.save();
   }

   @Override
   protected void init() {
      this.search = new EditBox(this.font, 0, 0, 100, 12, Component.literal("Search"));
      this.search.setHint(Component.literal("Search modules, settings").withStyle(st -> st.withColor(LABEL & 0xFFFFFF)));
      this.search.setBordered(false);
      this.search.setValue(this.query);
      this.search.setResponder(v -> {
         this.query = v;
         if (this.panelOpen && this.panelOf.searchOnly() && (v.isBlank()
               || !this.panelOf.name.toLowerCase(Locale.ROOT).contains(v.trim().toLowerCase(Locale.ROOT)))) {
            this.closeSettings(this.panel);
         }
         this.scroll = this.scrollTo = 0.0;
         // The title changes to "Search" and back.
         this.headTitleW = Fonts.titleWidth(this.font, this.heading(), 1.5F);
         this.layout();
      });
      this.addRenderableWidget(this.search);
      if (this.panel != null && this.panelOpen) {
         // Back from a screen the settings opened, or the window changed size.
         this.panel.embed(this, 0, 0, 200, 200);
         this.panel.init();
      }
      this.place();
      if (!this.restored) {
         this.restore();
      }
   }

   /** Window size and position: the saved size, centred, clamped to the screen. */
   private void place() {
      Theme.Config t = Theme.get();
      this.ww = Math.max(Math.min(MIN_W, this.width - 16), Math.min(this.width - 16, t.menuW > 0 ? t.menuW : DEFAULT_W));
      this.wh = Math.max(Math.min(MIN_H, this.height - 16), Math.min(this.height - 16, t.menuH > 0 ? t.menuH : DEFAULT_H));
      this.wx = (this.width - this.ww) / 2;
      this.wy = (this.height - this.wh) / 2;
      this.cx = this.wx + SIDEBAR_W + EDGE;
      this.cy = this.wy + HEAD;
      this.ch = this.wh - HEAD - 8;
      // Rows keep a readable size; if they don't fit, the list scrolls.
      this.rowH = Math.max(13, Math.min(17, this.catAreaH() / Category.values().length));
      this.clampCatScroll();
      int want = t.settingsW > 0 ? t.settingsW : Math.min(290, Math.round(this.ww * 0.37F));
      this.panelW = Math.max(205, Math.min(want, this.ww - SIDEBAR_W - EDGE * 2 - 120));
      if (this.panel != null) {
         this.panel.embed(this, this.wx + this.ww - this.panelW, this.wy, this.panelW, this.wh);
      }
      this.placeContent();
   }

   /** The list's width beside the settings, and what follows from it. */
   private void placeContent() {
      int taken = Math.round(this.panelW * FluffyScreen.ease(this.slide));
      this.cw = this.ww - SIDEBAR_W - EDGE * 2 - taken;
      this.headTitleW = Fonts.titleWidth(this.font, this.heading(), 1.5F);
      int seg = Ui.segWidth(this.font, FILTER);
      // Room for either title, so the box stays where it is while you type.
      int title = Math.max(this.headTitleW, Fonts.titleWidth(this.font, "Search", 1.5F));
      int sw = Math.max(56, Math.min(150, this.cw - title - 10 - seg - 6));
      this.search.setX(this.cx + this.cw - sw + 20);
      this.search.setY(this.wy + 16);
      this.search.setWidth(sw - 26);
      this.layout();
   }

   private int searchX() {
      return this.search.getX() - 20;
   }

   private int searchW() {
      return this.search.getWidth() + 26;
   }

   private int filterX() {
      return this.searchX() - 6 - Ui.segWidth(this.font, FILTER);
   }

   private String heading() {
      return this.searching() ? "Search" : selected.displayName;
   }

   /** Window edges under the mouse: 1 left, 2 right, 4 top, 8 bottom (corners combine two), 16 the settings' edge. */
   private int edgeAt(double mx, double my) {
      int e = 0;
      boolean inY = my >= this.wy - 4 && my <= this.wy + this.wh + 4;
      boolean inX = mx >= this.wx - 4 && mx <= this.wx + this.ww + 4;
      if (inY && Math.abs(mx - this.wx) <= 3) {
         e |= 1;
      }
      if (inY && Math.abs(mx - (this.wx + this.ww)) <= 3) {
         e |= 2;
      }
      if (inX && Math.abs(my - this.wy) <= 3) {
         e |= 4;
      }
      if (inX && Math.abs(my - (this.wy + this.wh)) <= 3) {
         e |= 8;
      }
      if (e == 0 && this.panelOpen && this.slide > 0.99F && inY && Math.abs(mx - (this.wx + this.ww - this.panelW)) <= 2) {
         e = 16;
      }
      return e;
   }

   private boolean searching() {
      return !this.query.isBlank();
   }

   private boolean nameMatches(Feature f, String q) {
      return f.name.toLowerCase(Locale.ROOT).contains(q) || f.description.toLowerCase(Locale.ROOT).contains(q)
         || f.category.displayName.toLowerCase(Locale.ROOT).contains(q);
   }

   private List<String> settingsOf(Feature f) {
      return this.settingLabels.computeIfAbsent(f, k -> {
         try {
            Screen screen = k.createSettingsScreen(null);
            return screen instanceof FluffyScreen vs ? vs.rowLabels() : List.of();
         } catch (Throwable t) {
            return List.of();
         }
      });
   }

   /** First setting of this module whose name contains the query, or null. */
   private String settingMatch(Feature f, String q) {
      if (q.isEmpty()) {
         return null;
      }
      for (String l : this.settingsOf(f)) {
         if (l.toLowerCase(Locale.ROOT).contains(q)) {
            return l;
         }
      }
      return null;
   }

   private List<Feature> shown() {
      List<Feature> out = new ArrayList<>();
      if (!this.searching()) {
         out.addAll(FeatureManager.in(selected));
         out.removeIf(Feature::searchOnly);
      } else {
         // Name matches first, then descriptions, then modules found only through a setting.
         String q = this.query.toLowerCase(Locale.ROOT).trim();
         List<Feature> byText = new ArrayList<>();
         List<Feature> bySetting = new ArrayList<>();
         for (Feature f : FeatureManager.in(Category.ALL)) {
            if (f.name.toLowerCase(Locale.ROOT).contains(q)) {
               out.add(f);
            } else if (f.searchOnly()) {
               continue;
            } else if (this.nameMatches(f, q)) {
               byText.add(f);
            } else if (this.settingMatch(f, q) != null) {
               bySetting.add(f);
            }
         }
         out.addAll(byText);
         out.addAll(bySetting);
      }
      if (onlyOn) {
         out.removeIf(f -> !f.isEnabled());
      }
      return out;
   }

   /** Positions in content space (0,0 = top-left of the scroll area). Keeps each card's animation state. */
   private void layout() {
      this.cards.clear();
      this.cardH = Theme.get().descriptions ? CARD_H : CARD_H_SMALL;
      int cols = Math.max(1, (this.cw + GAP) / (CARD_MIN_W + GAP));
      cols = Math.min(cols, 3);
      int cardW = (this.cw - (cols - 1) * GAP) / cols;
      String q = this.query.toLowerCase(Locale.ROOT).trim();
      List<Feature> fs = this.shown();
      for (int i = 0; i < fs.size(); i++) {
         Feature f = fs.get(i);
         Card c = this.known.computeIfAbsent(f, Card::new);
         c.place(i % cols * (cardW + GAP), i / cols * (this.cardH + GAP), cardW);
         c.setting = this.searching() ? this.settingMatch(f, q) : null;
         c.settingOnly = c.setting != null && !this.nameMatches(f, q);
         this.cards.add(c);
      }
      int rows = (fs.size() + cols - 1) / cols;
      this.contentH = Math.max(0, rows * (this.cardH + GAP) - GAP);
      this.clampScroll();
   }

   private void clampScroll() {
      double max = Math.max(0, this.contentH - this.ch);
      this.scrollTo = Math.max(0.0, Math.min(this.scrollTo, max));
      this.scroll = Math.max(0.0, Math.min(this.scroll, max));
   }

   private int sy(int contentY) {
      return this.cy + contentY - (int)Math.round(this.scroll);
   }

   private boolean inContent(double mx, double my) {
      return mx >= this.cx && mx < this.cx + this.cw && my >= this.cy && my < this.cy + this.ch;
   }

   // ---------------------------------------------------------------- the settings beside the list

   private void openSettings(Card c, String setting) {
      Screen s = c.feature.createSettingsScreen(this);
      if (s == null) {
         return;
      }
      if (s instanceof FluffyScreen fs) {
         if (setting != null) {
            fs.highlight(setting);
         }
         if (fs.embeddable()) {
            this.show(c.feature, fs);
            this.place();
            return;
         }
      }
      this.minecraft.gui.setScreen(s);
   }

   private void show(Feature f, FluffyScreen settings) {
      if (this.panel != null) {
         this.panel.leave();
      }
      this.panel = settings.of(f);
      this.panelOf = f;
      this.panelOpen = true;
      this.search.setFocused(false);
      this.setFocused(null);
   }

   /** Slides the settings away again. */
   void closeSettings(FluffyScreen s) {
      if (s == this.panel && this.panelOpen) {
         s.leave();
         this.panelOpen = false;
      }
   }

   private void moveSlide() {
      float to = this.panelOpen ? 1.0F : 0.0F;
      if (this.slide == to) {
         return;
      }
      float step = Theme.get().animations ? this.dt / 0.2F : 1.0F;
      this.slide = to > this.slide ? Math.min(1.0F, this.slide + step) : Math.max(0.0F, this.slide - step);
      if (this.slide == 0.0F) {
         this.panel = null;
         this.panelOf = null;
      }
      this.placeContent();
   }

   private int panelShift() {
      return this.panelW - Math.round(this.panelW * FluffyScreen.ease(this.slide));
   }

   private boolean overPanel(double mx, double my) {
      return this.panel != null && Ui.in(mx, my, this.wx + this.ww - this.panelW + this.panelShift(), this.wy, this.panelW, this.wh);
   }

   // ---------------------------------------------------------------- categories

   private int catY(int i) {
      return this.wy + CAT_TOP + i * this.rowH - (int)Math.round(this.catScroll);
   }

   /** Height available to the category list, above the bottom buttons. */
   private int catAreaH() {
      return Math.max(20, this.wh - CAT_TOP - 2 * BTN_H - 17);
   }

   private int catContentH() {
      return Category.values().length * this.rowH;
   }

   private boolean catOverflow() {
      return this.catContentH() > this.catAreaH();
   }

   private void clampCatScroll() {
      this.catScroll = Math.max(0.0, Math.min(this.catScroll, Math.max(0, this.catContentH() - this.catAreaH())));
   }

   private int catAt(double mx, double my) {
      if (!Ui.in(mx, my, this.wx + 6, this.wy + CAT_TOP, SIDEBAR_W - 12, Math.min(this.catAreaH(), this.catContentH()))) {
         return -1;
      }
      int i = (int)Math.floor((my - this.catY(0)) / this.rowH);
      return i >= 0 && i < Category.values().length ? i : -1;
   }

   private static int onCount(List<Feature> fs) {
      int n = 0;
      for (Feature f : fs) {
         if (!f.searchOnly() && f.isEnabled()) {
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
      this.moveSlide();
      if (Math.abs(this.scrollTo - this.scroll) < 0.4) {
         this.scroll = this.scrollTo;
      } else {
         this.scroll += (this.scrollTo - this.scroll) * Theme.lerp(this.dt, 20.0F);
      }
      Theme.dim(g, this.width, this.height);
      Theme.panel(g, this.wx, this.wy, this.ww, this.wh);
      // The sidebar and the settings are rounded with the window on the outside and straight on the inside.
      int r = Theme.radius() + 1;
      g.enableScissor(this.wx + 1, this.wy + 1, this.wx + SIDEBAR_W, this.wy + this.wh - 1);
      Draw.roundFill(g, this.wx + 1, this.wy + 1, SIDEBAR_W + r + 2, this.wh - 2, r, Theme.fade(Theme.sunken(), 0.75F));
      g.disableScissor();
      if (this.panel != null) {
         int x = this.wx + this.ww - this.panelW + this.panelShift();
         g.enableScissor(x, this.wy + 1, this.wx + this.ww - 1, this.wy + this.wh - 1);
         Draw.roundFill(g, this.wx + this.ww - this.panelW - r - 2, this.wy + 1, this.panelW + r + 1, this.wh - 2, r, Theme.fade(Theme.side(), Theme.get().background == Theme.GLASS ? 1.0F : 0.75F));
         g.disableScissor();
      }
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      boolean free = this.resizing == 0 && !this.overPanel(mx, my) && (this.panel == null || this.panel.openDropdown == null);
      int lx = free ? mx : -999;
      int ly = free ? my : -999;
      this.drawSidebar(g, lx, ly);
      this.drawHeader(g, lx, ly);
      super.extractRenderState(g, mx, my, partialTick);
      Card tip = this.drawContent(g, lx, ly);
      if (this.panel != null) {
         int shift = this.panelShift();
         int x = this.wx + this.ww - this.panelW + shift;
         boolean moving = shift != 0;
         if (moving) {
            g.enableScissor(x, this.wy, this.wx + this.ww - 1, this.wy + this.wh);
            g.pose().pushMatrix();
            g.pose().translate(shift, 0);
         }
         this.panel.frame(this.dt);
         this.panel.extractRenderState(g, this.resizing == 0 ? mx - shift : -999, this.resizing == 0 ? my : -999, partialTick);
         if (moving) {
            g.pose().popMatrix();
            g.disableScissor();
         }
      }
      this.drawEdges(g, mx, my);
      if (tip != null) {
         this.drawTip(g, tip, mx, my);
      }
   }

   /** Accent marks on the edges you can drag to resize. */
   private void drawEdges(GuiGraphicsExtractor g, int mx, int my) {
      int e = this.resizing != 0 ? this.resizing : this.edgeAt(mx, my);
      if (e == 0) {
         return;
      }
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
      if ((e & 16) != 0) {
         int x = this.wx + this.ww - this.panelW;
         g.fill(x, this.wy + 1, x + 1, this.wy + this.wh - 1, col);
      }
   }

   private void drawSidebar(GuiGraphicsExtractor g, int mx, int my) {
      Font f = this.font;
      int x = this.wx + 13;
      PixelIcons.CAT.draw(g, x, this.wy + 14, Theme.accent());
      Fonts.title(g, f, "Fluffy-Addons", x + 19, this.wy + 11, 1.0F, FluffyScreen.TEXT);
      String status = FluffyScreen.fit(f, FluffyAddons.version() + ", " + status(), SIDEBAR_W - 38);
      Fonts.text(g, f, status, x + 19, this.wy + 22, Updater.state() == Updater.State.FAILED ? Ui.BAD : this.overStatus(mx, my) ? FluffyScreen.TEXT : LABEL, false);
      int hovered = this.catAt(mx, my);
      Category[] cats = Category.values();
      int view = Math.min(this.catAreaH(), this.catContentH());
      boolean icons = Theme.get().categoryIcons;
      boolean counts = Theme.get().categoryCounts;
      g.enableScissor(this.wx, this.wy + CAT_TOP, this.wx + SIDEBAR_W, this.wy + CAT_TOP + view);
      for (int i = 0; i < cats.length; i++) {
         Category c = cats[i];
         int y = this.catY(i);
         boolean sel = c == selected && !this.searching();
         this.catHover[i] += ((i == hovered ? 1.0F : 0.0F) - this.catHover[i]) * Theme.lerp(this.dt, 18.0F);
         if (y + this.rowH < this.wy + CAT_TOP || y > this.wy + CAT_TOP + view) {
            continue;
         }
         int rx = this.wx + 6;
         int rw = SIDEBAR_W - 12;
         if (sel) {
            Draw.roundFill(g, rx, y, rw, this.rowH, Math.min(Theme.radius(), 5), Theme.cardHover());
         } else if (this.catHover[i] > 0.01F) {
            Draw.roundFill(g, rx, y, rw, this.rowH, Math.min(Theme.radius(), 5), FluffyScreen.alpha(0x12E4DCFF, this.catHover[i]));
         }
         if (icons) {
            icon(c).centered(g, x - 1, y, 11, this.rowH, c.color);
         }
         int ty = y + (this.rowH - 7) / 2;
         Fonts.text(g, f, c.displayName, icons ? x + 16 : x, ty, sel || i == hovered ? FluffyScreen.TEXT : LABEL, false);
         int on = counts ? onCount(FeatureManager.in(c)) : 0;
         if (on > 0) {
            String count = Integer.toString(on);
            Fonts.text(g, f, count, this.wx + SIDEBAR_W - 13 - Fonts.width(f, count), ty, FluffyScreen.ACCENT, false);
         }
      }
      g.disableScissor();
      Ui.scrollbar(g, this.wx + SIDEBAR_W - 4, this.wy + CAT_TOP, view, this.catContentH(), this.catScroll);
      // The update button is always there; it stands out only while an update waits.
      boolean waiting = this.updateWaiting();
      int[] u = this.updateBox();
      String s = switch (Updater.state()) {
         case AVAILABLE -> "Update to " + Updater.latestVersion();
         case READY -> "Restart to update";
         case DOWNLOADING -> "Downloading...";
         case CHECKING -> "Checking...";
         case UP_TO_DATE -> "Up to date";
         case FAILED -> "Check failed";
         case IDLE -> "Check updates";
      };
      Ui.button(g, f, u[0], u[1], u[2], BTN_H, s, PixelIcons.DOWNLOAD, over(u, mx, my), waiting);
      int[] eb = this.editBox();
      Ui.button(g, f, eb[0], eb[1], eb[2], BTN_H, "Edit GUI", PixelIcons.LAYOUT, over(eb, mx, my), !waiting);
      int[] sb = this.settingsBox();
      Ui.iconButton(g, sb[0], sb[1], BTN_H, PixelIcons.GEAR, over(sb, mx, my), true);
      int[] cb = this.changelogBox();
      Ui.iconButton(g, cb[0], cb[1], BTN_H, PixelIcons.LOG, over(cb, mx, my), true);
   }

   private static final PixelIcons[] ICONS = new PixelIcons[Category.values().length];

   /** The category's picture: the icon with the same name. */
   static PixelIcons icon(Category c) {
      PixelIcons p = ICONS[c.ordinal()];
      if (p == null) {
         try {
            p = PixelIcons.valueOf(c.name());
         } catch (IllegalArgumentException e) {
            p = PixelIcons.MISC;
         }
         ICONS[c.ordinal()] = p;
      }
      return p;
   }

   private static String status() {
      return switch (Updater.state()) {
         case AVAILABLE -> "update ready";
         case DOWNLOADING -> "downloading";
         case READY -> "restart";
         case CHECKING -> "checking";
         case UP_TO_DATE -> "newest";
         case FAILED -> "check failed";
         default -> "check";
      };
   }

   /** An update waits to be installed. */
   private boolean updateWaiting() {
      Updater.State s = Updater.state();
      return s == Updater.State.AVAILABLE || s == Updater.State.READY || s == Updater.State.DOWNLOADING;
   }

   private boolean overStatus(double mx, double my) {
      return Ui.in(mx, my, this.wx + 10, this.wy + 8, SIDEBAR_W - 20, 24);
   }

   /** Button spots in the sidebar: {x, y, w}. */
   private int[] editBox() {
      return new int[]{this.wx + 7, this.wy + this.wh - 7 - BTN_H, SIDEBAR_W - 14 - 2 * (BTN_H + 3)};
   }

   private int[] updateBox() {
      return new int[]{this.wx + 7, this.wy + this.wh - 11 - 2 * BTN_H, SIDEBAR_W - 14};
   }

   private int[] settingsBox() {
      return new int[]{this.wx + SIDEBAR_W - 7 - 2 * BTN_H - 3, this.wy + this.wh - 7 - BTN_H, BTN_H};
   }

   private int[] changelogBox() {
      return new int[]{this.wx + SIDEBAR_W - 7 - BTN_H, this.wy + this.wh - 7 - BTN_H, BTN_H};
   }

   private static boolean over(int[] b, double mx, double my) {
      return Ui.in(mx, my, b[0], b[1], b[2], BTN_H);
   }

   private static void clickUpdate() {
      switch (Updater.state()) {
         case AVAILABLE -> Updater.downloadAndInstallAsync();
         case READY -> Updater.restartNow();
         case CHECKING, DOWNLOADING -> {
         }
         default -> Updater.checkAsync();
      }
   }

   private void drawHeader(GuiGraphicsExtractor g, int mx, int my) {
      Fonts.title(g, this.font, this.heading(), this.cx, this.wy + 14, 1.5F, FluffyScreen.TEXT);
      int on = 0;
      for (Card c : this.cards) {
         if (c.feature.isEnabled()) {
            on++;
         }
      }
      int fx = this.filterX();
      String sub = this.cards.size() + (this.cards.size() == 1 ? " module, " : " modules, ") + on + " on";
      int sx = this.cx + this.headTitleW + 8;
      if (sx + Fonts.width(this.font, sub) + 8 <= fx) {
         Fonts.text(g, this.font, sub, sx, this.wy + 18, LABEL, false);
      }
      Ui.seg(g, this.font, fx, this.wy + 10, Ui.segWidth(this.font, FILTER), SEARCH_H, FILTER, onlyOn ? 1 : 0, mx, my);
      Ui.search(g, this.searchX(), this.wy + 10, this.searchW(), SEARCH_H, this.search.isFocused());
   }

   /** Draws the rows; returns the one whose full description should show. */
   private Card drawContent(GuiGraphicsExtractor g, int mx, int my) {
      Font f = this.font;
      g.enableScissor(this.cx - 3, this.cy - 1, this.cx + this.cw + 3, this.cy + this.ch + 1);
      boolean inside = this.inContent(mx, my);
      float k = Theme.lerp(this.dt, 14.0F);
      float kh = Theme.lerp(this.dt, 18.0F);
      boolean details = this.cardH == CARD_H;
      int radius = Theme.radius();
      Card tip = null;
      for (Card c : this.cards) {
         boolean on = c.feature.isEnabled();
         c.lit += ((on ? 1.0F : 0.0F) - c.lit) * k;
         int x = this.cx + c.x;
         int y = this.sy(c.y);
         if (y + this.cardH < this.cy - 1 || y > this.cy + this.ch + 1) {
            c.hover = 0.0F;
            continue;
         }
         boolean hover = inside && mx >= x && mx < x + c.w && my >= y && my < y + this.cardH;
         boolean current = this.panelOpen && c.feature == this.panelOf;
         c.hover += ((hover ? 1.0F : 0.0F) - c.hover) * kh;
         if (hover) {
            if (c.hoverSince == 0L) {
               c.hoverSince = System.currentTimeMillis();
            }
         } else {
            c.hoverSince = 0L;
         }
         float l = c.lit;
         float bright = current ? 1.0F : Math.max(l, c.hover);
         drawCard(g, x, y, c.w, this.cardH, l, current ? 1.0F : c.hover);
         if (current) {
            Draw.roundOutline(g, x, y, c.w, this.cardH, radius, Theme.accent());
         }
         int sx = x + c.w - 8 - Theme.SWITCH_W;
         Theme.toggle(g, sx, y + (this.cardH - Theme.SWITCH_H) / 2, l);
         int textW = sx - 6 - (c.hasSettings ? GEAR_W : 0) - (x + 8);
         if (c.hasSettings) {
            boolean gear = hover && this.overGear(c, x, y, mx, my);
            int gx = sx - GEAR_W;
            if (gear) {
               Draw.roundFill(g, gx, y + (this.cardH - 17) / 2, 17, 17, Math.min(radius, 5), Theme.raised());
            }
            PixelIcons.GEAR.centered(g, gx, y, 17, this.cardH, gear || current ? FluffyScreen.TEXT : Theme.mix(0xFF7D7590, FluffyScreen.TEXT_DIM, bright));
         }
         c.fit(f, textW, details);
         int ty = details ? y + 7 : y + (this.cardH - 7) / 2;
         Fonts.text(g, f, c.title, x + 8, ty, Theme.mix(0xFFC6BFD6, FluffyScreen.TEXT, bright), false);
         // Without descriptions the setting that was found stands beside the name instead.
         if ((this.searching() || selected == Category.ALL) && (details || c.setting == null)) {
            int tx = x + 8 + Fonts.width(f, c.title) + 6;
            String cat = c.feature.category.displayName;
            if (tx + Fonts.width(f, cat) <= x + 8 + textW) {
               Fonts.text(g, f, cat, tx, ty, FluffyScreen.alpha(c.feature.category.color, 0.85F), false);
            }
         }
         if (details) {
            boolean set = c.setting != null;
            Fonts.text(g, f, set ? c.settingLine : c.line, x + 8, y + 19, set ? Theme.accentLight() : FluffyScreen.TEXT_DIM, false);
         } else if (c.setting != null) {
            int tx = x + 8 + Fonts.width(f, c.title) + 6;
            Fonts.text(g, f, FluffyScreen.fit(f, c.settingLine, x + 8 + textW - tx), tx, ty, Theme.accentLight(), false);
         }
         if (hover && c.cut && System.currentTimeMillis() - c.hoverSince >= 900L) {
            tip = c;
         }
      }
      if (this.cards.isEmpty()) {
         String none = this.searching() ? "Nothing matches \"" + this.query + "\"" : onlyOn ? "Nothing here is turned on" : "No modules here yet";
         Fonts.text(g, f, none, this.cx + (this.cw - Fonts.width(f, none)) / 2, this.cy + 40, FluffyScreen.TEXT_DIM, false);
      }
      g.disableScissor();
      Ui.scrollbar(g, this.cx + this.cw + 6, this.cy, this.ch, this.contentH, this.scroll);
      return tip;
   }

   /** The whole description of a row where it was cut short. */
   private void drawTip(GuiGraphicsExtractor g, Card c, int mx, int my) {
      Font f = this.font;
      List<String> lines = Ui.wrap(f, c.feature.description, 190, 8);
      int tw = 0;
      for (String ln : lines) {
         tw = Math.max(tw, Fonts.width(f, ln));
      }
      int th = lines.size() * 10 + 10;
      int tx = Math.min(mx + 10, this.width - tw - 18);
      int ty = Math.min(my + 10, this.height - th - 4);
      g.nextStratum();
      Theme.popup(g, tx, ty, tw + 14, th);
      for (int i = 0; i < lines.size(); i++) {
         Fonts.text(g, f, lines.get(i), tx + 7, ty + 6 + i * 10, FluffyScreen.TEXT, false);
      }
   }

   /** The gear and a little space around it, left of the switch. */
   private boolean overGear(Card c, int x, int y, double mx, double my) {
      int sx = x + c.w - 8 - Theme.SWITCH_W;
      return mx >= sx - GEAR_W && mx < sx - 2 && my >= y && my < y + this.cardH;
   }

   /** A module row's body in the menu's style: a flat tone, tinted in the accent when on (lit 0-1). */
   static void drawCard(GuiGraphicsExtractor g, int x, int y, int w, int h, float lit, float hover) {
      int r = Theme.radius();
      Theme.StyleDef st = Theme.styleDef();
      int body = Theme.mix(Theme.mix(st.body(), Theme.accent(st.onAlpha()), st.onMix() * lit), st.bodyHover(), hover * (1.0F - 0.5F * lit));
      Draw.roundFill(g, x, y, w, h, r, body);
      if (st.glow() && (lit > 0.02F || hover > 0.02F)) {
         Draw.roundOutline(g, x - 1, y - 1, w + 2, h + 2, r + 1, FluffyScreen.alpha(lit > 0.5F ? Theme.accent(0.30F) : 0x18FFFFFF, Math.max(lit, hover)));
      }
      int off = Theme.mix(st.outline(), st.outlineHover(), hover);
      int outline = st.outlineOn() <= 0.0F ? off : Theme.mix(off, Theme.mix(Theme.accent(st.outlineOn()), Theme.accentLight(), hover * 0.5F), lit);
      if ((outline >>> 24) != 0) {
         Draw.roundOutline(g, x, y, w, h, r, outline);
      }
      if (st.bar() && lit > 0.02F) {
         int in = Math.min(r, 3) + 1;
         g.fill(x + 1, y + in, x + 3, y + h - in, Theme.accent(lit));
      }
   }

   // ---------------------------------------------------------------- input

   private boolean panelTakes(double mx, double my) {
      return this.panel != null && this.panelOpen && (this.panel.openDropdown != null || this.overPanel(mx, my));
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
      double mx = e.x();
      double my = e.y();
      boolean popup = this.panel != null && this.panel.openDropdown != null;
      int edge = Keys.button(e) == 0 && !popup ? this.edgeAt(mx, my) : 0;
      if (edge != 0) {
         this.resizing = edge;
         this.resizeX = mx;
         this.resizeY = my;
         this.resizeW = edge == 16 ? this.panelW : this.ww;
         this.resizeH = this.wh;
         return true;
      }
      if (this.panelTakes(mx, my)) {
         this.search.setFocused(false);
         this.setFocused(null);
         Feature edited = this.panelOf;
         boolean wasSearchOnly = edited.searchOnly();
         this.panel.mouseClicked(e, doubleClick);
         if (wasSearchOnly != edited.searchOnly()) this.layout();
         return true;
      }
      if (this.panel != null && this.panel.wantsKeys()) {
         // A click outside ends typing in the settings.
         this.panel.typing = null;
         this.panel.listening = null;
         this.panel.syncTextInput();
      }
      // The whole drawn box is the search bar, not just the (smaller) text box inside it.
      if (Ui.in(mx, my, this.searchX(), this.wy + 10, this.searchW(), SEARCH_H)) {
         this.setFocused(this.search);
         this.search.setFocused(true);
         if (Keys.button(e) == 1) {
            this.search.setValue("");
         } else if (mx >= this.search.getX()) {
            this.search.mouseClicked(e, doubleClick);
         }
         return true;
      }
      if (super.mouseClicked(e, doubleClick)) {
         return true;
      }
      this.search.setFocused(false);
      this.setFocused(null);
      int pick = Ui.segAt(this.font, this.filterX(), this.wy + 10, Ui.segWidth(this.font, FILTER), SEARCH_H, FILTER, mx, my);
      if (pick >= 0) {
         onlyOn = pick == 1;
         this.scroll = this.scrollTo = 0.0;
         this.layout();
         return true;
      }
      if (over(this.changelogBox(), mx, my)) {
         this.minecraft.gui.setScreen(new ChangelogScreen(this));
         return true;
      }
      if (over(this.settingsBox(), mx, my)) {
         this.minecraft.gui.setScreen(new MenuSettingsScreen(this));
         return true;
      }
      if (over(this.editBox(), mx, my)) {
         this.minecraft.gui.setScreen(new com.fluffyaddons.core.hud.HudEditorScreen(this));
         return true;
      }
      if (over(this.updateBox(), mx, my) || this.overStatus(mx, my)) {
         clickUpdate();
         return true;
      }
      int cat = this.catAt(mx, my);
      if (cat >= 0) {
         selected = Category.values()[cat];
         this.scroll = this.scrollTo = 0.0;
         if (this.searching()) {
            this.search.setValue("");
         }
         this.placeContent();
         return true;
      }
      if (this.inContent(mx, my)) {
         for (Card c : this.cards) {
            int x = this.cx + c.x;
            int y = this.sy(c.y);
            if (!Ui.in(mx, my, x, y, c.w, this.cardH)) {
               continue;
            }
            boolean gear = c.hasSettings && this.overGear(c, x, y, mx, my);
            // Found only through a setting: clicking the row (not its switch) goes straight to that setting.
            boolean toSetting = c.settingOnly && c.hasSettings && mx < x + c.w - 8 - Theme.SWITCH_W - 2;
            if (gear || toSetting || Keys.button(e) == 1 && c.hasSettings) {
               if (this.panelOpen && this.panelOf == c.feature && !toSetting) {
                  this.closeSettings(this.panel);
               } else {
                  this.openSettings(c, c.setting);
               }
            } else if (Keys.button(e) == 0) {
               c.feature.setEnabled(!c.feature.isEnabled());
            }
            return true;
         }
      }
      return false;
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      if (this.resizing == 16) {
         Theme.get().settingsW = Math.max(205, Math.min(this.ww - SIDEBAR_W - EDGE * 2 - 120, this.resizeW - (int)Math.round(e.x() - this.resizeX)));
         this.place();
         return true;
      }
      if (this.resizing != 0) {
         // The window stays centred, so it grows by twice the drag to keep the edge under the mouse.
         Theme.Config t = Theme.get();
         int ddx = (int)Math.round((e.x() - this.resizeX) * 2);
         int ddy = (int)Math.round((e.y() - this.resizeY) * 2);
         t.menuW = this.ww;
         t.menuH = this.wh;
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
      if (this.panel != null && this.panel.mouseDragged(e, dx, dy)) {
         return true;
      }
      return super.mouseDragged(e, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      if (this.resizing != 0) {
         this.resizing = 0;
         Theme.save();
         return true;
      }
      if (this.panel != null) {
         this.panel.mouseReleased(e);
      }
      return super.mouseReleased(e);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      if (this.panelTakes(mx, my)) {
         this.panel.mouseScrolled(mx, my, sx, sy);
         return true;
      }
      if (mx >= this.wx + SIDEBAR_W && this.inContent(this.cx + 1, my) && mx < this.wx + this.ww) {
         this.scrollTo -= sy * (this.cardH + GAP);
         this.clampScroll();
         return true;
      }
      if (this.catOverflow() && Ui.in(mx, my, this.wx, this.wy + CAT_TOP, SIDEBAR_W, this.catAreaH())) {
         this.catScroll -= sy * this.rowH * 2;
         this.clampCatScroll();
         return true;
      }
      return super.mouseScrolled(mx, my, sx, sy);
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      if (this.panel != null && this.panelOpen && this.panel.wantsKeys()) {
         return this.panel.keyPressed(e);
      }
      if (e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_F && (e.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
         this.setFocused(this.search);
         this.search.setFocused(true);
         return true;
      }
      return super.keyPressed(e);
   }

   @Override
   public boolean charTyped(CharacterEvent e) {
      if (this.panel != null && this.panelOpen && this.panel.wantsKeys()) {
         return this.panel.charTyped(e);
      }
      return super.charTyped(e);
   }

   @Override
   public void tick() {
      super.tick();
      if (this.panel != null && this.panelOpen) {
         this.panel.tick();
      }
   }

   @Override
   public void removed() {
      this.remember();
      if (this.panel != null && this.panelOpen) {
         this.panel.leave();
      }
      super.removed();
   }

   @Override
   public void onClose() {
      this.minecraft.gui.setScreen(this.parent);
   }

   private static final class Card {
      final Feature feature;
      final boolean hasSettings;
      int x;
      int y;
      int w;
      float hover;
      float lit;
      /** The texts cut to the row's width, worked out once instead of every frame. */
      String title = "";
      String line = "";
      String settingLine = "";
      private int fitW = -1;
      private int fitFont = -1;
      private String fitSetting;
      /** The description doesn't fit on its line. */
      boolean cut;
      /** Setting that matched the search, or null. */
      String setting;
      /** True when the module was found only through {@link #setting}. */
      boolean settingOnly;
      /** When the mouse started hovering this card (0 = not hovered). */
      long hoverSince;

      Card(Feature feature) {
         this.feature = feature;
         this.hasSettings = feature.createSettingsScreen(null) != null;
         this.lit = feature.isEnabled() ? 1.0F : 0.0F;
      }

      void place(int x, int y, int w) {
         this.x = x;
         this.y = y;
         this.w = w;
      }

      void fit(Font f, int width, boolean details) {
         int font = Fonts.active();
         if (this.fitW == width && this.fitFont == font && this.fitSetting == this.setting) {
            return;
         }
         this.fitFont = font;
         this.fitW = width;
         this.fitSetting = this.setting;
         this.title = FluffyScreen.fit(f, Draw.title(this.feature.name), width);
         this.line = details ? FluffyScreen.fit(f, this.feature.description, width) : "";
         this.cut = !this.line.equals(this.feature.description);
         this.settingLine = this.setting == null ? "" : FluffyScreen.fit(f, "Setting: " + this.setting, width);
      }
   }
}
