package com.fluffyaddons.core.ui;

/** Old colour indices; now backed by the shared {@link Palette}. */
public final class Colors {
   public static final String[] NAMES = Palette.NAMES;
   public static final int[] RGB = Palette.RGB;
   public static final int DARK_GREEN = 2;
   public static final int GOLD = 6;
   public static final int GRAY = 7;
   public static final int BLUE = 9;
   public static final int DARK_AQUA = 3;
   public static final int DARK_RED = 4;
   public static final int GREEN = 10;
   public static final int AQUA = 11;
   public static final int RED = 12;
   public static final int WHITE = 15;

   private Colors() {
   }

   public static int argb(int index) {
      return Palette.argb(index);
   }
}
