package com.fluffyaddons.core.ui;

/**
 * The shared colour set every module picks from (replaces the 16 Minecraft text colours and Galaxy Hand colours).
 * Indices 0-15 sit where the old Minecraft colours were, so saved configs keep a similar colour. The last entry,
 * {@link #CHROMA}, is an animated rainbow. Use {@link #argb(int)} every frame so Chroma animates, and the
 * {@code ColorPicker} row in {@link FluffyScreen} to let players choose.
 */
public final class Palette {
   public static final String[] NAMES = {
      "Black", "Navy", "Forest", "Teal", "Crimson", "Purple", "Amber", "Silver",
      "Slate", "Blue", "Green", "Cyan", "Red", "Pink", "Yellow", "White",
      "Orange", "Violet", "Lime", "Sky", "Lavender", "Mint", "Chroma"
   };
   /** RGB (no alpha). Chroma's slot holds its swatch colour; its real colour comes from {@link #argb(int)}. */
   public static final int[] RGB = {
      0x1C1C22, 0x3B5BDB, 0x2F9E44, 0x12B886, 0xE03131, 0x9C36B5, 0xF59F00, 0xADB5BD,
      0x495057, 0x4C6EF5, 0x51CF66, 0x22B8CF, 0xFF6B6B, 0xF783AC, 0xFFD43B, 0xF8F9FA,
      0xFF922B, 0x845EF7, 0x94D82D, 0x74C0FC, 0xB197FC, 0x63E6BE, 0xFF5CA8
   };
   public static final int COUNT = NAMES.length;
   public static final int CHROMA = COUNT - 1;
   /** Values with this bit set are a custom colour (wheel / hex): the low 24 bits are the RGB. */
   public static final int CUSTOM = 0x40000000;

   private Palette() {
   }

   public static int clamp(int i) {
      return isCustom(i) ? i : Math.max(0, Math.min(COUNT - 1, i));
   }

   public static boolean isCustom(int i) {
      return (i & CUSTOM) != 0;
   }

   /** Stored value for a custom RGB colour. */
   public static int custom(int rgb) {
      return CUSTOM | rgb & 0xFFFFFF;
   }

   public static String hex(int rgb) {
      return String.format("#%06X", rgb & 0xFFFFFF);
   }

   public static boolean isChroma(int i) {
      return clamp(i) == CHROMA;
   }

   public static String name(int i) {
      return isCustom(i) ? hex(i) : NAMES[clamp(i)];
   }

   /** Opaque ARGB. Chroma cycles through the rainbow over time. */
   public static int argb(int i) {
      return argb(i, 0.0F);
   }

   /** Opaque ARGB; offset (0-1) shifts Chroma's hue so several things can show a moving rainbow. */
   public static int argb(int i, float offset) {
      return 0xFF000000 | rgb(i, offset);
   }

   public static int rgb(int i) {
      return rgb(i, 0.0F);
   }

   public static int rgb(int i, float offset) {
      if (isCustom(i)) {
         return i & 0xFFFFFF;
      }
      i = clamp(i);
      if (i != CHROMA) {
         return RGB[i];
      }
      float hue = (System.currentTimeMillis() % 4000L) / 4000.0F + offset;
      return java.awt.Color.HSBtoRGB(hue - (float)Math.floor(hue), 0.62F, 1.0F) & 0xFFFFFF;
   }

   /** Same colour with the given alpha (0-1). */
   public static int argb(int i, float offset, float alpha) {
      return Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F) << 24 | rgb(i, offset);
   }

   /** Closest non-Chroma entry to an RGB colour (for configs that store raw colours). */
   public static int nearest(int rgb) {
      int best = 0;
      long bestD = Long.MAX_VALUE;
      for (int i = 0; i < CHROMA; i++) {
         int dr = (RGB[i] >> 16 & 0xFF) - (rgb >> 16 & 0xFF);
         int dg = (RGB[i] >> 8 & 0xFF) - (rgb >> 8 & 0xFF);
         int db = (RGB[i] & 0xFF) - (rgb & 0xFF);
         long d = (long)dr * dr + (long)dg * dg + (long)db * db;
         if (d < bestD) {
            bestD = d;
            best = i;
         }
      }
      return best;
   }
}
