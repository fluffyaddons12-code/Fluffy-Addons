package com.fluffyaddons.features.warnings;

import com.fluffyaddons.core.FeatureManager;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.Bubble;
import com.fluffyaddons.core.hud.HudPos;

/** Things that are easy to miss: the God Potion running out, the server about to close, and who is mayor. */
public final class Warnings {
   private Warnings() {
   }

   public static void registerAll() {
      FeatureManager.register(GodPotionWarning.INSTANCE);
      FeatureManager.register(RestartWarning.INSTANCE);
      FeatureManager.register(MayorPerks.INSTANCE);
   }

   static HudPos potionPos() {
      return new HudPos(0.40F, 0.16F);
   }

   static HudPos restartPos() {
      return new HudPos(0.40F, 0.08F);
   }

   static HudPos mayorPos() {
      return new HudPos(0.01F, 0.22F);
   }

   /** Saved HUD positions and bubble looks. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos potion = potionPos();
      public HudPos restart = restartPos();
      public HudPos mayor = mayorPos();
      public Bubble.Style potionBubble = style();
      public Bubble.Style restartBubble = style();

      static Bubble.Style style() {
         Bubble.Style s = new Bubble.Style();
         s.slideFrom = 2;
         s.seconds = 5.0F;
         return s;
      }

      static Cfg get() {
         if (instance == null) instance = JsonConfig.load("warnings", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         JsonConfig.save("warnings", this);
      }
   }
}
