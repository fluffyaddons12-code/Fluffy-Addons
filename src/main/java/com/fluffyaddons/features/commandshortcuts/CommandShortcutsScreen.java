package com.fluffyaddons.features.commandshortcuts;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.WindowScreen;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;

/** Your own shortcuts in folders, and the ready-made ones, each with what you type and what it runs. */
public class CommandShortcutsScreen extends WindowScreen {
   private static final int NAV = 108;
   private static final int ROW = 25;
   private static final int YOURS = 0;
   private static final String[] READY = {"Warps", "Menus", "Party", "Dungeons", "Kuudra"};
   private static final PixelIcons[] READY_ICONS = {PixelIcons.GLOBE, PixelIcons.LAYOUT, PixelIcons.DISCORD, PixelIcons.KEY, PixelIcons.STAR};
   /** 0: all of yours, above 0: a folder's id, below 0: ready-made ones. */
   private static int page = YOURS;

   private final Scroll scroll = new Scroll();
   private final Scroll pages = new Scroll();
   private String search = "";
   private EditBox folder;

   public CommandShortcutsScreen(Screen parent) {
      super("Commands", parent, 520, 310);
   }

   private static CommandShortcuts.Config c() {
      return CommandShortcuts.c();
   }

   @Override
   protected void init() {
      super.init();
      if (page > 0 && c().folder(page) == null || page == YOURS && c().custom.isEmpty() && c().folders.isEmpty()) {
         page = page > 0 ? YOURS : -1;
      }
      this.searchBox("Search", this.search, s -> {
         this.search = s;
         this.scroll.top();
      });
      CommandShortcuts.Folder f = c().folder(page);
      this.folder = this.box("Name of the folder", f == null ? "" : f.name, 32, s -> {
         CommandShortcuts.Folder now = c().folder(page);
         if (now != null) {
            now.name = s;
         }
      });
   }

   private void show(int to) {
      page = to;
      this.scroll.top();
      this.setFocused(null);
      CommandShortcuts.Folder f = c().folder(to);
      this.folder.setValue(f == null ? "" : f.name);
      this.folder.setFocused(false);
   }

   // ----- the lists -----

   static String folderName(CommandShortcuts.Folder f) {
      return f.name == null || f.name.isBlank() ? "Unnamed folder" : f.name;
   }

   static String shortcutName(CommandShortcuts.Shortcut s) {
      if (s.name != null && !s.name.isBlank()) {
         return s.name;
      }
      return s.command == null || s.command.isBlank() ? "Nothing yet" : slash(s.command);
   }

   static String keyName(int key) {
      return key < 0 ? "Set key" : InputConstants.Type.KEYSYM.getOrCreate(key).getDisplayName().getString();
   }

   private static String slash(String s) {
      s = s.strip();
      return s.startsWith("/") ? s : "/" + s;
   }

   private static int group(String command) {
      return command.startsWith("warp ") ? 0 : command.startsWith("party ") || command.equals("reparty") ? 2 : command.startsWith("joininstance kuudra") ? 4
         : command.startsWith("joininstance ") ? 3 : 1;
   }

   /** What a ready-made one does, in words. */
   private static String words(String command) {
      if (command.startsWith("joininstance ")) {
         String[] p = command.substring(13).split("_");
         String last = Character.toUpperCase(p[p.length - 1].charAt(0)) + p[p.length - 1].substring(1);
         return p[0].equals("kuudra") ? "Join Kuudra, " + last : (p[0].equals("master") ? "Join Master Floor " : "Join Floor ") + (List.of("one", "two", "three", "four", "five", "six", "seven").indexOf(p[p.length - 1]) + 1);
      }
      return "/" + command;
   }

   private static boolean has(String text, String q) {
      return text != null && text.toLowerCase(Locale.ROOT).contains(q);
   }

   private List<CommandShortcuts.Shortcut> own() {
      String q = this.search.strip().toLowerCase(Locale.ROOT);
      List<CommandShortcuts.Shortcut> out = new ArrayList<>();
      for (CommandShortcuts.Shortcut s : c().custom) {
         if (q.isEmpty() ? page == YOURS || page == s.folder : has(s.name, q) || has("/" + s.alias, q) || has(slash(s.command), q)) {
            out.add(s);
         }
      }
      return out;
   }

   private List<Map.Entry<String, String>> ready() {
      String q = this.search.strip().toLowerCase(Locale.ROOT);
      List<Map.Entry<String, String>> out = new ArrayList<>();
      for (Map.Entry<String, String> e : CommandShortcuts.PRESETS.entrySet()) {
         if (q.isEmpty() ? page == -1 - group(e.getValue()) : has("/" + e.getKey(), q) || has("/" + e.getValue(), q) || has(words(e.getValue()), q)) {
            out.add(e);
         }
      }
      return out;
   }

   private void add() {
      CommandShortcuts.Shortcut s = new CommandShortcuts.Shortcut();
      s.folder = Math.max(0, page);
      this.minecraft.gui.setScreen(new ShortcutScreen(this, s, true));
   }

