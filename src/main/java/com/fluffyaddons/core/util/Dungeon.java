package com.fluffyaddons.core.util;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;

/**
 * Catacombs state read from the sidebar and tab list. Boss-room bounds and the tab-list format come from NoammAddons
 * (https://github.com/Noamm9/NoammAddons, CC0).
 */
public final class Dungeon {
   /** "[45] Name ♲ (Mage XL)" / "[12] [MVP+] Name (DEAD)". */
   private static final Pattern TAB = Pattern.compile("\\[\\d+] (?:\\[[^]]+] )*([A-Za-z0-9_]{1,16}) .*\\((\\w+)(?: (\\w+))?\\)$");
   private static final AABB[] BOSS = {
      box(-14, 55, 49, -72, 146, -40),
      box(-40, 99, -40, 24, 54, 59),
      box(-40, 118, -40, 42, 64, 37),
      box(-40, 112, -40, 50, 53, 47),
      box(-40, 112, -8, 50, 53, 118),
      box(-40, 51, -8, 22, 110, 134),
      box(-8, 0, -8, 134, 254, 147)
   };

   public record Teammate(String name, String clazz, boolean dead) {
   }

   private static long teamAt;
   private static List<Teammate> team = List.of();

   private Dungeon() {
   }

   private static AABB box(double x0, double y0, double z0, double x1, double y1, double z1) {
      return new AABB(Math.min(x0, x1), Math.min(y0, y1), Math.min(z0, z1), Math.max(x0, x1), Math.max(y0, y1), Math.max(z0, z1));
   }

   private static long locAt;
   private static boolean inDungeon;
   private static int floor = -1;
   private static boolean master;
   /** The world the sidebar last named a floor in, and that floor. */
   private static Object knownLevel;
   private static int knownFloor;
   private static boolean knownMaster;
   private static final Pattern FLOOR = Pattern.compile("\\((?:([FM])(\\d)|E)\\)");
   private static final Pattern TAB_AREA = Pattern.compile("(?:Area|Dungeon):\\s*(?:The\\s*)?Catacombs", Pattern.CASE_INSENSITIVE);

   /** Keeps letters, digits, spaces and brackets: Hypixel splits sidebar lines with emoji/odd glyphs mid-word. */
   private static String letters(String raw) {
      String t = Skyblock.strip(raw);
      StringBuilder b = new StringBuilder(t.length());
      for (int i = 0; i < t.length(); i++) {
         char c = t.charAt(i);
         if (c < 128 && (Character.isLetterOrDigit(c) || c == ' ' || c == '(' || c == ')' || c == ':')) {
            b.append(c);
         }
      }
      return b.toString();
   }

   /**
    * A run keeps its world from start to end, so once the sidebar has named the floor it counts until the world changes or
    * another place is named. The line isn't always there: with the Wither King's dragons listed the sidebar runs out of room.
    */
   private static void refreshLocation() {
      long now = System.currentTimeMillis();
      Minecraft mc = Minecraft.getInstance();
      if (now - locAt < 1000L && (knownLevel == null || knownLevel == mc.level)) {
         return;
      }
      locAt = now;
      if (knownLevel != mc.level) {
         knownLevel = null;
      }
      boolean in = false;
      boolean elsewhere = false;
      int f = -1;
      boolean mm = false;
      try {
         for (String raw : com.fluffyaddons.features.tunnelmaps.Area.sidebarLines()) {
            String l = letters(raw);
            String squashed = l.replace(" ", "").toLowerCase(java.util.Locale.ROOT);
            // The queue line names the floor you are waiting for, not the one you are on.
            if (squashed.contains("thecatacombs") && !squashed.contains("queue")) {
               in = true;
               Matcher m = FLOOR.matcher(l.replace(" ", ""));
               if (m.find()) {
                  f = m.group(2) == null ? 0 : m.group(2).charAt(0) - '0';
                  mm = "M".equals(m.group(1));
               }
            } else if (raw.indexOf('⏣') >= 0 || raw.indexOf('ф') >= 0 || raw.indexOf('\uE067') >= 0) {
               elsewhere = true;
            }
         }
         if (!in) {
            if (mc.getConnection() != null) {
               for (PlayerInfo p : mc.getConnection().getOnlinePlayers()) {
                  Component name = p.getTabListDisplayName();
                  if (name != null && TAB_AREA.matcher(letters(name.getString())).find()) {
                     in = true;
                     break;
                  }
               }
            }
            if (!in && TabLines.find("Area:") != null) {
               elsewhere = true;
            }
         }
      } catch (Throwable ignored) {
      }
      if (f >= 0) {
         knownLevel = mc.level;
         knownFloor = f;
         knownMaster = mm;
      } else if (!in && (elsewhere || !Skyblock.inSkyblock())) {
         knownLevel = null;
      }
      boolean known = knownLevel != null;
      inDungeon = in || known;
      floor = known ? knownFloor : -1;
      master = known && knownMaster;
   }

