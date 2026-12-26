package com.fluffyaddons.features.crosshair;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.fluffyaddons.core.ui.Palette;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;

/**
 * The crosshair as a short list of rectangles in real screen pixels, so it is always sharp and exactly centred.
 * The list is only worked out again when a setting, the GUI scale or the spread changes; a normal frame just hands
 * the finished list to the GUI as one element.
 */
final class CrosshairShape {
   /** Everything the current list was built from. */
   private int[] key = {};
   /** x, y, width, height, then 0 for the shape, 1 for its outline, 2 for the inside of a filled shape. Never changed after being built: the GUI may still hold it. */
   private int[] quads = {};
   private int size;

   /** Draws the crosshair with its middle at (cx, cy), given in real screen pixels. spread is in GUI pixels. */
   void draw(GuiGraphicsExtractor g, Crosshair.Cfg c, float cx, float cy, float spread, int color) {
      int scale = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
      this.update(c, scale, Math.round(spread * scale));
      if (this.quads.length == 0) return;
      int x = (int)Math.floor(cx - this.size / 2.0F);
      int y = (int)Math.floor(cy - this.size / 2.0F);
      g.pose().pushMatrix();
      g.pose().scale(1.0F / scale, 1.0F / scale);
      Matrix3x2f pose = new Matrix3x2f(g.pose()).translate(x, y);
      if (c.spin > 0) {
         float turn = (float)(System.nanoTime() / 1.0E9 * c.spin % 1.0 * 2.0 * Math.PI);
         pose.rotateAbout(turn, this.size / 2.0F, this.size / 2.0F);
      }
      g.pose().popMatrix();
      ScreenRectangle clip = g.scissorStack.peek();
      ScreenRectangle area = new ScreenRectangle(0, 0, this.size, this.size).transformMaxBounds(pose);
      if (clip != null) area = clip.intersection(area);
      int alpha = Math.round(Math.max(0.0F, Math.min(1.0F, (float)c.opacity)) * 255.0F) << 24;
      int fill = c.invert ? 0xFFFFFFFF : alpha | color & 0xFFFFFF;
      int inner = c.invert ? fill : Math.round((alpha >>> 24) * (float)Math.max(0.0, Math.min(1.0, c.fillOpacity))) << 24 | color & 0xFFFFFF;
      g.guiRenderState.addGuiElement(new Element(this.quads, fill, alpha | Palette.rgb(c.outlineColor), inner, c.invert, pose, clip, area));
   }

   private void update(Crosshair.Cfg c, int scale, int spread) {
      int thick = Math.max(1, px(c.thickness, scale));
      int base = c.shape == Crosshair.DRAWN ? 7 + Crosshair.GRID : 9;
      int[] k = new int[base + 4];
      k[0] = c.shape;
      k[base] = Crosshair.canFill(c.shape) && (c.shape >= Crosshair.HEART ? c.hollow : c.filled) ? 1 : 0;
      k[base + 1] = Math.floorMod((int)Math.round(c.rotation), 360);
      k[base + 2] = (int)Math.round(c.width * 100);
      k[base + 3] = (int)Math.round(c.height * 100);
      k[1] = c.outline && !c.invert ? Math.max(1, px(c.outlineSize, scale)) : 0;
      if (c.shape == Crosshair.DRAWN) {
         k[2] = Math.max(1, px(c.cell, scale));
         System.arraycopy(c.drawing, 0, k, 7, Crosshair.GRID);
      } else {
         boolean art = c.shape >= Crosshair.HEART;
         k[2] = thick;
         k[3] = Math.max(1, px(c.length, scale));
         k[4] = px(c.gap, scale);
         k[5] = c.dot && !art || c.shape == Crosshair.DOT ? Math.max(1, px(c.dotSize, scale)) : 0;
         k[6] = c.shape == Crosshair.DOT || c.shape == Crosshair.ARROW || art ? 0 : spread;
      }
      if (Arrays.equals(k, this.key)) return;
      this.key = k;
      this.build(k);
   }

