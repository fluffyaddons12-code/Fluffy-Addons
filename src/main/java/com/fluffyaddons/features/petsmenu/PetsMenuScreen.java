package com.fluffyaddons.features.petsmenu;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Keys;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.petsmenu.PetStore.Pet;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/**
 * Draws the custom Pets menu: a header with search, sorting, refresh and Edit, the grid of pets, the real menu's
 * other buttons along the bottom and the Exp Share pets beside it.
 */
public final class PetsMenuScreen {
   private static final int PAD = 8;
   private static final int HEADER = 25;
   private static final int CHIP = 13;
   private static final int TEXT = 0xFFF2EEF9;
   private static final int DIM = 0xFFA9A1BA;
   private static final int MUTED = 0xFF857D99;
   private static final int RED = 0xFFFF6B6B;
   private static final int GREEN = 0xFF5FD38D;
   private static final int GOLD = 0xFFFFB454;
   private static final int[] RARITY = {0xFFF8F9FA, 0xFF51CF66, 0xFF5C7CFA, 0xFF9C36B5, 0xFFF59F00, 0xFFF783AC, 0xFF22B8CF, 0xFFFF6B6B, 0xFFE03131};
   private static final Pattern COUNT = Pattern.compile("(\\d+)/(\\d+)");
   private static final Pattern STATE = Pattern.compile("^(\\w[\\w ]{0,14}): (on|off|hidden|visible|shown|enabled|disabled)!?$", Pattern.CASE_INSENSITIVE);
   private static final Pattern PICKED = Pattern.compile("^[▶►➜] ?(.+)$");

   /** One of the real menu's buttons in the bottom bar. */
   private record Tool(int slot, ItemStack item, String label) {
   }

   private interface Press {
      void on(AbstractContainerScreen<?> s, int button);
   }

   private record Spot(int x, int y, int w, int h, Press press) {
      boolean has(double mx, double my) {
         return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
      }
   }

   private static final List<Spot> SPOTS = new ArrayList<>();
   private static final List<Tool> TOOLS = new ArrayList<>();
   private static int toolsOf;
   private static int max = 112;
   private static int back = -1;
   private static int share = -1;

   private static String query = "";
   private static boolean focused;
   private static boolean edit;
   private static int scroll;
   private static int maxScroll;
   private static int cell = 26;

   private PetsMenuScreen() {
   }

