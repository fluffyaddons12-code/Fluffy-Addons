package com.fluffyaddons.core.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class Draw {
   private Draw() {
   }

   /** Small words that stay lowercase in titles (unless first, or right after a colon). */
   private static final java.util.Set<String> MINOR = java.util.Set.of(
      "a", "an", "the", "and", "or", "but", "nor", "of", "to", "in", "on", "at", "by", "for", "with", "from", "as", "per", "via", "vs"
   );

   /** Results of {@link #title}, which menus ask for every frame with the same handful of strings. */
   private static final java.util.Map<String, String> TITLES = new java.util.concurrent.ConcurrentHashMap<>();

   /** Title Case: capitalises every major word, keeps small words like "a", "an", "the", "to" lowercase. Keeps § codes. */
   public static String title(String text) {
      String hit = TITLES.get(text);
      if (hit != null) {
         return hit;
      }
      String out = titleUncached(text);
      if (TITLES.size() > 2048) {
         TITLES.clear();
      }
      TITLES.put(text, out);
      return out;
   }

   private static String titleUncached(String text) {
      StringBuilder b = new StringBuilder(text.length());
      boolean start = true;
      boolean first = true;
      int n = text.length();
      for (int i = 0; i < n; i++) {
         char c = text.charAt(i);
         if (c == '\u00a7' && i + 1 < n) {
            b.append(c).append(text.charAt(++i));
         } else if (Character.isLetter(c)) {
            if (start) {
               int j = i;
               while (j < n && (Character.isLetter(text.charAt(j)) || text.charAt(j) == '\'')) {
                  j++;
               }
               String word = text.substring(i, j);
               boolean minor = !first && MINOR.contains(word.toLowerCase(java.util.Locale.ROOT));
               b.append(minor ? word.toLowerCase(java.util.Locale.ROOT) : Character.toUpperCase(word.charAt(0)) + word.substring(1));
               i = j - 1;
               first = false;
            } else {
               b.append(c);
            }
            start = false;
         } else {
            b.append(c);
            start = Character.isWhitespace(c) || c == '(' || c == '-' || c == '/' || c == '[' || c == '"';
            if (c == ':' || c == '.' || c == '!' || c == '?') {
               first = true;
            }
         }
      }
      return b.toString();
   }

   private static int inset(int r, int i) {
      double dy = r - i - 0.5;
      return (int)Math.round(r - Math.sqrt(Math.max(0.0, r * r - dy * dy)));
   }

   /** Sub-pixel sampling for smooth edges: physical pixels per GUI pixel, capped at 2 to keep the quad count low. */
   private static float scale() {
      try {
         return Math.max(1.0F, Math.min(3.0F, (float)net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale()));
      } catch (Throwable t) {
         return 1.0F;
      }
   }

   private static boolean smooth() {
      return Theme.get().smooth;
   }

   /** Fills [a, b) on physical row yy, with partial-alpha end pixels for smooth edges. */
   private static void span(QuadBatch g, float a, float b, int yy, int color) {
      span(g, a, b, yy, 1, color);
   }

   private static void span(QuadBatch g, float a, float b, int yy, int hh, int color) {
      if (b - a <= 0.01F) {
         return;
      }
      int ia = (int)Math.ceil(a);
      int ib = (int)Math.floor(b);
      if (ia > ib) {
         g.fill(ib, yy, ib + 1, yy + hh, FluffyScreen.alpha(color, b - a));
         return;
      }
      if (ib > ia) {
         g.fill(ia, yy, ib, yy + hh, color);
      }
      if (ia - a > 0.01F) {
         g.fill(ia - 1, yy, ia, yy + hh, FluffyScreen.alpha(color, ia - a));
      }
      if (b - ib > 0.01F) {
         g.fill(ib, yy, ib + 1, yy + hh, FluffyScreen.alpha(color, b - ib));
      }
   }

   /** How far a rounded rect's edge is pulled in on a row, in physical px. row is measured from the nearest top/bottom edge. */
   private static float edge(float r, float rowCenter) {
      if (rowCenter >= r) {
         return 0.0F;
      }
      float dy = r - rowCenter;
      return r - (float)Math.sqrt(Math.max(0.0F, r * r - dy * dy));
   }

   /** What a finished shape looks like. {@code scale} is 0 for shapes without smooth edges. */
   private record Shape(boolean outline, int w, int h, int r, int top, int bottom, float scale) {
   }

   private static final int SHAPES_KEPT = 512;
   /** Shapes are the same from frame to frame wherever they are, so their rows are worked out once. Render thread only. */
   private static final java.util.Map<Shape, QuadBatch> SHAPES = new java.util.HashMap<>();

   private static QuadBatch keep(Shape key, QuadBatch q) {
      if (SHAPES.size() >= SHAPES_KEPT) {
         SHAPES.clear();
      }
      SHAPES.put(key, q);
      return q;
   }

   /** Draws a shape at x, y. The rows of smooth ones are in physical pixels (s > 0). */
   private static void submitAt(GuiGraphicsExtractor g, QuadBatch q, int x, int y, float s) {
      g.pose().pushMatrix();
      g.pose().translate(x, y);
      if (s > 0.0F) {
         g.pose().scale(1.0F / s, 1.0F / s);
      }
      q.submit(g);
      g.pose().popMatrix();
   }

   public static void roundFill(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
      roundGradient(g, x, y, w, h, r, color, color);
   }

   /** Rounded rectangle with a vertical gradient (top colour to bottom colour). Smooth edges when enabled. */
   public static void roundGradient(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int top, int bottom) {
      if (w <= 0 || h <= 0 || ((top | bottom) >>> 24) == 0) {
         return;
      }
      r = Math.min(r, Math.min(w, h) / 2);
      boolean smooth = smooth() && r > 0;
      if (!smooth && top != bottom) {
         g.fillGradient(x, y, x + w, y + h, top, bottom);
         return;
      }
      float s = smooth ? scale() : 0.0F;
      Shape key = new Shape(false, w, h, r, top, bottom, s);
      QuadBatch q = SHAPES.get(key);
      if (q == null) {
         q = keep(key, smooth ? smoothFill(w, h, r, top, bottom, s) : plainFill(w, h, r, top));
      }
      submitAt(g, q, x, y, s);
   }

   private static QuadBatch plainFill(int w, int h, int r, int color) {
      QuadBatch b = QuadBatch.begin();
      for (int i = 0; i < r; i++) {
         int in = inset(r, i);
         b.fill(in, i, w - in, i + 1, color);
         b.fill(in, h - 1 - i, w - in, h - i, color);
      }
      b.fill(0, r, w, h - r, color);
      return b;
   }

   private static QuadBatch smoothFill(int w, int h, int r, int top, int bottom, float s) {
      int W = Math.round(w * s);
      int H = Math.round(h * s);
      float R = r * s;
      int band = (int)Math.ceil(R);
      QuadBatch q = QuadBatch.begin();
      if (top == bottom) {
         // Solid colour: merge runs of rows whose edge is (nearly) the same into one quad each.
         int lim = Math.min(band, H / 2);
         int j = 0;
         while (j < lim) {
            float e = Math.round(edge(R, j + 0.5F) * 4.0F) / 4.0F;
            int n = 1;
            while (j + n < lim && Math.round(edge(R, j + n + 0.5F) * 4.0F) / 4.0F == e) {
               n++;
            }
            span(q, e, W - e, j, n, top);
            span(q, e, W - e, H - j - n, n, top);
            j += n;
         }
         if (H - 2 * lim > 0) {
            q.fill(0, lim, W, H - lim, top);
         }
         return q;
      }
      for (int j = 0; j < band && j < H / 2 + 1; j++) {
         float e = edge(R, j + 0.5F);
         int ct = Theme.mix(top, bottom, (float)j / Math.max(1, H - 1));
         int cb = Theme.mix(top, bottom, (float)(H - 1 - j) / Math.max(1, H - 1));
         span(q, e, W - e, j, ct);
         if (H - 1 - j > j) {
            span(q, e, W - e, H - 1 - j, cb);
         }
      }
      if (H - 2 * band > 0) {
         int ct = Theme.mix(top, bottom, (float)band / Math.max(1, H - 1));
         int cb = Theme.mix(top, bottom, (float)(H - band) / Math.max(1, H - 1));
         if (ct == cb) {
            q.fill(0, band, W, H - band, ct);
         } else {
            q.gradient(0, band, W, H - band, ct, cb);
         }
      }
      return q;
   }

   public static void roundOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
      if (w <= 0 || h <= 0 || (color >>> 24) == 0) {
         return;
      }
      r = Math.min(r, Math.min(w, h) / 2);
      boolean smooth = smooth() && r > 0;
      float s = smooth ? scale() : 0.0F;
      Shape key = new Shape(true, w, h, r, color, color, s);
      QuadBatch q = SHAPES.get(key);
      if (q == null) {
         q = keep(key, smooth ? smoothOutline(w, h, r, color, s) : plainOutline(w, h, r, color));
      }
      submitAt(g, q, x, y, s);
   }

   private static QuadBatch plainOutline(int w, int h, int r, int color) {
      QuadBatch b = QuadBatch.begin();
      if (r == 0) {
         b.fill(0, 0, w, 1, color);
         b.fill(0, h - 1, w, h, color);
         b.fill(0, 1, 1, h - 1, color);
         b.fill(w - 1, 1, w, h - 1, color);
         return b;
      }
      for (int i = 0; i < r; i++) {
         int in = inset(r, i);
         int next = i + 1 < r ? inset(r, i + 1) : 0;
         int len = Math.max(1, in - next);
         if (i == 0) {
            b.fill(in, 0, w - in, 1, color);
            b.fill(in, h - 1, w - in, h, color);
         } else {
            b.fill(in, i, in + len, i + 1, color);
            b.fill(w - in - len, i, w - in, i + 1, color);
            b.fill(in, h - 1 - i, in + len, h - i, color);
            b.fill(w - in - len, h - 1 - i, w - in, h - i, color);
         }
      }
      b.fill(0, r, 1, h - r, color);
      b.fill(w - 1, r, w, h - r, color);
      return b;
   }

   private static QuadBatch smoothOutline(int w, int h, int r, int color, float s) {
      int W = Math.round(w * s);
      int H = Math.round(h * s);
      float R = r * s;
      // Line is one GUI pixel thick (at least one physical pixel).
      float t = Math.max(1.0F, s);
      float Ri = Math.max(0.0F, R - t);
      int band = (int)Math.ceil(R);
      QuadBatch q = QuadBatch.begin();
      for (int j = 0; j < band && j < H / 2 + 1; j++) {
         float c = j + 0.5F;
         float eo = edge(R, c);
         boolean solid = c < t;
         float ei = solid ? 0.0F : t + edge(Ri, c - t);
         // Top row, then its mirrored bottom row (unless they're the same row).
         int rows = H - 1 - j > j ? 2 : 1;
         for (int k = 0; k < rows; k++) {
            int yy = k == 0 ? j : H - 1 - j;
            if (solid) {
               span(q, eo, W - eo, yy, color);
            } else {
               span(q, eo, Math.min(W / 2.0F, ei), yy, color);
               span(q, Math.max(W / 2.0F, W - ei), W - eo, yy, color);
            }
         }
      }
      if (H - 2 * band > 0) {
         int it = Math.round(t);
         q.fill(0, band, it, H - band, color);
         q.fill(W - it, band, W, H - band, color);
      }
      return q;
   }
}
