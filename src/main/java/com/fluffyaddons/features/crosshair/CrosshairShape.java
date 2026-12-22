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
   /** x, y, width, height, 1 for outline / 0 for fill. Never changed after being built: the GUI may still hold it. */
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
      g.pose().popMatrix();
      ScreenRectangle clip = g.scissorStack.peek();
      ScreenRectangle area = new ScreenRectangle(0, 0, this.size, this.size).transformMaxBounds(pose);
      if (clip != null) area = clip.intersection(area);
      int alpha = Math.round(Math.max(0.0F, Math.min(1.0F, (float)c.opacity)) * 255.0F) << 24;
      int fill = c.invert ? 0xFFFFFFFF : alpha | color & 0xFFFFFF;
      g.guiRenderState.addGuiElement(new Element(this.quads, fill, alpha | Palette.rgb(c.outlineColor), c.invert, pose, clip, area));
   }

   private void update(Crosshair.Cfg c, int scale, int spread) {
      int thick = Math.max(1, px(c.thickness, scale));
      int[] k = new int[c.shape == Crosshair.DRAWN ? 7 + Crosshair.GRID : 9];
      k[0] = c.shape;
      k[1] = c.outline && !c.invert ? Math.max(1, px(c.outlineSize, scale)) : 0;
      if (c.shape == Crosshair.DRAWN) {
         k[2] = Math.max(1, px(c.cell, scale));
         System.arraycopy(c.drawing, 0, k, 7, Crosshair.GRID);
      } else {
         k[2] = thick;
         k[3] = Math.max(1, px(c.length, scale));
         k[4] = px(c.gap, scale);
         k[5] = c.dot || c.shape == Crosshair.DOT ? Math.max(1, px(c.dotSize, scale)) : 0;
         k[6] = c.shape == Crosshair.DOT || c.shape == Crosshair.ARROW ? 0 : spread;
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
      boolean[][] on;
      if (shape == Crosshair.DRAWN) {
         on = drawn(k, outline);
      } else {
         on = shape(shape, k[2], k[3], k[4], k[5], k[6], outline);
      }
      this.size = on.length;
      this.quads = rectangles(on, outline > 0 ? grow(on, outline) : null);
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

   private static boolean[][] shape(int shape, int thick, int length, int gap, int dot, int spread, int pad) {
      // Line and dot must both be odd or both be even, or one of them can't sit in the exact middle.
      int base = shape == Crosshair.DOT ? dot : thick;
      if (dot > 0 && (dot - base & 1) != 0) dot++;
      int reach = (shape == Crosshair.DOT ? 0 : shape == Crosshair.CIRCLE || shape == Crosshair.SQUARE ? length : shape == Crosshair.ARROW ? length + thick : gap + length) + spread;
      reach = Math.max(reach, (dot + 1) / 2);
      int n = base + 2 * (reach + pad);
      boolean[][] on = new boolean[n][n];
      // Distances are doubled so the middle of an even-sized shape is a whole number too.
      int hole = 2 * (gap + spread) + thick;
      int end = 2 * (gap + spread + length) + thick;
      int ring = 2 * (length + spread) + thick;
      for (int y = 0; y < n; y++) {
         int dy = 2 * y + 1 - n;
         for (int x = 0; x < n; x++) {
            int dx = 2 * x + 1 - n;
            int ax = Math.abs(dx);
            int ay = Math.abs(dy);
            int far = Math.max(ax, ay);
            boolean hit = switch (shape) {
               case Crosshair.CROSS, Crosshair.T -> Math.min(ax, ay) < thick && far > hole - (gap + spread == 0 ? hole + 1 : 0) && far < end && (shape == Crosshair.CROSS || dy > -thick);
               case Crosshair.X -> Math.abs(ax - ay) < Math.max(2, thick * 1.42) && far > (gap + spread == 0 ? -1 : hole) && far < end;
               case Crosshair.CIRCLE -> {
                  double d = Math.sqrt((double)dx * dx + (double)dy * dy);
                  yield d < ring && d >= ring - 2 * thick;
               }
               case Crosshair.SQUARE -> far < ring && far >= ring - 2 * thick;
               case Crosshair.ARROW -> dy >= ax - thick && dy < ax + thick * 2 && ax < 2 * length;
               default -> false;
            };
            on[y][x] = hit || far < dot;
         }
      }
      return on;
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
   private static int[] rectangles(boolean[][] on, boolean[][] outline) {
      int n = on.length;
      byte[] left = new byte[n * n];
      for (int y = 0; y < n; y++) {
         for (int x = 0; x < n; x++) {
            left[y * n + x] = (byte)(on[y][x] ? 1 : outline != null && outline[y][x] ? 2 : 0);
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

   private record Element(int[] quads, int fill, int outline, boolean invert, Matrix3x2f pose, ScreenRectangle scissorArea, ScreenRectangle bounds) implements GuiElementRenderState {
      @Override
      public void buildVertices(VertexConsumer vc) {
         int[] q = this.quads;
         for (int i = 0; i < q.length; i += 5) {
            float x0 = q[i];
            float y0 = q[i + 1];
            float x1 = x0 + q[i + 2];
            float y1 = y0 + q[i + 3];
            int c = q[i + 4] == 0 ? this.fill : this.outline;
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
