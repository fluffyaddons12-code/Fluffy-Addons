package com.fluffyaddons.features.crosshair;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Scenery;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.Thumbs;
import com.fluffyaddons.core.ui.Ui;
import com.fluffyaddons.core.util.Keys;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

/** Settings with a live preview and the shapes beside them; with "Draw" picked, the drawing board sits beside the preview. */
final class CrosshairScreen extends FluffyScreen {
   private static final String[] NAMES = {"Cross", "Dot", "Circle", "T", "X", "Square", "Arrow", "Draw",
      "Diamond", "Triangle", "Hexagon", "Octagon", "Corners", "Brackets", "Arcs", "Split", "Double", "Scope",
      "Star", "Y", "Chevrons", "Lines", "Dots", "Heart", "Paw", "Cat", "Sparkle", "Skull", "Smiley"};
   /** Room under the drawing board for the hint. */
   private static final int HINT = 14;
   private static final int SPACE = 6;
   private final CrosshairShape preview = new CrosshairShape();
   /** One small crosshair per shape for the tiles, so each keeps its worked-out rectangles. */
   private final CrosshairShape[] icons = new CrosshairShape[Crosshair.SHAPES.length];
   private final Crosshair.Cfg[] iconLooks = new Crosshair.Cfg[Crosshair.SHAPES.length];
   private Tiles shapes;
   /** The first line of shape tiles in view; the rest are reached with the mouse wheel. -1 = show the picked one. */
   private int line = -1;
   /** 0 = not drawing, 1 = adding squares, 2 = removing them. */
   private int brush;

   CrosshairScreen(Screen parent) {
      super(Crosshair.INSTANCE.name, parent);
      for (int i = 0; i < this.icons.length; i++) {
         this.icons[i] = new CrosshairShape();
         Crosshair.Cfg c = this.iconLooks[i] = new Crosshair.Cfg();
         c.shape = i;
         c.outline = false;
         c.dotSize = 2;
      }
   }

   private static Crosshair.Cfg cfg() {
      return Crosshair.Cfg.get();
   }

