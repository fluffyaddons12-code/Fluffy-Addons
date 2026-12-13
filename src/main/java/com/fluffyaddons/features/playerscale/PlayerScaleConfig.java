package com.fluffyaddons.features.playerscale;

import com.fluffyaddons.core.JsonConfig;

public final class PlayerScaleConfig {
   private static PlayerScaleConfig instance;

   /** Width, height and depth multipliers. 1 = normal. */
   public float x = 1.0F;
   public float y = 1.0F;
   public float z = 1.0F;
   public boolean spin = false;
   /** Degrees per second; negative spins the other way. */
   public float spinSpeed = 180.0F;
   public boolean showOthers = true;

   public static PlayerScaleConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("playerscale", PlayerScaleConfig.class, PlayerScaleConfig::new);
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("playerscale", this);
   }
}
