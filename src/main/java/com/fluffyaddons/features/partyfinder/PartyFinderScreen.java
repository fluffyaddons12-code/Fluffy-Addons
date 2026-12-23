package com.fluffyaddons.features.partyfinder;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.partyfinder.PartyFinderHelper.Member;
import com.fluffyaddons.features.partyfinder.PartyFinderHelper.Party;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

/**
 * The custom Party Finder overlay: parties as a list of cards, the one under the mouse in detail beside it, and the
 * menu's own buttons (refresh, search settings, pages...) along the bottom. Every click is passed on as one click on
 * the slot it stands for.
 */
public final class PartyFinderScreen {
   private static final int PAD = 8;
   private static final int HEADER = 24;
   /** One line of buttons, with its gap. */
   private static final int TOOL_ROW = 23;
   private static final int CARD = 30;
   private static final int STEP = CARD + 3;
   private static final int PIP = 11;
   /** How far the buttons shrink to stay on one line before they take a second one. */
   private static final float MIN_TOOLS = 0.75F;

   private record Row(int slot, ItemStack head, Party party) {
   }

   private record Tool(int slot, ItemStack item, String name) {
   }

   /** A clickable area; slot -1 is the "needs me" filter. */
   private record Spot(int slot, int x, int y, int w, int h) {
      boolean has(double mx, double my) {
         return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
      }
   }

   private static final List<Row> ROWS = new ArrayList<>();
   private static final List<Tool> TOOLS = new ArrayList<>();
   private static final List<Spot> SPOTS = new ArrayList<>();
   /** The menu's own words for an empty list (it puts them on an item between the parties), or "". */
   private static String notice = "";
   private static boolean onlyMine;
   private static int scroll;
   private static int maxScroll;
   /** Leader of the party shown in detail: the last one the mouse was on. */
   private static String shown = "";

   private PartyFinderScreen() {
   }

   static void register() {
      ContainerHooks.CLICKS.add(PartyFinderScreen::click);
      ContainerHooks.SCROLLS.add((s, mx, my, amount) -> {
         if (!PartyFinderHelper.INSTANCE.takesOver(s)) {
            return false;
         }
         scroll = Math.max(0, Math.min(maxScroll, scroll - (int)Math.round(amount * STEP)));
         return true;
      });
   }

   private static void collect(AbstractContainerScreen<?> s) {
      ROWS.clear();
      TOOLS.clear();
      notice = "";
      var slots = s.getMenu().slots;
      int top = Math.min(90, slots.size() - 36);
      for (int i = 0; i < top; i++) {
         ItemStack st = slots.get(i).getItem();
         if (st.isEmpty()) {
            continue;
         }
         if (PartyFinderHelper.isParty(i, st)) {
            ROWS.add(new Row(i, st, PartyFinderHelper.party(i, st)));
         } else if (PartyFinderHelper.inPartyArea(i)) {
            notice = Skyblock.strip(st.getHoverName().getString()).trim();
         } else if (!BuiltInRegistries.ITEM.getKey(st.getItem()).getPath().endsWith("glass_pane")) {
            TOOLS.add(new Tool(i, st, Skyblock.strip(st.getHoverName().getString()).trim()));
         }
      }
   }

   /** Text cut to a width, with dots when something is missing. */
   private static String fit(Font font, String s, int w) {
      if (Fonts.width(font, s) <= w) {
         return s;
      }
      int n = s.length();
      while (n > 0 && Fonts.width(font, s.substring(0, n) + "...") > w) {
         n--;
      }
      return s.substring(0, n).stripTrailing() + "...";
   }

   private static String wrapped = "";
   private static int wrappedFor;
   private static List<String> wrappedLines = List.of();