   @Override
   protected void buildRows() {
      Crosshair.Cfg c = cfg();
      BooleanSupplier drawn = () -> c.shape == Crosshair.DRAWN;
      this.rows.add(new Toggle("Enabled", Crosshair.INSTANCE::isEnabled, Crosshair.INSTANCE::setEnabled));
      this.shapes = new Tiles("", 8, 0.62F, () -> NAMES, () -> c.shape, v -> {
         c.shape = v;
         this.rebuildSoon();
      }, this::icon);
      if (drawn.getAsBoolean()) {
         this.rows.add(new Slider("Drawing scale", 0.5, 3, 0.5, () -> c.cell, v -> c.cell = v, v -> num(v) + "x"));
         this.rows.add(new Action("Clear drawing", () -> java.util.Arrays.fill(c.drawing, 0)));
      } else if (c.shape >= Crosshair.HEART) {
         this.rows.add(new Slider("Size", 1, 20, 0.5, () -> c.length, v -> c.length = v, CrosshairScreen::num));
      } else if (c.shape != Crosshair.DOT) {
         this.rows.add(new Slider("Size", 1, 20, 0.5, () -> c.length, v -> c.length = v, CrosshairScreen::num));
         this.rows.add(new Slider("Thickness", 0.5, 6, 0.5, () -> c.thickness, v -> c.thickness = v, CrosshairScreen::num));
         if (Crosshair.hasGap(c.shape)) {
            this.rows.add(new Slider("Gap", 0, 15, 0.5, () -> c.gap, v -> c.gap = v, CrosshairScreen::num));
         }
         this.rows.add(new Toggle("Center dot", () -> c.dot, v -> {
            c.dot = v;
            this.rebuildSoon();
         }));
      }
      if (!drawn.getAsBoolean() && (c.dot && c.shape < Crosshair.HEART || c.shape == Crosshair.DOT)) {
         this.rows.add(new Slider("Dot size", 0.5, 8, 0.5, () -> c.dotSize, v -> c.dotSize = v, CrosshairScreen::num));
      }
      if (Crosshair.canFill(c.shape)) {
         boolean picture = c.shape >= Crosshair.HEART;
         this.rows.add(new Toggle("Filled in", () -> picture ? !c.hollow : c.filled, v -> {
            if (picture) c.hollow = !v;
            else c.filled = v;
            this.rebuildSoon();
         }));
         if (!picture && c.filled) {
            this.lock(new Slider("Fill opacity", 0.1, 1, 0.05, () -> c.fillOpacity, v -> c.fillOpacity = v, v -> Math.round(v * 100) + "%"), () -> c.invert);
         }
      }
      this.rows.add(new Slider("Rotation", 0, 345, 15, () -> c.rotation, v -> c.rotation = v, v -> num(v) + "°"));
      this.rows.add(new Slider("Width", 0.5, 2, 0.1, () -> c.width, v -> c.width = v, v -> Math.round(v * 100) + "%"));
      this.rows.add(new Slider("Height", 0.5, 2, 0.1, () -> c.height, v -> c.height = v, v -> Math.round(v * 100) + "%"));
      this.rows.add(new Slider("Spin", 0, 2, 0.1, () -> c.spin, v -> c.spin = v, v -> v < 0.05 ? "Off" : num(Math.round(v * 10) / 10.0) + "x"));
      this.rows.add(new Header("Color"));
      this.rows.add(new Toggle("Rainbow", () -> c.rainbow, v -> {
         c.rainbow = v;
         this.rebuildSoon();
      }));
      if (c.rainbow) {
         this.rows.add(new Slider("Rainbow speed", 0.2, 3, 0.2, () -> c.rainbowSpeed, v -> c.rainbowSpeed = v, v -> num(Math.round(v * 10) / 10.0) + "x"));
      }
      this.lock(new ColorPicker("Color", () -> c.color, v -> c.color = v), () -> c.invert || c.rainbow);
      this.lock(new Slider("Opacity", 0.1, 1, 0.05, () -> c.opacity, v -> c.opacity = v, v -> Math.round(v * 100) + "%"), () -> c.invert);
      this.rows.add(new Toggle("Invert colors behind it", () -> c.invert, v -> c.invert = v));
      this.lock(new Toggle("Outline", () -> c.outline, v -> c.outline = v), () -> c.invert);
      this.lock(new ColorPicker("Outline color", () -> c.outlineColor, v -> c.outlineColor = v), () -> c.invert || !c.outline);
      this.lock(new Slider("Outline thickness", 0.5, 3, 0.5, () -> c.outlineSize, v -> c.outlineSize = v, CrosshairScreen::num), () -> c.invert || !c.outline);
      this.rows.add(new Header("In game"));
      this.lock(new Toggle("Change color on mobs in reach", () -> c.mobColor, v -> c.mobColor = v), () -> c.invert);
      this.lock(new ColorPicker("Color on mobs", () -> c.mobColorPick, v -> c.mobColorPick = v), () -> c.invert || !c.mobColor);
      this.lock(new Toggle("Spread while moving", () -> c.moveSpread, v -> c.moveSpread = v), () -> drawn.getAsBoolean() || c.shape == Crosshair.DOT || c.shape == Crosshair.ARROW || c.shape >= Crosshair.HEART);
      this.rows.add(new Toggle("Show in third person", () -> c.thirdPerson, v -> c.thirdPerson = v));
   }

   private void lock(Row row, BooleanSupplier locked) {
      row.locked = locked;
      this.rows.add(row);
   }

   private static String num(double v) {
      return v == Math.rint(v) ? String.valueOf((int)v) : String.valueOf(v);
   }

   private void icon(GuiGraphicsExtractor g, int i, int x, int y, int w, int h) {
      if (i == Crosshair.DRAWN) {
         PixelIcons.EDIT.centered(g, x, y, w, h, TEXT);
         return;
      }
      int scale = Math.max(1, this.minecraft.getWindow().getGuiScale());
      this.icons[i].draw(g, this.iconLooks[i], (x + w / 2.0F) * scale, (y + h / 2.0F) * scale, 0.0F, 0xFFFFFF);
   }

