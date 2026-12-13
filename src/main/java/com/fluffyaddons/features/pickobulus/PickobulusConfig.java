package com.fluffyaddons.features.pickobulus;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.Colors;

public final class PickobulusConfig {
   private static PickobulusConfig instance;

   public int color = Colors.AQUA;
   /** 0 = filled, 1 = outline, 2 = filled and outline. */
   public int style = 1;
   public int fillOpacity = 25;
   public float lineWidth = 2.0F;
   public boolean throughWalls = false;
   /** Only while Pickobulus is your selected pickaxe ability. */
   public boolean onlyWhenSelected = true;
   /** Only while Pickobulus is off cooldown. */
   public boolean onlyWhenReady = false;
   public boolean includeHardStone = false;
   public boolean centerMarker = true;
   public int range = 20;
   /** 0 = from your ability level, otherwise a fixed radius. */
   public int radiusOverride = 0;
   /** Core of the Mountain level, read from the Heart of the Mountain menu. -1 = not seen yet. */
   public int coreLevel = -1;

   public static PickobulusConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("pickobulus", PickobulusConfig.class, PickobulusConfig::new);
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("pickobulus", this);
   }
}