   /** The whole note, split at spaces (or inside a word too long for a line). Kept until another note, width or font is asked for. */
   private static List<String> noteLines(Font font, String note, int w) {
      int key = w * 100 + Fonts.active();
      if (note.equals(wrapped) && key == wrappedFor) {
         return wrappedLines;
      }
      List<String> out = new ArrayList<>();
      String line = "";
      for (String word : note.split(" +")) {
         String longer = line.isEmpty() ? word : line + " " + word;
         if (Fonts.width(font, longer) <= w) {
            line = longer;
            continue;
         }
         if (!line.isEmpty()) {
            out.add(line);
         }
         line = word;
         while (Fonts.width(font, line) > w) {
            int n = line.length() - 1;
            while (n > 1 && Fonts.width(font, line.substring(0, n)) > w) {
               n--;
            }
            out.add(line.substring(0, n));
            line = line.substring(n);
         }
      }
      if (!line.isEmpty()) {
         out.add(line);
      }
      wrapped = note;
      wrappedFor = key;
      wrappedLines = out;
      return out;
   }

   private static void right(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color) {
      Fonts.text(g, font, s, x - Fonts.width(font, s), y, color, false);
   }

   /** One class: a filled tile when taken, an outlined letter when still open. */
   private static void pip(GuiGraphicsExtractor g, Font font, int x, int y, int clazz, boolean taken) {
      int col = PartyFinderHelper.COLORS[clazz];
      if (taken) {
         Draw.roundFill(g, x, y, PIP, PIP, 3, Theme.fade(col, 0.9F));
      } else {
         Draw.roundOutline(g, x, y, PIP, PIP, 3, Theme.fade(col, 0.55F));
      }
      String l = PartyFinderHelper.CLASSES[clazz].substring(0, 1);
      Fonts.text(g, font, l, x + (PIP - Fonts.width(font, l) + 1) / 2, y + 2, taken ? 0xFF17131F : col, false);
   }

   private static void badge(GuiGraphicsExtractor g, Font font, Party p, int x, int y) {
      String b = p.badge();
      int col = p.master() ? 0xFFFF6B6B : 0xFF5FD38D;
      Draw.roundFill(g, x, y, Fonts.width(font, b) + 6, 11, 3, Theme.fade(col, 0.22F));
      Fonts.text(g, font, b, x + 3, y + 2, col, false);
   }

   public static void render(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, int mx, int my) {
      collect(s);
      SPOTS.clear();
      Font font = Minecraft.getInstance().font;
      PartyFinderHelper.Config c = PartyFinderHelper.c();
      Theme.dim(g, s.width, s.height);
      int tools = -4;
      for (Tool t : TOOLS) {
         tools += toolWidth(font, t) + 4;
      }
      int pw = Math.min(s.width - 12, Math.max(450, Math.min(520, tools + PAD * 2)));
      int ph = Math.min(s.height - 12, 270);
      int px = (s.width - pw) / 2;
      int py = (s.height - ph) / 2;
      Theme.panel(g, px, py, pw, ph);

      int mine = 0;
      for (Row r : ROWS) {
         mine += r.party().needsMe() ? 1 : 0;
      }
      header(g, font, px, py, pw, mine, mx, my);

      int listX = px + PAD;
      int listY = py + HEADER;
      int listW = Math.round((pw - PAD * 3) * 0.56F);
      float fit = Math.min(1.0F, (pw - PAD * 2) / (float)Math.max(1, tools));
      float toolScale = fit < MIN_TOOLS ? 1.0F : fit;
      List<List<Tool>> toolRows = toolRows(font, fit < MIN_TOOLS ? pw - PAD * 2 : tools);
      int footer = Math.max(1, toolRows.size()) * TOOL_ROW + 5;
      int listH = ph - HEADER - footer;
      Row hovered = list(g, font, c, listX, listY, listW, listH, mx, my);
      if (hovered != null) {
         shown = hovered.party().leader();
      }
      Row detail = hovered;
      for (Row r : ROWS) {
         if (detail == null && r.party().leader().equals(shown)) {
            detail = r;
         }
      }
      int dx = listX + listW + PAD;
      details(g, font, c, detail, dx, listY, px + pw - PAD - dx, listH);
      footer(g, font, toolRows, toolScale, px + PAD, py + ph - footer + 4, pw - PAD * 2, mx, my);
   }

