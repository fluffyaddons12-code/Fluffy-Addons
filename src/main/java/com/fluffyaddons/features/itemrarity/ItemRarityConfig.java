package com.fluffyaddons.features.itemrarity;

import com.fluffyaddons.core.JsonConfig;

public final class ItemRarityConfig {
   private static ItemRarityConfig instance;

   public boolean drawOnHotbar = true;
   public int opacity = 30;
   public int style = 0;
   public int colorStyle = 0;

   public static ItemRarityConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("itemrarity", ItemRarityConfig.class, ItemRarityConfig::new);
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("itemrarity", this);
   }
}