   private static int px(double gui, int scale) {
      return (int)Math.round(gui * scale);
   }

   private void build(int[] k) {
      int shape = k[0];
      int outline = k[1];
      int base = k.length - 4;
      // 0 = nothing, 1 = solid, 2 = the inside of a filled shape (it has its own opacity).
      byte[][] cells;
      if (shape == Crosshair.DRAWN) {
         cells = cells(drawn(k, 0), null);
      } else if (shape >= Crosshair.HEART) {
         int cell = Math.max(1, Math.round(k[3] / 4.0F));
         int edge = k[base] == 1 ? Math.max(1, Math.min(k[2], cell / 2)) : 0;
         boolean[][] on = art(ART[shape - Crosshair.HEART], cell, edge);
         if (edge > 0) hollow(on, edge);
         cells = cells(on, null);
      } else {
         boolean[][] inside = null;
         if (k[base] == 1) {
            // Filled: the same shape with a line thick enough to reach the middle.
            inside = shape(shape, k[2], k[3], k[4], 0, k[6], 0, true);
         }
         cells = cells(shape(shape, k[2], k[3], k[4], k[5], k[6], 0, false), inside);
      }
      cells = turned(cells, k[base + 1], k[base + 2] / 100.0, k[base + 3] / 100.0);
      cells = padded(cells, outline);
      this.size = cells.length;
      this.quads = rectangles(cells, outline > 0 ? grow(lit(cells), outline) : null);
   }

   /** Puts the solid pixels and the inside (which may be a different size, around the same middle) in one grid. */
   private static byte[][] cells(boolean[][] solid, boolean[][] inside) {
      int n = Math.max(solid.length, inside == null ? 0 : inside.length);
      byte[][] out = new byte[n][n];
      if (inside != null) put(out, inside, (byte)2);
      put(out, solid, (byte)1);
      return out;
   }

   private static void put(byte[][] out, boolean[][] on, byte kind) {
      int at = (out.length - on.length) / 2;
      for (int y = 0; y < on.length; y++) {
         for (int x = 0; x < on.length; x++) {
            if (on[y][x]) out[at + y][at + x] = kind;
         }
      }
   }

   private static byte[][] padded(byte[][] cells, int pad) {
      if (pad == 0) return cells;
      byte[][] out = new byte[cells.length + 2 * pad][cells.length + 2 * pad];
      for (int y = 0; y < cells.length; y++) System.arraycopy(cells[y], 0, out[y + pad], pad, cells.length);
      return out;
   }

   private static boolean[][] lit(byte[][] cells) {
      boolean[][] on = new boolean[cells.length][cells.length];
      for (int y = 0; y < cells.length; y++) {
         for (int x = 0; x < cells.length; x++) on[y][x] = cells[y][x] != 0;
      }
      return on;
   }

   /** Keeps only the pixels within edge of an unlit one. The border of the grid must be at least edge wide and empty. */
   private static void hollow(boolean[][] on, int edge) {
      int n = on.length;
      boolean[][] off = new boolean[n][n];
      for (int y = 0; y < n; y++) {
         for (int x = 0; x < n; x++) off[y][x] = !on[y][x];
      }
      boolean[][] near = grow(off, edge);
      for (int y = 0; y < n; y++) {
         for (int x = 0; x < n; x++) on[y][x] &= near[y][x];
      }
   }

