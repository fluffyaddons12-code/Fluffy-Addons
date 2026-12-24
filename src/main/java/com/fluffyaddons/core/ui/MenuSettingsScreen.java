package com.fluffyaddons.core.ui;

import com.fluffyaddons.core.hud.HudStyle;
import com.fluffyaddons.features.chatcopier.ChatCopier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** The menu's own settings: how it looks, its fonts, the HUD style and how it behaves, with a live preview beside them. */
public class MenuSettingsScreen extends WindowScreen {
   private static final String[] TABS = {"Look", "Fonts", "HUD", "Behavior", "Chat Copier"};
   /** Accent swatches: Palette values from purple round the color wheel. */
   private static final int[] ACCENTS = {17, 20, 13, 12, 16, 14, 10, 21, 11, 19, 9, 15};
   private static final int NAV_W = 88;
   private static final int PREVIEW_W = 124;
   private static int tab;
   private boolean demo = true;
   private String query = "";
   private final Scroll scroll = new Scroll();
   private final List<Item> items = new ArrayList<>();

   private interface Piece {
      void draw(GuiGraphicsExtractor g, int x, int y, int w);
   }

   /** One setting: half = it shares its line with the next one. */
   private record Item(int tab, String name, int h, boolean half, BooleanSupplier shown, Piece piece) {
   }

   public MenuSettingsScreen(Screen parent) {
      super("Menu settings", parent, 560, 340);
   }

   @Override
   protected void init() {
      super.init();
      this.searchBox("Search settings", this.query, s -> {
         this.query = s;
         this.scroll.top();
      });
      this.items.clear();
      Theme.Config c = Theme.get();
      this.add(0, "Style", 72, this::styles);
      this.add(0, "Accent color", 38, this::accents);
      this.bar(0, "Background", Theme.BACKGROUNDS, () -> c.background, v -> c.background = v);
      BooleanSupplier gradient = () -> c.background == Theme.GRADIENT;
      this.swatch("Gradient top color", gradient, () -> c.gradientTop, v -> c.gradientTop = v);
      this.swatch("Gradient bottom color", gradient, () -> c.gradientBottom, v -> c.gradientBottom = v);
      this.number(0, "Corner roundness", 0, Theme.MAX_RADIUS, 1, "", () -> true, () -> c.radius, v -> c.radius = v);
      this.number(0, "Menu opacity", 40, 100, 1, "%", () -> true, () -> c.opacity, v -> c.opacity = v);
      this.number(0, "Dim game behind menu", 0, 80, 5, "%", () -> true, () -> c.dim, v -> c.dim = v);
      this.flag(0, "Smooth edges", () -> c.smooth, v -> c.smooth = v);
      this.add(1, "Menu font", 14 + this.fontRows(Fonts.NAMES.length) * 24, (g, x, y, w) -> this.fonts(g, x, y, w, "Menu font", Fonts.NAMES, c.font, v -> c.font = v));
      this.add(1, "HUD font", 14 + this.fontRows(Fonts.HUD_NAMES.length) * 24, (g, x, y, w) -> this.fonts(g, x, y, w, "HUD font", Fonts.HUD_NAMES, c.hudFont, v -> c.hudFont = v));
      this.wide(1, "Use font everywhere (chat, HUD)", () -> c.fontEverywhere, v -> c.fontEverywhere = v);
      this.bar(2, "HUD style", HudStyle.NAMES, () -> c.hudStyle, v -> c.hudStyle = v);
      this.wide(2, "One opacity for every HUD and bubble", () -> c.globalHudOpacity, v -> c.globalHudOpacity = v);
      this.number(2, "HUD / bubble opacity", 0, 100, 1, "%", () -> c.globalHudOpacity, () -> c.hudOpacity, v -> c.hudOpacity = v);
      this.wide(3, "Animations", () -> c.animations, v -> c.animations = v);
      this.wide(3, "Show module descriptions", () -> c.descriptions, v -> c.descriptions = v);
      this.wide(3, "Show on/total counts", () -> c.categoryCounts, v -> c.categoryCounts = v);
      this.wide(3, "Category icons", () -> c.categoryIcons, v -> c.categoryIcons = v);
      this.add(3, "Reset menu size", 24, (g, x, y, w) -> {
         this.fit(g, "Menu size", x, y + 7, w / 2, FluffyScreen.TEXT);
         boolean custom = c.menuW != 0 || c.menuH != 0 || c.settingsW != 0 || c.settingsH != 0;
         String s = custom ? "Reset size" : "Standard size";
         int bw = this.buttonW(s, null);
         this.button(g, x + w - bw, y + 2, bw, 17, s, null, false, () -> {
            c.menuW = 0;
            c.menuH = 0;
            c.settingsW = 0;
            c.settingsH = 0;
         });
      });
      ChatCopier.Config cc = ChatCopier.get();
      this.bar(4, "Copy with", ChatCopier.BUTTONS, () -> cc.button, v -> cc.button = v);
      this.bar(4, "Hold key", ChatCopier.MODIFIERS, () -> cc.modifier, v -> cc.modifier = v);
   }