   private void newFolder() {
      CommandShortcuts.Folder f = new CommandShortcuts.Folder();
      f.id = c().nextFolderId++;
      f.name = "Folder " + (c().folders.size() + 1);
      c().folders.add(f);
      this.show(f.id);
      this.setFocused(this.folder);
      this.folder.setFocused(true);
      this.folder.moveCursorToStart(false);
      this.folder.moveCursorToEnd(true);
   }

   // ----- drawing -----

   @Override
   protected void drawHead(GuiGraphicsExtractor g) {
      super.drawHead(g);
      int bw = this.w < 420 ? 19 : this.buttonW("New shortcut", PixelIcons.PLUS);
      int bx = this.headRight - bw;
      if (bw == 19) {
         this.button(g, bx, this.y + 9, 19, 19, "", PixelIcons.PLUS, true, this::add);
         if (this.over(bx, this.y + 9, 19, 19)) {
            this.tip("New shortcut");
         }
      } else {
         this.button(g, bx, this.y + 9, bw, 19, "New shortcut", PixelIcons.PLUS, true, this::add);
      }
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      int nav = this.w < 420 ? 90 : NAV;
      int x = this.left() - 4;
      this.side(g, x, this.top(), nav);
      x += nav + 10;
      int w = this.right() - x;
      int y = this.top();
      boolean searching = !this.search.isBlank();
      CommandShortcuts.Folder f = searching ? null : c().folder(page);
      if (f != null) {
         this.field(g, this.folder, x, y, Math.min(w - 26, 180), 19);
         this.icon(g, x + w - 19, y, 19, PixelIcons.TRASH, "Delete the folder", true, () -> this.confirm("Delete " + folderName(f) + "?", "Its shortcuts stay, in \"All yours\".", "Delete", () -> {
            c().custom.stream().filter(s -> s.folder == f.id).forEach(s -> s.folder = 0);
            c().folders.remove(f);
            this.show(YOURS);
         }));
         y += 25;
      }
      boolean mine = page >= 0;
      List<CommandShortcuts.Shortcut> own = searching || mine ? this.own() : List.of();
      List<Map.Entry<String, String>> ready = searching || !mine ? this.ready() : List.of();
      int run = x + 9 + Math.min(80, w / 5);
      if (!own.isEmpty() || !ready.isEmpty()) {
         this.text(g, "You type", x + 9, y + 3, FluffyScreen.TEXT_DIM);
         this.text(g, "It runs", run, y + 3, FluffyScreen.TEXT_DIM);
         if (!own.isEmpty()) {
            this.text(g, "Key", x + w - 134, y + 3, FluffyScreen.TEXT_DIM);
         } else if (!searching) {
            boolean all = ready.stream().noneMatch(e -> c().disabledPresets.contains(e.getKey()));
            String s = all ? "Turn all off" : "Turn all on";
            int sw = Fonts.width(this.font, s);
            boolean over = this.over(x + w - sw - 6, y, sw + 6, 14);
            this.text(g, s, x + w - sw, y + 3, over ? FluffyScreen.TEXT : FluffyScreen.ACCENT);
            this.hit(x + w - sw - 6, y, sw + 6, 14, () -> {
               ready.forEach(e -> c().disabledPresets.remove(e.getKey()));
               if (all) {
                  ready.forEach(e -> c().disabledPresets.add(e.getKey()));
               }
            });
         }
         y += 15;
      } else {
         this.centerText(g, searching ? "Nothing found" : "No shortcuts here yet", x, y + 40, w, FluffyScreen.TEXT_DIM);
         if (!searching) {
            this.centerText(g, "Make one with \"New shortcut\", like /d for /warp dungeon_hub", x, y + 53, w, FluffyScreen.TEXT_MUTED);
         }
         return;
      }
      int h = this.bottom() - y;
      int top = this.beginScroll(g, this.scroll, x, y, w, h);
      int ry = top;
      for (CommandShortcuts.Shortcut s : own) {
         if (ry + ROW > y && ry < y + h) {
            this.own(g, s, x, ry, w, run);
         }
         ry += ROW;
      }
      for (Map.Entry<String, String> e : ready) {
         if (ry + ROW > y && ry < y + h) {
            this.preset(g, e.getKey(), e.getValue(), x, ry, w, run);
         }
         ry += ROW;
      }
      this.endScroll(g, this.scroll, ry - top - 3);
   }

