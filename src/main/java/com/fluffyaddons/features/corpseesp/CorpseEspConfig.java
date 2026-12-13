package com.fluffyaddons.features.corpseesp;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.Colors;

public final class CorpseEspConfig {
   private static CorpseEspConfig instance;

   public static final class Kind {
      public boolean show = true;
      public int color;

      public Kind() {
      }

      Kind(int color) {
         this.color = color;
      }
   }

   public Kind lapis = new Kind(Colors.BLUE);
   public Kind tungsten = new Kind(Colors.GRAY);
   public Kind umber = new Kind(Colors.GOLD);
   public Kind vanguard = new Kind(Colors.AQUA);
   public boolean showLabel = true;
   public boolean showDistance = true;
   public boolean solidLabelBackground = true;
   public boolean onlyInMineshafts = false;

   public static CorpseEspConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("corpseesp", CorpseEspConfig.class, CorpseEspConfig::new);
         CorpseEspConfig d = new CorpseEspConfig();
         if (instance.lapis == null) instance.lapis = d.lapis;
         if (instance.tungsten == null) instance.tungsten = d.tungsten;
         if (instance.umber == null) instance.umber = d.umber;
         if (instance.vanguard == null) instance.vanguard = d.vanguard;
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("corpseesp", this);
   }
}
