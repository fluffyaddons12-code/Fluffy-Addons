package com.fluffyaddons.features.playeresp;

import com.fluffyaddons.core.JsonConfig;

public final class PlayerEspConfig {
   private static PlayerEspConfig instance;

   /** Player names to highlight, separated by commas or spaces. Empty (and Party ESP off) = every player. */
   public String names = "";
   /** Highlight everyone in your party. */
   public boolean partyEsp = false;

   /** Old setting (0 = Galaxy, n = Colors index + 1); only read to migrate into colour. */
   public int color = 0;
   /** Palette index; -1 = not set yet (migrate from color). Default Chroma. */
   public int colour = -1;

   public int palette() {
      if (this.colour < 0) {
         this.colour = this.color > 0 ? this.color - 1 : com.fluffyaddons.core.ui.Palette.CHROMA;
      }
      return this.colour;
   }
   /** Glowing outline around the player's shape. */
   public boolean glow = true;
   /** See-through coloured fill on the player model. */
   public boolean modelFill = true;
   /** 3D box around the player's hitbox. */
   public boolean box = false;
   /** Fill the inside of the box too. */
   public boolean boxFill = false;
   public float boxLineWidth = 2.0F;

   public static PlayerEspConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("playeresp", PlayerEspConfig.class, PlayerEspConfig::new);
         if (instance.names == null) instance.names = "";
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("playeresp", this);
   }
}
