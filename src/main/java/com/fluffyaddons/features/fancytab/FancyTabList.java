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

   /** Sections: a header line (bold, ends the previous section) followed by its lines. */
   private static List<List<Component>> sections(Minecraft mc) {
      List<PlayerInfo> infos = new ArrayList<>(mc.getConnection().getListedOnlinePlayers());
      infos.sort(ORDER);
      List<List<Component>> out = new ArrayList<>();
      List<Component> cur = null;
      for (PlayerInfo info : infos) {
         Component c = mc.gui.hud.getTabList().getNameForDisplay(info);
         if (c == null) continue;
         String plain = Skyblock.strip(c.getString()).trim();
         if (plain.isEmpty()) continue;
         boolean header = c.getString().contains("§l") || c.getStyle().isBold() || plain.matches("^(Info|Players \\(\\d+\\)|Account Info|Area|Server Info)$");
         if (header || cur == null) {
            cur = new ArrayList<>();
            out.add(cur);
         }
         cur.add(c);
      }
      return out;
   }

   private void draw(GuiGraphicsExtractor g, Minecraft mc) {
      Font f = mc.font;
      List<List<Component>> secs = sections(mc);
      int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
      int maxH = sh - 40;
      // lay sections out in columns
      List<List<List<Component>>> cols = new ArrayList<>();
      List<List<Component>> col = new ArrayList<>();
      int colH = 0;
      for (List<Component> s : secs) {
         int h = s.size() * 10 + 8;
         if (colH + h > maxH && !col.isEmpty()) {
            cols.add(col);
            col = new ArrayList<>();
            colH = 0;
         }
         col.add(s);
         colH += h + 4;
      }
      if (!col.isEmpty()) cols.add(col);
      int[] widths = new int[cols.size()];
      int total = 0;
      for (int i = 0; i < cols.size(); i++) {
         int w = 60;
         for (List<Component> s : cols.get(i)) for (Component c : s) w = Math.max(w, f.width(c) + 12);
         widths[i] = w;
         total += w + 4;
      }
      int x = (sw - total) / 2, top = 12;
      for (int i = 0; i < cols.size(); i++) {
         int y = top;
         for (List<Component> s : cols.get(i)) {
            int h = s.size() * 10 + 8;
            Theme.panel(g, x, y, widths[i], h);
            int ly = y + 4;
            for (int k = 0; k < s.size(); k++) {
               Component c = s.get(k);
               int tx = k == 0 ? x + (widths[i] - f.width(c)) / 2 : x + 6;
               g.text(f, c, tx, ly, 0xFFFFFFFF, true);
               if (k == 0 && s.size() > 1) Draw.roundFill(g, x + 4, ly + 9, widths[i] - 8, 1, 0, 0x40FFFFFF);
               ly += 10;
            }
            y += h + 4;
         }
         x += widths[i] + 4;
      }
   }
}
