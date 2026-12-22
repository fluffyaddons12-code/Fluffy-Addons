package com.fluffyaddons.features.crosshair;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.util.Keys;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

/** Settings with a live preview beside them; with "Draw your own" picked, the drawing board sits under the preview. */
final class CrosshairScreen extends FluffyScreen {
   private static final int CARD = 137;
   private static final int EDGE = 8;
   /** Room under the drawing board for the hint. */
   private static final int HINT = 14;
   private final CrosshairShape preview = new CrosshairShape();
   /** 0 = not drawing, 1 = adding squares, 2 = removing them. */
   private int brush;

   CrosshairScreen(Screen parent) {
      super(Crosshair.INSTANCE.name, parent);
   }

   private static Crosshair.Cfg cfg() {
      return Crosshair.Cfg.get();
   }

   @Override
   protected void buildRows() {
      Crosshair.Cfg c = cfg();
      BooleanSupplier drawn = () -> c.shape == Crosshair.DRAWN;
      BooleanSupplier noLines = () -> c.shape == Crosshair.DRAWN || c.shape == Crosshair.DOT;
      this.rows.add(new Toggle("Enabled", Crosshair.INSTANCE::isEnabled, Crosshair.INSTANCE::setEnabled));
      this.rows.add(new Header("Shape"));
      this.rows.add(new Dropdown("Shape", Crosshair.SHAPES, () -> c.shape, v -> c.shape = v));
      this.lock(new Slider("Size", 1, 20, 0.5, () -> c.length, v -> c.length = v, CrosshairScreen::num), noLines);
      this.lock(new Slider("Thickness", 0.5, 6, 0.5, () -> c.thickness, v -> c.thickness = v, CrosshairScreen::num), noLines);
      this.lock(new Slider("Gap", 0, 15, 0.5, () -> c.gap, v -> c.gap = v, CrosshairScreen::num), () -> c.shape != Crosshair.CROSS && c.shape != Crosshair.T && c.shape != Crosshair.X);
      this.lock(new Toggle("Center dot", () -> c.dot, v -> c.dot = v), noLines);
      this.lock(new Slider("Dot size", 0.5, 8, 0.5, () -> c.dotSize, v -> c.dotSize = v, CrosshairScreen::num), () -> drawn.getAsBoolean() || c.shape != Crosshair.DOT && !c.dot);
      this.lock(new Slider("Drawing scale", 0.5, 3, 0.5, () -> c.cell, v -> c.cell = v, v -> num(v) + "x"), () -> !drawn.getAsBoolean());
      this.lock(new Action("Clear drawing", () -> java.util.Arrays.fill(c.drawing, 0)), () -> !drawn.getAsBoolean());
      this.rows.add(new Header("Color"));
      this.lock(new ColorPicker("Color", () -> c.color, v -> c.color = v), () -> c.invert);
      this.lock(new Slider("Opacity", 0.1, 1, 0.05, () -> c.opacity, v -> c.opacity = v, v -> Math.round(v * 100) + "%"), () -> c.invert);
      this.rows.add(new Toggle("Invert colors behind it", () -> c.invert, v -> c.invert = v));
      this.lock(new Toggle("Outline", () -> c.outline, v -> c.outline = v), () -> c.invert);
      this.lock(new ColorPicker("Outline color", () -> c.outlineColor, v -> c.outlineColor = v), () -> c.invert || !c.outline);
      this.lock(new Slider("Outline thickness", 0.5, 3, 0.5, () -> c.outlineSize, v -> c.outlineSize = v, CrosshairScreen::num), () -> c.invert || !c.outline);
      this.rows.add(new Header("In game"));
      this.lock(new Toggle("Change color on mobs in reach", () -> c.mobColor, v -> c.mobColor = v), () -> c.invert);
      this.lock(new ColorPicker("Color on mobs", () -> c.mobColorPick, v -> c.mobColorPick = v), () -> c.invert || !c.mobColor);
      this.lock(new Toggle("Spread while moving", () -> c.moveSpread, v -> c.moveSpread = v), () -> drawn.getAsBoolean() || c.shape == Crosshair.DOT || c.shape == Crosshair.ARROW);
      this.rows.add(new Toggle("Show in third person", () -> c.thirdPerson, v -> c.thirdPerson = v));
   }

   private void lock(Row row, BooleanSupplier locked) {
      row.locked = locked;
      this.rows.add(row);
   }

   private static String num(double v) {
      return v == Math.rint(v) ? String.valueOf((int)v) : String.valueOf(v);
   }

   @Override
   protected int cardWidth() {
      return CARD;
   }

   private int cell() {
      return Math.max(3, Math.min((CARD - 2 * EDGE) / Crosshair.GRID, (this.panelH - HEADER - HINT - 56) / Crosshair.GRID));
   }

   private int boardX() {
      return this.cardX + (CARD - this.cell() * Crosshair.GRID) / 2;
   }

   private int boardY() {
      return this.py + this.panelH - HINT - EDGE - this.cell() * Crosshair.GRID;
   }

   @Override
   protected void drawCard(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
      Crosshair.Cfg c = cfg();
      Fonts.text(g, this.font, "Preview", x + EDGE, y + PAD + 1, -1, false);
      boolean board = c.shape == Crosshair.DRAWN;
      int top = y + HEADER - 4;
      int bottom = board ? this.boardY() - EDGE : y + h - EDGE;
      // Half bright sky, half dark cave, to see whether it stands out on both.
      int mid = x + w / 2;
      g.fill(x + EDGE, top, mid, bottom, 0xFF8FB8E8);
      g.fill(mid, top, x + w - EDGE, bottom, 0xFF26232E);
      int scale = Math.max(1, this.minecraft.getWindow().getGuiScale());
      g.enableScissor(x + EDGE, top, x + w - EDGE, bottom);
      this.preview.draw(g, c, mid * scale, (top + bottom) / 2.0F * scale, 0.0F, Palette.rgb(c.color));
      g.disableScissor();
      if (board) this.drawBoard(g, c, mx, my);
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
      String hint = fit(this.font, "Click or drag to draw", CARD - 2 * EDGE);
      Fonts.text(g, this.font, hint, this.cardX + (CARD - Fonts.width(this.font, hint)) / 2, by + n + 7, TEXT_MUTED, false);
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