   private static void header(GuiGraphicsExtractor g, Font font, int px, int py, int pw, int mine, int mx, int my) {
      PixelIcons.CAT.draw(g, px + PAD, py + 6, Theme.accentLight());
      Fonts.text(g, font, "Party Finder", px + PAD + 18, py + 8, 0xFFF2EEF9, false);
      String count = ROWS.size() == 1 ? "1 party" : ROWS.size() + " parties";
      Fonts.text(g, font, count, px + PAD + 26 + Fonts.width(font, "Party Finder"), py + 8, 0xFF857D99, false);
      String label = "Needs " + PartyFinderHelper.myClass() + " (" + mine + ")";
      int w = Fonts.width(font, label) + 12;
      Spot chip = new Spot(-1, px + pw - PAD - w, py + 4, w, 15);
      SPOTS.add(chip);
      Theme.button(g, chip.x(), chip.y(), w, 15, chip.has(mx, my) ? 1.0F : 0.0F, onlyMine);
      Fonts.text(g, font, label, chip.x() + 6, chip.y() + 4, onlyMine ? Theme.onAccent() : 0xFFF2EEF9, false);
   }

   private static Row list(GuiGraphicsExtractor g, Font font, PartyFinderHelper.Config c, int x, int y, int w, int h, int mx, int my) {
      int n = 0;
      for (Row r : ROWS) {
         n += !onlyMine || r.party().needsMe() ? 1 : 0;
      }
      maxScroll = Math.max(0, n * STEP - 3 - h);
      scroll = Math.min(scroll, maxScroll);
      if (n == 0) {
         String none = ROWS.isEmpty() ? notice.isEmpty() ? "No parties found" : notice : "No party needs " + PartyFinderHelper.myClass() + " right now";
         Fonts.text(g, font, none, x + (w - Fonts.width(font, none)) / 2, y + h / 2 - 4, 0xFF857D99, false);
         return null;
      }
      int cw = maxScroll > 0 ? w - 5 : w;
      boolean inside = mx >= x && mx < x + cw && my >= y && my < y + h;
      Row hovered = null;
      g.enableScissor(x, y, x + w, y + h);
      int cy = y - scroll;
      for (Row r : ROWS) {
         if (onlyMine && !r.party().needsMe()) {
            continue;
         }
         if (cy + CARD > y && cy < y + h) {
            boolean over = inside && my >= cy && my < cy + CARD;
            card(g, font, c, r, x, cy, cw, over);
            if (over) {
               hovered = r;
               SPOTS.add(new Spot(r.slot(), x, cy, cw, CARD));
            }
         }
         cy += STEP;
      }
      g.disableScissor();
      if (maxScroll > 0) {
         int bar = Math.max(16, h * h / (h + maxScroll));
         Draw.roundFill(g, x + w - 3, y, 3, h, 1, Theme.sunken());
         Draw.roundFill(g, x + w - 3, y + (h - bar) * scroll / maxScroll, 3, bar, 1, Theme.accent(0.8F));
      }
      return hovered;
   }

