package com.fluffyaddons.features.cape;

import java.util.Locale;

/**
 * Which part of the image goes on the cape: centre (cx, cy), width w and height h, all as fractions of the image.
 * Width and height are independent, so the image can be stretched or squashed. h <= 0 means "keep the cape's
 * 10:16 shape". Shared with other players as a "#fluffycrop=cx,cy,w,h" link suffix.
 */
public record CapeCrop(float cx, float cy, float w, float h) {
   public static final float RATIO = 10.0F / 16.0F;
   private static final String TAG = "#fluffycrop=";
   private static final float MIN = 0.03F;

   /** Link without any crop suffix (what actually gets downloaded). */
   public static String base(String url) {
      int i = url.indexOf(TAG);
      return i < 0 ? url : url.substring(0, i);
   }

   /** Crop stored in a shared link, or null for the default. */
   public static CapeCrop parse(String url) {
      int i = url.indexOf(TAG);
      if (i < 0) {
         return null;
      }
      try {
         String[] p = url.substring(i + TAG.length()).split(",");
         float h = p.length > 3 ? Float.parseFloat(p[3]) : 0.0F;
         return new CapeCrop(Float.parseFloat(p[0]), Float.parseFloat(p[1]), Float.parseFloat(p[2]), h);
      } catch (Exception e) {
         return null;
      }
   }

   public String suffix() {
      return String.format(Locale.ROOT, "%s%.4f,%.4f,%.4f,%.4f", TAG, this.cx, this.cy, this.w, this.h);
   }

   /** Height to use: the stored one, or the one that keeps the cape shape. */
   public float height(int imgW, int imgH) {
      return this.h > 0.0F ? this.h : this.w * imgW / RATIO / imgH;
   }

   /** Biggest centred crop with the cape's shape (no stretching). */
   public static CapeCrop fill(int imgW, int imgH) {
      float ratio = (float)imgW / imgH;
      float w = ratio > RATIO ? RATIO / ratio : 1.0F;
      return new CapeCrop(0.5F, 0.5F, w, w * imgW / RATIO / imgH);
   }

   /** The whole image squeezed onto the cape. */
   public static CapeCrop stretch() {
      return new CapeCrop(0.5F, 0.5F, 1.0F, 1.0F);
   }

   /** Keeps the crop inside the image so the whole cape is always covered. */
   public CapeCrop clamp(int imgW, int imgH) {
      float w = Math.max(MIN, Math.min(1.0F, this.w));
      float h = Math.max(MIN, Math.min(1.0F, this.height(imgW, imgH)));
      float x = Math.max(w / 2.0F, Math.min(1.0F - w / 2.0F, this.cx));
      float y = Math.max(h / 2.0F, Math.min(1.0F - h / 2.0F, this.cy));
      return new CapeCrop(x, y, w, h);
   }

   /** {u0, u1, v0, v1} texture coordinates. */
   public float[] uv(int imgW, int imgH) {
      float h = this.height(imgW, imgH);
      return new float[]{this.cx - this.w / 2.0F, this.cx + this.w / 2.0F, this.cy - h / 2.0F, this.cy + h / 2.0F};
   }
}