   /**
    * The grid stretched and then turned around its middle. Each new pixel looks at 9 points of the old grid and is lit
    * when most of them are, so thin lines stay one piece.
    */
   private static byte[][] turned(byte[][] cells, int degrees, double wide, double tall) {
      if (degrees == 0 && wide == 1.0 && tall == 1.0) return cells;
      int n = cells.length;
      double cos = Math.cos(Math.toRadians(degrees));
      double sin = Math.sin(Math.toRadians(degrees));
      double w = n * wide;
      double h = n * tall;
      int size = (int)Math.ceil(Math.max(Math.abs(w * cos) + Math.abs(h * sin), Math.abs(w * sin) + Math.abs(h * cos)) - 1.0E-6);
      // Same odd or even as before, so the middle stays put.
      if ((size - n & 1) != 0) size++;
      byte[][] out = new byte[size][size];
      for (int y = 0; y < size; y++) {
         for (int x = 0; x < size; x++) {
            int solid = 0;
            int inner = 0;
            for (int i = 0; i < 9; i++) {
               double px = x + (i % 3 * 2 + 1) / 6.0 - size / 2.0;
               double py = y + (i / 3 * 2 + 1) / 6.0 - size / 2.0;
               int ox = (int)Math.floor((px * cos + py * sin) / wide + n / 2.0);
               int oy = (int)Math.floor((py * cos - px * sin) / tall + n / 2.0);
               if (ox < 0 || oy < 0 || ox >= n || oy >= n) continue;
               if (cells[oy][ox] == 1) solid++;
               else if (cells[oy][ox] == 2) inner++;
            }
            if (solid + inner >= 4) out[y][x] = (byte)(solid >= inner ? 1 : 2);
         }
      }
      return out;
   }

   private static boolean[][] drawn(int[] k, int pad) {
      int cell = k[2];
      int n = Crosshair.GRID * cell + 2 * pad;
      boolean[][] on = new boolean[n][n];
      for (int y = 0; y < Crosshair.GRID * cell; y++) {
         int row = k[7 + y / cell];
         for (int x = 0; row != 0 && x < Crosshair.GRID * cell; x++) {
            on[y + pad][x + pad] = (row >> x / cell & 1) != 0;
         }
      }
      return on;
   }

   /** The picture shapes, in the order of their numbers from Crosshair.HEART on. */
   private static final String[][] ART = {
      {".##...##.", "####.####", "#########", "#########", ".#######.", "..#####..", "...###...", "....#....", "........."},
      {"..##.##..", "..##.##..", "##.....##", "##.....##", "...###...", "..#####..", ".#######.", ".#######.", "..##.##.."},
      {"#.......#", "##.....##", "###...###", "#########", "#..###..#", "#..###..#", "####.####", ".#######.", "..#####.."},
      {"....#....", "....#....", "...###...", "..#####..", "#########", "..#####..", "...###...", "....#....", "....#...."},
      {"..#####..", ".#######.", "#########", "#..###..#", "#..###..#", "####.####", ".#######.", "..#.#.#..", "..#.#.#.."},
      {"..#####..", ".#.....#.", "#..#.#..#", "#..#.#..#", "#.......#", "#.#...#.#", "#..###..#", ".#.....#.", "..#####.."},
   };

   private static boolean[][] art(String[] rows, int cell, int pad) {
      int size = rows.length * cell;
      boolean[][] on = new boolean[size + 2 * pad][size + 2 * pad];
      for (int y = 0; y < size; y++) {
         for (int x = 0; x < size; x++) {
            on[y + pad][x + pad] = rows[y / cell].charAt(x / cell) == '#';
         }
      }
      return on;
   }