   private static void card(GuiGraphicsExtractor g, Font font, PartyFinderHelper.Config c, Row r, int x, int y, int w, boolean over) {
      Party p = r.party();
      boolean mine = c.highlight && p.needsMe();
      boolean dim = c.dimBlocked && p.blocked();
      int mark = 0xFF000000 | Palette.rgb(c.color, 0.0F);
      int radius = Math.min(Theme.radius(), 6);
      int bg = over ? Theme.cardHover() : Theme.card();
      Draw.roundFill(g, x, y, w, CARD, radius, mine ? Theme.mix(bg, mark, c.alpha / 100.0F * 0.3F) : bg);
      Draw.roundOutline(g, x, y, w, CARD, radius, mine ? Theme.fade(mark, over ? 1.0F : 0.7F) : over ? Theme.accent(0.7F) : Theme.line());
      g.item(r.head(), x + 6, y + 7);
      if (dim) {
         g.nextStratum(); // the head is an item, so its shade has to go in a layer above it
         g.fill(x + 6, y + 7, x + 22, y + 23, Theme.fade(bg, 0.6F));
      }
      int text = dim ? 0xFF857D99 : 0xFFF2EEF9;
      int tx = x + 28;
      int end = x + w - 6;
      int pips = 0;
      if (p.dungeon() && c.missingLetters) {
         pips = 5 * (PIP + 2) - 2;
         for (int i = 0; i < 5; i++) {
            pip(g, font, end - pips + i * (PIP + 2), y + 4, i, !p.missing().contains(PartyFinderHelper.CLASSES[i]));
         }
         if (dim) {
            g.fill(end - pips, y + 4, end, y + 4 + PIP, Theme.fade(bg, 0.6F));
         }
      }
      int badge = p.badge().isEmpty() ? 0 : Fonts.width(font, p.badge()) + 10;
      String name = fit(font, p.leader(), end - pips - badge - 4 - tx);
      Fonts.text(g, font, name, tx, y + 6, text, false);
      if (badge > 0) {
         badge(g, font, p, tx + Fonts.width(font, name) + 4, y + 4);
      }
      String size = p.members().size() + "/5";
      right(g, font, size, end, y + 18, p.full() ? 0xFFFF6B6B : 0xFFA9A1BA);
      int left = end - Fonts.width(font, size) - 6;
      if (c.levelReq && p.levelReq() > 0) {
         String lv = "Lv " + p.levelReq();
         boolean low = c.catacombsLevel > 0 && p.levelReq() > c.catacombsLevel;
         right(g, font, lv, left, y + 18, low ? 0xFFFF6B6B : 0xFFA9A1BA);
         left -= Fonts.width(font, lv) + 6;
      }
      Fonts.text(g, font, fit(font, p.note().isEmpty() ? "No note" : p.note(), left - tx), tx, y + 18, p.note().isEmpty() ? 0xFF5F5873 : 0xFFA9A1BA, false);
   }

   private static void details(GuiGraphicsExtractor g, Font font, PartyFinderHelper.Config c, Row r, int x, int y, int w, int h) {
      Draw.roundFill(g, x, y, w, h, Math.min(Theme.radius(), 6), Theme.sunken());
      if (r == null) {
         String hint = "Hover a party";
         Fonts.text(g, font, hint, x + (w - Fonts.width(font, hint)) / 2, y + h / 2 - 4, 0xFF857D99, false);
         return;
      }
      Party p = r.party();
      if (c.stats && p.dungeon()) {
         PartyStats.want(p);
      }
      int tx = x + 7;
      int tw = w - 14;
      int badge = p.badge().isEmpty() ? 0 : Fonts.width(font, p.badge()) + 10;
      Fonts.text(g, font, fit(font, p.leader() + "'s Party", tw - badge), tx, y + 7, 0xFFF2EEF9, false);
      if (badge > 0) {
         badge(g, font, p, x + w - 7 - badge + 4, y + 5);
      }
      int cy = y + 19;
      String sub = p.place() + (p.levelReq() > 0 ? (p.place().isEmpty() ? "" : ", ") + "level " + p.levelReq() : "");
      if (!sub.isEmpty()) {
         Fonts.text(g, font, fit(font, sub, tw), tx, cy, 0xFFA9A1BA, false);
         cy += 11;
      }
      if (!p.note().isEmpty()) {
         for (String line : noteLines(font, p.note(), tw)) {
            Fonts.text(g, font, line, tx, cy, Theme.accentLight(), false);
            cy += 11;
         }
      }
      g.fill(tx, cy + 1, x + w - 7, cy + 2, Theme.line());
      cy += 6;
      int bottom = y + h - 16;
      int step = Math.min(23, (bottom - (p.full() ? 0 : 13) - cy) / Math.max(1, Math.min(5, p.members().size())));
      for (int i = 0; i < Math.min(5, p.members().size()); i++) {
         Member m = p.members().get(i);
         int clazz = PartyFinderHelper.classIndex(m.clazz());
         if (clazz < 0) {
            Fonts.text(g, font, fit(font, m.raw(), tw), tx, cy, 0xFFF2EEF9, false);
         } else {
            pip(g, font, tx, cy - 1, clazz, true);
            String lv = (c.recolor ? PartyFinderHelper.levelColor(m.level()) : "") + m.level();
            right(g, font, lv, x + w - 7, cy + 1, 0xFFF2EEF9);
            Fonts.text(g, font, fit(font, m.name(), tw - 40), tx + 15, cy + 1, PartyFinderHelper.COLORS[clazz], false);
            if (c.stats && step >= 18) {
               Fonts.text(g, font, stats(font, m, p, tw - 15), tx + 15, cy + 11, 0xFFFFFFFF, false);
            }
         }
         cy += step;
      }
      if (p.dungeon() && !p.full() && !p.missing().isEmpty()) {
         Fonts.text(g, font, "Open", tx, bottom - 9, 0xFF857D99, false);
         int ox = tx + Fonts.width(font, "Open") + 5;
         for (String m : p.missing()) {
            pip(g, font, ox, bottom - 11, PartyFinderHelper.classIndex(m), false);
            ox += PIP + 2;
         }
      }
      boolean low = p.dungeon() && c.catacombsLevel > 0 && p.levelReq() > c.catacombsLevel;
      String state = p.full() ? "Party is full" : low ? "Needs Catacombs " + p.levelReq() : p.refused() ? "You can't join this one" : p.needsMe() ? "Needs you, click to join" : "Click to join";
      Fonts.text(g, font, fit(font, state, tw), tx, bottom + 4, p.blocked() ? 0xFFFF6B6B : 0xFF5FD38D, false);
   }

