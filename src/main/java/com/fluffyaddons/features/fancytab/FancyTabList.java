package com.fluffyaddons.features.fancytab;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;

/**
 * Fancy Tab List: redraws SkyBlock's tab list as tidy themed panels, one per section (Info, Players, Skills, ...),
 * with the empty filler lines dropped.
 */
public final class FancyTabList extends Feature {
   public static final FancyTabList INSTANCE = new FancyTabList();
   private static final Comparator<PlayerInfo> ORDER = Comparator
      .comparingInt((PlayerInfo i) -> i.getGameMode() == GameType.SPECTATOR ? 1 : 0)
      .thenComparing(i -> i.getTeam() == null ? "" : i.getTeam().getName())
      .thenComparing(i -> i.getProfile().name(), String.CASE_INSENSITIVE_ORDER);

   private FancyTabList() {
      super("fancytab", "Fancy Tab List", "Shows the SkyBlock tab list as clean themed panels without the empty lines", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "☰";
   }

   @Override
   public void init() {
      HudElementRegistry.replaceElement(VanillaHudElements.PLAYER_LIST, old -> (HudElement) (g, d) -> {
         Minecraft mc = Minecraft.getInstance();
         if (this.isEnabled() && Skyblock.inSkyblock() && mc.options.keyPlayerList.isDown() && mc.getConnection() != null) {
            try {
               this.draw(g, mc);
               return;
            } catch (Throwable ignored) {
            }
         }
         old.extractRenderState(g, d);
      });
   }

   /** Sections: a header line followed by its lines. Sections with the same header (Hypixel repeats "Players (n)" per column) are merged. */
   private static List<List<Component>> sections(Minecraft mc) {
      List<PlayerInfo> infos = new ArrayList<>(mc.getConnection().getListedOnlinePlayers());
      // Hypixel's real tab lines are fake profiles named "!A-a", "!B-b"... in column order; everything else (NPCs, real entities) is skipped
      infos.removeIf(i -> !i.getProfile().name().startsWith("!"));
      infos.sort(Comparator.comparing(i -> i.getProfile().name()));
      java.util.LinkedHashMap<String, List<Component>> out = new java.util.LinkedHashMap<>();
      java.util.Set<String> seen = new java.util.HashSet<>();
      List<Component> cur = null;
      String curKey = null;
      for (PlayerInfo info : infos) {
         Component c = mc.gui.hud.getTabList().getNameForDisplay(info);
         if (c == null) continue;
         String plain = Skyblock.strip(c.getString()).trim();
         if (plain.isEmpty()) continue;
         boolean known = plain.matches("^(Info|Players \\(\\d+\\)|Account Info|Area|Server Info)$");
         boolean bold = (c.getString().contains("§l") || c.getStyle().isBold()) && !plain.startsWith("[");
         if (known || bold || cur == null) {
            curKey = plain;
            cur = out.computeIfAbsent(curKey, k -> new ArrayList<>(List.of(c)));
            continue;
         }
         if (seen.add(curKey + "\u0000" + plain)) cur.add(c);
      }
      return new ArrayList<>(out.values());
   }

   private static boolean isPlayers(List<Component> s) {
      return Skyblock.strip(s.get(0).getString()).trim().startsWith("Players");
   }

   private void draw(GuiGraphicsExtractor g, Minecraft mc) {
      Font f = mc.font;
      List<List<Component>> secs = sections(mc);
      int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
      final int gap = 4, line = 10, pad = 8;
      List<Component> players = null;
      List<List<Component>> rest = new ArrayList<>();
      for (List<Component> s : secs) if (players == null && isPlayers(s)) players = s; else rest.add(s);

      // each panel (Info, ...) is split into its sub-blocks ("Area:", "Profile:", "Pet:" ...) laid out side by side
      List<List<List<Component>>> blocks = new ArrayList<>();
      int groupW = 90, maxGroups = 1;
      for (List<Component> s : rest) {
         List<List<Component>> gs = new ArrayList<>();
         List<Component> cur = null;
         for (int k = 1; k < s.size(); k++) {
            Component c = s.get(k);
            String raw = Skyblock.strip(c.getString());
            if (cur == null || (!raw.startsWith(" ") && raw.trim().endsWith(":")) || (!raw.startsWith(" ") && raw.contains(": ") && !cur.isEmpty() && Skyblock.strip(cur.get(0).getString()).startsWith(" "))) {
               cur = new ArrayList<>();
               gs.add(cur);
            }
            cur.add(c);
            groupW = Math.max(groupW, f.width(c) + 14);
         }
         blocks.add(gs);
         maxGroups = Math.max(maxGroups, gs.size());
      }
      int restCols = rest.isEmpty() ? 0 : Math.max(1, Math.min(maxGroups, Math.min(4, (sw - 20) / groupW)));
      int cellW = groupW;
      // players panel: names in a grid, roughly square overall
      int nameW = 60, pRows = 0, pCols = 0;
      if (players != null) {
         for (int i = 1; i < players.size(); i++) nameW = Math.max(nameW, f.width(players.get(i)) + 10);
         int n = players.size() - 1;
         int targetW = Math.max(restCols * (cellW + gap) - gap, nameW);
         pCols = Math.max(1, Math.min(n, (targetW + 4) / nameW));
         if (n > 0) pCols = Math.max(pCols, (int) Math.ceil(Math.sqrt(n / 2.0)));
         while (pCols > 1 && pCols * nameW > sw - 20) pCols--;
         pRows = n == 0 ? 0 : (n + pCols - 1) / pCols;
      }
      int pW = players == null ? 0 : pCols * nameW + 8;
      int restW = restCols == 0 ? 0 : restCols * (cellW + gap) - gap;
      int totalW = Math.max(pW, restW);
      if (restCols > 0) cellW = (totalW - (restCols - 1) * gap) / restCols;
      if (players != null) nameW = (totalW - 8) / pCols;
      int x0 = (sw - totalW) / 2, y = 12;

      if (players != null) {
         int h = (pRows + 1) * line + pad + 2;
         Theme.panel(g, x0, y, totalW, h);
         Component head = players.get(0);
         g.text(f, head, x0 + (totalW - f.width(head)) / 2, y + 4, 0xFFFFFFFF, true);
         Draw.roundFill(g, x0 + 4, y + 13, totalW - 8, 1, 0, 0x40FFFFFF);
         for (int i = 1; i < players.size(); i++) {
            int idx = i - 1, col = idx / pRows, row = idx % pRows;
            g.text(f, players.get(i), x0 + 6 + col * nameW, y + 4 + line + 2 + row * line, 0xFFFFFFFF, true);
         }
         y += h + gap;
      }

      for (int si = 0; si < rest.size(); si++) {
         List<Component> s = rest.get(si);
         List<List<Component>> gs = blocks.get(si);
         int cols = Math.max(1, Math.min(gs.size(), (totalW - 8) / groupW));
         int colW = (totalW - 8) / cols;
         // place blocks in the shortest column, in order
         int[] colH = new int[cols];
         int[][] at = new int[gs.size()][2];
         for (int gi = 0; gi < gs.size(); gi++) {
            int c = 0;
            for (int k = 1; k < cols; k++) if (colH[k] < colH[c]) c = k;
            at[gi][0] = c;
            at[gi][1] = colH[c];
            colH[c] += gs.get(gi).size() * line + 4;
         }
         int inner = 0;
         for (int v : colH) inner = Math.max(inner, v);
         int h = line + 6 + inner + 2;
         Theme.panel(g, x0, y, totalW, h);
         Component head = s.get(0);
         g.text(f, head, x0 + (totalW - f.width(head)) / 2, y + 4, 0xFFFFFFFF, true);
         Draw.roundFill(g, x0 + 4, y + 13, totalW - 8, 1, 0, 0x40FFFFFF);
         for (int c = 1; c < cols; c++) Draw.roundFill(g, x0 + 4 + c * colW - 3, y + 17, 1, inner - 6, 0, 0x30FFFFFF);
         for (int gi = 0; gi < gs.size(); gi++) {
            int ly = y + line + 6 + at[gi][1];
            for (Component t : gs.get(gi)) {
               g.text(f, t, x0 + 6 + at[gi][0] * colW, ly, 0xFFFFFFFF, true);
               ly += line;
            }
         }
         y += h + gap;
      }
   }
}
