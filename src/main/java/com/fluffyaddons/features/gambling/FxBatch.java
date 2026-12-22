package com.fluffyaddons.features.gambling;

import com.fluffyaddons.FluffyAddons;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/**
 * One layer of effects for the gambling animations. Everything added between {@link #begin} and {@link #end} goes to the
 * GUI as a single element with one texture, so hundreds of particles cost one draw instead of one each.
 *
 * <p>The texture holds premultiplied shapes, so the same draw can mix normal shapes (which cover what is behind them) and
 * light (which only adds brightness).
 */
final class FxBatch {
   private static final Identifier SHEET = FluffyAddons.id("textures/gambling/fx.png");
   private static final float SHEET_SIZE = 512F;

   /** A shape on the sheet: its corner and size in pixels. */
   enum Shape {
      RUNE(0, 0, 256, 256), GLOW(256, 0, 128, 128), RING(384, 0, 128, 128), RAY(256, 128, 256, 32), STREAK(256, 160, 128, 16),
      STAR(256, 192, 64, 64), DISC(320, 192, 32, 32), SPARK(352, 192, 32, 32), SOLID(391, 199, 2, 2), COIN(402, 194, 28, 28),
      FLARE(0, 256, 256, 32), BURST(256, 256, 256, 256);

      final float u0, v0, u1, v1;

      Shape(int x, int y, int w, int h) {
         this.u0 = x / SHEET_SIZE;
         this.v0 = y / SHEET_SIZE;
         this.u1 = (x + w) / SHEET_SIZE;
         this.v1 = (y + h) / SHEET_SIZE;
      }
   }

   // The GUI may still hold last frame's lists when the next ones are filled, so three sets take turns.
   private final float[][] posSets = {new float[1024], new float[1024], new float[1024]};
   private final int[][] colorSets = {new int[256], new int[256], new int[256]};
   private int set;
   private float[] pos;
   private int[] colors;
   private int verts;
   private final Matrix3x2f pose = new Matrix3x2f();

   FxBatch begin(GuiGraphicsExtractor g) {
      this.set = (this.set + 1) % 3;
      this.pos = this.posSets[this.set];
      this.colors = this.colorSets[this.set];
      this.verts = 0;
      this.pose.set(g.pose());
      return this;
   }

