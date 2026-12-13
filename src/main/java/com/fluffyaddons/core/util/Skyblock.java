package com.fluffyaddons.core.util;

import com.fluffyaddons.features.tunnelmaps.Area;
import net.minecraft.client.Minecraft;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;

/** Location checks from the vanilla scoreboard, so no other mod is needed. */
public final class Skyblock {
   /** Same as {@code replaceAll("§.", "")}, compiled once instead of on every call. */
   private static final java.util.regex.Pattern CODES = java.util.regex.Pattern.compile("§.");
   private static long checkedAt;
   private static boolean inSkyblock;
   private static String area = "";

   private Skyblock() {
   }

   public static String strip(String s) {
      if (s == null) {
         return "";
      }
      // Most strings have no codes: skip the regex entirely.
      return s.indexOf('§') < 0 ? s : CODES.matcher(s).replaceAll("");
   }

   private static void refresh() {
      long now = System.currentTimeMillis();
      if (now - checkedAt < 1000L) {
         return;
      }
      checkedAt = now;
      try {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level == null) {
            inSkyblock = false;
            area = "";
            return;
         }
         Objective obj = mc.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
         inSkyblock = obj != null && strip(obj.getDisplayName().getString()).toUpperCase().contains("SKYBLOCK");
         String a = "";
         for (String line : Area.sidebarLines()) {
            if (line.contains("⏣") || line.contains("ф")) {
               a = Area.plain(line);
               break;
            }
         }
         area = a;
      } catch (Throwable t) {
         inSkyblock = false;
      }
   }

   public static boolean inSkyblock() {
      refresh();
      return inSkyblock;
   }

   /** The sidebar location line, like "Dwarven Mines". Empty if unknown. */
   public static String area() {
      refresh();
      return area;
   }
}
