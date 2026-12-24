package com.fluffyaddons.features.petsmenu;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.TypeBox;
import com.fluffyaddons.core.ui.Ui;
import com.fluffyaddons.core.ui.WindowScreen;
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
 * Draws the custom Pets menu: a header with search, sorting, refresh and Edit, the grid of pets with the real menu's
 * other buttons under it, and beside it the pet that is out and the Exp Share pets.
 */
public final class PetsMenuScreen {
   private static final int PAD = Ui.PAD;
   private static final int BUTTON = 17;
   private static final int SIDE = 128;
   private static final int TEXT = FluffyScreen.TEXT;
   private static final int DIM = FluffyScreen.TEXT_DIM;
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

   private static final TypeBox SEARCH = new TypeBox(40);
   private static boolean edit;
   private static int scroll;
   private static int maxScroll;
   private static int cell = 44;
   /** How much the menu was enlarged when last drawn; {@link #SPOTS} are in its own, unscaled points. */
   private static float scale = 1.0F;
   /** The real mouse, where tooltips go. */
   private static int tipX;
   private static int tipY;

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
      boolean typing = SEARCH.focused();
      SEARCH.focus(false);
      if (stillPets) {
         SEARCH.focus(typing);
      } else {
         SEARCH.value = "";
         edit = false;
         scroll = 0;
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

   /** A short text for a button: what it is set to when its lore says so ("Pets hidden, Tags on"), else its name. */
   private static String label(String name, ItemStack st) {
      StringBuilder states = new StringBuilder();
      String picked = "";
      String count = "";
      for (String line : ItemData.lore(st)) {
         String l = Skyblock.strip(line).trim();
         Matcher m = STATE.matcher(l);
         if (m.matches()) {
            states.append(states.isEmpty() ? "" : ", ").append(m.group(1)).append(' ').append(m.group(2).toLowerCase(Locale.ROOT));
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

      boolean sharing = c.expShare && (share >= 0 || PetStore.shareSeen);
      int cols = Math.max(7, Math.min(14, c.columns));
      int side = s.width - 12 - PAD * 2 - SIDE - 10 >= cols * 20 ? SIDE + 10 : 0;
      int room = s.width - 12 - PAD * 2 - 4 - side;
      cell = Math.max(18, Math.min(44, room / cols));
      // Size widens or narrows the window in whole pets and makes it taller or shorter; the pets stay as large.
      cols = Math.min(Math.max(5, Math.round(cols * c.size / 100.0F)), room / cell);
      int gridW = cols * cell;
      int pw = gridW + PAD * 2 + 4 + side;
      // Everything below is laid out and drawn unscaled, in a screen that is smaller by the chosen size.
      scale = fit(c.scale / 100.0F, s.width, s.height, pw);
      int sw = (int)(s.width / scale);
      int sh = (int)(s.height / scale);
      tipX = mx;
      tipY = my;
      mx = (int)(mx / scale);
      my = (int)(my / scale);

      List<Pet> pets = PetStore.view(SEARCH.value, edit);
      int foot = footer(g, font, 0, 0, gridW, -1, -1, false);
      int all = Math.max(1, (Math.max(pets.size(), PetStore.size() - (edit ? 0 : c.hidden.size())) + cols - 1) / cols);
      // A smaller Size never cuts off the Exp Share pets beside the grid.
      int maxH = Math.min(sh - 12, Math.max(Math.round(330 * c.size / 100.0F), side > 0 && sharing ? 236 : 0));
      int gridH = Math.min(all * cell, maxH - Ui.HEAD - foot - 9 - PAD);
      if (side > 0) {
         gridH = Math.max(gridH, Math.min(maxH - Ui.HEAD - foot - 9 - PAD, (sharing ? 192 : 84) - foot - 9));
      }
      int ph = Ui.HEAD + gridH + 9 + foot + PAD;
      int px = (sw - pw) / 2;
      int py = (sh - ph) / 2;
      g.pose().pushMatrix();
      g.pose().scale(scale, scale);
      Theme.panel(g, px, py, pw, ph);

      Pet over = grid(g, font, c, pets, px + PAD, py + Ui.HEAD, cols, gridH, mx, my);
      header(g, font, px, py, pw, mx, my);
      footer(g, font, px + PAD, py + Ui.HEAD + gridH + 9, gridW, mx, my, true);
      if (side > 0) {
         int sx = px + pw - PAD - SIDE;
         int sy = py + Ui.HEAD;
         int bottom = py + ph - PAD;
         sy = active(g, font, over, sx, sy, SIDE);
         if (sharing && sy + 30 <= bottom) {
            share(g, font, sx, sy, SIDE, bottom, mx, my);
         }
      }
      g.pose().popMatrix();
      if (over != null) {
         g.setTooltipForNextFrame(font, over.stack, tipX, tipY);
      }
   }

   /**
    * The chosen size, but never so large that the window of width {@code pw} leaves the screen. A tall menu just shows
    * fewer rows and scrolls, down to the height the side panel needs.
    */
   private static float fit(float wanted, int width, int height, int pw) {
      float most = Math.min(width / (pw + 12.0F), height / 248.0F);
      return Math.min(wanted, Math.max(1.0F, most));
   }

   private static void tip(GuiGraphicsExtractor g, Font font, String text) {
      g.setTooltipForNextFrame(font, Component.literal(text), tipX, tipY);
   }

   private static void header(GuiGraphicsExtractor g, Font font, int px, int py, int pw, int mx, int my) {
      int shown = PetStore.size();
      if (back >= 0) {
         int slot = back;
         spot(px + PAD, py + 9, Ui.ICON, Ui.ICON, (s, button) -> PetPages.slot(s, slot, 0));
      }
      int x = Ui.head(g, font, px, py, "Pets", pw >= 330 ? shown + " of " + max : "", back >= 0, mx, my) + 10;
      boolean wide = pw >= 300;
      int y = py + 9;
      int h = 19;

      int right = px + pw - PAD;
      String done = edit ? "Done" : "Edit";
      int w = wide ? Fonts.width(font, done) + 28 : h;
      Spot e = spot(right - w, y, w, h, (s, button) -> {
         edit = !edit;
         scroll = 0;
      });
      PixelIcons mark = edit ? PixelIcons.CHECK : PixelIcons.EDIT;
      if (wide) {
         Ui.button(g, font, e.x(), y, w, h, done, mark, e.has(mx, my), edit);
      } else {
         Ui.iconButton(g, e.x(), y, h, mark, e.has(mx, my) || edit, true);
      }
      right -= w + 4;

      Spot r = spot(right - h, y, h, h, (s, button) -> PetPages.refresh());
      Ui.iconButton(g, r.x(), y, h, PixelIcons.REFRESH, r.has(mx, my) || PetPages.busy(), true);
      if (PetStore.stale() && !PetPages.busy()) {
         Draw.roundFill(g, r.x() + h - 6, y + 2, 4, 4, 2, Ui.BAD);
      }
      right -= h + 4;

      String sort = PetsMenu.SORTS[Math.max(0, Math.min(PetsMenu.SORTS.length - 1, PetsMenu.c().sort))];
      w = wide ? 28 + Fonts.width(font, sort) : h;
      Spot o = spot(right - w, y, w, h, (s, button) -> {
         PetsMenu.Config c = PetsMenu.c();
         int n = PetsMenu.SORTS.length;
         c.sort = (c.sort + (button == 1 ? n - 1 : 1)) % n;
         c.save();
         PetStore.changed();
         toolsOf = 0;
      });
      if (wide) {
         Ui.button(g, font, o.x(), y, w, h, sort, PixelIcons.LIST, o.has(mx, my), false);
      } else {
         Ui.iconButton(g, o.x(), y, h, PixelIcons.LIST, o.has(mx, my), true);
      }
      right -= w + 6;

      int fw = Math.min(130, right - x);
      if (fw >= 40) {
         spot(right - fw, y, fw, h, (s, button) -> {
            if (button == 1) {
               SEARCH.value = "";
            }
            SEARCH.focus(true);
         });
         SEARCH.draw(g, font, right - fw, y, fw, h, "Search pets", true);
      }

      if (e.has(mx, my) && !edit) {
         tip(g, font, "Pick favorites and hide pets");
      } else if (r.has(mx, my)) {
         tip(g, font, PetPages.busy() ? "Reading your pets..." : PetStore.stale() ? "Refresh: some pages may be out of date" : "Refresh");
      } else if (o.has(mx, my)) {
         tip(g, font, "Sorted by " + sort.toLowerCase(Locale.ROOT) + ". Click for the next order");
      }
   }

   private static Spot spot(int x, int y, int w, int h, Press press) {
      Spot s = new Spot(x, y, w, h, press);
      SPOTS.add(s);
      return s;
   }

   private static Pet grid(GuiGraphicsExtractor g, Font font, PetsMenu.Config c, List<Pet> pets, int x, int y, int cols, int h, int mx, int my) {
      int w = cols * cell;
      maxScroll = Math.max(0, (pets.size() + cols - 1) / cols * cell - 3 - h);
      scroll = Math.max(0, Math.min(scroll, maxScroll));
      if (pets.isEmpty()) {
         String none = PetStore.size() == 0 ? "Reading your pets..." : "No pet found";
         Fonts.text(g, font, none, x + (w - Fonts.width(font, none)) / 2, y + h / 2 - 4, DIM, false);
         return null;
      }
      Pet over = null;
      int box = cell - (cell >= 26 ? 4 : 2);
      int radius = Math.min(Theme.radius(), Math.max(3, box / 6));
      // The level goes under the pet when there is room, else in its corner.
      boolean under = c.levels && cell >= 34;
      float size = cell >= 40 ? 24.0F : 16.0F;
      int inX = Math.round((box - size) / 2.0F);
      int inY = under ? Math.round((box - size - 9.0F) / 2.0F) : inX;
      boolean inside = mx >= x && mx < x + w && my >= y && my < y + h;
      int active = Palette.argb(c.activeColor);
      int first = scroll / cell * cols;
      int last = Math.min(pets.size(), first + (h / cell + 2) * cols);
      g.enableScissor(x, y, x + w, y + h);
      for (int i = first; i < last; i++) {
         Pet p = pets.get(i);
         int cx = x + i % cols * cell;
         int cy = y + i / cols * cell - scroll;
         boolean hover = inside && mx >= cx && mx < cx + box && my >= cy && my < cy + box;
         if (hover) {
            over = p;
            spot(cx, Math.max(y, cy), box, box, (s, button) -> pet(s, p, button));
         }
         int bg = c.rarity && p.rank >= 0 ? Theme.fade(RARITY[p.rank], hover ? 0.32F : 0.2F) : hover ? Theme.raised() : p.active ? Theme.cardHover() : Theme.card();
         Draw.roundFill(g, cx, cy, box, box, radius, bg);
         if (p.active) {
            Draw.roundOutline(g, cx, cy, box, box, radius, active);
         }
         WindowScreen.item(g, p.stack, cx + inX, cy + inY, size);
      }
      g.nextStratum(); // stars, levels and shades belong above the heads
      for (int i = first; i < last; i++) {
         Pet p = pets.get(i);
         int cx = x + i % cols * cell;
         int cy = y + i / cols * cell - scroll;
         if (edit && c.hidden.contains(p.key)) {
            Draw.roundFill(g, cx, cy, box, box, radius, Theme.fade(Theme.sunken(), 0.72F));
            PixelIcons.BAN.centered(g, cx, cy, box, box, Ui.BAD);
         }
         if (c.favorites.contains(p.key)) {
            PixelIcons.STAR.draw(g, cx + 2, cy + 2, Ui.GOLD);
         }
         if (c.levels) {
            String l = String.valueOf(p.level);
            if (under) {
               Fonts.text(g, font, l, cx + (box - Fonts.width(font, l)) / 2, cy + box - 11, p.level >= 100 ? Ui.GOLD : DIM, false);
            } else {
               g.pose().pushMatrix();
               g.pose().translate(cx + box - 1 - Fonts.width(font, l) * 0.6F, cy + box - 6);
               g.pose().scale(0.6F, 0.6F);
               Fonts.text(g, font, l, 0, 0, TEXT, true);
               g.pose().popMatrix();
            }
         }
      }
      g.disableScissor();
      Ui.scrollbar(g, x + w + 1, y, h, h + maxScroll, scroll);
      return over;
   }

   /** The buttons at the bottom; returns their height. With {@code draw} off they are only measured. */
   private static int footer(GuiGraphicsExtractor g, Font font, int x, int y, int w, int mx, int my, boolean draw) {
      if (edit) {
         if (draw) {
            Fonts.text(g, font, FluffyScreen.fit(font, "Click: favorite.  Right-click: hide", w), x + 1, y + 5, DIM, false);
         }
         return BUTTON;
      }
      int cx = x;
      int cy = y;
      for (Tool t : TOOLS) {
         int cw = Math.min(w, Fonts.width(font, t.label()) + 14);
         if (cx + cw > x + w && cx > x) {
            cx = x;
            cy += BUTTON + 4;
         }
         if (draw) {
            Spot b = spot(cx, cy, cw, BUTTON, (s, button) -> PetPages.slot(s, t.slot(), button));
            Ui.button(g, font, cx, cy, cw, BUTTON, t.label(), null, b.has(mx, my), false);
            if (b.has(mx, my)) {
               g.setTooltipForNextFrame(font, t.item(), tipX, tipY);
            }
         }
         cx += cw + 4;
      }
      return cy - y + BUTTON;
   }

   /** The pet that is out, or the one under the mouse. Returns the y below it. */
   private static int active(GuiGraphicsExtractor g, Font font, Pet over, int x, int y, int w) {
      Pet p = over != null ? over : PetStore.active();
      int h = 74;
      Draw.roundFill(g, x, y, w, h, Theme.radius(), Theme.card());
      if (p == null) {
         String none = "No pet out";
         Fonts.text(g, font, none, x + (w - Fonts.width(font, none)) / 2, y + h / 2 - 4, DIM, false);
         return y + h + 10;
      }
      WindowScreen.item(g, p.stack, x + w / 2 - 16, y + 6, 32);
      String name = FluffyScreen.fit(font, p.name, w - 12);
      Fonts.text(g, font, name, x + (w - Fonts.width(font, name)) / 2, y + 44, TEXT, false);
      String line = "Level " + p.level + (p.active ? ", out now" : "");
      Fonts.text(g, font, line, x + (w - Fonts.width(font, line)) / 2, y + 57, DIM, false);
      return y + h + 10;
   }

   private static void share(GuiGraphicsExtractor g, Font font, int x, int y, int w, int bottom, int mx, int my) {
      Fonts.title(g, font, "Exp Share", x, y + 1, Ui.H2, TEXT);
      int slot = share;
      for (int i = 0; i < 3; i++) {
         int cy = y + 16 + i * 29;
         if (cy + 26 > bottom) {
            return;
         }
         Pet p = PetStore.SHARE[i];
         boolean over = mx >= x && mx < x + w && my >= cy && my < cy + 26;
         if (slot >= 0) {
            spot(x, cy, w, 26, (s, button) -> PetPages.slot(s, slot, 0));
         }
         Draw.roundFill(g, x, cy, w, 26, Math.min(Theme.radius(), 6), over ? Theme.cardHover() : Theme.card());
         boolean on = p != null && PetPages.shareOn(i);
         String name = p != null ? p.name : PetStore.shareSeen ? "Empty" : "Not read yet";
         Fonts.text(g, font, FluffyScreen.fit(font, name, w - 34), x + 28, cy + 4, p == null ? DIM : TEXT, false);
         String state = p == null ? PetStore.shareSeen ? "Click to add a pet" : "Click to open" : on ? "Active" : "Not active";
         double rate = on ? PetPages.shareRate(p) : 0.0;
         if (rate > 0.0) {
            state += String.format(Locale.ROOT, ", %.1f%%", rate);
         }
         if (p != null) {
            g.item(p.stack, x + 6, cy + 5);
         } else {
            PixelIcons.PLUS.centered(g, x + 5, cy, 18, 26, FluffyScreen.TEXT_MUTED);
         }
         Fonts.text(g, font, FluffyScreen.fit(font, state, w - 34), x + 28, cy + 14, p == null ? FluffyScreen.TEXT_MUTED : on ? Ui.OK : Ui.BAD, false);
         if (over && p != null) {
            g.setTooltipForNextFrame(font, p.stack, tipX, tipY);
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
      SEARCH.focus(false);
      int button = Keys.button(e);
      if (button > 2) {
         return true;
      }
      for (Spot spot : SPOTS) {
         if (spot.has(e.x() / scale, e.y() / scale)) {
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
         SEARCH.focus(true);
         return true;
      }
      if (!SEARCH.focused()) {
         return false;
      }
      if (e.key() == GLFW.GLFW_KEY_ESCAPE) {
         SEARCH.focus(false);
      } else if (SEARCH.erase(e)) {
         scroll = 0;
      } else if (e.key() == GLFW.GLFW_KEY_ENTER || e.key() == GLFW.GLFW_KEY_KP_ENTER) {
         List<Pet> found = PetStore.view(SEARCH.value, edit);
         SEARCH.focus(false);
         if (!edit && !SEARCH.value.isBlank() && !found.isEmpty()) {
            PetPages.click(s, found.getFirst(), 0);
         }
      }
      return true;
   }

   private static boolean type(net.minecraft.client.gui.screens.Screen s, CharacterEvent e) {
      if (!SEARCH.focused() || !PetsMenu.INSTANCE.takesOver(s)) {
         return false;
      }
      if (SEARCH.type(e)) {
         scroll = 0;
      }
      return true;
   }
}