   // ---- kinds of settings

   private void add(int tab, String name, int h, Piece p) {
      this.items.add(new Item(tab, name, h, false, () -> true, p));
   }

   private void flag(int tab, String name, BooleanSupplier get, Consumer<Boolean> set) {
      this.items.add(new Item(tab, name, 30, true, () -> true, (g, x, y, w) -> this.toggle(g, x, y + 4, w, name, get.getAsBoolean(), set)));
   }

   private void wide(int tab, String name, BooleanSupplier get, Consumer<Boolean> set) {
      this.items.add(new Item(tab, name, 24, false, () -> true, (g, x, y, w) -> this.toggle(g, x, y, w, name, get.getAsBoolean(), set)));
   }

   private void number(int tab, String name, int min, int max, int step, String unit, BooleanSupplier shown, IntSupplier get, IntConsumer set) {
      this.items.add(new Item(tab, name, 30, true, shown, (g, x, y, w) ->
         this.slider(g, x, y, w, name, get.getAsInt() + unit, min, max, step, get::getAsInt, v -> set.accept((int)Math.round(v)))));
   }

   private void bar(int tab, String name, String[] options, IntSupplier get, IntConsumer set) {
      this.items.add(new Item(tab, name, 26, false, () -> true, (g, x, y, w) -> {
         int sw = Ui.segWidth(this.font, options);
         if (Fonts.width(this.font, name) + sw + 8 > w) {
            this.choice(g, x, y, w, name, options, get.getAsInt(), set);
            return;
         }
         this.text(g, name, x, y + 7, FluffyScreen.TEXT);
         this.seg(g, x + w - sw, y + 1, 0, 19, options, get.getAsInt(), set);
      }));
   }

   private void swatch(String name, BooleanSupplier shown, IntSupplier get, IntConsumer set) {
      this.items.add(new Item(0, name, 24, true, shown, (g, x, y, w) -> {
         this.fit(g, name, x, y + 6, w - 30, FluffyScreen.TEXT);
         this.color(g, x + w - 22, y + 3, 22, 13, true, get, set);
      }));
   }

   private void styles(GuiGraphicsExtractor g, int x, int y, int w) {
      this.label(g, "Style", x, y + 1);
      int gap = 5;
      int n = Theme.STYLES.length;
      int tw = (w - gap * (n - 1)) / n;
      for (int i = 0; i < n; i++) {
         Theme.StyleDef def = Theme.STYLE_DEFS[i];
         int tx = x + i * (tw + gap);
         int ty = y + 13;
         boolean on = Theme.style() == i;
         boolean over = this.over(tx, ty, tw, 54);
         Draw.roundFill(g, tx, ty, tw, 54, Math.min(Theme.radius(), 6), on || over ? Theme.cardHover() : Theme.card());
         if (on) {
            Draw.roundOutline(g, tx, ty, tw, 54, Math.min(Theme.radius(), 6), Theme.accent());
         }
         // A tiny menu in that style: one card on, one off.
         int r = Math.min(def.radius(), 7);
         Draw.roundFill(g, tx + 6, ty + 6, tw - 12, 32, r, Theme.sunken());
         for (int k = 0; k < 2; k++) {
            int cy = ty + 10 + k * 13;
            Draw.roundFill(g, tx + 10, cy, tw - 20, 11, Math.min(r, 5), k > 0 ? Theme.card() : i == Theme.BUBBLE ? Theme.mix(Theme.sunken(), Theme.accent(), 0.42F) : Theme.cardHover());
            g.fill(tx + 14, cy + 5, tx + 14 + Math.max(8, (tw - 20) * (k > 0 ? 24 : 34) / 100), cy + 7, k > 0 ? FluffyScreen.TEXT_DIM : FluffyScreen.TEXT);
            Draw.roundFill(g, tx + tw - 21, cy + 4, 7, 4, Math.min(r, 2), k > 0 ? Theme.groove() : Theme.accent());
         }
         this.fit(g, def.name(), tx + 7, ty + 42, tw - 12, on || over ? FluffyScreen.TEXT : FluffyScreen.TEXT_DIM);
         int style = i;
         this.hit(tx, ty, tw, 54, () -> Theme.setStyle(style));
      }
   }

