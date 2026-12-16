package com.fluffyaddons.features.itemrename;

import com.fluffyaddons.core.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Pick an item from your inventory or armour, then set its name, dye, model and skin. */
public final class ItemRenameScreen extends Screen {
   private static final int CELL = 18;
   private final List<ItemStack> items = new ArrayList<>();
   private int selected = -1;
   private EditBox name, dye, model, skin;
   private int gx, gy, fx, sx;
   private static final int SKIN_W = 170, ROW = 22, LIST_H = 6 * ROW;
   private EditBox search;
   // Colour code popout (draggable by its title bar).
   private static final String CODES = "0123456789abcdefklmnor";
   private static final String[] FORMAT_NAMES = {"Obfuscated", "Bold", "Strike", "Underline", "Italic", "Reset"};
   private static final int[] COLORS = {0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};
   private static final String[] COLOR_NAMES = {"Black", "Dark Blue", "Dark Green", "Dark Aqua", "Dark Red", "Dark Purple", "Gold", "Gray", "Dark Gray", "Blue", "Green", "Aqua", "Red", "Light Purple", "Yellow", "White"};
   private boolean pop, dragging;
   private int popX = -1, popY, dragDX, dragDY;
   private static final int POP_W = 8 * 18 + 8, POP_H = 14 + 3 * 18 + 6;

   private int codeX(int i) {
      return this.popX + 4 + (i % 8) * 18;
   }

   private int codeY(int i) {
      return this.popY + 14 + (i / 8) * 18;
   }
   private int scroll;
   private List<com.fluffyaddons.features.itemlist.ItemRepo.Entry> skins = new ArrayList<>();
   private int repoSize = -1;

   private boolean dyesTab;

   private void setTab(boolean dyes) {
      this.dyesTab = dyes;
      this.scroll = 0;
      filter();
   }

   private static final java.util.regex.Pattern HEX = java.util.regex.Pattern.compile("#[0-9A-Fa-f]{6}");

   /** "#AABBCC" or, for animated dyes, "#AABBCC-#DDEEFF". Empty if the entry has no colour. */
   static String dyeValue(com.fluffyaddons.features.itemlist.ItemRepo.Entry e) {
      List<String> hex = new ArrayList<>();
      for (String l : e.lore) {
         java.util.regex.Matcher m = HEX.matcher(l.replaceAll("§.", ""));
         while (m.find()) hex.add(m.group());
      }
      if (hex.isEmpty()) return "";
      return hex.size() == 1 ? hex.get(0) : hex.get(0) + "-" + hex.get(1);
   }

   /** Helmet skins (or dyes) from the item repo, matching the search. */
   private void filter() {
      var all = com.fluffyaddons.features.itemlist.ItemRepo.all();
      this.repoSize = all.size();
      String q = this.search == null ? "" : this.search.getValue().trim().toLowerCase(java.util.Locale.ROOT);
      List<com.fluffyaddons.features.itemlist.ItemRepo.Entry> out = new ArrayList<>();
      for (var e : all) {
         if (this.dyesTab) {
            if (!e.id.startsWith("DYE_") || dyeValue(e).isEmpty()) continue;
         } else {
            if (e.texture == null || !(e.id.contains("SKIN") || e.plainName.contains("skin"))) continue;
            if (e.id.startsWith("PET_SKIN") || e.id.contains("MINION") || e.plainName.contains("minion")) continue;
            boolean pet = false;
            for (String l : e.lore) if (l.contains("Pet skins") || l.contains(" pets.") || l.contains("Minion Skin")) pet = true;
            if (pet) continue;
         }
         if (!q.isEmpty() && !e.plainName.contains(q)) continue;
         out.add(e);
      }
      out.sort(java.util.Comparator.comparing(e -> e.plainName));
      this.skins = out;
   }

   private int listY() {
      return this.gy + 18;
   }

   private static String desc(com.fluffyaddons.features.itemlist.ItemRepo.Entry e) {
      if (e.id.startsWith("DYE_")) {
         String v = dyeValue(e);
         return (v.contains("-") ? "§dAnimated §7" : "§7") + v;
      }
      for (int i = 0; i < e.lore.size(); i++) {
         String p = e.lore.get(i).replaceAll("§.", "").trim();
         if (p.contains("applied to")) {
            String rest = p.substring(p.indexOf("applied to") + 10).trim();
            if (rest.isEmpty() && i + 1 < e.lore.size()) rest = e.lore.get(i + 1).replaceAll("§.", "").trim();
            return "§7For " + rest.replaceAll("[.!]$", "");
         }
      }
      for (String l : e.lore) {
         String p = l.replaceAll("§.", "").trim();
         if (!p.isEmpty() && !p.startsWith("This skin can") && !p.contains("Consumed on use") && !p.contains("RARITY") && !p.contains("COSMETIC")) return "§7" + p;
      }
      return "";
   }
   private String status = "";