   /** Hands the layer to the GUI, above everything drawn so far and inside the current scissor. */
   void end(GuiGraphicsExtractor g) {
      if (this.verts == 0) return;
      ScreenRectangle clip = g.scissorStack.peek();
      ScreenRectangle area = clip != null ? clip : new ScreenRectangle(0, 0, g.guiWidth(), g.guiHeight());
      var tex = Minecraft.getInstance().getTextureManager().getTexture(SHEET);
      TextureSetup setup = TextureSetup.singleTexture(tex.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
      g.guiRenderState.addGuiElement(new Element(this.pos, this.colors, this.verts, setup, clip, area));
   }

   private static int premultiply(int argb, boolean light) {
      int a = argb >>> 24;
      int r = (argb >> 16 & 255) * a / 255, g = (argb >> 8 & 255) * a / 255, b = (argb & 255) * a / 255;
      // Light keeps an alpha of 1: the GUI shader throws away pixels with none.
      return (light ? 1 : a) << 24 | r << 16 | g << 8 | b;
   }

   private void vertex(float x, float y, float u, float v, int color) {
      int i = this.verts * 4;
      if (i + 4 > this.pos.length) {
         this.pos = this.posSets[this.set] = Arrays.copyOf(this.pos, this.pos.length * 2);
         this.colors = this.colorSets[this.set] = Arrays.copyOf(this.colors, this.colors.length * 2);
      }
      Matrix3x2f m = this.pose;
      this.pos[i] = m.m00 * x + m.m10 * y + m.m20;
      this.pos[i + 1] = m.m01 * x + m.m11 * y + m.m21;
      this.pos[i + 2] = u;
      this.pos[i + 3] = v;
      this.colors[this.verts++] = color;
   }

   /** A shape centred on (x, y), turned by rot. */
   private void shape(Shape s, float x, float y, float w, float h, float rot, int argb, boolean light) {
      if ((argb >>> 24) < 2 || w <= 0 || h <= 0) return;
      int c = premultiply(argb, light);
      float cos = rot == 0 ? 1 : Mth.cos(rot), sin = rot == 0 ? 0 : Mth.sin(rot);
      float ax = cos * w / 2, ay = sin * w / 2, bx = -sin * h / 2, by = cos * h / 2;
      this.vertex(x - ax - bx, y - ay - by, s.u0, s.v0, c);
      this.vertex(x - ax + bx, y - ay + by, s.u0, s.v1, c);
      this.vertex(x + ax + bx, y + ay + by, s.u1, s.v1, c);
      this.vertex(x + ax - bx, y + ay - by, s.u1, s.v0, c);
   }

   /** Light: brightens what is behind it. */
   void light(Shape s, float x, float y, float w, float h, float rot, int argb) {
      this.shape(s, x, y, w, h, rot, argb, true);
   }

   /** A normal shape that covers what is behind it. */
   void solid(Shape s, float x, float y, float w, float h, float rot, int argb) {
      this.shape(s, x, y, w, h, rot, argb, false);
   }

   /** Round light with radius r. */
   void glow(float x, float y, float r, int argb) {
      this.shape(Shape.GLOW, x, y, 2 * r, 2 * r, 0, argb, true);
   }

   /** A ray of light starting at (x, y). */
   void ray(float x, float y, float len, float width, float angle, int argb) {
      this.shape(Shape.RAY, x + Mth.cos(angle) * len / 2, y + Mth.sin(angle) * len / 2, len, width, angle, argb, true);
   }

   /** A comet of light with its head at (x, y), flying towards angle. */
   void comet(float x, float y, float len, float width, float angle, int argb) {
      this.shape(Shape.STREAK, x - Mth.cos(angle) * len / 2, y - Mth.sin(angle) * len / 2, len, width, angle, argb, true);
   }

   /** A flat rectangle with a colour per corner. */
   void rect(float x0, float y0, float x1, float y1, int topLeft, int topRight, int bottomLeft, int bottomRight) {
      Shape s = Shape.SOLID;
      this.vertex(x0, y0, s.u0, s.v0, premultiply(topLeft, false));
      this.vertex(x0, y1, s.u0, s.v0, premultiply(bottomLeft, false));
      this.vertex(x1, y1, s.u0, s.v0, premultiply(bottomRight, false));
      this.vertex(x1, y0, s.u0, s.v0, premultiply(topRight, false));
   }

   void rect(float x0, float y0, float x1, float y1, int color) {
      if ((color >>> 24) != 0) this.rect(x0, y0, x1, y1, color, color, color, color);
   }

   /** Top to bottom gradient. */
   void down(float x0, float y0, float x1, float y1, int top, int bottom) {
      this.rect(x0, y0, x1, y1, top, top, bottom, bottom);
   }

   /** Left to right gradient. */
   void across(float x0, float y0, float x1, float y1, int left, int right) {
      this.rect(x0, y0, x1, y1, left, right, left, right);
   }

   /** The pose shapes are placed with; change it to draw something turned or scaled. */
   Matrix3x2f pose() {
      return this.pose;
   }

   private record Element(float[] pos, int[] colors, int verts, TextureSetup textureSetup, ScreenRectangle scissorArea,
                          ScreenRectangle bounds) implements GuiElementRenderState {
      private static final Matrix3x2fc PLAIN = new Matrix3x2f();

      @Override
      public void buildVertices(VertexConsumer out) {
         for (int v = 0, i = 0; v < this.verts; v++, i += 4) {
            out.addVertexWith2DPose(PLAIN, this.pos[i], this.pos[i + 1]).setUv(this.pos[i + 2], this.pos[i + 3]).setColor(this.colors[v]);
         }
      }

      @Override
      public RenderPipeline pipeline() {
         return RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA;
      }
   }
}