   private static String stats(Font font, Member m, Party p, int w) {
      String s = PartyStats.line(m.name(), p.master(), p.floor());
      return Fonts.width(font, s) <= w ? s : s.replace("§7MP ", "");
   }

   private static int toolWidth(Font font, Tool t) {
      return Fonts.width(font, t.name()) + 28;
   }

   /** The menu's other items split into as many lines as their names need. */
   private static List<List<Tool>> toolRows(Font font, int w) {
      List<List<Tool>> rows = new ArrayList<>();
      int used = 0;
      for (Tool t : TOOLS) {
         int tw = toolWidth(font, t);
         if (rows.isEmpty() || used + 4 + tw > w) {
            rows.add(new ArrayList<>());
            used = -4;
         }
         rows.getLast().add(t);
         used += 4 + tw;
      }
      return rows;
   }

   /** The menu's other items as buttons with icon and name, each line centred. */
   private static void footer(GuiGraphicsExtractor g, Font font, List<List<Tool>> rows, float k, int x, int y, int w, int mx, int my) {
      for (List<Tool> row : rows) {
         int total = -4;
         for (Tool t : row) {
            total += toolWidth(font, t) + 4;
         }
         float left = x + (w - total * k) / 2.0F;
         float top = y + 10 - 10 * k;
         g.pose().pushMatrix();
         g.pose().translate(left, top);
         g.pose().scale(k, k);
         int bx = 0;
         for (Tool t : row) {
            int bw = toolWidth(font, t);
            Spot spot = new Spot(t.slot(), Math.round(left + bx * k), Math.round(top), Math.round(bw * k), Math.round(20 * k));
            SPOTS.add(spot);
            boolean over = spot.has(mx, my);
            Theme.button(g, bx, 0, bw, 20, over ? 1.0F : 0.0F, false);
            g.item(t.item(), bx + 4, 2);
            Fonts.text(g, font, t.name(), bx + 23, 6, 0xFFF2EEF9, false);
            if (over) {
               g.setTooltipForNextFrame(font, t.item(), mx, my);
            }
            bx += bw + 4;
         }
         g.pose().popMatrix();
         y += TOOL_ROW;
      }
   }

   private static boolean click(AbstractContainerScreen<?> s, MouseButtonEvent e) {
      if (!PartyFinderHelper.INSTANCE.takesOver(s)) {
         return false;
      }
      int button = com.fluffyaddons.core.util.Keys.button(e);
      if (button > 1) {
         return true;
      }
      for (Spot spot : SPOTS) {
         if (!spot.has(e.x(), e.y())) {
            continue;
         }
         Minecraft mc = Minecraft.getInstance();
         mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
         if (spot.slot() < 0) {
            onlyMine = !onlyMine;
            scroll = 0;
         } else if (mc.gameMode != null && mc.player != null) {
            mc.gameMode.handleContainerInput(s.getMenu().containerId, spot.slot(), button, ContainerInput.PICKUP, mc.player);
         }
         break;
      }
      return true;
   }
}