   public ItemRenameScreen() {
      super(Component.literal("Item Rename & Dyes"));
   }

   @Override
   protected void init() {
      this.items.clear();
      var p = Minecraft.getInstance().player;
      if (p != null) {
         var inv = p.getInventory();
         // Armour + offhand first, then hotbar, then the rest.
         for (int i = 36; i < inv.getContainerSize(); i++) this.items.add(inv.getItem(i));
         for (int i = 0; i < 36; i++) this.items.add(inv.getItem(i));
      }
      int panelW = 9 * CELL + 200 + 30;
      this.gx = (this.width - panelW - SKIN_W - 6) / 2 + 10;
      this.gy = this.height / 2 - 70;
      this.sx = this.gx - 10 + panelW + 6;
      this.search = new EditBox(this.font, this.sx + 6, this.gy + 1, SKIN_W - 12, 14, Component.literal("Search skins"));
      this.search.setHint(Component.literal("§8Search skins..."));
      this.search.setResponder(t -> {
         this.scroll = 0;
         filter();
      });
      this.addRenderableWidget(this.search);
      this.addRenderableWidget(Button.builder(Component.literal("Skins"), b -> setTab(false)).bounds(this.sx + 6, this.gy - 14, (SKIN_W - 16) / 2, 14).build());
      this.addRenderableWidget(Button.builder(Component.literal("Dyes"), b -> setTab(true)).bounds(this.sx + 10 + (SKIN_W - 16) / 2, this.gy - 14, (SKIN_W - 16) / 2, 14).build());
      if (com.fluffyaddons.features.itemlist.ItemRepo.all().isEmpty()) {
         Thread t = new Thread(() -> com.fluffyaddons.features.itemlist.ItemRepo.load(false), "fluffy-skins");
         t.setDaemon(true);
         t.start();
      }
      filter();
      this.gy = this.height / 2 - 70;
      this.fx = this.gx + 9 * CELL + 20;
      int y = this.gy + 12;
      this.name = box(y, "Name (& colours)", 128);
      this.name.setWidth(172);
      this.addRenderableWidget(Button.builder(Component.literal("§c&"), b -> {
         this.pop = !this.pop;
         if (this.popX < 0) {
            this.popX = this.fx + 196;
            this.popY = this.gy;
         }
      }).bounds(this.fx + 176, y, 16, 16).build());
      this.dye = box(y + 36, "#ff66cc", 15);
      this.model = box(y + 72, "minecraft_stick", 64);
      this.skin = box(y + 108, "player name or texture", 32767);
      this.addRenderableWidget(Button.builder(Component.literal("Save"), b -> save()).bounds(this.fx, y + 136, 60, 20).build());
      this.addRenderableWidget(Button.builder(Component.literal("Reset"), b -> reset()).bounds(this.fx + 66, y + 136, 60, 20).build());
      this.addRenderableWidget(Button.builder(Component.literal("Done"), b -> this.onClose()).bounds(this.fx + 132, y + 136, 60, 20).build());
      if (this.selected >= 0) load();
   }

   /** Armour + offhand on the first row, then the hotbar, then the inventory. */
   private int cx(int i) {
      return this.gx + (i < 5 ? i : (i - 5) % 9) * CELL;
   }

   private int cy(int i) {
      return this.gy + 12 + (i < 5 ? 0 : 6 + (1 + (i - 5) / 9) * CELL);
   }

   private EditBox box(int y, String hint, int max) {
      EditBox b = new EditBox(this.font, this.fx, y, 192, 16, Component.literal(hint));
      b.setMaxLength(max);
      b.setHint(Component.literal("§8" + hint));
      this.addRenderableWidget(b);
      return b;
   }

   private ItemStack sel() {
      return this.selected >= 0 && this.selected < this.items.size() ? this.items.get(this.selected) : ItemStack.EMPTY;
   }

   private void load() {
      ItemRename.Look l = ItemRename.look(sel());
      this.name.setValue(l == null ? "" : l.name);
      this.dye.setValue(l == null ? "" : l.dye);
      this.model.setValue(l == null ? "" : l.model);
      this.skin.setValue(l == null ? "" : l.skin);
   }

