package com.fluffyaddons.core.util;

import com.fluffyaddons.features.tunnelmaps.Area;
import net.minecraft.client.Minecraft;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;

/** Location checks from the vanilla scoreboard, so no other mod is needed. */
public final class Skyblock {
   private static long checkedAt;
   private static boolean inSkyblock;
   private static String area = "";
   private static String island = "";

   private Skyblock() {
   }

   /** Same as {@code replaceAll("§.", "")}, by hand: this runs for every tag, tab and sidebar line. */
   public static String strip(String s) {
      if (s == null) {
         return "";
      }
      int at = s.indexOf('§');
      if (at < 0) {
         return s;
      }
      int n = s.length();
      StringBuilder b = new StringBuilder(n);
      int from = 0;
      while (at >= 0 && at + 1 < n) {
         char c = s.charAt(at + 1);
         // A line end isn't a code, so that § stays (the regex's "." doesn't match one either).
         if (c == '\n' || c == '\r' || c == '\u0085' || c == '\u2028' || c == '\u2029') {
            at = s.indexOf('§', at + 1);
            continue;
         }
         b.append(s, from, at);
         from = at + (Character.isHighSurrogate(c) && at + 2 < n && Character.isLowSurrogate(s.charAt(at + 2)) ? 3 : 2);
         at = s.indexOf('§', from);
      }
      return b.append(s, from, n).toString();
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
            String c = strip(line).trim();
            // Hypixel now draws the location icon as a private-use font glyph in some versions, so accept those too.
            if (c.contains("⏣") || c.contains("ф") || c.indexOf('\uE067') >= 0 || (!c.isEmpty() && c.charAt(0) >= '\uE000' && c.charAt(0) <= '\uF8FF' && Character.isLetter(Area.plain(c).isEmpty() ? '0' : Area.plain(c).charAt(0)))) {
               a = Area.plain(c);
               break;
            }
         }
         // The tab list's "Area: Dwarven Mines" names the island; add it so island checks work in every sub-zone.
         String isl = "";
         String tab = TabLines.find("Area:");
         if (tab == null) tab = TabLines.find("Dungeon:");
         if (tab != null) isl = tab.substring(tab.indexOf(':') + 1).trim();
         island = isl;
         if (!isl.isEmpty() && !a.contains(isl)) a = a.isEmpty() ? isl : a + " / " + isl;
         if (!inSkyblock && !isl.isEmpty()) inSkyblock = true;
         area = a;
      } catch (Throwable t) {
         inSkyblock = false;
      }
   }

   public static boolean inSkyblock() {
      refresh();
      return inSkyblock;
   }

   private static String xpLine = "";
   private static long xpChangedAt, slayerCheckedAt;
   private static boolean bossUp;

   /**
    * True while a slayer quest is being actively progressed: the sidebar's "(x/y) Combat XP" changed in the last
    * minute, or the boss is up ("Slay the boss!").
    */
   public static boolean slayerActive() {
      long now = System.currentTimeMillis();
      if (now - slayerCheckedAt >= 500L) {
         slayerCheckedAt = now;
         boolean quest = false, boss = false;
         String xp = "";
         try {
            for (String raw : Area.sidebarLines()) {
               String l = strip(raw).trim();
               if (l.equalsIgnoreCase("Slayer Quest")) quest = true;
               else if (l.contains("Slay the boss")) boss = true;
               else if (l.endsWith("Combat XP") || l.endsWith("Kills")) xp = l;
            }
         } catch (Throwable ignored) {
         }
         if (!quest) xp = "";
         if (!xp.isEmpty() && !xp.equals(xpLine)) {
            if (!xpLine.isEmpty()) xpChangedAt = now;
            xpLine = xp;
         }
         bossUp = quest && boss;
      }
      return bossUp || (!xpLine.isEmpty() && now - xpChangedAt < 60_000L);
   }

   /** The island from the tab list ("Dwarven Mines", "Crystal Hollows", "The Rift"...). Empty if unknown. */
   public static String island() {
      refresh();
      return island;
   }

   /** Dwarven Mines, Crystal Hollows, Glacite Tunnels/Mineshafts. */
   public static boolean inMining() {
      String a = area().toLowerCase(java.util.Locale.ROOT);
      return a.contains("dwarven") || a.contains("crystal hollows") || a.contains("mineshaft") || a.contains("glacite") || a.contains("mines");
   }

   /** The Rift. */
   public static boolean inRift() {
      String a = area();
      return a.contains("Rift") || island().contains("Rift");
   }

   /** The sidebar location line, like "Dwarven Mines". Empty if unknown. */
   public static String area() {
      refresh();
      return area;
   }
}
