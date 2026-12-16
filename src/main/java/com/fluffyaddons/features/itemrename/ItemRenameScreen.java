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
   private int gx, gy, fx;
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
      this.gx = (this.width - panelW) / 2 + 10;
      this.gy = this.height / 2 - 70;
      this.fx = this.gx + 9 * CELL + 20;
      int y = this.gy + 12;
      this.name = box(y, "Name (& colours)", 128);
      this.dye = box(y + 36, "#ff66cc", 7);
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
      if (!this.dye.getValue().isBlank() && ItemRename.dye(this.dye.getValue()) < 0) {
         this.status = "§cDye must be a hex colour like #ff66cc";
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
   public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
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
      g.text(this.font, "§7Leather dye (hex)", this.fx, y + 36, 0xFFFFFFFF, false);
      g.text(this.font, "§7Item model (e.g. minecraft_stick)", this.fx, y + 72, 0xFFFFFFFF, false);
      g.text(this.font, "§7Head skin (player name or texture)", this.fx, y + 108, 0xFFFFFFFF, false);
      int sy = cy(this.items.size() - 1) + CELL + 4;
      for (var line : this.font.split(Component.literal(this.status), 9 * CELL)) {
         g.text(this.font, line, this.gx, sy, 0xFFFFFFFF, false);
         sy += 10;
      }
      super.extractRenderState(g, mx, my, dt);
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