   /** Master Mode run (from "The Catacombs (M7)"). */
   public static boolean master() {
      refreshLocation();
      return master;
   }

   public static boolean inDungeon() {
      refreshLocation();
      return inDungeon;
   }

   /** 1-7 from "The Catacombs (M7)", 0 for Entrance, -1 when unknown. */
   public static int floor() {
      refreshLocation();
      return floor;
   }

   public static boolean inBoss() {
      Minecraft mc = Minecraft.getInstance();
      int f = floor();
      if (mc.player == null || f < 1 || f > 7) {
         return false;
      }
      return BOSS[f - 1].contains(mc.player.position());
   }

   /** Whether a point is inside the boss room area of a floor (1-7), whether or not you are in a dungeon. */
   public static boolean inBossArea(int floor, double x, double y, double z) {
      return floor >= 1 && floor <= BOSS.length && BOSS[floor - 1].contains(x, y, z);
   }

   /** In a dungeon but not in the boss room. */
   public static boolean inClear() {
      return inDungeon() && !inBoss();
   }

   /** Party members from the tab list (yourself included). Cached for half a second. */
   public static List<Teammate> teammates() {
      long now = System.currentTimeMillis();
      if (now - teamAt < 500L) {
         return team;
      }
      teamAt = now;
      List<Teammate> out = new ArrayList<>();
      try {
         Minecraft mc = Minecraft.getInstance();
         if (mc.getConnection() != null) {
            // Tab-list order: Hypixel numbers the dungeon map icons in this order, so the map needs it.
            List<PlayerInfo> infos = new ArrayList<>(mc.getConnection().getOnlinePlayers());
            infos.sort(java.util.Comparator
               .comparingInt((PlayerInfo i) -> i.getGameMode() == net.minecraft.world.level.GameType.SPECTATOR ? 1 : 0)
               .thenComparing(i -> i.getTeam() == null ? "" : i.getTeam().getName())
               .thenComparing(i -> i.getProfile().name(), String.CASE_INSENSITIVE_ORDER));
            for (PlayerInfo p : infos) {
               Component name = p.getTabListDisplayName();
               if (name == null) {
                  continue;
               }
               Matcher m = TAB.matcher(Skyblock.strip(name.getString()).trim());
               if (m.find()) {
                  String clazz = m.group(2);
                  boolean dead = clazz.equalsIgnoreCase("DEAD");
                  String prev = "";
                  for (Teammate t : team) {
                     if (t.name().equals(m.group(1))) {
                        prev = t.clazz();
                     }
                  }
                  out.add(new Teammate(m.group(1), dead ? prev : clazz, dead));
               }
            }
         }
      } catch (Throwable ignored) {
      }
      team = out;
      return out;
   }

   public static Teammate teammate(String name) {
      for (Teammate t : teammates()) {
         if (t.name().equalsIgnoreCase(name)) {
            return t;
         }
      }
      return null;
   }

   /** Default text colour of a dungeon class. */
   public static int classColor(String clazz) {
      return switch (clazz == null ? "" : clazz) {
         case "Archer" -> 0xFFFF5555;
         case "Berserk" -> 0xFFFFAA00;
         case "Healer" -> 0xFFFF55FF;
         case "Mage" -> 0xFF55FFFF;
         case "Tank" -> 0xFF55FF55;
         default -> 0xFFAAAAAA;
      };
   }

   /** /fluffy dungeondebug: what the dungeon features see. */
   public static void dump() {
      locAt = 0L;
      teamAt = 0L;
      Chat.mod("§7In dungeon: §f" + inDungeon() + " §7floor: §f" + floor() + " §7master: §f" + master() + " §7boss: §f" + inBoss() + " §7F7 phase: §f" + F7.phase());
      for (String raw : com.fluffyaddons.features.tunnelmaps.Area.sidebarLines()) {
         String l = Skyblock.strip(raw).trim();
         if (!l.isEmpty()) {
            Chat.mod("§8sidebar: §7" + l);
         }
      }
      StringBuilder t = new StringBuilder();
      for (Teammate m : teammates()) {
         t.append(m.name()).append(" (").append(m.clazz()).append(m.dead() ? ", dead" : "").append(") ");
      }
      Chat.mod("§7Teammates: §f" + (t.length() == 0 ? "none" : t.toString()));
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && mc.player != null) {
         int stars = 0;
         String sample = null;
         for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
            if (e.hasCustomName() && e.distanceToSqr(mc.player) < 40 * 40) {
               String n = PlainText.of(e.getCustomName());
               if (n.contains("✯")) {
                  stars++;
                  if (sample == null) {
                     sample = n + " [" + e.getClass().getSimpleName() + "]";
                  }
               }
            }
         }
         Chat.mod("§7Starred tags within 40 blocks: §f" + stars + (sample == null ? "" : " §7e.g. §f" + sample));
      }
   }
}
