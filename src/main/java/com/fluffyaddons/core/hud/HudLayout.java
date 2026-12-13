package com.fluffyaddons.core.hud;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Every movable on-screen element, for the Edit GUI screen. */
public final class HudLayout {
   private static final List<Movable> ELEMENTS = new ArrayList<>();

   private HudLayout() {
   }

   public static void register(Movable m) {
      ELEMENTS.add(m);
   }

   public static List<Movable> all() {
      List<Movable> out = new ArrayList<>();
      for (Movable m : ELEMENTS) {
         if (m.visible()) {
            out.add(m);
         }
      }
      return Collections.unmodifiableList(out);
   }
}