   private void save() {
      ItemStack st = sel();
      if (st.isEmpty()) {
         this.status = "§cPick an item first";
         return;
      }
      if (ItemRename.key(st) == null) {
         this.status = "§cOnly SkyBlock items can be changed";
         return;
      }
      if (!this.dye.getValue().isBlank() && ItemRename.dyeNow(this.dye.getValue()) < 0) {
         this.status = "§cDye must be a hex colour like #ff66cc (or #aa0000-#0000aa)";
         return;
      }
      if (!this.model.getValue().isBlank() && ItemRename.modelId(this.model.getValue()) == null) {
         this.status = "§cUnknown model id";
         return;
      }
      ItemRename.Look l = new ItemRename.Look();
      l.name = this.name.getValue();
      l.dye = this.dye.getValue();
      l.model = this.model.getValue();
      l.skin = this.skin.getValue();
      ItemRename.restoreNow(ItemRename.key(st));
      ItemRename.put(st, l);
      ItemRename.apply(st);
      this.status = "§aSaved";
   }

   private void reset() {
      ItemStack st = sel();
      if (st.isEmpty()) return;
      String k = ItemRename.key(st);
      ItemRename.put(st, null);
      ItemRename.restoreNow(k);
      load();
      this.status = "§aReset";
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sxx, double sy) {
      if (mx >= this.sx && mx < this.sx + SKIN_W && my >= listY() && my < listY() + LIST_H) {
         int max = Math.max(0, this.skins.size() * ROW - LIST_H);
         this.scroll = Math.max(0, Math.min(max, this.scroll - (int) (sy * ROW)));
         return true;
      }
      return super.mouseScrolled(mx, my, sxx, sy);
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      if (this.dragging) {
         this.popX = Math.max(0, Math.min(this.width - POP_W, (int) e.x() - this.dragDX));
         this.popY = Math.max(0, Math.min(this.height - POP_H, (int) e.y() - this.dragDY));
         return true;
      }
      return super.mouseDragged(e, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      this.dragging = false;
      return super.mouseReleased(e);
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
      if (this.pop && e.x() >= this.popX && e.x() < this.popX + POP_W && e.y() >= this.popY && e.y() < this.popY + POP_H) {
         if (e.y() < this.popY + 12) {
            if (e.x() >= this.popX + POP_W - 12) {
               this.pop = false;
               return true;
            }
            this.dragging = true;
            this.dragDX = (int) e.x() - this.popX;
            this.dragDY = (int) e.y() - this.popY;
            return true;
         }
         for (int i = 0; i < CODES.length(); i++) {
            int x = codeX(i), y = codeY(i);
            if (e.x() >= x && e.x() < x + 16 && e.y() >= y && e.y() < y + 16) {
               this.name.insertText("&" + CODES.charAt(i));
               this.setFocused(this.name);
               return true;
            }
         }
         return true;
      }
      if (e.x() >= this.sx && e.x() < this.sx + SKIN_W && e.y() >= listY() && e.y() < listY() + LIST_H) {
         int idx = (int) ((e.y() - listY() + this.scroll) / ROW);
         if (idx >= 0 && idx < this.skins.size()) {
            var sk = this.skins.get(idx);
            if (this.dyesTab) this.dye.setValue(dyeValue(sk));
            else this.skin.setValue(sk.texture);
            this.status = "§aPicked " + sk.name + "§a, press Save";
            return true;
         }
      }
      for (int i = 0; i < this.items.size(); i++) {
         int x = cx(i), y = cy(i);
         if (e.x() >= x && e.x() < x + CELL && e.y() >= y && e.y() < y + CELL) {
            this.selected = i;
            this.status = "";
            load();
            return true;
         }
      }
      return super.mouseClicked(e, doubled);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
      Theme.panel(g, this.gx - 10, this.gy - 10, 9 * CELL + 200 + 30, 196);
      g.text(this.font, "§dItem Rename & Dyes §7- pick an item", this.gx, this.gy - 2, 0xFFFFFFFF, true);
      for (int i = 0; i < this.items.size(); i++) {
         int x = cx(i), y = cy(i);
         g.fill(x, y, x + CELL - 1, y + CELL - 1, i == this.selected ? 0xAAFF77FF : 0x55000000);
         ItemStack st = this.items.get(i);
         if (!st.isEmpty()) {
            g.item(st, x + 1, y + 1);
            if (ItemRename.look(st) != null) g.fill(x + 13, y + 1, x + 16, y + 4, 0xFF55FF55);
         }
      }
      int y = this.gy + 2;
      g.text(this.font, "§7Name", this.fx, y, 0xFFFFFFFF, false);
      g.text(this.font, "§7Leather dye (hex, or #a-#b animated)", this.fx, y + 36, 0xFFFFFFFF, false);
      g.text(this.font, "§7Item model (e.g. minecraft_stick)", this.fx, y + 72, 0xFFFFFFFF, false);
      g.text(this.font, "§7Head skin (player name or texture)", this.fx, y + 108, 0xFFFFFFFF, false);
      int sy = cy(this.items.size() - 1) + CELL + 4;
      for (var line : this.font.split(Component.literal(this.status), 9 * CELL)) {
         g.text(this.font, line, this.gx, sy, 0xFFFFFFFF, false);
         sy += 10;
      }
      // Skin list on the right.
      if (this.repoSize != com.fluffyaddons.features.itemlist.ItemRepo.all().size()) filter();
      Theme.panel(g, this.sx, this.gy - 18, SKIN_W, 204);
      g.text(this.font, (this.dyesTab ? "§dDyes §8(" : "§dHelmet skins §8(") + this.skins.size() + ")", this.sx + 6, this.gy + 160, 0xFFFFFFFF, true);
      g.enableScissor(this.sx, listY(), this.sx + SKIN_W, listY() + LIST_H);
      com.fluffyaddons.features.itemlist.ItemRepo.Entry hovered = null;
      int first = this.scroll / ROW;
      for (int i = first; i < this.skins.size() && i <= first + LIST_H / ROW + 1; i++) {
         var sk = this.skins.get(i);
         int ry = listY() + i * ROW - this.scroll;
         boolean hov = mx >= this.sx && mx < this.sx + SKIN_W && my >= Math.max(ry, listY()) && my < Math.min(ry + ROW, listY() + LIST_H);
         if (hov) {
            g.fill(this.sx + 2, ry, this.sx + SKIN_W - 2, ry + ROW, 0x33FFFFFF);
            hovered = sk;
         }
         g.item(sk.stack(), this.sx + 4, ry + 3);
         if (this.dyesTab) {
            int c = ItemRename.dyeNow(dyeValue(sk));
            if (c >= 0) g.fill(this.sx + SKIN_W - 12, ry + 6, this.sx + SKIN_W - 4, ry + 14, 0xFF000000 | c);
         }
         g.text(this.font, this.font.plainSubstrByWidth(sk.name, SKIN_W - 28), this.sx + 24, ry + 2, 0xFFFFFFFF, false);
         g.text(this.font, this.font.plainSubstrByWidth(desc(sk), SKIN_W - 28), this.sx + 24, ry + 12, 0xFFFFFFFF, false);
      }
      g.disableScissor();
      if (this.skins.isEmpty()) {
         g.text(this.font, com.fluffyaddons.features.itemlist.ItemRepo.all().isEmpty() ? "§7Loading..." : "§7Nothing found", this.sx + 8, listY() + 4, 0xFFFFFFFF, false);
      }
      super.extractRenderState(g, mx, my, dt);
      if (hovered != null) g.setTooltipForNextFrame(this.font, hovered.stack(), mx, my);
      if (this.pop) {
         g.nextStratum();
         Theme.panel(g, this.popX, this.popY, POP_W, POP_H);
         g.fill(this.popX, this.popY, this.popX + POP_W, this.popY + 12, 0x44000000);
         g.text(this.font, "§fColour codes §8(drag)", this.popX + 4, this.popY + 2, 0xFFFFFFFF, false);
         g.text(this.font, "§c✕", this.popX + POP_W - 10, this.popY + 2, 0xFFFFFFFF, false);
         String tip = null;
         for (int i = 0; i < CODES.length(); i++) {
            char c = CODES.charAt(i);
            int x = codeX(i), cy = codeY(i);
            boolean hov = mx >= x && mx < x + 16 && my >= cy && my < cy + 16;
            if (i < 16) {
               int col = COLORS[i];
               g.fill(x, cy, x + 16, cy + 16, hov ? 0xFFFFFFFF : 0xFF000000);
               g.fill(x + 1, cy + 1, x + 15, cy + 15, 0xFF000000 | col);
               if (hov) tip = "§" + c + "&" + c + " §7" + COLOR_NAMES[i];
            } else {
               g.fill(x, cy, x + 16, cy + 16, hov ? 0x88FFFFFF : 0x55000000);
               String label = "§" + c + (c == 'r' ? "R" : "A");
               g.text(this.font, label, x + 8 - this.font.width(label) / 2, cy + 4, 0xFFFFFFFF, true);
               if (hov) tip = "§f&" + c + " §7" + FORMAT_NAMES[i - 16];
            }
         }
         if (tip != null) g.setTooltipForNextFrame(this.font, Component.literal(tip), mx, my);
      }
      for (int i = 0; i < this.items.size(); i++) {
         int x = cx(i), yy = cy(i);
         ItemStack st = this.items.get(i);
         if (!st.isEmpty() && mx >= x && mx < x + CELL && my >= yy && my < yy + CELL) {
            g.setTooltipForNextFrame(this.font, st, mx, my);
         }
      }
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }
}