   private void accents(GuiGraphicsExtractor g, int x, int y, int w) {
      Theme.Config c = Theme.get();
      this.label(g, "Accent color", x, y + 1);
      int hexW = 58;
      int size = 17;
      int step = Math.min(size + 4, (w - hexW - 6) / ACCENTS.length);
      for (int i = 0; i < ACCENTS.length; i++) {
         int v = ACCENTS[i];
         int sx = x + i * step;
         int sw = Math.min(size, step - 3);
         int sy = y + 13 + (size - sw) / 2;
         Draw.roundFill(g, sx, sy, sw, sw, Math.min(Theme.radius(), 5), Palette.argb(v));
         if (c.accent == v || this.over(sx, sy, sw, sw)) {
            Draw.roundOutline(g, sx - 2, sy - 2, sw + 4, sw + 4, Math.min(Theme.radius(), 5) + 1, c.accent == v ? Theme.accentLight() : 0x60FFFFFF);
         }
         this.hit(sx - 1, y + 12, step, size + 2, () -> c.accent = v);
      }
      // The code box opens the full picker, for any other color.
      int hx = x + w - hexW;
      boolean over = this.over(hx, y + 12, hexW, 19);
      Draw.roundFill(g, hx, y + 12, hexW, 19, Math.min(Theme.radius(), 5), over ? Theme.cardHover() : Theme.sunken());
      this.centerText(g, Palette.isChroma(c.accent) ? "Chroma" : Palette.hex(Palette.rgb(c.accent)), hx, y + 18, hexW, FluffyScreen.TEXT);
      this.hit(hx, y + 12, hexW, 19, () -> this.openColor(hx + hexW, y + 34, true, () -> c.accent, v -> c.accent = v));
   }

   private int fontCols() {
      return Math.max(2, this.listW() / 100);
   }

   private int fontRows(int n) {
      return (n + this.fontCols() - 1) / this.fontCols();
   }

   /** Every font as a tile written in itself. */
   private void fonts(GuiGraphicsExtractor g, int x, int y, int w, String title, String[] names, int selected, IntConsumer pick) {
      this.label(g, title, x, y + 1);
      int cols = this.fontCols();
      int tw = (w - 4 * (cols - 1)) / cols;
      for (int i = 0; i < names.length; i++) {
         int tx = x + i % cols * (tw + 4);
         int ty = y + 12 + i / cols * 24;
         boolean on = i == selected;
         boolean over = this.over(tx, ty, tw, 20);
         Draw.roundFill(g, tx, ty, tw, 20, Math.min(Theme.radius(), 5), on || over ? Theme.cardHover() : Theme.card());
         if (on) {
            Draw.roundOutline(g, tx, ty, tw, 20, Math.min(Theme.radius(), 5), Theme.accent());
         }
         Fonts.sample(g, this.font, names[i], i, tx + 7, ty + 6, tw - 12, on || over ? FluffyScreen.TEXT : FluffyScreen.TEXT_DIM);
         int v = i;
         this.hit(tx, ty, tw, 20, () -> pick.accept(v));
      }
   }

   // ---- layout

   private boolean preview() {
      return this.w >= 470;
   }

   private int listX() {
      return this.x + 6 + NAV_W + 14;
   }

