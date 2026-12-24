package com.fluffyaddons.core.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Minecraft's color and format codes. Clicking one copies it (as "&amp;x") to paste into a text box with Ctrl+V. */
public final class FormatCodesScreen extends WindowScreen {
   private static final String[][] COLORS = {
      {"0", "Black"}, {"1", "Dark blue"}, {"2", "Dark green"}, {"3", "Dark aqua"},
      {"4", "Dark red"}, {"5", "Dark purple"}, {"6", "Gold"}, {"7", "Gray"},
      {"8", "Dark gray"}, {"9", "Blue"}, {"a", "Green"}, {"b", "Aqua"},
      {"c", "Red"}, {"d", "Light purple"}, {"e", "Yellow"}, {"f", "White"}};
   private static final int[] RGB = {
      0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
      0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};
   private static final String[][] FORMATS = {
      {"l", "Bold"}, {"o", "Italic"}, {"n", "Underline"}, {"m", "Strike"}, {"k", "Scrambled"}, {"r", "Reset"}};

   private String copied = "";
   private long copiedAt;

   public FormatCodesScreen(Screen parent) {
      super("Color Codes", parent, 330, 250);
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      int x = this.left();
      int w = this.right() - x;
      int y = this.top();
      int gap = 4;
      int cell = (w - gap * 2) / 3;
      int row = Math.min(21, (this.bottom() - 14 - y - 6) / 8);
      for (int i = 0; i < COLORS.length; i++) {
         int cx = x + i % 3 * (cell + gap);
         int cy = y + i / 3 * row;
         this.cell(g, cx, cy, cell, row - 3, COLORS[i][0]);
         Draw.roundFill(g, cx + 5, cy + (row - 13) / 2, 10, 10, Math.min(Theme.radius(), 3), 0xFF000000 | RGB[i]);
         this.fit(g, COLORS[i][1], cx + 20, cy + (row - 11) / 2, cell - 38, FluffyScreen.TEXT);
      }
      y += row * 6 + 6;
      for (int i = 0; i < FORMATS.length; i++) {
         int cx = x + i % 3 * (cell + gap);
         int cy = y + i / 3 * row;
         this.cell(g, cx, cy, cell, row - 3, FORMATS[i][0]);
         // Minecraft's own font: the format shows in it.
         g.text(this.font, "\u00a7" + FORMATS[i][0] + FORMATS[i][1], cx + 7, cy + (row - 11) / 2, FluffyScreen.TEXT, false);
      }
      boolean recent = System.currentTimeMillis() - this.copiedAt < 1500L;
      this.fit(g, recent ? "Copied &" + this.copied + ", paste it with Ctrl+V" : "Click one to copy it, then put it in front of the text", x, this.bottom() - 8, w, recent ? Ui.OK : FluffyScreen.TEXT_DIM);
   }

   private void cell(GuiGraphicsExtractor g, int x, int y, int w, int h, String code) {
      Draw.roundFill(g, x, y, w, h, Math.min(Theme.radius(), 6), this.over(x, y, w, h) ? Theme.raised() : Theme.card());
      this.rightText(g, "&" + code, x + w - 6, y + (h - 8) / 2, FluffyScreen.TEXT_DIM);
      this.hit(x, y, w, h, () -> {
         Minecraft.getInstance().keyboardHandler.setClipboard("&" + code);
         this.copied = code;
         this.copiedAt = System.currentTimeMillis();
      });
   }
}
