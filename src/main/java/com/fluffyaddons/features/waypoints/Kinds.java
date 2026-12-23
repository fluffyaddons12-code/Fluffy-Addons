package com.fluffyaddons.features.waypoints;

import java.util.ArrayList;
import java.util.List;

/** What a dungeon waypoint can be. */
enum Kinds {
   SECRET("Secret", Point.SECRET, Icon.CHEST),
   ETHERWARP("Etherwarp", Point.ETHERWARP, Icon.ETHERWARP),
   DUNGEONBREAKER("Dungeonbreaker", Point.BREAKER, Icon.BREAKER),
   SUPERBOOM("Superboom", Point.SUPERBOOM, Icon.SUPERBOOM),
   PEARL("Pearl", Point.PEARL, Icon.PEARL),
   PEARL_TARGET("Pearl target", Point.PEARL_LANDING, Icon.PEARL_TARGET),
   ITEM("Item", Point.ITEM, Icon.ITEM),
   BAT("Bat", Point.BAT, Icon.BAT);

   final String label;
   final int flag;
   final Icon icon;

   Kinds(String label, int flag, Icon icon) {
      this.label = label;
      this.flag = flag;
      this.icon = icon;
   }

   static List<Kinds> of(Point p) {
      List<Kinds> out = new ArrayList<>();
      for (Kinds k : values()) {
         if (p.has(k.flag)) {
            out.add(k);
         }
      }
      return out;
   }
}