   private static boolean[][] shape(int shape, int thick, int length, int gap, int dot, int spread, int pad, boolean fill) {
      // Line and dot must both be odd or both be even, or one of them can't sit in the exact middle.
      int base = shape == Crosshair.DOT ? dot : thick;
      if (dot > 0 && (dot - base & 1) != 0) dot++;
      // How far the shape goes from the middle: rings and outlines ignore the gap.
      int reach = switch (shape) {
         case Crosshair.DOT -> 0;
         case Crosshair.CROSS, Crosshair.T, Crosshair.X, Crosshair.STAR, Crosshair.Y, Crosshair.SIDE_LINES, Crosshair.FOUR_DOTS -> gap + length;
         case Crosshair.ARROW -> length + thick;
         case Crosshair.CHEVRONS -> gap + length + thick;
         default -> length;
      } + spread;
      reach = Math.max(reach, (dot + 1) / 2);
      int n = base + 2 * (reach + pad);
      boolean[][] on = new boolean[n][n];
      // Distances are doubled so the middle of an even-sized shape is a whole number too.
      int hole = 2 * (gap + spread) + thick;
      int end = 2 * (gap + spread + length) + thick;
      int ring = 2 * (length + spread) + thick;
      int open = 2 * (gap + spread);
      // A filled shape is its outline with a line that reaches the middle.
      int line = fill ? ring : thick;
      for (int y = 0; y < n; y++) {
         int dy = 2 * y + 1 - n;
         for (int x = 0; x < n; x++) {
            int dx = 2 * x + 1 - n;
            int ax = Math.abs(dx);
            int ay = Math.abs(dy);
            int far = Math.max(ax, ay);
            // A circle's distance from the middle, and whether a pixel is on the circle's or the square's edge.
            double d = Math.sqrt((double)dx * dx + (double)dy * dy);
            boolean round = d < ring && d >= ring - 2 * line;
            boolean boxed = far < ring && far >= ring - 2 * line;
            boolean hit = switch (shape) {
               case Crosshair.CROSS, Crosshair.T -> Math.min(ax, ay) < thick && far > hole - (gap + spread == 0 ? hole + 1 : 0) && far < end && (shape == Crosshair.CROSS || dy > -thick);
               case Crosshair.X -> Math.abs(ax - ay) < Math.max(2, thick * 1.42) && far > (gap + spread == 0 ? -1 : hole) && far < end;
               case Crosshair.CIRCLE -> round;
               case Crosshair.SQUARE -> boxed;
               case Crosshair.ARROW -> dy >= ax - thick && dy < ax + thick * 2 && ax < 2 * length;
               case Crosshair.DIAMOND -> band(ax + ay, ring, 2.8 * line);
               case Crosshair.TRIANGLE -> band(Math.max(dy, 0.866 * ax - 0.5 * dy), ring / 2.0, fill ? 4.0 * ring : 2 * thick);
               case Crosshair.HEXAGON -> band(Math.max(ax, 0.5 * ax + 0.866 * ay), ring, 2 * line);
               case Crosshair.OCTAGON -> band(Math.max(far, 0.7071 * (ax + ay)), ring, 2 * line);
               case Crosshair.CORNERS -> boxed && 2 * Math.min(ax, ay) > ring;
               case Crosshair.BRACKETS -> boxed && 2 * ax > ring;
               case Crosshair.ARCS -> round && ax >= ay;
               case Crosshair.SPLIT_RING -> round && 4 * Math.min(ax, ay) > ring;
               case Crosshair.DOUBLE_RING -> round || band(d, Math.max(2 * thick, ring / 2.0), 2 * thick);
               case Crosshair.SCOPE -> round || Math.min(ax, ay) < thick && d < ring && 3 * far >= ring;
               case Crosshair.STAR -> far < end && (gap + spread == 0 || far > hole) && (Math.min(ax, ay) < thick || Math.abs(ax - ay) < Math.max(2, thick * 1.42));
               case Crosshair.Y -> {
                  int from = gap + spread == 0 ? -thick : hole;
                  yield arm(dx, dy, 0.0, -1.0, thick, from, end) || arm(dx, dy, -0.866, 0.5, thick, from, end) || arm(dx, dy, 0.866, 0.5, thick, from, end);
               }
               case Crosshair.CHEVRONS -> ax - ay >= open && ax - ay < open + 2.8 * thick && ay < 2 * length;
               case Crosshair.SIDE_LINES -> ay < thick && ax < end && (gap + spread == 0 || ax > hole);
               case Crosshair.FOUR_DOTS -> Math.min(ax, ay) < thick && far < end && far >= end - 2 * thick;
               default -> false;
            };
            on[y][x] = hit || far < dot;
         }
      }
      return on;
   }

   /** On the edge of a shape: distance within width inside its size. */
   private static boolean band(double distance, double size, double width) {
      return distance < size && distance >= size - width;
   }

