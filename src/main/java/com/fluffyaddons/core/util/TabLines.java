package com.fluffyaddons.core.util;

import com.fluffyaddons.mixin.fancytab.TabOverlayAccessor;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;

/** Tab list text lines (colour codes kept), in tab order, cached for half a second. Also reads Hypixel tab widgets. */
public final class TabLines {
   private static final Comparator<PlayerInfo> ORDER = Comparator
      .comparingInt((PlayerInfo info) -> info.getGameMode() == GameType.SPECTATOR ? 1 : 0)
      .thenComparing(info -> info.getTeam() == null ? "" : info.getTeam().getName())
      .thenComparing(info -> info.getProfile().name(), String.CASE_INSENSITIVE_ORDER);
   private static List<String> cache = List.of();
   private static List<String> plain = List.of();
   private static long at;

   private TabLines() {
   }

   /** Formatted lines (with § codes). */
   public static List<String> lines() {
      long now = System.currentTimeMillis();
      if (now - at < 500L) return cache;
      at = now;
      List<String> out = new ArrayList<>();
      try {
         Minecraft mc = Minecraft.getInstance();
         if (mc.getConnection() != null) {
            List<PlayerInfo> infos = new ArrayList<>(mc.getConnection().getListedOnlinePlayers());
            infos.sort(ORDER);
            for (PlayerInfo info : infos) {
               Component name = info.getTabListDisplayName();
               if (name != null) out.add(ItemData.formatted(name));
            }
         }
      } catch (Throwable ignored) {
      }
      List<String> bare = new ArrayList<>(out.size());
      for (String s : out) bare.add(Skyblock.strip(s));
      cache = out;
      plain = bare;
      return out;
   }

   /** The same lines without colour codes. */
   public static List<String> plain() {
      lines();
      return plain;
   }

   /** {@code line.trim().startsWith(header)} without making a new string for every tab line. */
   private static boolean startsWith(String line, String header) {
      int i = 0;
      while (i < line.length() && line.charAt(i) <= ' ') i++;
      return line.startsWith(header, i);
   }

   /**
    * A Hypixel tab widget: the header line whose plain text starts with {@code header} (like "Composter:"), plus the
    * indented lines under it. Empty when the widget isn't shown.
    */
   public static List<String> widget(String header) {
      List<String> all = lines();
      List<String> bare = plain;
      List<String> out = new ArrayList<>();
      for (int i = 0; i < all.size(); i++) {
         if (!startsWith(bare.get(i), header)) continue;
         out.add(all.get(i).trim());
         for (int j = i + 1; j < all.size(); j++) {
            String p = bare.get(j);
            if (p.isBlank() || !p.startsWith(" ")) break;
            out.add(all.get(j).trim());
         }
         break;
      }
      return out;
   }

   private static List<String> footer = List.of();
   private static Component footerSeen;

   /** The lines under the tab list (Active Effects, Cookie Buff...), trimmed and without colour codes. Read again only when Hypixel sends a new one. */
   public static List<String> footer() {
      Component now = ((TabOverlayAccessor) Minecraft.getInstance().gui.hud.getTabList()).fluffy$footer();
      if (now != footerSeen) {
         footerSeen = now;
         footer = now == null ? List.of() : Skyblock.strip(now.getString()).lines().map(String::trim).toList();
      }
      return footer;
   }

   /** First plain tab line containing text, or null. */
   public static String find(String text) {
      for (String p : plain()) {
         if (p.contains(text)) return p.trim();
      }
      return null;
   }
}