   @Override
   protected int stageWidth() {
      return 404;
   }

   private boolean drawing() {
      return cfg().shape == Crosshair.DRAWN;
   }

   @Override
   protected int stageHeight() {
      return 312;
   }

   /** Lines of tiles in view: two, or one in a low window so there is room to draw. */
   private int shown() {
      return this.stageH >= 220 ? 2 : 1;
   }

   /** Tiles in one line: the same sum Tiles does for its own width (the stage plus 8 at each side). */
   private int perLine() {
      return Math.max(8, (this.stageW + 16 - 12) / 72);
   }

   private int lines() {
      return (Crosshair.SHAPES.length + this.perLine() - 1) / this.perLine();
   }

   /** How far apart the lines of tiles are, again as Tiles lays them out. */
   private int lineH() {
      int tile = (this.stageW - (this.perLine() - 1) * 4) / this.perLine();
      return Math.round((tile - 4) * 0.62F) + 2 + 14 + 4;
   }

   private int tilesH() {
      return this.shown() * this.lineH() + 4;
   }

   private int tilesTop() {
      return this.stageY + this.stageH - this.tilesH() + 4;
   }

   /** Height of the picture above the shape tiles. */
   private int viewH() {
      return this.stageH - this.tilesH() - 2;
   }

   private int cell() {
      return Math.max(3, Math.min((this.stageW * 3 / 5) / Crosshair.GRID, (this.viewH() - HINT) / Crosshair.GRID));
   }

   private int boardX() {
      return this.stageX + this.stageW - this.cell() * Crosshair.GRID - 2;
   }

   private int boardY() {
      return this.stageY + (this.viewH() - HINT - this.cell() * Crosshair.GRID) / 2;
   }

   @Override
   protected void drawStage(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
      Crosshair.Cfg c = cfg();
      this.drawTiles(g, x - 8, w + 16, mx, my);
      int vh = this.viewH();
      int vw = this.drawing() ? this.boardX() - SPACE - x : w;
      if (!Thumbs.draw(g, "scenery", x, y, vw, vh, () -> new Thumbs.Pixels(Scenery.day(192, 108), 192, 108))) {
         g.fill(x, y, x + vw, y + vh, Theme.sunken());
      }
      int scale = Math.max(1, this.minecraft.getWindow().getGuiScale());
      g.enableScissor(x, y, x + vw, y + vh);
      this.preview.draw(g, c, (x + vw / 2.0F) * scale, (y + vh / 2.0F) * scale, 0.0F, Crosshair.color(c, c.color));
      g.disableScissor();
      if (c.mobColor && !c.invert && !this.drawing()) {
         String note = "Changes color on mobs";
         int nw = Fonts.width(this.font, note) + 12;
         Draw.roundFill(g, x + 6, y + vh - 22, nw, 16, 5, Theme.fade(Theme.bg(), 0.9F));
         Fonts.text(g, this.font, note, x + 12, y + vh - 18, TEXT, false);
      }
      if (this.drawing()) this.drawBoard(g, c, mx, my);
   }

   private void drawTiles(GuiGraphicsExtractor g, int x, int w, int mx, int my) {
      int most = this.lines() - this.shown();
      if (this.line < 0) this.line = cfg().shape / this.perLine() - this.shown() + 1;
      this.line = Math.max(0, Math.min(most, this.line));
      int top = this.tilesTop();
      int height = this.shown() * this.lineH();
      g.enableScissor(x, top, x + w, top + height);
      this.stageRow(g, this.shapes, x, top - this.line * this.lineH(), w, mx, my);
      g.disableScissor();
      Ui.scrollbar(g, x + w - 6, top, height, this.lines() * this.lineH(), this.line * this.lineH());
   }

   private boolean onTiles(double my) {
      return my >= this.tilesTop() && my < this.tilesTop() + this.shown() * this.lineH();
   }

