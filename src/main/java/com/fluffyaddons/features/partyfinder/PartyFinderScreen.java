package com.fluffyaddons.features.partyfinder;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Ui;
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
   private static final int PAD = Ui.PAD;
   private static final int HEADER = Ui.HEAD + 2;
   /** One line of buttons, with its gap. */
   private static final int TOOL_ROW = 23;
   private static final int CARD = 34;
   private static final int STEP = CARD + 4;
   private static final int PIP = 14;
   /** Clicks that aren't a slot of the menu. */
   private static final int NEEDS_ME = -1, ALL = -2;

   private record Row(int slot, ItemStack head, Party party) {
   }

   private record Tool(int slot, ItemStack item, String name) {
   }

   /** A clickable area: a slot of the menu, or one of the list's own choices. */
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
      refresh = create = null;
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
            Tool t = new Tool(i, st, Skyblock.strip(st.getHoverName().getString()).trim());
            if (t.name().equals("Refresh")) {
               refresh = t;
            } else if (t.name().startsWith("Start ") && t.name().endsWith("Queue")) {
               create = t;
            } else {
               TOOLS.add(t);
            }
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

   /** One class: a tinted tile with its letter when taken, an empty tile when still open. */
   private static void pip(GuiGraphicsExtractor g, Font font, int x, int y, int clazz, boolean taken, boolean dim) {
      int col = PartyFinderHelper.COLORS[clazz];
      Draw.roundFill(g, x, y, PIP, PIP, Math.min(Theme.radius(), 4), taken ? Theme.fade(col, dim ? 0.1F : 0.24F) : Theme.fade(0xFFE4DCFF, 0.05F));
      String l = PartyFinderHelper.CLASSES[clazz].substring(0, 1);
      Fonts.text(g, font, l, x + (PIP - Fonts.width(font, l) + 1) / 2, y + 4, taken ? dim ? Theme.fade(col, 0.5F) : col : 0xFF5F5873, false);
   }

   private static int floorColor(Party p) {
      return p.master() ? Ui.BAD : Theme.accentLight();
   }

   public static void render(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, int mx, int my) {
      collect(s);
      SPOTS.clear();
      Font font = Minecraft.getInstance().font;
      PartyFinderHelper.Config c = PartyFinderHelper.c();
      Theme.dim(g, s.width, s.height);
      // A fixed size: the menu swaps its buttons after clicks, which must not resize the panel or them.
      int pw = Math.min(s.width - 12, 560);
      int ph = Math.min(s.height - 12, 330);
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
      int listW = Math.round((pw - PAD * 3) * 0.64F);
      List<List<Tool>> toolRows = toolRows(font, pw - PAD * 2);
      int footer = Math.max(1, toolRows.size()) * TOOL_ROW + 9;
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
      int dx = listX + listW + PAD - 2;
      details(g, font, c, detail, dx, listY, px + pw - PAD - dx, listH, mx, my);
      footer(g, font, toolRows, px + PAD, py + ph - footer + 4, pw - PAD * 2, mx, my);
   }

   /** The menu's own refresh button, shown as an icon in the title bar. */
   private static Tool refresh;
   /** The menu's "Start New Queue", the main button in the title bar. */
   private static Tool create;

   private static void header(GuiGraphicsExtractor g, Font font, int px, int py, int pw, int mine, int mx, int my) {
      int hx = px + pw - PAD, y = py + 9;
      if (create != null) {
         int w = Fonts.width(font, "New party") + 18;
         hx -= w;
         Spot spot = new Spot(create.slot(), hx, y, w, 18);
         SPOTS.add(spot);
         Ui.button(g, font, hx, y, w, 18, "New party", null, spot.has(mx, my), true);
         tip(g, font, create, spot, mx, my);
         hx -= 6;
      }
      if (refresh != null) {
         hx -= 18;
         Spot spot = new Spot(refresh.slot(), hx, y, 18, 18);
         SPOTS.add(spot);
         Ui.iconButton(g, hx, y, 18, PixelIcons.REFRESH, spot.has(mx, my), true);
         tip(g, font, refresh, spot, mx, my);
         hx -= 6;
      }
      String[] show = {"All", "Needs " + PartyFinderHelper.myClass() + (mine > 0 ? " (" + mine + ")" : "")};
      int w = Ui.segWidth(font, show), all = Fonts.width(font, show[0]) + 15;
      hx -= w;
      Ui.seg(g, font, hx, y, w, 18, show, onlyMine ? 1 : 0, mx, my);
      SPOTS.add(new Spot(ALL, hx, y, all, 18));
      SPOTS.add(new Spot(NEEDS_ME, hx + all, y, w - all, 18));
      String count = ROWS.size() == 1 ? "1 party" : ROWS.size() + " parties";
      int room = hx - px - PAD - 20 - Fonts.titleWidth(font, "Party Finder", Ui.H1) - 14;
      Ui.head(g, font, px, py, "Party Finder", Fonts.width(font, count) <= room ? count : "", false, mx, my);
   }

   private static void tip(GuiGraphicsExtractor g, Font font, Tool t, Spot spot, int mx, int my) {
      if (spot.has(mx, my)) {
         g.setTooltipForNextFrame(font, t.item(), mx, my);
      }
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
         Fonts.text(g, font, none, x + (w - Fonts.width(font, none)) / 2, y + h / 2 - 4, FluffyScreen.TEXT_DIM, false);
         return null;
      }
      int cw = maxScroll > 0 ? w - 6 : w;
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
      Ui.scrollbar(g, x + w - 2, y, h, h + maxScroll, scroll);
      return hovered;
   }

   private static void card(GuiGraphicsExtractor g, Font font, PartyFinderHelper.Config c, Row r, int x, int y, int w, boolean over) {
      Party p = r.party();
      boolean mine = c.highlight && p.needsMe();
      boolean dim = c.dimBlocked && p.blocked();
      int mark = 0xFF000000 | Palette.rgb(c.color, 0.0F);
      int radius = Math.min(Theme.radius(), 6);
      int bg = over ? Theme.cardHover() : Theme.card();
      Draw.roundFill(g, x, y, w, CARD, radius, mine ? Theme.mix(bg, mark, c.alpha / 100.0F * 0.35F) : bg);
      if (p.leader().equals(shown)) {
         Draw.roundOutline(g, x, y, w, CARD, radius, Theme.accent());
      }
      int text = dim ? FluffyScreen.TEXT_MUTED : FluffyScreen.TEXT;
      if (p.badge().isEmpty()) {
         g.item(r.head(), x + 9, y + 9);
      } else {
         Fonts.title(g, font, p.badge(), x + 9, y + 12, Ui.H1, dim ? FluffyScreen.TEXT_MUTED : floorColor(p));
      }
      int tx = x + 33;
      int end = x + w - 9;
      if (p.dungeon() && c.missingLetters) {
         int step = PIP + 2;
         end -= 5 * step - 2;
         for (int i = 0; i < 5; i++) {
            pip(g, font, end + i * step, y + 10, i, !p.missing().contains(PartyFinderHelper.CLASSES[i]), dim);
         }
         end -= 8;
      } else {
         String size = p.members().size() + "/5";
         right(g, font, size, end, y + 13, p.full() ? Ui.BAD : FluffyScreen.TEXT_DIM);
         end -= Fonts.width(font, size) + 8;
      }
      boolean named = !p.note().isEmpty();
      Fonts.text(g, font, fit(font, named ? p.note() : p.leader() + "'s party", end - tx), tx, y + 8, text, false);
      String under = named ? p.leader() : "No note";
      int low = FluffyScreen.TEXT_DIM;
      if (c.levelReq && p.levelReq() > 0) {
         String lv = ", level " + p.levelReq();
         if (c.catacombsLevel > 0 && p.levelReq() > c.catacombsLevel) {
            low = Ui.BAD;
         }
         under = fit(font, under, end - tx - Fonts.width(font, lv));
         Fonts.text(g, font, lv, tx + Fonts.width(font, under), y + 20, low, false);
      }
      Fonts.text(g, font, fit(font, under, end - tx), tx, y + 20, FluffyScreen.TEXT_DIM, false);
   }

   private static void details(GuiGraphicsExtractor g, Font font, PartyFinderHelper.Config c, Row r, int x, int y, int w, int h, int mx, int my) {
      Draw.roundFill(g, x, y, w, h, Theme.radius(), Theme.card());
      if (r == null) {
         String hint = "Point at a party";
         Fonts.text(g, font, hint, x + (w - Fonts.width(font, hint)) / 2, y + h / 2 - 4, FluffyScreen.TEXT_DIM, false);
         return;
      }
      Party p = r.party();
      if (c.stats && p.dungeon()) {
         PartyStats.want(p);
      }
      int tx = x + 10;
      int tw = w - 20;
      int badge = p.badge().isEmpty() ? 0 : Fonts.titleWidth(font, p.badge(), 1.15F) + 6;
      if (badge > 0) {
         Fonts.title(g, font, p.badge(), x + w - 10 - badge + 6, y + 9, 1.15F, floorColor(p));
      }
      String title = p.leader() + "'s party";
      if (Fonts.titleWidth(font, title, 1.15F) <= tw - badge) {
         Fonts.title(g, font, title, tx, y + 9, 1.15F, FluffyScreen.TEXT);
      } else {
         Fonts.text(g, font, fit(font, title, tw - badge), tx, y + 9, FluffyScreen.TEXT, false);
      }
      int cy = y + 23;
      String sub = p.place() + (p.levelReq() > 0 ? (p.place().isEmpty() ? "Level " : ", level ") + p.levelReq() : "");
      if (!sub.isEmpty()) {
         Fonts.text(g, font, fit(font, sub, tw), tx, cy, FluffyScreen.TEXT_DIM, false);
         cy += 12;
      }
      if (!p.note().isEmpty()) {
         // A long note gives up lines before the members do
         int most = Math.max(1, (y + h - 32 - Math.min(5, p.members().size()) * 15 - cy) / 11);
         List<String> note = noteLines(font, p.note(), tw);
         for (int i = 0; i < Math.min(most, note.size()); i++) {
            String line = i == most - 1 && note.size() > most ? fit(font, note.get(i) + "......", tw) : note.get(i);
            Fonts.text(g, font, line, tx, cy, Theme.accentLight(), false);
            cy += 11;
         }
      }
      cy += 6;
      int bottom = y + h - 26;
      boolean open = p.dungeon() && !p.full() && !p.missing().isEmpty();
      int rows = Math.max(1, Math.min(5, p.members().size()));
      int step = Math.max(13, Math.min(27, (bottom - (open ? 20 : 4) - cy) / rows));
      for (int i = 0; i < Math.min(5, p.members().size()); i++) {
         Member m = p.members().get(i);
         int clazz = PartyFinderHelper.classIndex(m.clazz());
         if (clazz < 0) {
            Fonts.text(g, font, fit(font, m.raw(), tw), tx, cy + 1, FluffyScreen.TEXT, false);
         } else {
            boolean two = c.stats && step >= 20;
            pip(g, font, tx, cy + (two ? 2 : -2), clazz, true, false);
            String lv = (c.recolor ? PartyFinderHelper.levelColor(m.level()) : "") + m.level();
            right(g, font, lv, x + w - 10, cy + 1, FluffyScreen.TEXT);
            Fonts.text(g, font, fit(font, m.name(), tw - PIP - 6 - 20), tx + PIP + 6, cy + 1, FluffyScreen.TEXT, false);
            if (two) {
               Fonts.text(g, font, stats(font, m, p, tw - PIP - 6), tx + PIP + 6, cy + 12, 0xFFFFFFFF, false);
            }
         }
         cy += step;
      }
      if (open) {
         Fonts.text(g, font, "Open", tx, bottom - 13, FluffyScreen.TEXT_DIM, false);
         int ox = tx + Fonts.width(font, "Open") + 6;
         for (String m : p.missing()) {
            int i = PartyFinderHelper.classIndex(m), col = PartyFinderHelper.COLORS[i];
            Draw.roundOutline(g, ox, bottom - 17, PIP, PIP, Math.min(Theme.radius(), 4), Theme.fade(col, 0.5F));
            String l = m.substring(0, 1);
            Fonts.text(g, font, l, ox + (PIP - Fonts.width(font, l) + 1) / 2, bottom - 13, col, false);
            ox += PIP + 3;
         }
      }
      boolean low = p.dungeon() && c.catacombsLevel > 0 && p.levelReq() > c.catacombsLevel;
      Spot join = new Spot(r.slot(), tx - 2, bottom, tw + 4, 18);
      if (p.blocked()) {
         String why = p.full() ? "Party is full" : low ? "Needs Catacombs " + p.levelReq() : "You can't join this one";
         Fonts.text(g, font, fit(font, why, tw), x + (w - Fonts.width(font, fit(font, why, tw))) / 2, bottom + 6, Ui.BAD, false);
      } else {
         SPOTS.add(join);
         Ui.button(g, font, join.x(), join.y(), join.w(), join.h(), p.needsMe() ? "Join as " + PartyFinderHelper.myClass() : "Join party", null, join.has(mx, my), true);
      }
   }

   private static String stats(Font font, Member m, Party p, int w) {
      String s = PartyStats.line(m.name(), p.master(), p.floor());
      if (Fonts.width(font, s) <= w) {
         return s;
      }
      // A wide font: first the "MP" label goes, then whole figures from the end.
      s = s.replace("§7MP ", "");
      while (Fonts.width(font, s) > w && s.lastIndexOf(' ') > 0) {
         s = s.substring(0, s.lastIndexOf(' '));
      }
      return s;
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
   private static void footer(GuiGraphicsExtractor g, Font font, List<List<Tool>> rows, int x, int y, int w, int mx, int my) {
      for (List<Tool> row : rows) {
         int total = -4;
         for (Tool t : row) {
            total += toolWidth(font, t) + 4;
         }
         int bx = x + (w - total) / 2;
         for (Tool t : row) {
            int bw = toolWidth(font, t);
            Spot spot = new Spot(t.slot(), bx, y, bw, 20);
            SPOTS.add(spot);
            boolean over = spot.has(mx, my);
            Theme.button(g, bx, y, bw, 20, over ? 1.0F : 0.0F, false);
            g.item(t.item(), bx + 4, y + 2);
            Fonts.text(g, font, t.name(), bx + 23, y + 6, FluffyScreen.TEXT, false);
            if (over) {
               g.setTooltipForNextFrame(font, t.item(), mx, my);
            }
            bx += bw + 4;
         }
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
            onlyMine = spot.slot() == NEEDS_ME;
            scroll = 0;
         } else if (mc.gameMode != null && mc.player != null) {
            mc.gameMode.handleContainerInput(s.getMenu().containerId, spot.slot(), button, ContainerInput.PICKUP, mc.player);
         }
         break;
      }
      return true;
   }
}
