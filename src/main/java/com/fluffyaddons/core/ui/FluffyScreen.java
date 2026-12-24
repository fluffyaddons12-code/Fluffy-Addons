package com.fluffyaddons.core.ui;

import com.fluffyaddons.core.opts.SoundOptions;
import com.fluffyaddons.core.util.Keys;

import com.fluffyaddons.core.Feature;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Shared look for every Fluffy-Addons settings screen: a window of rows (toggles, sliders, dropdowns, links) under the
 * module's name, its on/off switch and what it does, with Reset/Done at the bottom and an optional card on the right
 * (e.g. a live preview). Module settings screens extend this and add their rows in {@link #buildRows()}. The mod menu
 * shows the same screen beside its module list (see {@link #embed}).
 */
public abstract class FluffyScreen extends FluffyBaseScreen {
   public static final int PANEL = 0xF0000000;
   public static final int BORDER = 0x40FFFFFF;
   public static final int ROW = 0x12E4DCFF;
   /** Theme-driven; updated every frame by {@link Theme#refresh()}. */
   public static int HOVER = 0x4D845EF7;
   public static int ENABLED = 0x29845EF7;
   public static final int TEXT = 0xFFF2EEF9;
   public static final int TEXT_DIM = 0xFFA9A1BA;
   /** Labels and hints that should stay in the background. */
   public static final int TEXT_MUTED = 0xFF857D99;
   public static int ACCENT = 0xFFC9BCFB;
   public static final int BG = 0xFF050A0C;

   /** Panel width; set from Menu Settings' saved size each time a screen lays out (drag the panel's edge to change it). */
   protected static int PANEL_W = 270;
   protected static final int DEFAULT_W = 270;
   protected static final int DEFAULT_H = 340;
   protected static final int ROW_H = 22;
   protected static final int GAP = 1;
   protected static final int PAD = 6;
   protected static final int HEADER = Ui.HEAD;
   /** Space the Reset / Done row takes under the list. */
   private static final int FOOTER = ROW_H + 6;
   protected static final int CARD_GAP = 12;

   protected final Screen parent;
   protected final List<Row> rows = new ArrayList<>();
   private Buttons buttons;
   protected Dropdown openDropdown;
   private Dropdown closingDropdown;
   private float openAnim;
   private float closeAnim;
   private Row dragging;
   /** Something changed that moves the rows (a choice list got other options). */
   private boolean relayout;
   private long lastFrame = System.nanoTime();
   protected float dt;
   private double mouseX;
   private double mouseY;
   protected int px;
   protected int py;
   protected int panelH;
   /** This screen's own width; {@link #PANEL_W} belongs to whichever was laid out last. */
   private int panelW;
   private int headH = HEADER;
   protected int cardX;
   private int listTop;
   private int listH;
   private int contentH;
   private double scroll;
   /** Where the list is scrolling to; it glides there. */
   private double scrollTo;
   /** Edge being dragged to resize the panel: bit 1 = left/right, bit 2 = bottom; sign of the drag in resizeDir. */
   private int resizing;
   private int resizeDirX;
   private double resizeX;
   private double resizeY;
   private int resizeW;
   private int resizeH;

   protected FluffyScreen(String title, Screen parent) {
      super(Component.literal(title), parent);
      this.parent = parent;
   }

   /** Row label to point out when the screen opens (set by menu search), or null. */
   private String highlight;
   private boolean highlightScrolled;
   private long highlightAt;

   /** Scrolls to the row with this label when the screen opens and pulses an outline around it. */
   public FluffyScreen highlight(String label) {
      this.highlight = label;
      this.highlightScrolled = false;
      return this;
   }

   /** Labels of this screen's rows, built without showing it. Used by menu search. */
   public List<String> rowLabels() {
      List<String> out = new ArrayList<>();
      try {
         this.rows.clear();
         this.allRows();
         for (Row r : this.rows) {
            String l = r.label == null ? "" : r.label.trim();
            if (!l.isEmpty() && !l.equalsIgnoreCase("Enabled") && !out.contains(l)) {
               out.add(l);
            }
         }
      } catch (Throwable ignored) {
         // Some screens need the game state to build; search just skips what it can't read.
      }
      this.rows.clear();
      return out;
   }

   /** Add this screen's rows with {@code rows.add(...)}. The button row is added after. */
   protected abstract void buildRows();

   /** The module whose shared sound sliders this screen shows, or null. */
   protected String soundModule() {
      return SoundOptions.byName(this.title.getString());
   }

   /** The module's own switch, taken out of the list and shown beside its name. */
   private Toggle power;
   /** The module this screen belongs to, or null; its description stands under the name. */
   private Feature module;
   private boolean moduleKnown;
   private List<String> about = List.of();
   /** The name's font size and text, so a long name still fits beside the switch. */
   private float headingSize = Ui.H1;
   private String heading = "";
   private int fontUsed = -1;

   private Feature module() {
      if (!this.moduleKnown) {
         this.moduleKnown = true;
         String name = this.title.getString();
         for (Feature f : com.fluffyaddons.core.FeatureManager.all()) {
            if (f.name.equalsIgnoreCase(name)) {
               this.module = f;
               break;
            }
         }
      }
      return this.module;
   }

   /** Tells the screen its module, for screens named differently. */
   public FluffyScreen of(Feature f) {
      this.module = f;
      this.moduleKnown = true;
      return this;
   }

   /** One or two sentences under the title, or "". */
   protected String about() {
      Feature f = this.module();
      return f == null ? "" : f.description;
   }

   private void allRows() {
      this.power = null;
      this.buildRows();
      if (!this.rows.isEmpty() && this.rows.getFirst() instanceof Toggle t && "Enabled".equalsIgnoreCase(t.label)) {
         this.power = t;
         this.rows.removeFirst();
      }
      String module = this.soundModule();
      if (module != null) {
         SoundOptions.rows(this, this.rows, module);
      }
   }

   private void saveAll() {
      this.save();
      if (this.soundModule() != null) {
         SoundOptions.save();
      }
   }

   /** Against the right edge instead of centred, for screens that leave the game visible beside them. */
   protected boolean dockRight() {
      return false;
   }

   /** Width of the card on the right, or 0 for none. */
   protected int cardWidth() {
      return 0;
   }

   protected void drawCard(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
   }

   /** How to use the screen, after what the module does, or "". */
   protected String headerHint() {
      return "";
   }

   /** Called when the screen closes. Save settings here. */
   protected void save() {
   }

   /** Restores defaults. Return false (the default) to hide the Reset button. */
   protected boolean reset() {
      return false;
   }

   protected boolean canReset() {
      return false;
   }

   /** Rebuilds the rows, e.g. after Reset swapped out the objects they point at. */
   protected void rebuild() {
      this.init();
   }

   /** Set when shown inside another screen (Tabs layout): drawn at embedX/embedY, no dim, no backdrop, no card. */
   boolean embedded;
   int embedX;
   int embedY;
   int embedW;
   int embedH;
   /** The mod menu this screen is shown in, or null. */
   private FluffyMenuScreen host;

   /** Whether the mod menu can show this screen beside its list. The others open as their own window. */
   boolean embeddable() {
      return this.cardWidth() == 0 && !this.dockRight();
   }

   /** Lays this screen out inside the mod menu. */
   void embed(FluffyMenuScreen host, int x, int y, int w, int h) {
      this.embedded = true;
      this.host = host;
      this.embedX = x;
      this.embedY = y;
      this.embedW = w;
      this.embedH = h;
      this.width = host.width;
      this.height = host.height;
      if (this.buttons == null) {
         this.init();
      } else {
         this.place();
         this.layout();
      }
   }

   /** Behind the panels: a light tint so the game stays visible around the window. */
   protected void drawScreenBackground(GuiGraphicsExtractor g) {
      if (this.embedded) {
         return;
      }
      Theme.dim(g, this.width, this.height);
   }

   /** Fills a panel's area with the menu background chosen in Settings. */
   protected void panelBackdrop(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      Theme.panel(g, x, y, w, h);
   }

   @Override
   protected void init() {
      this.rows.clear();
      this.openDropdown = null;
      this.closingDropdown = null;
      this.allRows();
      this.buttons = new Buttons();
      this.place();

      if (this.highlight != null && !this.highlightScrolled) {
         this.highlightScrolled = true;
         this.highlightAt = System.currentTimeMillis();
         for (int i = 0; i < this.rows.size(); i++) {
            if (this.rows.get(i).label != null && this.rows.get(i).label.trim().equalsIgnoreCase(this.highlight)) {
               int top = 0;
               for (int j = 0; j < i; j++) {
                  top += this.rows.get(j).pitch();
               }
               double target = top - (this.listH - ROW_H) / 2.0;
               this.scroll = this.scrollTo = Math.max(0.0, Math.min(target, Math.max(0, this.contentH - this.listH)));
               break;
            }
         }
      }
      this.layout();
   }

   /** Panel size and position from the saved size; the panel grows around the screen's centre. */
   private void place() {
      Theme.Config tc = Theme.get();
      this.fontUsed = Fonts.active();
      int card = this.embedded ? 0 : this.cardWidth();
      int cardSpace = card > 0 ? CARD_GAP + card : 0;
      PANEL_W = this.embedded ? this.embedW : Math.max(220, Math.min(Math.min(520, this.width - 8 - cardSpace), tc.settingsW > 0 ? tc.settingsW : DEFAULT_W));
      this.panelW = PANEL_W;
      this.placeHead();
      int targetH = tc.settingsH > 0 ? tc.settingsH : DEFAULT_H;
      this.contentH = 0;
      for (Row r : this.rows) {
         r.w = this.panelW - 2 * PAD;
         r.measure();
         this.contentH += r.pitch();
      }
      int avail = this.embedded ? this.embedH : this.dockRight() ? this.height - 8 : Math.min(this.height - 20, Math.max(140, targetH));
      int maxList = Math.max(ROW_H + GAP, avail - this.headH - FOOTER - Ui.PAD);
      this.listH = this.embedded ? maxList : Math.min(this.contentH, maxList);
      this.panelH = this.headH + this.listH + FOOTER + Ui.PAD;
      // Fixed anchor: the panel's top-left never moves when rows are added/removed or the side card shows/hides.
      int total = PANEL_W + cardSpace;
      this.px = Math.max(4, (this.width - total) / 2);
      if (this.dockRight()) {
         this.px = Math.max(4, this.width - PANEL_W - 4);
      }
      int fullH = this.headH + maxList + FOOTER + Ui.PAD;
      this.py = Math.max(4, Math.min((this.height - fullH) / 2, this.height - this.panelH - 4));
      if (this.embedded) {
         this.px = this.embedX;
         this.py = this.embedY;
      }
      this.cardX = this.px + PANEL_W + CARD_GAP;
      this.listTop = this.py + this.headH;
      this.buttons.x = this.px + Ui.PAD;
      this.buttons.y = this.listTop + this.listH + 6;
      this.buttons.w = this.panelW - 2 * Ui.PAD;
      this.buttons.h = 20;
      this.scroll = Math.max(0.0, Math.min(this.scroll, this.contentH - this.listH));
      this.scrollTo = Math.max(0.0, Math.min(this.scrollTo, this.contentH - this.listH));
   }

   /** Name, switch and description: how much room they take for the current width and font. */
   private void placeHead() {
      int right = this.headRight();
      int left = this.embedded ? Ui.PAD : Ui.PAD + (this.parent != null ? Ui.ICON + 8 : 20);
      this.heading = Draw.title(this.title.getString());
      this.headingSize = Ui.H1;
      int room = this.panelW - left - right - 6;
      while (this.headingSize > 0.85F && Fonts.titleWidth(this.font, this.heading, this.headingSize) > room) {
         this.headingSize -= 0.1F;
      }
      if (Fonts.titleWidth(this.font, this.heading, this.headingSize) > room) {
         String h = this.heading;
         while (h.length() > 1 && Fonts.titleWidth(this.font, h + "...", this.headingSize) > room) {
            h = h.substring(0, h.length() - 1);
         }
         this.heading = h.trim() + "...";
      }
      String text = this.about();
      String hint = this.headerHint();
      if (!hint.isEmpty()) {
         text = text.isEmpty() ? hint : text + (text.endsWith(".") ? " " : ". ") + hint;
      }
      this.about = text == null || text.isBlank() ? List.of() : Ui.wrap(this.font, text, this.panelW - 2 * Ui.PAD, this.height < 320 ? 2 : 3);
      this.headH = HEADER + (this.about.isEmpty() ? 0 : this.about.size() * 10 + 5);
   }

   /** Room the switch and the close button take at the right of the title. */
   private int headRight() {
      int w = Ui.PAD;
      if (this.embedded) {
         w += Ui.ICON - 3;
      }
      if (this.power != null) {
         w += Theme.SWITCH_W + (this.embedded ? 5 : 0);
      }
      return w;
   }

   private int powerX() {
      return this.px + this.panelW - Ui.PAD - Theme.SWITCH_W - (this.embedded ? Ui.ICON + 2 : 0);
   }

   private boolean overPower(double mx, double my) {
      return this.power != null && Ui.in(mx, my, this.powerX() - 3, this.py + 9, Theme.SWITCH_W + 6, Ui.ICON);
   }

   private boolean overClose(double mx, double my) {
      return this.embedded && Ui.in(mx, my, this.px + this.panelW - Ui.PAD - Ui.ICON + 3, this.py + 9, Ui.ICON, Ui.ICON);
   }

   private boolean overBack(double mx, double my) {
      return !this.embedded && this.parent != null && Ui.overBack(this.px, this.py, mx, my);
   }

   private void drawHead(GuiGraphicsExtractor g, int mx, int my) {
      boolean free = this.openDropdown == null;
      int tx = this.px + Ui.PAD;
      if (!this.embedded) {
         if (this.parent != null) {
            Ui.iconButton(g, tx, this.py + 9, Ui.ICON, PixelIcons.BACK, free && this.overBack(mx, my), true);
            tx += Ui.ICON + 8;
         } else {
            PixelIcons.CAT.draw(g, tx, this.py + 13, Theme.accent());
            tx += 20;
         }
      }
      Fonts.title(g, this.font, this.heading, tx, this.py + 13 + Math.round((Ui.H1 - this.headingSize) * 5), this.headingSize, TEXT);
      if (this.power != null) {
         this.power.y = this.py + 9;
         this.power.h = Ui.ICON;
         this.power.drawBox(g, this.powerX() + Theme.SWITCH_W - 10);
      }
      if (this.embedded) {
         Ui.iconButton(g, this.px + this.panelW - Ui.PAD - Ui.ICON + 3, this.py + 9, Ui.ICON, PixelIcons.X, free && this.overClose(mx, my), false);
      }
      for (int i = 0; i < this.about.size(); i++) {
         Fonts.text(g, this.font, this.about.get(i), this.px + Ui.PAD, this.py + HEADER - 2 + i * 10, TEXT_DIM, false);
      }
   }

   /** Which panel edges are under the mouse (bit 1 = left/right edge, bit 2 = bottom edge), 0 = none. */
   private int edgeAt(double mx, double my) {
      if (this.embedded || this.openDropdown != null || this.dockRight()) {
         return 0;
      }
      int e = 0;
      boolean rows = my >= this.py && my <= this.py + this.panelH + 3;
      if (rows && (Math.abs(mx - (this.px + PANEL_W)) <= 3 || Math.abs(mx - this.px) <= 3)) {
         e |= 1;
      }
      boolean canGrowH = this.contentH > this.listH || Theme.get().settingsH > 0;
      if (canGrowH && mx >= this.px - 3 && mx <= this.px + PANEL_W + 3 && Math.abs(my - (this.py + this.panelH)) <= 3) {
         e |= 2;
      }
      return e;
   }

   /** Thin accent marks on the edges you can drag, plus a grip in the bottom-right corner. */
   private void drawResize(GuiGraphicsExtractor g, int mx, int my) {
      if (this.embedded || this.dockRight()) {
         return;
      }
      int e = this.resizing != 0 ? this.resizing : this.edgeAt(mx, my);
      int col = Theme.accent(0.85F);
      if ((e & 1) != 0) {
         int ex = this.resizing != 0 ? (this.resizeDirX > 0 ? this.px + PANEL_W - 1 : this.px) : (Math.abs(mx - this.px) <= 3 ? this.px : this.px + PANEL_W - 1);
         g.fill(ex, this.py + 6, ex + 1, this.py + this.panelH - 6, col);
      }
      if ((e & 2) != 0) {
         g.fill(this.px + 6, this.py + this.panelH - 1, this.px + PANEL_W - 6, this.py + this.panelH, col);
      }
   }

   private void layout() {
      int y = this.listTop - (int)Math.round(this.scroll);
      for (Row r : this.rows) {
         r.x = this.px + PAD;
         r.y = y;
         r.w = this.panelW - 2 * PAD;
         y += r.pitch();
      }
   }

   /** How far down the list is, to open it there again. */
   int scrolled() {
      return (int)Math.round(this.scrollTo);
   }

   void scrollTo(int y) {
      this.scroll = this.scrollTo = Math.max(0.0, Math.min(y, this.contentH - this.listH));
      this.layout();
   }

   /** The time since the last frame, for a screen the mod menu draws. */
   void frame(float dt) {
      this.dt = dt;
   }

   private boolean inList(double mx, double my) {
      return my >= this.listTop && my < this.listTop + this.listH;
   }

   public static int alpha(int argb, float a) {
      int al = Math.round((argb >>> 24 & 0xFF) * Math.max(0.0F, Math.min(1.0F, a)));
      return al << 24 | argb & 0xFFFFFF;
   }

   public static float ease(float t) {
      t = Math.max(0.0F, Math.min(1.0F, t));
      float u = 1.0F - t;
      return 1.0F - u * u * u;
   }

   protected void openDropdownNow(Dropdown d) {
      if (this.openDropdown != null) {
         this.closingDropdown = this.openDropdown;
         this.closeAnim = this.openAnim;
      }
      this.openDropdown = d;
      this.openAnim = 0.0F;
   }

   protected void closeDropdown() {
      if (this.openDropdown != null) {
         this.closingDropdown = this.openDropdown;
         this.closeAnim = this.openAnim;
         this.openDropdown = null;
      }
   }

   @Override
   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      long now = System.nanoTime();
      this.dt = Math.min(0.1F, (float)(now - this.lastFrame) / 1.0E9F);
      this.lastFrame = now;
      Theme.refresh();
      if (this.returning) {
         return;
      }
      this.drawScreenBackground(g);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      if (this.returning) {
         this.returning = false;
         this.minecraft.gui.setScreen(this.host);
         return;
      }
      this.mouseX = mx;
      this.mouseY = my;
      super.extractRenderState(g, mx, my, partialTick);
      if (this.openDropdown != null) {
         this.openAnim = Math.min(1.0F, this.openAnim + this.dt / 0.18F);
      }
      if (this.closingDropdown != null) {
         this.closeAnim -= this.dt / 0.14F;
         if (this.closeAnim <= 0.0F) {
            this.closingDropdown = null;
         }
      }

      if (this.fontUsed != Fonts.active() || this.relayout) {
         this.relayout = false;
         this.place();
      }
      if (!this.embedded) {
         this.panelBackdrop(g, this.px, this.py, PANEL_W, this.panelH);
      }
      if (Math.abs(this.scrollTo - this.scroll) < 0.4) {
         this.scroll = this.scrollTo;
      } else {
         this.scroll += (this.scrollTo - this.scroll) * Theme.lerp(this.dt, 20.0F);
      }
      this.drawHead(g, mx, my);

      boolean overList = this.openDropdown != null && this.openDropdown.hoveredItem(mx, my) >= 0;
      this.layout();
      g.enableScissor(this.px, this.listTop, this.px + PANEL_W, this.listTop + this.listH);
      for (Row r : this.rows) {
         boolean hover = this.dragging == r || this.dragging == null && !overList && this.inList(mx, my) && r.contains(mx, my);
         r.tickHover(hover && !r.locked.getAsBoolean());
         if (r.y + r.h >= this.listTop && r.y < this.listTop + this.listH) {
            r.draw(g);
            if (r.locked.getAsBoolean()) {
               Draw.roundFill(g, r.x, r.y, r.w, r.h, Theme.radius(), Theme.fade(Theme.bg(), 0.65F));
            }
            this.drawHighlight(g, r);
         }
      }
      g.disableScissor();

      Ui.scrollbar(g, this.px + this.panelW - 4, this.listTop, this.listH, this.contentH, this.scroll);

      this.buttons.tickHover(false);
      this.buttons.draw(g);
      this.drawResize(g, mx, my);

      int card = this.embedded ? 0 : this.cardWidth();
      if (card > 0) {
         this.panelBackdrop(g, this.cardX, this.py, card, this.panelH);
         this.drawCard(g, this.cardX, this.py, card, this.panelH, mx, my);
      }

      if (this.closingDropdown != null || this.openDropdown != null) {
         g.nextStratum();
      }
      if (this.closingDropdown != null) {
         this.closingDropdown.drawList(g, this.closeAnim, mx, my, false);
      }
      if (this.openDropdown != null) {
         this.openDropdown.drawList(g, this.openAnim, mx, my, true);
      }
   }

   /** Shortens text with "..." so it fits, or "" when there's no room at all. */
   public static String fit(net.minecraft.client.gui.Font f, String s, int maxW) {
      if (Fonts.width(f, s) <= maxW) {
         return s;
      }
      int n = s.length();
      while (n > 0 && Fonts.width(f, s.substring(0, n) + "...") > maxW) {
         n--;
      }
      return n <= 1 ? "" : s.substring(0, n).trim() + "...";
   }

   /** Pulsing accent outline on the row menu search pointed at, fading out after a few seconds. */
   private void drawHighlight(GuiGraphicsExtractor g, Row r) {
      if (this.highlight == null || r.label == null || !r.label.trim().equalsIgnoreCase(this.highlight)) {
         return;
      }
      long age = System.currentTimeMillis() - this.highlightAt;
      if (age > 4000L) {
         return;
      }
      float fade = age < 3000L ? 1.0F : 1.0F - (age - 3000L) / 1000.0F;
      float pulse = 0.55F + 0.45F * (float)Math.abs(Math.sin(age / 250.0));
      Draw.roundFill(g, r.x, r.y, r.w, r.h, Theme.radius(), Theme.accent(0.18F * fade));
      Draw.roundOutline(g, r.x, r.y, r.w, r.h, Theme.radius(), Theme.accent(pulse * fade));
   }

   /** Keybind row waiting for a key, or null. */
   protected Keybind listening;

   /** Text row being typed into, or null. */
   protected TextInput typing;

   /**
    * 26.3 (SDL3) only sends typed characters while text input is switched on, which vanilla does for its own edit
    * boxes only. Turn it on while one of our text rows (or a colour hex field) is focused, off otherwise.
    */
   @Override
   public void tick() {
      super.tick();
      this.syncTextInput();
   }

   void syncTextInput() {
      if (this.minecraft == null) {
         return;
      }
      boolean want = this.typing != null || this.openDropdown instanceof ColorPicker cp && cp.pane.typing();
      if (want) {
         this.minecraft.textInputManager().startTextInput(this);
      } else {
         this.minecraft.textInputManager().stopTextInput(this);
      }
   }

   @Override
   public void removed() {
      if (this.minecraft != null) {
         this.minecraft.textInputManager().stopTextInput(this);
      }
      super.removed();
   }

   @Override
   public boolean charTyped(net.minecraft.client.input.CharacterEvent e) {
      if (this.openDropdown instanceof ColorPicker cp && cp.pane.typing()) {
         cp.pane.type(e.codepoint());
         return true;
      }
      if (this.typing != null) {
         this.typing.type(e.codepoint());
         return true;
      }
      return super.charTyped(e);
   }

   @Override
   public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
      if (this.openDropdown instanceof ColorPicker cp && cp.pane.typing()) {
         cp.pane.key(e);
         return true;
      }
      if (this.typing != null) {
         int k = e.key();
         if (e.isPaste()) {
            this.typing.paste(this.minecraft.keyboardHandler.getClipboard());
         } else if (k == com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE) {
            this.typing.backspace();
         } else if (k == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE || k == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || k == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) {
            this.typing = null;
         }
         return true;
      }
      if (this.listening != null) {
         Keybind k = this.listening;
         this.listening = null;
         k.bind(e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE ? com.mojang.blaze3d.platform.InputConstants.UNKNOWN : com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(e.key()));
         return true;
      }
      return super.keyPressed(e);
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
      double mx = e.x();
      double my = e.y();
      if (this.typing != null && !this.typing.contains(mx, my)) {
         this.typing = null;
      }
      int edge = Keys.button(e) == 0 ? this.edgeAt(mx, my) : 0;
      if (edge != 0) {
         this.resizing = edge;
         this.resizeDirX = Math.abs(mx - this.px) <= 3 ? -1 : 1;
         this.resizeX = mx;
         this.resizeY = my;
         this.resizeW = PANEL_W;
         this.resizeH = this.panelH;
         return true;
      }
      if (this.listening != null && Keys.button(e) > 1) {
         Keybind k = this.listening;
         this.listening = null;
         k.bind(com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(e.button()));
         return true;
      }
      if (this.openDropdown instanceof ColorPicker cp && cp.clickInside(mx, my)) {
         return true;
      }
      if (this.openDropdown != null) {
         Dropdown d = this.openDropdown;
         boolean handled = d.clickList(mx, my) || d.contains(mx, my);
         this.closeDropdown();
         if (handled) {
            return true;
         }
      }
      if (this.overPower(mx, my)) {
         this.power.click(mx, my);
         return true;
      }
      if (this.overClose(mx, my) || this.overBack(mx, my)) {
         this.onClose();
         return true;
      }
      if (this.buttons.contains(mx, my)) {
         this.buttons.click(mx, my);
         return true;
      }
      if (this.inList(mx, my)) {
         for (Row r : this.rows) {
            if (r.contains(mx, my)) {
               if (!r.locked.getAsBoolean()) r.click(mx, my);
               return true;
            }
         }
      }
      return super.mouseClicked(e, doubleClick);
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      if (this.resizing != 0) {
         Theme.Config tc = Theme.get();
         // The panel stays centred, so it grows by twice the drag to keep the edge under the mouse.
         if ((this.resizing & 1) != 0) {
            tc.settingsW = Math.max(220, Math.min(520, this.resizeW + (int)Math.round((e.x() - this.resizeX) * 2 * this.resizeDirX)));
         }
         if ((this.resizing & 2) != 0) {
            int needed = this.headH + this.contentH + FOOTER + Ui.PAD;
            tc.settingsH = Math.max(140, Math.min(Math.min(this.height - 20, needed), this.resizeH + (int)Math.round((e.y() - this.resizeY) * 2)));
         }
         this.place();
         this.layout();
         return true;
      }
      if (this.dragging != null) {
         this.dragging.drag(e.x());
         return true;
      }
      if (this.openDropdown instanceof ColorPicker cp && cp.pane.dragging()) {
         cp.pane.drag(e.x(), e.y());
         return true;
      }
      return super.mouseDragged(e, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      if (this.resizing != 0) {
         this.resizing = 0;
         Theme.save();
         // Re-wrap text rows for the new width.
         this.init();
         return true;
      }
      this.dragging = null;
      if (this.openDropdown instanceof ColorPicker cp) {
         cp.pane.release();
      }
      return super.mouseReleased(e);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      if (this.contentH > this.listH && this.openDropdown == null) {
         this.scrollTo = Math.max(0.0, Math.min(this.contentH - this.listH, this.scrollTo - sy * (ROW_H + GAP)));
         return true;
      }
      return super.mouseScrolled(mx, my, sx, sy);
   }

   @Override
   public void added() {
      super.added();
      if (this.embedded) {
         // A screen opened from here went back to it: it lives in the mod menu, so show that.
         this.returning = true;
      }
   }

   private boolean returning;

   /** Closes this screen: back to the screen before it, or shut the panel in the mod menu. */
   @Override
   public void onClose() {
      this.saveAll();
      if (this.embedded && this.host != null) {
         this.host.closeSettings(this);
      } else {
         this.minecraft.gui.setScreen(this.parent);
      }
   }

   /** Called when the mod menu shows another panel or closes. */
   void leave() {
      this.saveAll();
      this.typing = null;
      this.listening = null;
      this.openDropdown = null;
      if (this.minecraft != null) {
         this.minecraft.textInputManager().stopTextInput(this);
      }
   }

   /** Whether keys belong to a text box, a colour code or a key row here. */
   boolean wantsKeys() {
      return this.typing != null || this.listening != null || this.openDropdown instanceof ColorPicker cp && cp.pane.typing();
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   // ---------------------------------------------------------------- rows

   public abstract class Row {
      protected final String label;
      public int x;
      public int y;
      public int w;
      public int h = ROW_H;
      protected float hoverAnim;
      /** Greyed out and can't be clicked while this is true. */
      public java.util.function.BooleanSupplier locked = () -> false;

      protected Row(String label) {
         this.label = label;
      }

      public boolean contains(double mx, double my) {
         return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
      }

      protected boolean enabled() {
         return false;
      }

      protected abstract String value();

      protected void click(double mx, double my) {
      }

      /** The label split over two lines when it doesn't fit beside the value, or null. */
      private List<String> split;

      /** Room the right end needs next to the label. */
      protected int valueWidth() {
         return 0;
      }

      /** Works out the row's height for its width. */
      protected void measure() {
         int room = this.w - 16 - this.valueWidth();
         this.split = null;
         String t = this.title();
         if (this.wraps() && room > 40 && Fonts.width(FluffyScreen.this.font, t) > room) {
            this.split = Ui.wrap(FluffyScreen.this.font, t, room, 2);
            this.h = ROW_H + 8;
         } else if (this.wraps()) {
            this.h = ROW_H;
         }
      }

      /** Rows with a fixed height of their own keep it. */
      protected boolean wraps() {
         return false;
      }

      protected void drawLabel(GuiGraphicsExtractor g, int ty) {
         if (this.split == null) {
            Fonts.text(g, FluffyScreen.this.font, this.title(), this.x + 8, ty, TEXT, false);
            return;
         }
         for (int i = 0; i < this.split.size(); i++) {
            Fonts.text(g, FluffyScreen.this.font, this.split.get(i), this.x + 8, this.y + (this.h - 17) / 2 + i * 10, TEXT, false);
         }
      }

      protected void drag(double mx) {
      }

      protected void tickHover(boolean hover) {
         float target = hover ? 1.0F : 0.0F;
         this.hoverAnim += (target - this.hoverAnim) * Theme.lerp(FluffyScreen.this.dt, 18.0F);
      }

      /** The label as it is drawn. */
      protected String title() {
         return Draw.title(this.label);
      }

      /** Space at the right end that the value leaves free. */
      protected int endSpace() {
         return 0;
      }

      /** Distance to the next row. */
      protected int pitch() {
         return this.h + GAP;
      }

      /** Whether this row sits in the shared card with its neighbours (headings and free text don't). */
      protected boolean grouped() {
         return true;
      }

      /** Whether the value is drawn inside a small box, like a key cap. */
      protected boolean boxedValue() {
         return false;
      }

      /** Hover and "in use" fill. */
      protected void drawBack(GuiGraphicsExtractor g) {
         int r = Math.min(Theme.radius(), 5);
         if (this.enabled()) {
            Draw.roundFill(g, this.x, this.y, this.w, this.h, r, ENABLED);
         }
         if (this.hoverAnim > 0.01F) {
            Draw.roundFill(g, this.x, this.y, this.w, this.h, r, alpha(0x0EE4DCFF, this.hoverAnim));
         }
      }

      protected int textY() {
         return this.y + (this.h - 7) / 2;
      }

      protected void draw(GuiGraphicsExtractor g) {
         this.drawBack(g);
         net.minecraft.client.gui.Font f = FluffyScreen.this.font;
         int ty = this.textY();
         this.drawLabel(g, ty);
         String v = Draw.title(this.value());
         if (v.isEmpty()) {
            return;
         }
         int col = this.hoverAnim > 0.5F ? TEXT : TEXT_DIM;
         int right = this.x + this.w - 8 - this.endSpace();
         if (v.equals("↺")) {
            Ui.iconButton(g, right - 16, this.y + (this.h - 16) / 2, 16, PixelIcons.REFRESH, this.hoverAnim > 0.5F, true);
            return;
         }
         if (this.boxedValue()) {
            v = fit(f, v, Math.max(40, this.w / 2));
            int vw = Fonts.width(f, v) + 14;
            Draw.roundFill(g, right - vw, this.y + (this.h - 16) / 2, vw, 16, Math.min(Theme.radius(), 5),
               this.enabled() ? Theme.accent() : Theme.mix(Theme.cardHover(), Theme.raised(), this.hoverAnim));
            Fonts.text(g, f, v, right - vw + 7, this.y + (this.h - 7) / 2, this.enabled() ? Theme.onAccent() : TEXT, false);
            return;
         }
         v = fit(f, v, Math.max(40, this.w - 24 - this.endSpace() - (this.split == null ? Fonts.width(f, this.title()) : this.w / 2)));
         Fonts.text(g, f, v, right - Fonts.width(f, v), ty, col, false);
      }
   }

   /** Sunken box behind a value you can type in or pick. */
   public static void field(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean active) {
      int r = Math.min(Theme.radius(), 5);
      Draw.roundFill(g, x, y, w, h, r, Theme.sunken());
      if (active) {
         Draw.roundOutline(g, x, y, w, h, r, Theme.accent());
      }
   }

   /** Section heading inside the list. */
   public class Header extends Row {
      public Header(String label) {
         super(label);
      }

      @Override
      protected String value() {
         return "";
      }

      @Override
      protected void tickHover(boolean hover) {
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         Fonts.text(g, FluffyScreen.this.font, Draw.title(this.label), this.x + 8, this.y + this.h - 12, ACCENT, false);
      }

      @Override
      protected boolean grouped() {
         return false;
      }
   }

   public class Slider extends Row {
      final double min;
      final double max;
      final DoubleSupplier get;
      final DoubleConsumer set;
      final DoubleFunction<String> fmt;
      final double step;

      public Slider(String label, double min, double max, DoubleSupplier get, DoubleConsumer set, DoubleFunction<String> fmt) {
         this(label, min, max, 0.0, get, set, fmt);
      }

      /** step &gt; 0 snaps the value to multiples of step. */
      public Slider(String label, double min, double max, double step, DoubleSupplier get, DoubleConsumer set, DoubleFunction<String> fmt) {
         super(label);
         this.h = 28;
         this.step = step;
         this.min = min;
         this.max = max;
         this.get = get;
         this.set = set;
         this.fmt = fmt;
      }

      @Override
      protected String value() {
         return this.fmt.apply(this.get.getAsDouble());
      }

      double frac() {
         return (this.get.getAsDouble() - this.min) / (this.max - this.min);
      }

      @Override
      protected void click(double mx, double my) {
         FluffyScreen.this.dragging = this;
         this.drag(mx);
      }

      @Override
      protected void drag(double mx) {
         double f = Math.max(0.0, Math.min(1.0, (mx - this.x - 11.0) / (this.w - 23)));
         double v = this.min + (this.max - this.min) * f;
         if (this.step > 0.0) {
            v = Math.max(this.min, Math.min(this.max, Math.round(v / this.step) * this.step));
         }
         this.set.accept(v);
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         super.draw(g);
         Theme.slider(g, this.x + 8, this.y + this.h - 11, this.w - 16, this.frac(), this.hoverAnim);
      }

      @Override
      protected int textY() {
         return this.y + 5;
      }
   }

   /** Slider with an on/off switch at its right end; it reads "Off" while the switch is off. */
   public class SwitchSlider extends Slider {
      final BooleanSupplier on;
      final Consumer<Boolean> setOn;
      float fillAnim;
      private String title;
      private int titleRoom;

      public SwitchSlider(String label, BooleanSupplier on, Consumer<Boolean> setOn, double min, double max, double step, DoubleSupplier get, DoubleConsumer set,
         DoubleFunction<String> fmt) {
         super(label, min, max, step, get, set, fmt);
         this.on = on;
         this.setOn = setOn;
         this.fillAnim = on.getAsBoolean() ? 1.0F : 0.0F;
      }

      /** A name too long for the row loses its middle, since similar names differ at their end. */
      @Override
      protected String title() {
         int room = this.w - 16 - this.endSpace() - 34;
         if (this.title == null || this.titleRoom != room) {
            net.minecraft.client.gui.Font f = FluffyScreen.this.font;
            String full = super.title();
            String s = full;
            for (int cut = 2; Fonts.width(f, s) > room && cut < full.length() - 2; cut++) {
               int from = (full.length() - cut) / 2;
               s = full.substring(0, from).stripTrailing() + "..." + full.substring(from + cut).stripLeading();
            }
            this.title = s;
            this.titleRoom = room;
         }
         return this.title;
      }

      @Override
      protected int endSpace() {
         return Theme.SWITCH_W + 8;
      }

      @Override
      protected String value() {
         return this.on.getAsBoolean() ? super.value() : "Off";
      }

      @Override
      protected void click(double mx, double my) {
         if (my < this.y + 16 && mx >= this.x + this.w - 8 - Theme.SWITCH_W - 4) {
            this.setOn.accept(!this.on.getAsBoolean());
         } else {
            super.click(mx, my);
         }
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         super.draw(g);
         this.fillAnim += ((this.on.getAsBoolean() ? 1.0F : 0.0F) - this.fillAnim) * Theme.lerp(FluffyScreen.this.dt, 16.0F);
         Theme.toggle(g, this.x + this.w - 8 - Theme.SWITCH_W, this.y + 3, this.fillAnim);
      }
   }

   public class Toggle extends Row {
      final BooleanSupplier get;
      final Consumer<Boolean> set;
      float fillAnim;

      public Toggle(String label, BooleanSupplier get, Consumer<Boolean> set) {
         super(label);
         this.get = get;
         this.set = set;
         this.fillAnim = get.getAsBoolean() ? 1.0F : 0.0F;
      }

      @Override
      protected String value() {
         return "";
      }

      @Override
      protected boolean wraps() {
         return true;
      }

      @Override
      protected int valueWidth() {
         return Theme.SWITCH_W + 8;
      }

      @Override
      protected void click(double mx, double my) {
         this.set.accept(!this.get.getAsBoolean());
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         super.draw(g);
         this.drawBox(g, this.x + this.w - 8 - 10);
      }

      protected void drawBox(GuiGraphicsExtractor g, int bx) {
         this.fillAnim += ((this.get.getAsBoolean() ? 1.0F : 0.0F) - this.fillAnim) * Theme.lerp(FluffyScreen.this.dt, 16.0F);
         Theme.toggle(g, bx + 10 - Theme.SWITCH_W, this.y + (this.h - Theme.SWITCH_H) / 2, this.fillAnim);
      }
   }

   /** Row that rebinds a key mapping. Click, then press a key (Esc clears it). */
   public class Keybind extends Row {
      final net.minecraft.client.KeyMapping mapping;

      public Keybind(String label, net.minecraft.client.KeyMapping mapping) {
         super(label);
         this.mapping = mapping;
      }

      @Override
      protected String value() {
         if (FluffyScreen.this.listening == this) {
            return "Press a key";
         }
         return this.mapping.getTranslatedKeyMessage().getString();
      }

      @Override
      protected boolean enabled() {
         return FluffyScreen.this.listening == this;
      }

      @Override
      protected boolean boxedValue() {
         return true;
      }

      @Override
      protected boolean wraps() {
         return true;
      }

      @Override
      protected int valueWidth() {
         return 80;
      }

      @Override
      protected void click(double mx, double my) {
         FluffyScreen.this.listening = FluffyScreen.this.listening == this ? null : this;
      }

      protected void bind(com.mojang.blaze3d.platform.InputConstants.Key key) {
         this.mapping.setKey(key);
         net.minecraft.client.KeyMapping.resetMapping();
         FluffyScreen.this.minecraft.options.save();
      }
   }

   /** Key picker that stores a raw key code (keyboard keys; -1 = none, Esc clears) instead of a game KeyMapping. */
   public class KeyCapture extends Keybind {
      final java.util.function.IntSupplier get;
      final java.util.function.IntConsumer set;

      public KeyCapture(String label, java.util.function.IntSupplier get, java.util.function.IntConsumer set) {
         super(label, null);
         this.get = get;
         this.set = set;
      }

      @Override
      protected String value() {
         if (FluffyScreen.this.listening == this) {
            return "Press a key";
         }
         int k = this.get.getAsInt();
         return k < 0 ? "None" : com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(k).getDisplayName().getString();
      }

      @Override
      protected void bind(com.mojang.blaze3d.platform.InputConstants.Key key) {
         boolean keyboard = key.getType() == com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM;
         this.set.accept(keyboard && key != com.mojang.blaze3d.platform.InputConstants.UNKNOWN ? key.getValue() : -1);
      }
   }

   /** Single-line text field. Click to type, Enter/Esc or click elsewhere to finish. */
   public class TextInput extends Row {
      final Supplier<String> get;
      final Consumer<String> set;
      final String placeholder;
      final int max;
      /** Lets "§" through, for boxes that take Minecraft colour codes. */
      boolean allowSection;

      public TextInput(String label, String placeholder, int max, Supplier<String> get, Consumer<String> set) {
         super(label);
         this.placeholder = placeholder;
         this.max = max;
         this.get = get;
         this.set = set;
      }

      /** This box takes Minecraft colour / format codes: "§" may be typed or pasted too. */
      public TextInput codes() {
         this.allowSection = true;
         return this;
      }

      boolean focused() {
         return FluffyScreen.this.typing == this;
      }

      @Override
      protected String value() {
         return this.get.get();
      }

      @Override
      protected void click(double mx, double my) {
         FluffyScreen.this.typing = this.focused() ? null : this;
         FluffyScreen.this.syncTextInput();
      }

      void type(int codepoint) {
         String v = this.get.get();
         if (codepoint >= 32 && codepoint != 127 && (codepoint != 0xA7 || this.allowSection) && v.length() < this.max) {
            this.set.accept(v + new String(Character.toChars(codepoint)));
         }
      }

      /** Ctrl+V: appends the clipboard text (one line, no colour codes) up to the length limit. */
      void paste(String clip) {
         if (clip == null) {
            return;
         }
         StringBuilder add = new StringBuilder();
         String v = this.get.get();
         clip.codePoints().filter(c -> c >= 32 && c != 127 && (c != 0xA7 || this.allowSection)).forEach(add::appendCodePoint);
         String out = v + add;
         if (out.length() > this.max) {
            out = out.substring(0, this.max);
         }
         this.set.accept(out);
      }

      void backspace() {
         String v = this.get.get();
         if (!v.isEmpty()) {
            this.set.accept(v.substring(0, v.offsetByCodePoints(v.length(), -1)));
         }
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         this.drawBack(g);
         int ty = this.textY();
         String label = Draw.title(this.label);
         Fonts.text(g, FluffyScreen.this.font, label, this.x + 8, ty, TEXT, false);
         String v = this.get.get();
         boolean empty = v.isEmpty();
         String shown = empty && !this.focused() ? this.placeholder : v;
         if (this.focused() && System.currentTimeMillis() / 500L % 2L == 0L) {
            shown = shown + "_";
         }
         int room = this.w - 36 - Fonts.width(FluffyScreen.this.font, label);
         while (shown.length() > 1 && Fonts.width(FluffyScreen.this.font, shown) > room) {
            shown = shown.substring(1);
         }
         int col = empty && !this.focused() ? TEXT_MUTED : TEXT;
         int fw = Math.min(room, Math.max(80, Fonts.width(FluffyScreen.this.font, shown))) + 10;
         int fx = this.x + this.w - 8 - fw;
         field(g, fx, this.y + 3, fw, this.h - 5, this.focused());
         Fonts.text(g, FluffyScreen.this.font, shown, fx + 5, ty, col, false);
      }
   }

   /** Row that runs something when clicked. */
   public class Action extends Row {
      final Runnable run;

      public Action(String label, Runnable run) {
         super(label);
         this.run = run;
      }

      @Override
      protected String value() {
         return "↺";
      }

      @Override
      protected boolean boxedValue() {
         return true;
      }

      @Override
      protected boolean wraps() {
         return true;
      }

      @Override
      protected int valueWidth() {
         return Math.min(this.w / 2, Fonts.width(FluffyScreen.this.font, Draw.title(this.value())) + 22);
      }

      @Override
      protected void click(double mx, double my) {
         this.run.run();
      }
   }

   /** Row that opens another screen when clicked. */
   public class Link extends Row {
      final Supplier<Screen> target;
      final Supplier<String> value;

      public Link(String label, Supplier<String> value, Supplier<Screen> target) {
         super(label);
         this.value = value;
         this.target = target;
      }

      @Override
      protected String value() {
         return (this.value.get() + "  ›").trim();
      }

      @Override
      protected boolean boxedValue() {
         return true;
      }

      @Override
      protected boolean wraps() {
         return true;
      }

      @Override
      protected int valueWidth() {
         return Math.min(this.w / 2, Fonts.width(FluffyScreen.this.font, Draw.title(this.value())) + 22);
      }

      @Override
      protected void click(double mx, double my) {
         Screen s = this.target.get();
         if (s != null) {
            FluffyScreen.this.saveAll();
            FluffyScreen.this.minecraft.gui.setScreen(s);
         }
      }
   }

   public class Dropdown extends Row {
      protected final Supplier<String[]> optionsSupplier;
      final IntSupplier get;
      final IntConsumer set;
      protected String[] options;
      static final int ITEM_H = 16;

      public Dropdown(String label, String[] options, IntSupplier get, IntConsumer set) {
         this(label, () -> options, get, set);
      }

      public Dropdown(String label, Supplier<String[]> options, IntSupplier get, IntConsumer set) {
         super(label);
         this.optionsSupplier = options;
         this.get = get;
         this.set = set;
         this.options = options.get();
      }

      protected String current() {
         int i = this.get.getAsInt();
         return i >= 0 && i < this.options.length ? this.options[i] : "Custom";
      }

      @Override
      protected String value() {
         this.options = this.optionsSupplier.get();
         return this.current() + (FluffyScreen.this.openDropdown == this ? "  ▴" : "  ▾");
      }

      /** 0 = a list that opens, 1 = every choice side by side, 2 = the same on a line below the name. */
      private int bar;

      @Override
      protected void measure() {
         this.options = this.optionsSupplier.get();
         this.bar = 0;
         this.h = ROW_H;
         // Two to four short choices all show at once, so picking one takes a single click.
         if (this.getClass() == Dropdown.class && this.options.length >= 2 && this.options.length <= 4) {
            net.minecraft.client.gui.Font f = FluffyScreen.this.font;
            int room = this.w - 16;
            int sw = Ui.segWidth(f, this.options);
            if (Fonts.width(f, this.title()) + 10 + sw <= room) {
               this.bar = 1;
               this.h = ROW_H + 2;
               return;
            }
            if (sw <= room) {
               this.bar = 2;
               this.h = 40;
               return;
            }
         }
         super.measure();
      }

      @Override
      protected boolean wraps() {
         return this.bar == 0;
      }

      /** Widest the picked value may get beside a long name. */
      private int valueRoom() {
         return Math.max(60, Math.max(this.w / 2 - 8, this.w - 16 - Fonts.width(FluffyScreen.this.font, this.title()) - 8));
      }

      @Override
      protected int valueWidth() {
         return Math.min(this.valueRoom(), Fonts.width(FluffyScreen.this.font, Draw.title(this.current())) + this.dot() + 24) + 6;
      }

      private int barX() {
         return this.bar == 1 ? this.x + this.w - 8 - Ui.segWidth(FluffyScreen.this.font, this.options) : this.x + 8;
      }

      private int barW() {
         return this.bar == 1 ? Ui.segWidth(FluffyScreen.this.font, this.options) : this.w - 16;
      }

      private int barY() {
         return this.bar == 1 ? this.y + 3 : this.y + 19;
      }

      /** Space for a colour dot left of the value. */
      protected int dot() {
         return 0;
      }

      protected void drawDot(GuiGraphicsExtractor g, int dx) {
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         String[] now = this.optionsSupplier.get();
         if (now != this.options && !java.util.Arrays.equals(now, this.options)) {
            FluffyScreen.this.relayout = true;
         }
         this.options = now;
         net.minecraft.client.gui.Font f = FluffyScreen.this.font;
         if (this.bar > 0) {
            Fonts.text(g, f, this.title(), this.x + 8, this.bar == 1 ? this.textY() : this.y + 6, TEXT, false);
            boolean free = this.hoverAnim > 0.01F;
            Ui.seg(g, f, this.barX(), this.barY(), this.barW(), 18, this.options, this.get.getAsInt(), free ? FluffyScreen.this.mouseX : -1, free ? FluffyScreen.this.mouseY : -1);
            return;
         }
         this.drawBack(g);
         this.drawLabel(g, this.textY());
         boolean open = FluffyScreen.this.openDropdown == this;
         String v = fit(f, Draw.title(this.current()), this.valueRoom() - this.dot() - 24);
         int fw = Fonts.width(f, v) + this.dot() + 24;
         int fx = this.x + this.w - 8 - fw;
         int fy = this.y + (this.h - 16) / 2;
         Draw.roundFill(g, fx, fy, fw, 16, Math.min(Theme.radius(), 5), open ? Theme.raised() : Theme.mix(Theme.cardHover(), Theme.raised(), this.hoverAnim));
         this.drawDot(g, fx + 5);
         Fonts.text(g, f, v, fx + 7 + this.dot(), this.y + (this.h - 7) / 2, TEXT, false);
         (open ? PixelIcons.UP : PixelIcons.DOWN).draw(g, fx + fw - 12, this.y + (this.h - 3) / 2, open ? ACCENT : TEXT_DIM);
      }

      @Override
      protected void click(double mx, double my) {
         this.options = this.optionsSupplier.get();
         if (this.bar > 0) {
            int i = Ui.segAt(FluffyScreen.this.font, this.barX(), this.barY(), this.barW(), 18, this.options, mx, my);
            if (i >= 0) {
               this.set.accept(i);
            }
            return;
         }
         if (FluffyScreen.this.openDropdown == this) {
            FluffyScreen.this.closeDropdown();
         } else if (this.options.length > 0) {
            FluffyScreen.this.openDropdownNow(this);
         }
      }

      /** Columns the open list uses: a long list (like the font list) wraps into more columns instead of running off screen. */
      int cols() {
         int fit = Math.max(1, (FluffyScreen.this.height - 8 - 4) / ITEM_H);
         int maxCols = Math.max(1, (FluffyScreen.this.width - 8) / Math.max(1, this.w));
         return Math.max(1, Math.min(maxCols, (this.options.length + fit - 1) / fit));
      }

      int rows() {
         int c = this.cols();
         return (this.options.length + c - 1) / c;
      }

      int listW() {
         return this.w * this.cols();
      }

      /** Left edge of the open list: a wide (multi-column) list is moved left so it stays on screen. */
      int listX() {
         return Math.max(4, Math.min(this.x, FluffyScreen.this.width - 4 - this.listW()));
      }

      int listY() {
         // Open upwards (or as high as needed) when a long list would run off the bottom of the screen.
         int below = this.y + this.h + 2;
         int bottom = FluffyScreen.this.height - 4;
         if (below + this.listH() <= bottom) {
            return below;
         }
         int above = this.y - 2 - this.listH();
         return above >= 4 ? above : Math.max(4, bottom - this.listH());
      }

      int listH() {
         return this.rows() * ITEM_H + 4;
      }

      public int hoveredItem(double mx, double my) {
         int ly = this.listY() + 2;
         int lx = this.listX();
         if (mx < lx || mx >= lx + this.listW() || my < ly || my >= ly + this.rows() * ITEM_H) {
            return -1;
         }
         int i = (int)((mx - lx) / this.w) * this.rows() + (int)((my - ly) / ITEM_H);
         return i < this.options.length ? i : -1;
      }

      void drawList(GuiGraphicsExtractor g, float anim, int mx, int my, boolean interactive) {
         float e = ease(anim);
         int vis = Math.max(1, Math.round(this.listH() * e));
         int ly = this.listY();
         int lx = this.listX();
         int lw = this.listW();
         int rows = this.rows();
         int slide = Math.round((1.0F - e) * -6.0F);
         int r = Math.min(Theme.radius(), 7);
         Draw.roundFill(g, lx, ly, lw, vis, r, alpha(Theme.card(), e));
         Draw.roundOutline(g, lx, ly, lw, vis, r, alpha(Theme.line(), e));
         g.enableScissor(lx, ly, lx + lw, ly + vis);
         int hov = interactive ? this.hoveredItem(mx, my) : -1;
         for (int i = 0; i < this.options.length; i++) {
            int ix = lx + i / rows * this.w;
            int iy = ly + 2 + i % rows * ITEM_H + slide;
            boolean sel = i == this.get.getAsInt();
            if (i == hov) {
               Draw.roundFill(g, ix + 2, iy, this.w - 4, ITEM_H, Math.min(r, 4), alpha(Theme.raised(), e));
            }
            Fonts.text(g, FluffyScreen.this.font, Draw.title(this.options[i]), ix + 9, iy + 4, alpha(!sel && i != hov ? TEXT_DIM : TEXT, e), false);
            if (sel) {
               PixelIcons.CHECK.draw(g, ix + this.w - 15, iy + 5, alpha(Theme.accentLight(), e));
            }
         }
         g.disableScissor();
      }

      boolean clickList(double mx, double my) {
         int i = this.hoveredItem(mx, my);
         if (i >= 0 && i < this.options.length) {
            this.set.accept(i);
            FluffyScreen.this.relayout = true;
            return true;
         }
         return false;
      }
   }

   /**
    * Color choice, opened as a {@link ColorPane}. get/set use Palette values (see {@link Palette#custom(int)}). Pass
    * chroma=false for things that can't animate.
    */
   public class ColorPicker extends Dropdown {
      private static final int IN = 8;
      private final ColorPane pane;

      public ColorPicker(String label, IntSupplier get, IntConsumer set) {
         this(label, true, get, set);
      }

      public ColorPicker(String label, boolean chroma, IntSupplier get, IntConsumer set) {
         super(label, chroma ? Palette.NAMES : java.util.Arrays.copyOf(Palette.NAMES, Palette.CHROMA), get, set);
         this.pane = new ColorPane(chroma, get, set);
      }

      @Override
      protected String current() {
         return Palette.name(this.get.getAsInt());
      }

      @Override
      protected void click(double mx, double my) {
         super.click(mx, my);
         this.pane.sync();
      }

      @Override
      protected int dot() {
         return 13;
      }

      @Override
      protected void drawDot(GuiGraphicsExtractor g, int dx) {
         Draw.roundFill(g, dx, this.y + (this.h - 10) / 2, 12, 10, Math.min(Theme.radius(), 3), Palette.argb(this.get.getAsInt()));
      }

      @Override
      int listW() {
         return Math.max(176, Math.min(this.w, 230));
      }

      @Override
      int listX() {
         return Math.max(4, Math.min(this.x + this.w - this.listW(), FluffyScreen.this.width - 4 - this.listW()));
      }

      @Override
      int listH() {
         this.pane.w = this.listW() - 2 * IN;
         return this.pane.height() + 2 * IN;
      }

      /** Opens upward when there isn't room below. */
      @Override
      int listY() {
         int below = this.y + this.h + 2;
         int all = this.listH();
         int bottom = FluffyScreen.this.height - 4;
         return below + all <= bottom ? below : this.y - all - 2 >= 4 ? this.y - all - 2 : Math.max(4, bottom - all);
      }

      private ColorPane place() {
         this.pane.w = this.listW() - 2 * IN;
         this.pane.x = this.listX() + IN;
         this.pane.y = this.listY() + IN;
         return this.pane;
      }

      @Override
      public int hoveredItem(double mx, double my) {
         return Ui.in(mx, my, this.listX(), this.listY(), this.listW(), this.listH()) ? 0 : -1;
      }

      @Override
      boolean clickList(double mx, double my) {
         return false;
      }

      /** Clicks anywhere in the picker keep it open, so shades can be compared. */
      boolean clickInside(double mx, double my) {
         if (this.hoveredItem(mx, my) < 0) {
            return false;
         }
         this.place().click(mx, my);
         FluffyScreen.this.syncTextInput();
         return true;
      }

      @Override
      void drawList(GuiGraphicsExtractor g, float anim, int mx, int my, boolean interactive) {
         int lx = this.listX();
         int ly = this.listY();
         int lw = this.listW();
         int vis = Math.max(1, Math.round(this.listH() * ease(anim)));
         int r = Math.min(Theme.radius(), 8);
         Draw.roundFill(g, lx, ly, lw, vis, r, Theme.card());
         Draw.roundOutline(g, lx, ly, lw, vis, r, Theme.line());
         g.enableScissor(lx, ly, lx + lw, ly + vis);
         this.place().draw(g, FluffyScreen.this.font, interactive ? mx : -999, my);
         g.disableScissor();
      }
   }

   /** Reset / Done (or just Done) at the bottom of the panel. */
   private class Buttons extends Row {
      float lh;
      float rh;

      Buttons() {
         super("");
      }

      @Override
      protected String value() {
         return "";
      }

      private int split() {
         return FluffyScreen.this.canReset() ? this.w / 2 : 0;
      }

      @Override
      protected void click(double mx, double my) {
         if (mx < this.x + this.split()) {
            FluffyScreen.this.reset();
            if (FluffyScreen.this.soundModule() != null) {
               SoundOptions.reset(FluffyScreen.this.soundModule());
            }
            FluffyScreen.this.closeDropdown();
         } else {
            FluffyScreen.this.onClose();
         }
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         int half = this.split();
         boolean in = this.contains(FluffyScreen.this.mouseX, FluffyScreen.this.mouseY)
            && FluffyScreen.this.dragging == null
            && FluffyScreen.this.openDropdown == null;
         float k = Theme.lerp(FluffyScreen.this.dt, 18.0F);
         this.lh += ((in && FluffyScreen.this.mouseX < this.x + half ? 1.0F : 0.0F) - this.lh) * k;
         this.rh += ((in && FluffyScreen.this.mouseX >= this.x + half ? 1.0F : 0.0F) - this.rh) * k;
         if (half > 0) {
            this.button(g, this.x, half - 3, "Reset", this.lh, false);
            this.button(g, this.x + half + 3, this.w - half - 3, "Done", this.rh, true);
         } else {
            this.button(g, this.x, this.w, "Done", this.rh, true);
         }
      }

      void button(GuiGraphicsExtractor g, int bx, int bw, String text, float hv, boolean primary) {
         Theme.button(g, bx, this.y, bw, this.h, hv, primary);
         Fonts.text(g, FluffyScreen.this.font, text, bx + (bw - Fonts.width(FluffyScreen.this.font, text)) / 2, this.textY(), primary ? Theme.onAccent() : TEXT, false);
      }
   }
}