   static void register() {
      ContainerHooks.CLICKS.add(PetsMenuScreen::click);
      ContainerHooks.KEYS.add(0, PetsMenuScreen::key);
      ContainerHooks.SCROLLS.add((s, mx, my, amount) -> {
         if (!PetsMenu.INSTANCE.takesOver(s)) {
            return false;
         }
         scroll = Math.max(0, Math.min(maxScroll, scroll - (int)Math.round(amount * cell)));
         return true;
      });
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (screen instanceof AbstractContainerScreen<?>) {
            ScreenKeyboardEvents.allowCharType(screen).register((s, e) -> !type(s, e));
         }
      });
   }

   /** Another screen opened. Turning a page is one too, so what was typed stays while the menu does. */
   static void screenChanged(boolean stillPets) {
      toolsOf = 0;
      boolean typing = focused;
      focus(false);
      if (stillPets) {
         focus(typing);
      } else {
         query = "";
         edit = false;
         scroll = 0;
      }
   }

   /** Minecraft 26.3 only sends typed characters while text input is started. */
   private static void focus(boolean on) {
      if (focused == on) {
         return;
      }
      focused = on;
      if (on) {
         Minecraft.getInstance().textInputManager().startTextInput(PetsMenuScreen.class);
      } else {
         Minecraft.getInstance().textInputManager().stopTextInput(PetsMenuScreen.class);
      }
   }

   // ----- the real menu's own buttons -----

   /** Reads the buttons again when one of them changed. */
   private static void readTools(AbstractContainerScreen<?> s) {
      List<Slot> slots = s.getMenu().slots;
      int sign = 1;
      for (int i = 0; i < 54; i++) {
         if (!PetPages.petSlot(i)) {
            sign = sign * 31 + System.identityHashCode(slots.get(i).getItem());
         }
      }
      if (sign == toolsOf) {
         return;
      }
      List<Tool> now = new ArrayList<>();
      int newBack = -1;
      int newShare = -1;
      for (int i = 0; i < 54; i++) {
         ItemStack st = slots.get(i).getItem();
         if (i == 4 || PetPages.petSlot(i) || st.isEmpty() || BuiltInRegistries.ITEM.getKey(st.getItem()).getPath().endsWith("glass_pane")) {
            continue;
         }
         String name = Skyblock.strip(st.getHoverName().getString()).trim();
         if (name.equals("Go Back")) {
            newBack = i;
         } else if (name.contains("Exp Shar")) {
            newShare = i;
            if (!PetsMenu.c().expShare) {
               now.add(new Tool(i, st, "Exp Share"));
            }
         } else if (name.startsWith("Sort") && PetsMenu.c().sort != 3) {
            continue; // the real menu's order only shows while sorting by "Menu"
         } else if (!name.isEmpty() && !name.equals("Close") && !name.equals("Next Page") && !name.equals("Previous Page")) {
            now.add(new Tool(i, st, label(name, st)));
         }
      }
      if (now.isEmpty() && newBack < 0 && !TOOLS.isEmpty()) {
         return; // a page that is still arriving: keep the bar as it was
      }
      toolsOf = sign;
      back = newBack;
      share = newShare;
      TOOLS.clear();
      TOOLS.addAll(now);
      for (String line : ItemData.lore(slots.get(4).getItem())) {
         String l = Skyblock.strip(line);
         Matcher m = COUNT.matcher(l);
         if (l.toLowerCase(Locale.ROOT).contains("pets") && m.find()) {
            max = Integer.parseInt(m.group(2));
         }
      }
   }

   /** A short text for a button: what it is set to when its lore says so ("Pets hidden · Tags on"), else its name. */
   private static String label(String name, ItemStack st) {
      StringBuilder states = new StringBuilder();
      String picked = "";
      String count = "";
      for (String line : ItemData.lore(st)) {
         String l = Skyblock.strip(line).trim();
         Matcher m = STATE.matcher(l);
         if (m.matches()) {
            states.append(states.isEmpty() ? "" : " · ").append(m.group(1)).append(' ').append(m.group(2).toLowerCase(Locale.ROOT));
         } else if ((m = PICKED.matcher(l)).matches()) {
            picked = m.group(1);
         } else if (count.isEmpty() && (m = COUNT.matcher(l)).find()) {
            count = m.group();
         }
      }
      if (name.startsWith("Autopet")) {
         return count.isEmpty() ? "Autopet" : "Autopet " + count;
      }
      if (name.startsWith("Convert")) {
         name = "To item";
      }
      return !states.isEmpty() ? states.toString() : picked.isEmpty() ? name : name + ": " + picked;
   }

   // ----- drawing -----

   public static void render(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, int mx, int my) {
      PetStore.load(Minecraft.getInstance());
      readTools(s);
      SPOTS.clear();
      Font font = Minecraft.getInstance().font;
      PetsMenu.Config c = PetsMenu.c();
      Theme.dim(g, s.width, s.height);

      boolean side = c.expShare && (share >= 0 || PetStore.shareSeen);
      int sideW = side ? 104 : 0;
      int room = s.width - 8 - (side ? sideW + 4 : 0) - PAD * 2 - 4;
      int cols = Math.max(7, Math.min(14, c.columns));
      cell = Math.max(17, Math.min(26, room / cols));
      cols = Math.min(cols, room / cell);
      int gridW = cols * cell;
      int pw = gridW + PAD * 2;

      List<Pet> pets = PetStore.view(query, edit);
      int foot = footer(g, font, 0, 0, gridW, -1, -1, false);
      int all = Math.max(1, (Math.max(pets.size(), PetStore.size() - (edit ? 0 : c.hidden.size())) + cols - 1) / cols);
      int rows = Math.max(3, Math.min(all, (s.height - 12 - HEADER - foot - 10) / cell));
      int ph = HEADER + rows * cell + 5 + foot + 5;
      int px = (s.width - pw - (side ? sideW + 4 : 0)) / 2;
      int py = (s.height - ph) / 2;
      Theme.panel(g, px, py, pw, ph);

      header(g, font, px, py, pw, mx, my);
      Pet over = grid(g, font, c, pets, px + PAD, py + HEADER, cols, rows, mx, my);
      footer(g, font, px + PAD, py + HEADER + rows * cell + 5, gridW, mx, my, true);
      if (side) {
         share(g, font, px + pw + 4, py, sideW, mx, my);
      }
      if (over != null) {
         g.setTooltipForNextFrame(font, over.stack, mx, my);
      }
   }

   private static void tip(GuiGraphicsExtractor g, Font font, String text, int mx, int my) {
      g.setTooltipForNextFrame(font, Component.literal(text), mx, my);
   }

   private static void header(GuiGraphicsExtractor g, Font font, int px, int py, int pw, int mx, int my) {
      int y = py + 5;
      int x = px + PAD;
      if (back >= 0) {
         int slot = back;
         Spot b = spot(x - 2, y, 12, 15, (s, button) -> PetPages.slot(s, slot, 0));
         PixelIcons.LEFT.centered(g, b.x(), y, 12, 15, b.has(mx, my) ? TEXT : DIM);
         x += 14;
      }
      Fonts.text(g, font, "Pets", x, y + 4, TEXT, false);
      x += Fonts.width(font, "Pets") + 7;
      boolean wide = pw >= 226;

      int right = px + pw - PAD;
      String done = edit ? "Done" : "Edit";
      int w = wide ? Fonts.width(font, done) + 21 : 15;
      Spot e = spot(right - w, y, w, 15, (s, button) -> {
         edit = !edit;
         scroll = 0;
      });
      button(g, e, edit, mx, my);
      int ink = edit ? Theme.onAccent() : TEXT;
      (edit ? PixelIcons.CHECK : PixelIcons.EDIT).centered(g, e.x() + (wide ? 3 : 0), y, wide ? 11 : 15, 15, ink);
      if (wide) {
         Fonts.text(g, font, done, e.x() + 16, y + 4, ink, false);
      }
      right -= w + 4;

      Spot r = spot(right - 15, y, 15, 15, (s, button) -> PetPages.refresh());
      button(g, r, false, mx, my);
      PixelIcons.REFRESH.centered(g, r.x(), y, 15, 15, PetPages.busy() ? Theme.accentLight() : TEXT);
      if (PetStore.stale() && !PetPages.busy()) {
         Draw.roundFill(g, r.x() + 12, y - 1, 4, 4, 2, RED);
      }
      right -= 19;

      String sort = PetsMenu.SORTS[Math.max(0, Math.min(PetsMenu.SORTS.length - 1, PetsMenu.c().sort))];
      w = wide ? 21 + Fonts.width(font, sort) : 15;
      Spot o = spot(right - w, y, w, 15, (s, button) -> {
         PetsMenu.Config c = PetsMenu.c();
         int n = PetsMenu.SORTS.length;
         c.sort = (c.sort + (button == 1 ? n - 1 : 1)) % n;
         c.save();
         PetStore.changed();
         toolsOf = 0;
      });
      button(g, o, false, mx, my);
      PixelIcons.LIST.centered(g, o.x() + (wide ? 3 : 0), y, wide ? 11 : 15, 15, DIM);
      if (wide) {
         Fonts.text(g, font, sort, o.x() + 16, y + 4, TEXT, false);
      }
      right -= w + 4;

      Spot f = spot(x, y, right - x, 15, (s, button) -> {
         if (button == 1) {
            query = "";
         }
         focus(true);
      });
      int radius = Math.min(Theme.radius(), 7);
      Draw.roundFill(g, x, y, f.w(), 15, radius, Theme.sunken());
      Draw.roundOutline(g, x, y, f.w(), 15, radius, focused ? Theme.accent() : Theme.line());
      PixelIcons.SEARCH.centered(g, x + 3, y, 10, 15, MUTED);
      String shown = query;
      while (!shown.isEmpty() && Fonts.width(font, shown) > f.w() - 21) {
         shown = shown.substring(1);
      }
      if (query.isEmpty() && !focused) {
         if (Fonts.width(font, "Search") <= f.w() - 18) {
            Fonts.text(g, font, "Search", x + 16, y + 4, MUTED, false);
         }
      } else {
         Fonts.text(g, font, shown, x + 16, y + 4, TEXT, false);
         if (focused && System.currentTimeMillis() / 500L % 2L == 0L) {
            int cx = x + 16 + Fonts.width(font, shown);
            g.fill(cx, y + 3, cx + 1, y + 12, TEXT);
         }
      }

      if (e.has(mx, my) && !edit) {
         tip(g, font, "Pick favourites and hide pets", mx, my);
      } else if (r.has(mx, my)) {
         tip(g, font, PetPages.busy() ? "Reading your pets..." : PetStore.stale() ? "Refresh: some pages may be out of date" : "Refresh", mx, my);
      } else if (o.has(mx, my)) {
         tip(g, font, "Sorted by " + sort.toLowerCase(Locale.ROOT), mx, my);
      }
   }

   private static Spot spot(int x, int y, int w, int h, Press press) {
      Spot s = new Spot(x, y, w, h, press);
      SPOTS.add(s);
      return s;
   }

   private static void button(GuiGraphicsExtractor g, Spot s, boolean on, int mx, int my) {
      Theme.button(g, s.x(), s.y(), s.w(), s.h(), s.has(mx, my) ? 1.0F : 0.0F, on);
   }

   private static Pet grid(GuiGraphicsExtractor g, Font font, PetsMenu.Config c, List<Pet> pets, int x, int y, int cols, int rows, int mx, int my) {
      int w = cols * cell;
      int h = rows * cell;
      int radius = Math.min(Theme.radius(), 6);
      Draw.roundFill(g, x, y, w, h, radius, Theme.sunken());
      maxScroll = Math.max(0, ((pets.size() + cols - 1) / cols - rows) * cell);
      scroll = Math.min(scroll, maxScroll);
      if (pets.isEmpty()) {
         String none = PetStore.size() == 0 ? "Reading your pets..." : "No pet found";
         Fonts.text(g, font, none, x + (w - Fonts.width(font, none)) / 2, y + h / 2 - 4, MUTED, false);
         return null;
      }
      Pet over = null;
      int inset = (cell - 16) / 2;
      int box = Math.min(cell, 22);
      int edge = (cell - box) / 2;
      boolean inside = mx >= x && mx < x + w && my >= y && my < y + h;
      int active = Palette.argb(c.activeColor);
      int first = scroll / cell * cols;
      int last = Math.min(pets.size(), first + (rows + 1) * cols);
      if (maxScroll > 0) {
         g.enableScissor(x, y, x + w, y + h);
      }
      for (int i = first; i < last; i++) {
         Pet p = pets.get(i);
         int cx = x + i % cols * cell;
         int cy = y + i / cols * cell - scroll;
         boolean hover = inside && mx >= cx && mx < cx + cell && my >= cy && my < cy + cell;
         if (hover) {
            over = p;
            spot(cx, Math.max(y, cy), cell, cell, (s, button) -> pet(s, p, button));
         }
         if (c.rarity && p.rank >= 0) {
            Draw.roundFill(g, cx + edge, cy + edge, box, box, 4, Theme.fade(RARITY[p.rank], hover ? 0.32F : 0.2F));
         } else if (hover) {
            Draw.roundFill(g, cx + edge, cy + edge, box, box, 4, Theme.cardHover());
         }
         if (p.active) {
            Draw.roundOutline(g, cx + edge, cy + edge, box, box, 4, active);
         }
         g.item(p.stack, cx + inset, cy + inset);
      }
      g.nextStratum(); // stars, levels and shades belong above the heads
      for (int i = first; i < last; i++) {
         Pet p = pets.get(i);
         int cx = x + i % cols * cell;
         int cy = y + i / cols * cell - scroll;
         if (edit && c.hidden.contains(p.key)) {
            Draw.roundFill(g, cx + edge, cy + edge, box, box, 4, Theme.fade(Theme.sunken(), 0.72F));
            PixelIcons.BAN.centered(g, cx, cy, cell, cell, RED);
         }
         if (c.favorites.contains(p.key)) {
            PixelIcons.STAR.draw(g, cx + edge + 1, cy + edge + 1, GOLD);
         }
         if (c.levels) {
            String l = String.valueOf(p.level);
            g.pose().pushMatrix();
            g.pose().translate(cx + cell - edge - 1 - Fonts.width(font, l) * 0.6F, cy + cell - edge - 6);
            g.pose().scale(0.6F, 0.6F);
            Fonts.text(g, font, l, 0, 0, TEXT, true);
            g.pose().popMatrix();
         }
      }
      if (maxScroll > 0) {
         g.disableScissor();
         int bar = Math.max(16, h * h / (h + maxScroll));
         Draw.roundFill(g, x + w + 3, y, 2, h, 1, Theme.sunken());
         Draw.roundFill(g, x + w + 3, y + (h - bar) * scroll / maxScroll, 2, bar, 1, Theme.accent(0.8F));
      }
      return over;
   }

   /** The bottom bar; returns its height. With {@code draw} off it is only measured. */
   private static int footer(GuiGraphicsExtractor g, Font font, int x, int y, int w, int mx, int my, boolean draw) {
      if (edit) {
         if (draw) {
            String hint = "Click: favourite  Right-click: hide";
            Fonts.text(g, font, Fonts.width(font, hint) <= w ? hint : "Left: star  Right: hide", x + 1, y + 3, DIM, false);
         }
         return CHIP;
      }
      int cx = chip(g, font, PetStore.size() + "/" + max, x, y, mx, my, draw, null, null);
      int cy = y;
      for (Tool t : TOOLS) {
         int cw = Fonts.width(font, t.label()) + 8;
         if (cx + cw > x + w && cx > x) {
            cx = x;
            cy += CHIP + 3;
         }
         cx = chip(g, font, t.label(), cx, cy, mx, my, draw, t, (s, button) -> PetPages.slot(s, t.slot(), button));
      }
      return cy - y + CHIP;
   }

   private static int chip(GuiGraphicsExtractor g, Font font, String text, int x, int y, int mx, int my, boolean draw, Tool tool, Press press) {
      int w = Fonts.width(font, text) + 8;
      if (draw) {
         boolean over = press != null && mx >= x && mx < x + w && my >= y && my < y + CHIP;
         Theme.button(g, x, y, w, CHIP, over ? 1.0F : 0.0F, false);
         Fonts.text(g, font, text, x + 4, y + 3, over ? TEXT : DIM, false);
         if (press != null) {
            spot(x, y, w, CHIP, press);
         }
         if (over) {
            g.setTooltipForNextFrame(font, tool.item(), mx, my);
         }
      }
      return x + w + 3;
   }

   private static void share(GuiGraphicsExtractor g, Font font, int x, int y, int w, int mx, int my) {
      int h = 21 + 3 * 27 + 3;
      Theme.panel(g, x, y, w, h);
      Fonts.text(g, font, "Exp Share", x + 7, y + 8, TEXT, false);
      int slot = share;
      for (int i = 0; i < 3; i++) {
         int cy = y + 21 + i * 27;
         Pet p = PetStore.SHARE[i];
         boolean over = mx >= x + 5 && mx < x + w - 5 && my >= cy && my < cy + 24;
         if (slot >= 0) {
            spot(x + 5, cy, w - 10, 24, (s, button) -> PetPages.slot(s, slot, 0));
         }
         Draw.roundFill(g, x + 5, cy, w - 10, 24, Math.min(Theme.radius(), 5), over ? Theme.cardHover() : Theme.card());
         boolean on = p != null && PetPages.shareOn(i);
         String name = p != null ? p.name : PetStore.shareSeen ? "§7Empty" : "§7Not read yet";
         while (Fonts.width(font, name) > w - 39 && name.length() > 3) {
            name = name.substring(0, name.length() - 1);
         }
         Fonts.text(g, font, name, x + 29, cy + 3, TEXT, false);
         String state = p == null ? PetStore.shareSeen ? "" : "Click to open" : on ? "Active" : "Inactive";
         double rate = on ? PetPages.shareRate(p) : 0.0;
         if (rate > 0.0) {
            state += String.format(Locale.ROOT, " %.1f%%", rate);
         }
         int color = p == null ? MUTED : on ? GREEN : RED;
         if (p != null) {
            g.item(p.stack, x + 9, cy + 4);
            Draw.roundFill(g, x + 29, cy + 16, 3, 3, 1, color);
         }
         Fonts.text(g, font, state, x + (p == null ? 29 : 35), cy + 13, color, false);
         if (over && p != null) {
            g.setTooltipForNextFrame(font, p.stack, mx, my);
         }
      }
   }

   // ----- input -----

   private static void pet(AbstractContainerScreen<?> s, Pet p, int button) {
      if (edit || button == 2) {
         PetsMenu.Config c = PetsMenu.c();
         Set<String> list = edit && button == 1 ? c.hidden : c.favorites;
         if (!list.remove(p.key)) {
            list.add(p.key);
         }
         c.save();
         PetStore.changed();
      } else {
         PetPages.click(s, p, button);
      }
   }

   private static boolean click(AbstractContainerScreen<?> s, MouseButtonEvent e) {
      if (!PetsMenu.INSTANCE.takesOver(s)) {
         return false;
      }
      focus(false);
      int button = Keys.button(e);
      if (button > 2) {
         return true;
      }
      for (Spot spot : SPOTS) {
         if (spot.has(e.x(), e.y())) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            spot.press().on(s, button);
            break;
         }
      }
      return true;
   }

   private static boolean key(AbstractContainerScreen<?> s, KeyEvent e) {
      if (!PetsMenu.INSTANCE.takesOver(s)) {
         return false;
      }
      boolean ctrl = (e.modifiers() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0;
      if (ctrl && e.key() == GLFW.GLFW_KEY_F) {
         focus(true);
         return true;
      }
      if (!focused) {
         return false;
      }
      if (e.key() == GLFW.GLFW_KEY_ESCAPE) {
         focus(false);
      } else if (e.key() == GLFW.GLFW_KEY_BACKSPACE && !query.isEmpty()) {
         query = ctrl ? "" : query.substring(0, query.length() - 1);
         scroll = 0;
      } else if (e.key() == GLFW.GLFW_KEY_ENTER || e.key() == GLFW.GLFW_KEY_KP_ENTER) {
         List<Pet> found = PetStore.view(query, edit);
         focus(false);
         if (!edit && !query.isBlank() && !found.isEmpty()) {
            PetPages.click(s, found.getFirst(), 0);
         }
      }
      return true;
   }

   private static boolean type(net.minecraft.client.gui.screens.Screen s, CharacterEvent e) {
      if (!focused || !PetsMenu.INSTANCE.takesOver(s)) {
         return false;
      }
      if (e.isAllowedChatCharacter() && query.length() < 40) {
         query += e.codepointAsString();
         scroll = 0;
      }
      return true;
   }
}
