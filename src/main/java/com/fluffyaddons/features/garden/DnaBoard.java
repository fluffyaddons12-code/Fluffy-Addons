package com.fluffyaddons.features.garden;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The DNA Analyzer's puzzle: every column holds the four colours once, two colours in a column can be swapped, and each colour
 * has to touch itself in the next column (one row up or down at most). Finds the fewest swaps. Based on SkyHanni (LGPL-2.1).
 */
final class DnaBoard {
   private static final int[][] ORDERS = orders();
   /** Which orders can stand next to each other. */
   private static final boolean[][] FITS = fits();
   private static final int NONE = 1000;

   private DnaBoard() {
   }

   /** Swaps as {column, row, other row}, or null without a solution. colors[column][row] is 0 to 3. */
   static List<int[]> solve(int[][] colors) {
      int n = colors.length;
      int[][] cost = new int[n][ORDERS.length];
      int[][] from = new int[n][ORDERS.length];
      for (int c = 0; c < n; c++) {
         for (int o = 0; o < ORDERS.length; o++) {
            int own = swaps(colors[c], ORDERS[o], c, null);
            if (c == 0) {
               cost[c][o] = own;
               continue;
            }
            int best = NONE;
            for (int q = 0; q < ORDERS.length; q++) {
               if (cost[c - 1][q] < best && FITS[q][o]) {
                  best = cost[c - 1][q];
                  from[c][o] = q;
               }
            }
            cost[c][o] = Math.min(NONE, best + own);
         }
      }
      int end = 0;
      for (int o = 1; o < ORDERS.length; o++) if (cost[n - 1][o] < cost[n - 1][end]) end = o;
      if (cost[n - 1][end] >= NONE) return null;
      int[] pick = new int[n];
      for (int c = n - 1; c >= 0; c--) {
         pick[c] = end;
         end = from[c][end];
      }
      List<int[]> out = new ArrayList<>();
      for (int c = 0; c < n; c++) swaps(colors[c], ORDERS[pick[c]], c, out);
      return out;
   }

   /** How many swaps turn one column into the other, added to out when it isn't null. */
   private static int swaps(int[] now, int[] want, int column, List<int[]> out) {
      int[] c = now.clone();
      int n = 0;
      for (int r = 0; r < 4; r++) {
         if (c[r] == want[r]) continue;
         int o = r + 1;
         while (c[o] != want[r]) o++;
         c[o] = c[r];
         c[r] = want[r];
         n++;
         if (out != null) out.add(new int[]{column, r, o});
      }
      return n;
   }

   private static int[][] orders() {
      List<int[]> out = new ArrayList<>();
      for (int i = 0; i < 256; i++) {
         int[] o = {i & 3, i >> 2 & 3, i >> 4 & 3, i >> 6 & 3};
         if (Arrays.stream(o).distinct().count() == 4L) out.add(o);
      }
      return out.toArray(new int[0][]);
   }

   private static boolean[][] fits() {
      boolean[][] out = new boolean[ORDERS.length][ORDERS.length];
      for (int a = 0; a < ORDERS.length; a++) {
         for (int b = 0; b < ORDERS.length; b++) {
            boolean ok = true;
            for (int r = 0; r < 4; r++) {
               int o = 0;
               while (ORDERS[b][o] != ORDERS[a][r]) o++;
               ok &= Math.abs(o - r) <= 1;
            }
            out[a][b] = ok;
         }
      }
      return out;
   }
}