   private int listW() {
      return this.x + this.w - Ui.PAD - (this.preview() ? PREVIEW_W + 14 : 4) - this.listX();
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      String q = this.query.trim().toLowerCase(Locale.ROOT);
      for (int i = 0; i < TABS.length; i++) {
         int t = i;
         this.nav(g, this.x + 6, this.top() + 2 + i * 20, NAV_W, 19, TABS[i], tab == i && q.isEmpty(), () -> {
            tab = t;
            this.query = "";
            this.rebuildWidgets();
            this.scroll.top();
         });
      }
      this.button(g, this.x + 6, this.bottom() - 19, NAV_W, 19, "Reset all", PixelIcons.UNDO, false, () -> {
         Theme.reset();
         this.rebuildWidgets();
      });
      int lx = this.listX();
      int lw = this.listW();
      int vh = this.bottom() - this.top();
      int top = this.beginScroll(g, this.scroll, lx - 3, this.top(), lw + 6, vh);
      int cy = top + 2;
      boolean half = false;
      int halfW = (lw - 16) / 2;
      Item last = null;
      for (Item it : this.items) {
         if (!it.shown.getAsBoolean() || (q.isEmpty() ? it.tab != tab : !it.name.toLowerCase(Locale.ROOT).contains(q))) {
            continue;
         }
         boolean pair = it.half && half && last.h == it.h;
         if (half && !pair) {
            cy += last.h;
         }
         int ix = pair ? lx + halfW + 16 : lx;
         if (cy + it.h > this.top() && cy < this.top() + vh) {
            it.piece.draw(g, ix, cy, it.half ? halfW : lw);
         }
         half = it.half && !pair;
         if (!half) {
            cy += it.h;
         }
         last = it;
      }
      if (half) {
         cy += last.h;
      }
      this.endScroll(g, this.scroll, cy - top);
      if (last == null) {
         this.centerText(g, "No setting is called that", lx, this.top() + vh / 2 - 4, lw, FluffyScreen.TEXT_DIM);
      }
      if (this.preview()) {
         this.drawPreview(g, this.right() - PREVIEW_W, this.top() + 2, PREVIEW_W);
      }
   }

   /** Two example modules, drawn the way the menu draws them. */
   private void drawPreview(GuiGraphicsExtractor g, int x, int y, int w) {
      int ch = Theme.get().descriptions ? 32 : 22;
      int h = 30 + 2 * (ch + 4) + 16;
      Draw.roundFill(g, x, y, w, h, Math.min(Theme.radius(), 8), Theme.sunken());
      PixelIcons.CAT.draw(g, x + 8, y + 9, Theme.accent());
      Fonts.title(g, this.font, "Live preview", x + 25, y + 10, Ui.H2, FluffyScreen.TEXT);
      int cy = y + 26;
      for (int i = 0; i < 2; i++) {
         boolean on = i == 0 == this.demo;
         float t = this.anim("demo" + i, on, 14.0F);
         FluffyMenuScreen.drawCard(g, x + 6, cy, w - 12, ch, t, this.anim("demoOver" + i, this.over(x + 6, cy, w - 12, ch), 14.0F));
         this.text(g, i == 0 ? "Dungeon Map" : "Zoom", x + 14, cy + (Theme.get().descriptions ? 7 : 8), on ? FluffyScreen.TEXT : 0xFFC6BFD6);
         if (Theme.get().descriptions) {
            this.text(g, on ? "Turned on" : "Turned off", x + 14, cy + 19, FluffyScreen.TEXT_DIM);
         }
         Theme.toggle(g, x + w - 14 - Theme.SWITCH_W, cy + (ch - Theme.SWITCH_H) / 2, t);
         this.hit(x + 6, cy, w - 12, ch, () -> this.demo = !this.demo);
         cy += ch + 4;
      }
      this.centerText(g, "Click one to try it", x, cy + 3, w, FluffyScreen.TEXT_DIM);
   }

   @Override
   protected void save() {
      Theme.save();
      ChatCopier.save();
   }

   /** Back to the menu, built again in case the layout changed. */
   @Override
   public void onClose() {
      if (this.parent instanceof FluffyMenuScreen) {
         this.save();
         this.minecraft.gui.setScreen(FluffyMenuScreen.open(null));
      } else {
         super.onClose();
      }
   }
}
