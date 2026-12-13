package com.fluffyaddons.features.playerdisplay;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.ui.Colors;

public final class PlayerDisplayConfig {
   private static PlayerDisplayConfig instance;

   public static final class Hud {
      public boolean show;
      public int color;
      public HudPos pos;

      public Hud() {
      }

      Hud(boolean show, int color, float fx, float fy) {
         this.show = show;
         this.color = color;
         this.pos = new HudPos(fx, fy);
      }
   }

   // Vanilla HUD
   public boolean hideArmor = false;
   public boolean hideFood = false;
   public boolean hideHearts = false;
   public boolean hideXp = false;
   // Action bar
   public boolean hideHealth = true;
   public boolean hideMana = true;
   public boolean hideOverflow = true;
   public boolean hideDefense = true;
   public boolean hideVitality = true;
   // Overflow mana
   public boolean separateOverflow = true;
   public boolean hideZeroOverflow = true;
   public boolean showIcons = true;

   public Hud health = new Hud(true, Colors.RED, 0.30F, 0.80F);
   public Hud mana = new Hud(true, Colors.AQUA, 0.58F, 0.80F);
   public Hud overflow = new Hud(false, Colors.DARK_AQUA, 0.58F, 0.84F);
   public Hud defense = new Hud(true, Colors.GREEN, 0.45F, 0.76F);
   public Hud vitality = new Hud(false, Colors.DARK_RED, 0.30F, 0.84F);
   public Hud ehp = new Hud(false, Colors.DARK_GREEN, 0.45F, 0.72F);
   public Hud speed = new Hud(false, Colors.WHITE, 0.45F, 0.68F);

   public static PlayerDisplayConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("playerdisplay", PlayerDisplayConfig.class, PlayerDisplayConfig::new);
         PlayerDisplayConfig d = new PlayerDisplayConfig();
         // Fill anything missing from an older file.
         if (instance.health == null || instance.health.pos == null) instance.health = d.health;
         if (instance.mana == null || instance.mana.pos == null) instance.mana = d.mana;
         if (instance.overflow == null || instance.overflow.pos == null) instance.overflow = d.overflow;
         if (instance.defense == null || instance.defense.pos == null) instance.defense = d.defense;
         if (instance.vitality == null || instance.vitality.pos == null) instance.vitality = d.vitality;
         if (instance.ehp == null || instance.ehp.pos == null) instance.ehp = d.ehp;
         if (instance.speed == null || instance.speed.pos == null) instance.speed = d.speed;
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("playerdisplay", this);
   }
}
