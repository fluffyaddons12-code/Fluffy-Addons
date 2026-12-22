package com.fluffyaddons.core.hud;

import java.util.function.IntSupplier;

/** A saved HUD position as a fraction of the screen (so it survives resizing) plus a scale. */
public final class HudPos {
   public float fx;
   public float fy;
   public float scale = 1.0F;
   /**
    * Edge anchoring, set when you place a HUD in the Edit GUI: 0 left/top, 1 centre, 2 right/bottom, -1 = the old
    * screen-fraction position. Anchored HUDs keep a fixed pixel distance from their edge, so window size and GUI
    * scale changes don't move them.
    */
   public int ax = -1;
   public int ay = -1;
   /** Pixel offset from the anchor to the HUD's left / top edge (right / bottom: from that edge to the HUD's far edge). */
   public float ox;
   public float oy;
   /** HUD size (scaled) when it was placed, for right / bottom anchors. */
   public float ew;
   public float eh;

   /** The HUD's unscaled size, so a default place near the right or bottom edge can't leave it half off a small screen. */
   private transient IntSupplier width;
   private transient IntSupplier height;
   private transient int fitW = -1;
   private transient int fitH = -1;
   private transient int maxX;
   private transient int maxY;
   private transient float fitScaleX;
   private transient float fitScaleY;

   public HudPos() {
   }

   /** Tells this place how big its HUD is. */
   void size(IntSupplier width, IntSupplier height) {
      this.width = width;
      this.height = height;
   }

   /** Furthest left edge that keeps the HUD on screen. Measured only when the window or scale changes. */
   private int maxX(int w) {
      if (this.width == null || this.fx < 0.5F) {
         return Math.max(0, w - 1);
      }
      if (this.fitW != w || this.fitScaleX != this.scale) {
         this.maxX = Math.max(0, w - 1 - (int)Math.ceil(this.width.getAsInt() * this.scale));
         this.fitW = w;
         this.fitScaleX = this.scale;
      }
      return this.maxX;
   }

   private int maxY(int h) {
      if (this.height == null || this.fy < 0.5F) {
         return Integer.MAX_VALUE;
      }
      if (this.fitH != h || this.fitScaleY != this.scale) {
         this.maxY = Math.max(0, h - 1 - (int)Math.ceil(this.height.getAsInt() * this.scale));
         this.fitH = h;
         this.fitScaleY = this.scale;
      }
      return this.maxY;
   }

   public HudPos(float fx, float fy) {
      this.fx = fx;
      this.fy = fy;
   }

   /**
    * Width of the frame HUD x fractions are measured in. Normally the screen; with Screen Stretch's "keep mod
    * HUDs in place" it is a fixed 16:9 frame around the centre, so a resolution or aspect change doesn't move them.
    */
   public static float frame(int w) {
      return com.fluffyaddons.features.screenstretch.ScreenStretch.hudFrame(w);
   }

   public int x(int w) {
      if (this.ax >= 0) {
         float x = this.ax == 0 ? this.ox : this.ax == 1 ? w / 2.0F + this.ox : w - this.ox - this.ew;
         return Math.max(0, Math.min(Math.max(0, w - 1), Math.round(x)));
      }
      float f = frame(w);
      return Math.max(0, Math.min(this.maxX(w), Math.round(w / 2.0F + (this.fx - 0.5F) * f)));
   }

   /** The fraction to store for a left edge at x. */
   public static float fraction(int x, int w) {
      float f = frame(w);
      return f <= 0 ? 0.0F : 0.5F + (x - w / 2.0F) / f;
   }

   public int y(int h) {
      if (this.ay >= 0) {
         float y = this.ay == 0 ? this.oy : this.ay == 1 ? h / 2.0F + this.oy : h - this.oy - this.eh;
         return Math.max(0, Math.min(Math.max(0, h - 1), Math.round(y)));
      }
      return Math.min(this.maxY(h), Math.round(this.fy * h));
   }

   public void set(int x, int y, float scale, int w, int h) {
      this.fx = w <= 0 ? 0.0F : fraction(x, w);
      this.fy = h <= 0 ? 0.0F : (float)y / h;
      this.scale = scale;
      this.ax = -1;
      this.ay = -1;
   }

   /** Places the HUD and anchors it to the nearest edge (or the centre) using its scaled size ew x eh. */
   public void set(int x, int y, float scale, int w, int h, float ew, float eh) {
      this.set(x, y, scale, w, h);
      this.ew = ew;
      this.eh = eh;
      float cx = x + ew / 2.0F;
      float cy = y + eh / 2.0F;
      this.ax = cx < w / 3.0F ? 0 : cx > w * 2 / 3.0F ? 2 : 1;
      this.ay = cy < h / 3.0F ? 0 : cy > h * 2 / 3.0F ? 2 : 1;
      this.ox = this.ax == 0 ? x : this.ax == 1 ? x - w / 2.0F : w - x - ew;
      this.oy = this.ay == 0 ? y : this.ay == 1 ? y - h / 2.0F : h - y - eh;
   }

   boolean same(HudPos o) {
      return this.fx == o.fx && this.fy == o.fy && this.scale == o.scale && this.ax == o.ax && this.ay == o.ay && this.ox == o.ox && this.oy == o.oy;
   }

   public void copy(HudPos o) {
      this.fx = o.fx;
      this.fy = o.fy;
      this.scale = o.scale;
      this.ax = o.ax;
      this.ay = o.ay;
      this.ox = o.ox;
      this.oy = o.oy;
      this.ew = o.ew;
      this.eh = o.eh;
   }
}
