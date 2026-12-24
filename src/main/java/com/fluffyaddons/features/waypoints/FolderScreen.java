package com.fluffyaddons.features.waypoints;

import com.fluffyaddons.core.ui.PixelIcons;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

/** Makes a folder, or changes the name and color of one. */
final class FolderScreen extends Menu {
   private final String zone;
   private final Folder folder;
   private final List<Route> put;
   private String name;
   private int color;
   private EditBox box;

   FolderScreen(Screen parent, String zone, Folder folder, List<Route> put) {
      super(folder == null ? "New folder" : "Folder", parent, 236, folder == null && put.isEmpty() ? 118 : 132);
      this.zone = zone;
      this.folder = folder;
      this.put = put;
      this.name = folder == null ? free(this.library, zone) : folder.name;
      this.color = folder == null ? Folder.COLOR : folder.color;
   }

   static String free(Library library, String zone) {
      int i = 1;
      while (library.folderByName(zone, "Folder " + i) != null) {
         i++;
      }
      return "Folder " + i;
   }

   private String detail() {
      return this.folder != null ? Texts.count(this.library.inside(this.folder).size(), "route") + " in it"
         : this.put.isEmpty() ? "" : Texts.count(this.put.size(), "route") + (this.put.size() == 1 ? " goes into it" : " go into it");
   }

   @Override
   protected void init() {
      super.init();
      this.box = this.box("Folder name", this.name, 64, s -> this.name = s);
      this.setInitialFocus(this.box);
   }

   private boolean fine() {
      return !Texts.clean(this.name).isBlank();
   }

   private void done() {
      if (!this.fine()) {
         return;
      }
      String clean = Texts.clean(this.name).strip();
      Folder f = this.folder;
      if (f == null) {
         f = new Folder(UUID.randomUUID().toString(), clean, this.zone, false, this.color);
      } else {
         f.name = clean;
         f.color = this.color;
         f.collapsed = false;
      }
      this.library.add(f, this.put);
      this.onClose();
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      int x = this.left();
      int w = this.right() - x;
      int y = this.top();
      if (this.folder != null) {
         this.icon(g, this.right() - 18, this.y + 9, 18, PixelIcons.TRASH, "Delete this folder", true, () -> this.confirm("Delete this folder?",
            "Its routes stay, just without a folder.", "Delete", () -> {
               this.library.remove(this.folder);
               this.onClose();
            }));
      }
      this.field(g, this.box, x, y, w - 28, 19);
      this.color(g, x + w - 22, y, 22, 19, false, () -> 0xFF000000 | this.color, c -> this.color = c & 0xFFFFFF);
      if (this.over(x + w - 22, y, 22, 19)) {
         this.tip("Its color");
      }
      if (!this.detail().isEmpty()) {
         this.fit(g, this.detail(), x, y + 28, w, DIM);
      }
      int half = (w - 6) / 2;
      int by = this.bottom() - 19;
      this.button(g, x, by, half, 19, "Cancel", null, false, this::onClose);
      this.button(g, x + w - half, by, half, this.folder == null ? "Make it" : "Save", null, true, this.fine(), this::done);
   }

   @Override
   boolean key(KeyEvent e, boolean typing) {
      if (enter(e)) {
         this.done();
         return true;
      }
      return false;
   }
}
