package com.fluffyaddons.features.slotbinding;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.Colors;
import java.util.HashMap;
import java.util.Map;

public final class SlotBindingConfig {
   private static SlotBindingConfig instance;

   /** Inventory slot index to hotbar slot index (36-44). */
   public Map<Integer, Integer> binds = new HashMap<>();
   public boolean showBound = true;
   public boolean hoverOnly = false;
   public boolean drawBorder = true;
   public boolean drawLine = true;
   public int borderColor = 13;
   public int lineColor = Colors.WHITE;

   public static SlotBindingConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("slotbinding", SlotBindingConfig.class, SlotBindingConfig::new);
         if (instance.binds == null) instance.binds = new HashMap<>();
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("slotbinding", this);
   }
}
