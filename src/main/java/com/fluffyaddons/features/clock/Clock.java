package com.fluffyaddons.features.clock;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.TextHud;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** Clock: a movable HUD showing your computer's local time and date. */
public final class Clock extends Feature {
   public static final Clock INSTANCE = new Clock();
   private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT);
   private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);

   private Clock() {
      super("clock", "Clock", "Shows your computer's time and date on screen", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⌚";
   }

   /** Saved HUD position. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos pos = new HudPos(0.90F, 0.01F);

      static Cfg get() {
         if (instance == null) instance = com.fluffyaddons.core.JsonConfig.load("clock", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         com.fluffyaddons.core.JsonConfig.save("clock", this);
      }
   }

   @Override
   public void init() {
      TextHud.register("Clock", "clock", () -> Cfg.get().pos, new HudPos(0.90F, 0.01F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 60, preview -> {
         LocalDateTime now = LocalDateTime.now();
         return List.of("§b" + TIME.format(now), "§7" + DATE.format(now));
      });
   }
}
