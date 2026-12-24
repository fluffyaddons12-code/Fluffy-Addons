package com.fluffyaddons.features.slayerextras;

import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.slayerbosses.BossFinder;
import com.fluffyaddons.features.tunnelmaps.Area;

/** The slayer quest on the sidebar. */
record SlayerQuest(int type, String progress, boolean boss) {
   static final String[] NAMES = {
      "Revenant Horror", "Tarantula Broodfather", "Sven Packmaster", "Voidgloom Seraph", "Inferno Demonlord", "Riftstalker Bloodfiend"
   };

   /** Null without a quest. progress is the "Combat XP" or "Kills" line, "" when there is none. */
   static SlayerQuest read() {
      boolean quest = false, boss = false;
      int type = -1;
      String progress = "";
      for (String raw : Area.sidebarLines()) {
         String l = BossFinder.questLine(Skyblock.strip(raw).trim());
         if (l.equalsIgnoreCase("Slayer Quest")) quest = true;
         else if (l.contains("Slay the boss")) boss = true;
         else if (l.endsWith("Combat XP") || l.endsWith("Kills")) progress = l;
         else {
            int t = type(l);
            if (t >= 0) type = t;
         }
      }
      return quest && type >= 0 ? new SlayerQuest(type, progress, boss) : null;
   }

   /** Which slayer a name starts with, or -1. */
   static int type(String text) {
      for (int i = 0; i < NAMES.length; i++) {
         if (text.startsWith(NAMES[i])) return i;
      }
      return -1;
   }
}