   @Override
   protected boolean scrollStage(double mx, double my, double by) {
      if (!this.onTiles(my) || by == 0) return false;
      this.line = Math.max(0, Math.min(this.lines() - this.shown(), this.line - (int)Math.signum(by)));
      return true;
   }

   @Override
   protected boolean clickStage(double mx, double my, int button) {
      if (this.onTiles(my) && this.shapes.contains(mx, my)) {
         this.shapes.click(mx, my);
         return true;
      }
      return false;
   }

   private void drawBoard(GuiGraphicsExtractor g, Crosshair.Cfg c, int mx, int my) {
      int s = this.cell();
      int bx = this.boardX();
      int by = this.boardY();
      int n = Crosshair.GRID * s;
      int lit = Palette.argb(c.color);
      Draw.roundFill(g, bx - 2, by - 2, n + 4, n + 4, 2, Theme.sunken());
      // The middle row and column, so it's easy to keep a drawing centred.
      int mid = Crosshair.GRID / 2 * s;
      g.fill(bx + mid, by, bx + mid + s, by + n, 0x18FFFFFF);
      g.fill(bx, by + mid, bx + n, by + mid + s, 0x18FFFFFF);
      for (int i = 1; i < Crosshair.GRID; i++) {
         g.fill(bx + i * s, by, bx + i * s + 1, by + n, 0x14FFFFFF);
         g.fill(bx, by + i * s, bx + n, by + i * s + 1, 0x14FFFFFF);
      }
      for (int row = 0; row < Crosshair.GRID; row++) {
         int bits = c.drawing[row];
         for (int col = 0; bits >> col != 0; col++) {
            // Neighbours in one bar, so a full board stays a handful of rectangles.
            if ((bits >> col & 1) == 0) continue;
            int end = col;
            while ((bits >> end & 1) != 0) end++;
            g.fill(bx + col * s, by + row * s, bx + end * s, by + row * s + s, lit);
            col = end - 1;
         }
      }
      if (this.onBoard(mx, my) && this.openDropdown == null) {
         int hx = bx + (mx - bx) / s * s;
         int hy = by + (my - by) / s * s;
         g.fill(hx, hy, hx + s, hy + s, Theme.accent(0.6F));
      }
      String hint = fit(this.font, "Click or drag to draw", n);
      Fonts.text(g, this.font, hint, bx + (n - Fonts.width(this.font, hint)) / 2, by + n + 6, TEXT_MUTED, false);
   }

   private boolean onBoard(double mx, double my) {
      int n = this.cell() * Crosshair.GRID;
      return cfg().shape == Crosshair.DRAWN && mx >= this.boardX() && mx < this.boardX() + n && my >= this.boardY() && my < this.boardY() + n;
   }

   private void paint(double mx, double my) {
      if (!this.onBoard(mx, my)) return;
      int bit = 1 << (int)(mx - this.boardX()) / this.cell();
      int row = (int)(my - this.boardY()) / this.cell();
      if (this.brush == 1) cfg().drawing[row] |= bit;
      else cfg().drawing[row] &= ~bit;
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
      if (this.openDropdown == null && this.onBoard(e.x(), e.y()) && Keys.button(e) <= 1) {
         int bit = 1 << (int)(e.x() - this.boardX()) / this.cell();
         boolean lit = (cfg().drawing[(int)(e.y() - this.boardY()) / this.cell()] & bit) != 0;
         this.brush = Keys.button(e) == 1 || lit ? 2 : 1;
         this.paint(e.x(), e.y());
         return true;
      }
      return super.mouseClicked(e, doubleClick);
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      if (this.brush != 0) {
         // Fill in between two mouse positions, so a fast stroke has no holes.
         int steps = Math.max(1, (int)Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)) / this.cell()));
         for (int i = 0; i <= steps; i++) this.paint(e.x() - dx * i / steps, e.y() - dy * i / steps);
         return true;
      }
      return super.mouseDragged(e, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      if (this.brush != 0) {
         this.brush = 0;
         return true;
      }
      return super.mouseReleased(e);
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      Crosshair.Cfg.reset();
      this.rebuild();
      return true;
   }

   @Override
   protected void save() {
      cfg().save();
   }
}
