package com.fluffyaddons.features.garden;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The DNA Analyzer's puzzle: every column holds the four colours once, two colours in a column can be swapped, and each colour
 * has to touch itself in the next column (one row up or down at most). Finds the fewest swaps.
 *
 * <p>A column is one number with two bits per row. When nothing may move more than one row, the next column can only be
 * the same one with neighbouring pairs swapped, and there are just five ways to do that.
 */
final class DnaBoard {
   /** The five ways: bit 0 swaps rows 0 and 1, bit 1 rows 1 and 2, bit 2 rows 2 and 3. */
   private static final int[] STEPS = {0, 1, 2, 4, 5};
   private static final int FAR = 1 << 20;

   private DnaBoard() {
   }

   /** Swaps as {column, row, other row}, or null without a solution. colors[column][row] is 0 to 3. */
   static List<int[]> solve(int[][] colors) {
      int[][] before = new int[colors.length][256];
      int[] total = new int[256];
      for (int c = 0; c < colors.length; c++) {
         int[] next = new int[256];
         Arrays.fill(next, FAR);
         for (int col = 0; col < 256; col++) {
            if (!whole(col)) continue;
            int prev = col;
            if (c > 0) for (int s : STEPS) {
               int p = step(col, s);
               if (total[p] < total[prev] || total[p] == total[prev] && p < prev) prev = p;
            }
            before[c][col] = prev;
            next[col] = (c == 0 ? 0 : total[prev]) + change(colors[c], col, c, null);
         }
         total = next;
      }
      int at = 0;
      for (int col = 1; col < 256; col++) if (total[col] < total[at]) at = col;
      if (total[at] >= FAR) return null;
      List<int[]> out = new ArrayList<>();
      for (int c = colors.length - 1; c >= 0; c--) {
         List<int[]> own = new ArrayList<>();
         change(colors[c], at, c, own);
         out.addAll(0, own);
         at = before[c][at];
      }
      return out;
   }

   /** Whether a column has all four colours. */
   private static boolean whole(int col) {
      return (1 << (col & 3) | 1 << (col >> 2 & 3) | 1 << (col >> 4 & 3) | 1 << (col >> 6)) == 15;
   }

   private static int step(int col, int swaps) {
      for (int r = 0; r < 3; r++) {
         if ((swaps >> r & 1) == 0) continue;
         int diff = (col >> 2 * r ^ col >> 2 * r + 2) & 3;
         col ^= diff << 2 * r | diff << 2 * r + 2;
      }
      return col;
   }

   /** How many swaps turn a column into the wanted one, added to out when it isn't null. */
   private static int change(int[] now, int want, int column, List<int[]> out) {
      int[] c = now.clone();
      int n = 0;
      for (int r = 0; r < 3; r++) {
         int color = want >> 2 * r & 3;
         for (int o = r + 1; o < 4 && c[r] != color; o++) {
            if (c[o] != color) continue;
            c[o] = c[r];
            c[r] = color;
            n++;
            if (out != null) out.add(new int[]{column, r, o});
         }
      }
      return n;
   }
}
