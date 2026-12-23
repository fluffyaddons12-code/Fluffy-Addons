package com.fluffyaddons.features.waypoints;

import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;

/** Makes a folder, or changes the name and colour of one. */
final class FolderScreen extends Menu {
   private final String zone;
   private final Folder folder;
   private final List<Route> put;
   private String name;
   private String color;
   private EditBox colorBox;
   private Knob save;

   FolderScreen(Screen parent, String zone, Folder folder, List<Route> put) {
      super(folder == null ? "Create Route Folder" : "Edit Route Folder", parent);
      this.zone = zone;
      this.folder = folder;
      this.put = put;
      this.name = folder == null ? free(this.library, zone) : folder.name;
      this.color = ColorScreen.code(folder == null ? Folder.COLOR : folder.color);
   }

   static String free(Library library, String zone) {
      int i = 1;
      while (library.folderByName(zone, "Folder " + i) != null) {
         i++;
      }
      return "Folder " + i;
   }

   private String detail() {
      return this.folder != null ? Texts.count(this.library.inside(this.folder).size(), "route")
         : this.put.isEmpty() ? "" : Texts.count(this.put.size(), "selected route") + " will be moved into it.";
   }

   private int shift() {
      return this.detail().isEmpty() ? 0 : 17;
   }

   @Override
   protected void init() {
      this.dialog(Math.min(360, this.width - GAP * 2), 163 + this.shift());
      int x = this.px + EDGE;
      int w = this.pw - EDGE * 2;
      int y = this.py + EDGE + 10 + this.shift() + GAP + 11;
      EditBox box = this.field(x, y, w, this.name, "", 64);
      box.setResponder(s -> {
         this.name = s;
         this.check();
      });
      this.setInitialFocus(box);
      y += BUTTON + GAP + 11;
      this.add(new Knob(x, y, BUTTON, "", () -> this.go(new ColorScreen(this, "Folder Band Color", this.shown(), c -> this.color = ColorScreen.code(c))))
         .chip(this::shown).hint("Folder color"));
      int reset = Math.min(64, w / 4);
      this.colorBox = this.field(x + BUTTON + 4, y, w - BUTTON - 8 - reset, this.color, "", 7);
      this.colorBox.setResponder(s -> {
         this.color = s;
         this.check();
      });
      this.add(new Knob(x + w - reset, y, reset, "Default", () -> this.colorBox.setValue(ColorScreen.code(Folder.COLOR))));
      y = this.py + this.ph - EDGE - BUTTON;
      this.add(new Knob(x, y, 60, "Cancel", this::onClose));
      int right = x + w;
      if (this.folder != null) {
         this.add(new Knob(right - 64, y, 64, "Delete", () -> this.go(new AskScreen(this, "Delete folder?",
            "Delete folder " + this.folder.name + "? Routes inside it will stay saved.", "Delete", () -> {
               this.library.remove(this.folder);
               this.onClose();
            }))).ink(RED));
         right -= 64 + GAP;
      }
      this.save = this.add(new Knob(right - 64, y, 64, "Save", this::save));
      this.check();
   }

   private int shown() {
      int c = ColorScreen.read(this.color);
      return c < 0 ? Folder.COLOR : c;
   }

   private void check() {
      this.save.active = !Texts.clean(this.name).isBlank() && ColorScreen.read(this.color) >= 0;
   }

   private void save() {
      String clean = Texts.clean(this.name).strip();
      Folder f = this.folder;
      if (f == null) {
         f = new Folder(UUID.randomUUID().toString(), clean, this.zone, false, ColorScreen.read(this.color));
      } else {
         f.name = clean;
         f.color = ColorScreen.read(this.color);
         f.collapsed = false;
      }
      this.library.add(f, this.put);
      this.onClose();
   }

   @Override
   void paint(GuiGraphicsExtractor g, int mx, int my) {
      int x = this.px + EDGE;
      int w = this.pw - EDGE * 2;
      g.fill(this.px + 1, this.py, this.px + this.pw - 1, this.py + 3, 0xFF000000 | this.shown());
      g.text(this.font, this.title, x, this.py + EDGE, TEXT, false);
      this.clip(g, this.detail(), x, this.py + EDGE + 14, w, DIM);
      int y = this.py + EDGE + 10 + this.shift();
      g.fill(x, y, x + w, y + 1, BORDER);
      g.text(this.font, "Folder name", x, y + GAP, DIM, false);
      g.text(this.font, "Band color", x, y + GAP + 11 + BUTTON + GAP, DIM, false);
      if (ColorScreen.read(this.color) < 0) {
         this.clip(g, "Enter a six-digit hex color, such as #4FB3C4.", x, y + GAP + 22 + BUTTON * 2 + GAP + 4, w, RED);
      }
   }
}