   /** On a line going out from the middle in direction (ux, uy). */
   private static boolean arm(int dx, int dy, double ux, double uy, int thick, int from, int to) {
      double along = dx * ux + dy * uy;
      return along > from && along < to && Math.abs(dx * uy - dy * ux) < thick;
   }

   /** Every pixel within r of a lit one, as a square; done one direction at a time so it stays quick. */
   private static boolean[][] grow(boolean[][] on, int r) {
      int n = on.length;
      boolean[][] wide = new boolean[n][n];
      boolean[][] out = new boolean[n][n];
      for (int y = 0; y < n; y++) {
         for (int x = 0; x < n; x++) {
            if (on[y][x]) Arrays.fill(wide[y], Math.max(0, x - r), Math.min(n, x + r + 1), true);
         }
      }
      for (int y = 0; y < n; y++) {
         for (int x = 0; x < n; x++) {
            if (!wide[y][x]) continue;
            for (int i = Math.max(0, y - r); i < Math.min(n, y + r + 1); i++) out[i][x] = true;
         }
      }
      return out;
   }

   /** Covers the lit pixels, then the outline around them, with as few rectangles as is cheap to find. */
   private static int[] rectangles(byte[][] cells, boolean[][] outline) {
      int n = cells.length;
      byte[] left = new byte[n * n];
      for (int y = 0; y < n; y++) {
         for (int x = 0; x < n; x++) {
            left[y * n + x] = (byte)(cells[y][x] == 1 ? 1 : cells[y][x] == 2 ? 3 : outline != null && outline[y][x] ? 2 : 0);
         }
      }
      int[] q = new int[80];
      int len = 0;
      for (int y = 0; y < n; y++) {
         for (int x = 0; x < n; x++) {
            byte kind = left[y * n + x];
            if (kind == 0) continue;
            int w = 1;
            while (x + w < n && left[y * n + x + w] == kind) w++;
            int h = 1;
            while (y + h < n && same(left, (y + h) * n + x, w, kind)) h++;
            for (int i = 0; i < h; i++) Arrays.fill(left, (y + i) * n + x, (y + i) * n + x + w, (byte)0);
            if (len + 5 > q.length) q = Arrays.copyOf(q, q.length * 2);
            q[len++] = x;
            q[len++] = y;
            q[len++] = w;
            q[len++] = h;
            q[len++] = kind - 1;
         }
      }
      return Arrays.copyOf(q, len);
   }

   private static boolean same(byte[] a, int from, int w, byte kind) {
      for (int i = from; i < from + w; i++) {
         if (a[i] != kind) return false;
      }
      return true;
   }

   private record Element(int[] quads, int fill, int outline, int inner, boolean invert, Matrix3x2f pose, ScreenRectangle scissorArea, ScreenRectangle bounds) implements GuiElementRenderState {
      @Override
      public void buildVertices(VertexConsumer vc) {
         int[] q = this.quads;
         for (int i = 0; i < q.length; i += 5) {
            float x0 = q[i];
            float y0 = q[i + 1];
            float x1 = x0 + q[i + 2];
            float y1 = y0 + q[i + 3];
            int c = q[i + 4] == 0 ? this.fill : q[i + 4] == 1 ? this.outline : this.inner;
            vc.addVertexWith2DPose(this.pose, x0, y0).setColor(c);
            vc.addVertexWith2DPose(this.pose, x0, y1).setColor(c);
            vc.addVertexWith2DPose(this.pose, x1, y1).setColor(c);
            vc.addVertexWith2DPose(this.pose, x1, y0).setColor(c);
         }
      }

      @Override
      public com.mojang.blaze3d.pipeline.RenderPipeline pipeline() {
         return this.invert ? RenderPipelines.GUI_INVERT : RenderPipelines.GUI;
      }

      @Override
      public TextureSetup textureSetup() {
         return TextureSetup.noTexture();
      }
   }
}
