package com.fluffyaddons.features.armorhider;

import com.fluffyaddons.core.JsonConfig;

public final class ArmorHiderConfig {
   private static ArmorHiderConfig instance;

   public boolean self = true;
   public boolean others = false;
   public boolean helmet = true;
   public boolean chestplate = true;
   public boolean leggings = true;
   public boolean boots = true;

   public static ArmorHiderConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("armorhider", ArmorHiderConfig.class, ArmorHiderConfig::new);
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("armorhider", this);
   }
}
