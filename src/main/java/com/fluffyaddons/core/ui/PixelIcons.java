package com.fluffyaddons.core.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Small icons for the mod's own screens, drawn as plain rectangles in any colour. The font's symbols (gear, search)
 * come out tiny and off-centre next to the Minecraft font; these sit on the same pixel grid as the text.
 */
public enum PixelIcons {
   /** The brand mark: a cat's head. */
   CAT(".X.........X.",
      ".XX.......XX.",
      ".XXX.....XXX.",
      ".XXXXXXXXXXX.",
      "XXXXXXXXXXXXX",
      "XXX.XXXXX.XXX",
      "XXX.XXXXX.XXX",
      "XXXXXXXXXXXXX",
      "XXXXXX.XXXXXX",
      ".XXXXXXXXXXX.",
      "..XXXXXXXXX.."),
   GEAR("...XXX...",
      ".XXXXXXX.",
      ".XXXXXXX.",
      "XXX...XXX",
      "XXX...XXX",
      "XXX...XXX",
      ".XXXXXXX.",
      ".XXXXXXX.",
      "...XXX..."),
   SEARCH(".XXXX....",
      "X....X...",
      "X....X...",
      "X....X...",
      "X....X...",
      ".XXXX....",
      ".....XX..",
      "......XX.",
      ".......X."),
   LIST("X.XXXXXXX",
      ".........",
      ".........",
      "X.XXXXXXX",
      ".........",
      ".........",
      "X.XXXXXXX"),
   LAYOUT("XXXXXXXXX",
      "X...X...X",
      "X...X...X",
      "X...XXXXX",
      "X...X...X",
      "X...X...X",
      "XXXXXXXXX"),
   REFRESH("...XXX.X.",
      ".XX...XX.",
      ".X...XXX.",
      "X........",
      "X.......X",
      "........X",
      ".XXX...X.",
      ".XX...XX.",
      ".X.XXX..."),
   DOWN("X...X",
      ".X.X.",
      "..X.."),
   UP("..X..",
      ".X.X.",
      "X...X"),
   RIGHT("X..",
      ".X.",
      "..X",
      ".X.",
      "X.."),
   STAR("..X..",
      ".XXX.",
      "XXXXX",
      ".XXX.",
      ".X.X."),
   CHECK("......X",
      ".....XX",
      "X...XX.",
      "XX.XX..",
      ".XXX...",
      "..X...."),
   LEFT("...XX",
      "..XX.",
      ".XX..",
      "XX...",
      ".XX..",
      "..XX.",
      "...XX"),
   NEXT("XX...",
      ".XX..",
      "..XX.",
      "...XX",
      "..XX.",
      ".XX..",
      "XX..."),
   BACK("...X.....",
      "..XX.....",
      ".XXXXXX..",
      "XXXXXXXX.",
      ".XXX..XXX",
      "..XX...XX",
      "...X...XX",
      "......XXX",
      "..XXXXXX."),
   PLUS("...XXX...",
      "...XXX...",
      "...XXX...",
      "XXXXXXXXX",
      "XXXXXXXXX",
      "XXXXXXXXX",
      "...XXX...",
      "...XXX...",
      "...XXX..."),
   BAN("..XXXXX..",
      ".XX...XX.",
      "XX...XXXX",
      "X...XXX.X",
      "X..XXX..X",
      "X.XXX...X",
      "XXXX...XX",
      ".XX...XX.",
      "..XXXXX.."),
   EDIT("......XX.",
      ".....XXXX",
      "....X.XXX",
      "...XXX.X.",
      "..XXXXX..",
      ".XXXXX...",
      "XXXXX....",
      "X.XX.....",
      "XXX......"),
   TRASH("...XXX...",
      "XXXXXXXXX",
      ".........",
      ".XXXXXXX.",
      ".X.X.X.X.",
      ".X.X.X.X.",
      ".X.X.X.X.",
      ".X.X.X.X.",
      ".XXXXXXX."),
   SAVE("XXXXXXXX.",
      "XX....XXX",
      "XX....XXX",
      "XXXXXXXXX",
      "XXXXXXXXX",
      "XX.....XX",
      "XX.....XX",
      "XX.....XX",
      "XXXXXXXXX");

   public final int w;
   public final int h;
   /** x, y, length of each horizontal run. */
   private final int[] runs;

   PixelIcons(String... rows) {
      this.h = rows.length;
      this.w = rows[0].length();
      int[] out = new int[rows.length * this.w * 3];
      int n = 0;
      for (int y = 0; y < rows.length; y++) {
         for (int x = 0; x < this.w; x++) {
            int s = x;
            while (x < this.w && rows[y].charAt(x) == 'X') {
               x++;
            }
            if (x > s) {
               out[n++] = s;
               out[n++] = y;
               out[n++] = x - s;
            }
         }
      }
      this.runs = java.util.Arrays.copyOf(out, n);
   }

   public void draw(GuiGraphicsExtractor g, int x, int y, int color) {
      if ((color >>> 24) == 0) {
         return;
      }
      QuadBatch b = QuadBatch.begin();
      for (int i = 0; i < this.runs.length; i += 3) {
         b.fill(x + this.runs[i], y + this.runs[i + 1], x + this.runs[i] + this.runs[i + 2], y + this.runs[i + 1] + 1, color);
      }
      b.submit(g);
   }

   /** Centred in a box. */
   public void centered(GuiGraphicsExtractor g, int x, int y, int bw, int bh, int color) {
      this.draw(g, x + (bw - this.w) / 2, y + (bh - this.h) / 2, color);
   }
}