   private void own(GuiGraphicsExtractor g, CommandShortcuts.Shortcut s, int x, int y, int w, int run) {
      int h = ROW - 3;
      Draw.roundFill(g, x, y, w, h, Math.min(Theme.radius(), 6), this.over(x, y, w, h) ? Theme.raised() : Theme.card());
      Runnable edit = () -> this.minecraft.gui.setScreen(new ShortcutScreen(this, s, false));
      this.hit(x, y, w, h, edit);
      int right = x + w - 4;
      this.icon(g, right -= 17, y + 2, 17, PixelIcons.TRASH, "Delete", false, () -> this.confirm("Delete " + (s.alias.isBlank() ? shortcutName(s) : "/" + s.alias) + "?", "This can't be undone.", "Delete", () -> c().custom.remove(s)));
      this.icon(g, right -= 18, y + 2, 17, PixelIcons.EDIT, "Change it", false, edit);
      right -= Theme.SWITCH_W + 6;
      Theme.toggle(g, right, y + 6, this.anim(s, s.enabled, 16.0F));
      this.hit(right - 2, y, Theme.SWITCH_W + 4, h, () -> s.enabled = !s.enabled);
      right -= 62;
      Draw.roundFill(g, right, y + 3, 54, h - 6, Math.min(Theme.radius(), 5), Theme.sunken());
      this.centerText(g, keyName(s.key), right + 2, y + 7, 50, s.key < 0 ? FluffyScreen.TEXT_DIM : FluffyScreen.TEXT);
      int c = s.enabled ? FluffyScreen.TEXT : FluffyScreen.TEXT_DIM;
      this.fit(g, s.alias.isBlank() ? "Only a key" : "/" + s.alias, x + 9, y + 7, run - x - 14, s.alias.isBlank() ? FluffyScreen.TEXT_DIM : s.enabled ? FluffyScreen.ACCENT : FluffyScreen.TEXT_DIM);
      this.fit(g, shortcutName(s), run, y + 7, right - run - 6, c);
   }

   private void preset(GuiGraphicsExtractor g, String alias, String command, int x, int y, int w, int run) {
      int h = ROW - 3;
      boolean on = !c().disabledPresets.contains(alias);
      Draw.roundFill(g, x, y, w, h, Math.min(Theme.radius(), 6), this.over(x, y, w, h) ? Theme.raised() : Theme.card());
      this.text(g, "/" + alias, x + 9, y + 7, on ? FluffyScreen.ACCENT : FluffyScreen.TEXT_DIM);
      this.fit(g, words(command), run, y + 7, x + w - 40 - run, on ? FluffyScreen.TEXT : FluffyScreen.TEXT_DIM);
      Theme.toggle(g, x + w - 8 - Theme.SWITCH_W, y + 6, this.anim("preset" + alias, on, 16.0F));
      this.hit(x, y, w, h, () -> {
         c().disabledPresets.remove(alias);
         if (on) {
            c().disabledPresets.add(alias);
         }
      });
   }

   private void side(GuiGraphicsExtractor g, int x, int y, int w) {
      int foot = this.bottom() - 19;
      this.button(g, x + 4, foot, w - 4, 19, "Reset", PixelIcons.UNDO, false, () -> this.confirm("Reset the commands?", "Deletes your own shortcuts and folders, and turns every ready-made one on.", "Reset", () -> {
         JsonConfig.assign(c(), new CommandShortcuts.Config());
         this.show(-1);
      }));
      int h = foot - 6 - y;
      int top = this.beginScroll(g, this.pages, x, y, w, h);
      int ny = top;
      this.page(g, x, ny, w, YOURS, "All yours", PixelIcons.ALL, c().custom.size());
      ny += 20;
      for (CommandShortcuts.Folder f : c().folders) {
         this.page(g, x, ny, w, f.id, folderName(f), PixelIcons.FOLDER, (int)c().custom.stream().filter(s -> s.folder == f.id).count());
         ny += 20;
      }
      this.button(g, x + 4, ny + 2, w - 4, 18, "New folder", PixelIcons.PLUS, false, this::newFolder);
      ny += 28;
      this.text(g, "Ready-made", x + 9, ny + 2, FluffyScreen.TEXT_DIM);
      ny += 14;
      for (int i = 0; i < READY.length; i++) {
         int n = i;
         this.page(g, x, ny, w, -1 - i, READY[i], READY_ICONS[i], (int)CommandShortcuts.PRESETS.values().stream().filter(v -> group(v) == n).count());
         ny += 20;
      }
      this.endScroll(g, this.pages, ny - top);
   }

   private void page(GuiGraphicsExtractor g, int x, int y, int w, int id, String name, PixelIcons icon, int count) {
      boolean on = page == id && this.search.isBlank();
      float over = this.anim("page" + id, this.over(x, y, w, 18), 18.0F);
      if (on || over > 0.01F) {
         Draw.roundFill(g, x, y, w, 18, Math.min(Theme.radius(), 6), on ? Theme.raised() : Theme.fade(Theme.raised(), over * 0.6F));
      }
      int color = on ? FluffyScreen.TEXT : FluffyScreen.TEXT_DIM;
      icon.centered(g, x + 5, y, 14, 18, on ? FluffyScreen.ACCENT : color);
      String n = String.valueOf(count);
      this.fit(g, name, x + 23, y + 5, w - 34 - Fonts.width(this.font, n), color);
      this.rightText(g, n, x + w - 6, y + 5, FluffyScreen.TEXT_DIM);
      this.hit(x, y, w, 18, () -> {
         if (!this.search.isEmpty()) {
            this.search = "";
            this.init(this.width, this.height);
         }
         this.show(id);
      });
   }

   @Override
   protected void save() {
      c().save();
   }
}
