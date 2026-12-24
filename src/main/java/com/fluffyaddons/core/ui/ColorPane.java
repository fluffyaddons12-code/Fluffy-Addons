package com.fluffyaddons.core.ui;

import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Where a color is picked: a square of shades with a rainbow bar under it, a hex code box and the shared
 * {@link Palette}'s presets. Used by the settings rows and by the mod's own windows. Values are Palette values
 * (see {@link Palette#custom(int)}).
 */
public final class ColorPane {
   private static final int SQUARE_H = 62;
   private static final int HUE_H = 7;
   private static final int CELL = 14;
   private static final int GAP = 6;
   private final IntSupplier get;
   private final IntConsumer set;
   private final int presets;
   public int x;
   public int y;
   public int w = 160;
   private float hue;
   private float sat;
   private float val = 1.0F;
   /** 0 = none, 1 = square, 2 = rainbow bar. */
   private int drag;
   private boolean typing;
   private String hex = "";

   /** chroma = false leaves out the rainbow preset, for things that can't animate. */
   public ColorPane(boolean chroma, IntSupplier get, IntConsumer set) {
      this.get = get;
      this.set = set;
      this.presets = chroma ? Palette.COUNT : Palette.CHROMA;
      this.sync();
   }

   /** Reads the value again, after it changed from outside. */
   public void sync() {
      int rgb = Palette.rgb(this.get.getAsInt());
      this.hsv(rgb);
      this.hex = Palette.hex(rgb).substring(1);
      this.typing = false;
   }

   private void hsv(int rgb) {
      float[] hsb = java.awt.Color.RGBtoHSB(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, null);
      if (hsb[1] > 0.0F) {
         this.hue = hsb[0];
      }
      this.sat = hsb[1];
      this.val = hsb[2];
   }

   private void applyHsv() {
      int rgb = java.awt.Color.HSBtoRGB(this.hue, this.sat, this.val) & 0xFFFFFF;
      this.set.accept(Palette.custom(rgb));
      this.hex = Palette.hex(rgb).substring(1);
   }

   private int cols() {
      return Math.max(1, (this.w + 3) / CELL);
   }

   private int rows() {
      return (this.presets + this.cols() - 1) / this.cols();
   }

   public int height() {
      return SQUARE_H + GAP + HUE_H + GAP + 16 + GAP + this.rows() * CELL - 2;
   }

   private int hueY() {
      return this.y + SQUARE_H + GAP;
   }

   private int hexY() {
      return this.hueY() + HUE_H + GAP;
   }

   private int presetY() {
      return this.hexY() + 16 + GAP;
   }

   public boolean typing() {
      return this.typing;
   }

   public boolean dragging() {
      return this.drag != 0;
   }

   private int presetAt(double mx, double my) {
      if (!Ui.in(mx, my, this.x, this.presetY(), this.cols() * CELL, this.rows() * CELL)) {
         return -1;
      }
      int i = (int)((my - this.presetY()) / CELL) * this.cols() + (int)((mx - this.x) / CELL);
      return i < this.presets ? i : -1;
   }

   public boolean click(double mx, double my) {
      this.typing = Ui.in(mx, my, this.x + 22, this.hexY(), 58, 16);
      int i = this.presetAt(mx, my);
      if (i >= 0) {
         this.set.accept(i);
         this.sync();
         return true;
      }
      if (!this.typing) {
         this.drag = Ui.in(mx, my, this.x - 2, this.y - 2, this.w + 4, SQUARE_H + 4) ? 1 : Ui.in(mx, my, this.x - 2, this.hueY() - 2, this.w + 4, HUE_H + 4) ? 2 : 0;
         this.drag(mx, my);
      }
      return this.typing || this.drag != 0;
   }

   public void drag(double mx, double my) {
      if (this.drag == 1) {
         this.sat = (float)Math.max(0.0, Math.min(1.0, (mx - this.x) / this.w));
         this.val = (float)Math.max(0.0, Math.min(1.0, 1.0 - (my - this.y) / SQUARE_H));
         this.applyHsv();
      } else if (this.drag == 2) {
         this.hue = (float)Math.max(0.0, Math.min(0.999, (mx - this.x) / this.w));
         if (this.sat < 0.05F || this.val < 0.05F) {
            this.sat = 1.0F;
            this.val = 1.0F;
         }
         this.applyHsv();
      }
   }

   public void release() {
      this.drag = 0;
   }

   public void stopTyping() {
      this.typing = false;
   }

   public void type(int codepoint) {
      char c = Character.toUpperCase((char)codepoint);
      if (this.hex.length() < 6 && (c >= '0' && c <= '9' || c >= 'A' && c <= 'F')) {
         this.hex = this.hex + c;
         this.applyHex();
      }
   }

   public void paste(String clip) {
      if (clip == null) {
         return;
      }
      String t = clip.trim().toUpperCase(Locale.ROOT);
      t = t.startsWith("#") ? t.substring(1) : t;
      if (t.matches("[0-9A-F]{6}")) {
         this.hex = t;
         this.applyHex();
      }
   }

   public void backspace() {
      if (!this.hex.isEmpty()) {
         this.hex = this.hex.substring(0, this.hex.length() - 1);
      }
   }

   private void applyHex() {
      if (this.hex.length() == 6) {
         int rgb = Integer.parseInt(this.hex, 16);
         this.set.accept(Palette.custom(rgb));
         this.hsv(rgb);
      }
   }

   /** Handles a key while the hex box is typed in. */
   public void key(net.minecraft.client.input.KeyEvent e) {
      int k = e.key();
      if (e.isPaste()) {
         this.paste(net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard());
      } else if (k == com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE) {
         this.backspace();
      } else if (k == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE || k == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || k == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) {
         this.typing = false;
      }
   }

   /** The square and the rainbow, built again only when the hue or the place changes. */
   private QuadBatch shades;
   private float shadesHue = Float.NaN;
   private int shadesX;
   private int shadesY;
   private int shadesW;

   private QuadBatch shades() {
      if (this.shades == null || this.shadesHue != this.hue || this.shadesX != this.x || this.shadesY != this.y || this.shadesW != this.w) {
         QuadBatch b = QuadBatch.begin();
         int end = this.x + this.w;
         for (int i = 0; i < this.w; i += 2) {
            int x1 = Math.min(end, this.x + i + 2);
            int top = 0xFF000000 | java.awt.Color.HSBtoRGB(this.hue, i / (float)(this.w - 1), 1.0F) & 0xFFFFFF;
            b.gradient(this.x + i, this.y, x1, this.y + SQUARE_H, top, 0xFF000000);
            b.fill(this.x + i, this.hueY(), x1, this.hueY() + HUE_H, 0xFF000000 | java.awt.Color.HSBtoRGB(i / (float)this.w, 1.0F, 1.0F) & 0xFFFFFF);
         }
         this.shades = b;
         this.shadesHue = this.hue;
         this.shadesX = this.x;
         this.shadesY = this.y;
         this.shadesW = this.w;
      }
      return this.shades;
   }

   public void draw(GuiGraphicsExtractor g, Font f, double mx, double my) {
      this.shades().submit(g);
      int kx = this.x + Math.round(this.sat * (this.w - 1));
      int ky = this.y + Math.round((1.0F - this.val) * (SQUARE_H - 1));
      Draw.roundOutline(g, kx - 3, ky - 3, 7, 7, 3, this.val > 0.6F && this.sat < 0.5F ? 0xFF17131F : 0xFFFFFFFF);
      Draw.roundFill(g, this.x + Math.round(this.hue * (this.w - 1)) - 2, this.hueY() - 1, 4, HUE_H + 2, 1, 0xFFFFFFFF);
      int sel = this.get.getAsInt();
      int hov = this.presetAt(mx, my);
      int hy = this.hexY();
      Draw.roundFill(g, this.x, hy, 18, 16, Math.min(Theme.radius(), 4), Palette.argb(sel));
      FluffyScreen.field(g, this.x + 22, hy, 58, 16, this.typing);
      String shown = "#" + this.hex + (this.typing && System.currentTimeMillis() / 500L % 2L == 0L ? "_" : "");
      Fonts.text(g, f, shown, this.x + 28, hy + 5, this.hex.length() == 6 || this.typing ? FluffyScreen.TEXT : FluffyScreen.TEXT_DIM, false);
      int shownIdx = hov >= 0 ? hov : sel;
      String name = Palette.isCustom(shownIdx) ? "Your own" : Palette.name(shownIdx);
      Fonts.text(g, f, FluffyScreen.fit(f, name, this.w - 88), this.x + 88, hy + 5, FluffyScreen.TEXT_DIM, false);
      int cols = this.cols();
      int r = Math.min(Theme.radius(), 3);
      for (int i = 0; i < this.presets; i++) {
         int cx = this.x + i % cols * CELL;
         int cy = this.presetY() + i / cols * CELL;
         Draw.roundFill(g, cx + 1, cy + 1, CELL - 4, CELL - 4, r, Palette.argb(i, i * 0.04F));
         if (i == sel || i == hov) {
            Draw.roundOutline(g, cx - 1, cy - 1, CELL, CELL, r + 1, i == sel ? 0xFFFFFFFF : 0x90FFFFFF);
         }
      }
   }
}
