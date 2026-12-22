package com.fluffyaddons.features.cape;

import com.fluffyaddons.core.JsonConfig;

public final class CapeConfig {
   private static CapeConfig instance;

   /** Your cape's image or GIF link. Empty = no cape. */
   public String url = "";
   public boolean showOthers = true;
   /** With Wavey Capes installed, let it draw (and wave) Fluffy capes. */
   public boolean waveyCapes = true;
   public boolean animate = true;
   public float speed = 1.0F;
   /** Part of the image on the cape (see CapeCrop). cropW <= 0 means the default centred fill. */
   public float cropX = 0.5F;
   public float cropY = 0.5F;
   public float cropW = 0.0F;
   public float cropH = 0.0F;

   public CapeCrop crop() {
      return this.cropW > 0.0F ? new CapeCrop(this.cropX, this.cropY, this.cropW, this.cropH) : null;
   }

   public void setCrop(CapeCrop c) {
      this.cropX = c == null ? 0.5F : c.cx();
      this.cropY = c == null ? 0.5F : c.cy();
      this.cropW = c == null ? 0.0F : c.w();
      this.cropH = c == null ? 0.0F : c.h();
   }

   /** Capes saved in the wardrobe. */
   public java.util.List<Saved> saved = new java.util.ArrayList<>();

   public static final class Saved {
      /** Shown above it in the wardrobe; empty = "Cape 1", "Cape 2"... */
      public String name = "";
      public String url = "";
      public float cropX = 0.5F;
      public float cropY = 0.5F;
      public float cropW = 0.0F;
      public float cropH = 0.0F;

      CapeCrop crop() {
         return this.cropW > 0.0F ? new CapeCrop(this.cropX, this.cropY, this.cropW, this.cropH) : null;
      }
   }

   /** Name of the saved cape at this position. */
   public String nameOf(int i) {
      String n = this.saved.get(i).name;
      return n == null || n.isBlank() ? "Cape " + (i + 1) : n;
   }

   /** Position of the cape you're wearing in the saved list, or -1. */
   public int savedIndex() {
      for (int i = 0; i < this.saved.size(); i++) {
         if (this.saved.get(i).url.equals(this.url)) {
            return i;
         }
      }
      return -1;
   }

   public static CapeConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("cape", CapeConfig.class, CapeConfig::new);
         if (instance.url == null) {
            instance.url = "";
         }
         if (instance.saved == null) {
            instance.saved = new java.util.ArrayList<>();
         }
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("cape", this);
   }
}
