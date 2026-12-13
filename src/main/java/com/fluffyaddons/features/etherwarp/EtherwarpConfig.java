package com.fluffyaddons.features.etherwarp;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.Colors;

public final class EtherwarpConfig {
   private static EtherwarpConfig instance;

   public boolean showGuess = true;
   public int successColor = Colors.GREEN;
   public boolean showFailed = true;
   /** Show the box without crouching while holding an Aspect of the Void. */
   public boolean aotvUncrouched = false;
   public int failColor = Colors.RED;
   /** 0 = filled, 1 = outline, 2 = filled and outline. */
   public int style = 2;
   public int fillOpacity = 35;
   public float lineWidth = 2.0F;
   public boolean serverPosition = false;
   public boolean fullBlock = false;
   public boolean throughWalls = false;
   public boolean customSound = false;
   public int sound = 0;
   public float soundVolume = 1.0F;
   public float soundPitch = 1.0F;

   public static EtherwarpConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("etherwarp", EtherwarpConfig.class, EtherwarpConfig::new);
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("etherwarp", this);
   }
}
