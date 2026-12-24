package com.fluffyaddons.features.commandshortcuts;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.WindowScreen;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

/** One shortcut of your own: what you type, what it runs, its key and its folder. */
final class ShortcutScreen extends WindowScreen {
   private final CommandShortcuts.Shortcut shortcut;
   private final boolean fresh;
   private String alias;
   private String command;
   private String name;
   private int key;
   private int folder;
   private boolean listening;
   private EditBox aliasBox;
   private EditBox commandBox;
   private EditBox nameBox;

   ShortcutScreen(Screen parent, CommandShortcuts.Shortcut s, boolean fresh) {
      super(fresh ? "New shortcut" : "Shortcut", parent, 280, 196);
      this.shortcut = s;
      this.fresh = fresh;
      this.alias = s.alias == null ? "" : s.alias;
      this.command = s.command == null ? "" : s.command;
      this.name = s.name;
      this.key = s.key;
      this.folder = s.folder;
   }

   @Override
   protected void init() {
      super.init();
      this.aliasBox = this.box("d", this.alias, 24, s -> {
         String clean = s.replace("/", "").replace(" ", "");
         this.alias = clean;
         if (!clean.equals(s)) {
            this.aliasBox.setValue(clean);
         }
      });
      this.commandBox = this.box("/warp dungeon_hub", this.command, 120, s -> this.command = s);
      this.nameBox = this.box("Not needed", this.name, 32, s -> this.name = s);
      this.setInitialFocus(this.aliasBox);
   }

   private void done() {
      this.shortcut.alias = this.alias;
      this.shortcut.command = this.command.strip();
      this.shortcut.name = this.name.strip();
      this.shortcut.key = this.key;
      this.shortcut.folder = this.folder;
      if (this.fresh) {
         CommandShortcuts.c().custom.add(this.shortcut);
      }
      CommandShortcuts.c().save();
      this.onClose();
   }

   private boolean ready() {
      return !this.command.isBlank() && (!this.alias.isBlank() || this.key >= 0);
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      int x = this.left();
      int w = this.right() - x;
      int y = this.top();
      int in = x + 62;
      int iw = w - 62;
      this.row(g, "You type", x, y);
      this.field(g, this.aliasBox, in, y, iw, 19);
      y += 24;
      this.row(g, "It runs", x, y);
      this.field(g, this.commandBox, in, y, iw, 19);
      y += 24;
      this.row(g, "Its name", x, y);
      this.field(g, this.nameBox, in, y, iw, 19);
      y += 24;
      this.row(g, "Key", x, y);
      Draw.roundFill(g, in, y, iw, 19, Math.min(Theme.radius(), 6), Theme.sunken());
      if (this.listening) {
         Draw.roundOutline(g, in, y, iw, 19, Math.min(Theme.radius(), 6), Theme.accent());
      }
      this.fit(g, this.listening ? "Press a key, Esc for none" : this.key < 0 ? "None, click to set one" : CommandShortcutsScreen.keyName(this.key), in + 7, y + 6, iw - 14,
         this.listening || this.key < 0 ? FluffyScreen.TEXT_DIM : FluffyScreen.TEXT);
      this.hit(in, y, iw, 19, () -> {
         this.setFocused(null);
         this.listening = true;
      });
      y += 23;
      var folders = CommandShortcuts.c().folders;
      if (!folders.isEmpty()) {
         String[] names = new String[folders.size() + 1];
         names[0] = "None";
         int at = 0;
         for (int i = 0; i < folders.size(); i++) {
            names[i + 1] = CommandShortcutsScreen.folderName(folders.get(i));
            if (folders.get(i).id == this.folder) {
               at = i + 1;
            }
         }
         this.choice(g, x, y, w, "Folder", names, at, i -> this.folder = i == 0 ? 0 : folders.get(i - 1).id);
      } else {
         this.fit(g, "What you type after it is passed on", x, y + 5, w, FluffyScreen.TEXT_MUTED);
      }
      int by = this.bottom() - 19;
      int half = (w - 6) / 2;
      this.button(g, x, by, half, 19, "Cancel", null, false, this::onClose);
      if (this.ready()) {
         this.button(g, x + w - half, by, half, 19, this.fresh ? "Add" : "Save", null, true, this::done);
      } else {
         Theme.button(g, x + w - half, by, half, 19, 0.0F, false);
         this.centerText(g, this.fresh ? "Add" : "Save", x + w - half, by + 6, half, FluffyScreen.TEXT_MUTED);
      }
   }

   private void row(GuiGraphicsExtractor g, String s, int x, int y) {
      this.text(g, s, x, y + 6, FluffyScreen.TEXT);
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      if (this.listening) {
         this.key = e.isEscape() ? -1 : e.key();
         this.listening = false;
         return true;
      }
      if (!this.popupOpen() && (e.key() == GLFW.GLFW_KEY_ENTER || e.key() == GLFW.GLFW_KEY_KP_ENTER)) {
         if (this.ready()) {
            this.done();
         }
         return true;
      }
      return super.keyPressed(e);
   }
}
