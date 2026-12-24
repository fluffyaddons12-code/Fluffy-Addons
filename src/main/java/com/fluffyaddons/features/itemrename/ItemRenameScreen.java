package com.fluffyaddons.features.itemrename;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.Ui;
import com.fluffyaddons.core.ui.WindowScreen;
import com.fluffyaddons.features.itemlist.ItemRepo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Pick an item from your inventory or armour, then set its name, dye, model and skin, with a preview beside it. */
public final class ItemRenameScreen extends WindowScreen {
   private static final String CODES = "0123456789abcdef";
   private static final int[] COLORS = {0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};
   private static final String[] COLOR_NAMES = {"Black", "Dark Blue", "Dark Green", "Dark Aqua", "Dark Red", "Dark Purple", "Gold", "Gray", "Dark Gray", "Blue", "Green", "Aqua", "Red", "Light Purple", "Yellow", "White"};
   private static final String FORMATS = "lonmkr";
   private static final String[] FORMAT_LABELS = {"§lB", "§oI", "§nU", "§mS", "?!", "R"};
   private static final String[] FORMAT_NAMES = {"Bold", "Italic", "Underline", "Strike", "Obfuscated", "Reset"};
   private static final java.util.regex.Pattern HEX = java.util.regex.Pattern.compile("#[0-9A-Fa-f]{6}");

   /** Armour + offhand first, then the inventory rows, then the hotbar, as {@link ItemStack}s. */
   private final List<ItemStack> items = new ArrayList<>();
   private int selected = -1;
   private EditBox name;
   private EditBox dye;
   private EditBox model;
   private EditBox skin;
   private String status = "";
   private int statusColor = FluffyScreen.TEXT_DIM;
   /** The item with the look typed so far, and what it was built from. */
   private ItemStack preview = ItemStack.EMPTY;
   private String previewOf = "";
   private List<Component> previewLines = List.of();
   /** Field text kept while a picker is open. */
   private String[] kept;

   public ItemRenameScreen() {
      super("Item Rename", null, 560, 320);
   }

   /** "#AABBCC" or, for animated dyes, "#AABBCC-#DDEEFF". Empty if the entry has no colour. */
   static String dyeValue(ItemRepo.Entry e) {
      List<String> hex = new ArrayList<>();
      for (String l : e.lore) {
         java.util.regex.Matcher m = HEX.matcher(l.replaceAll("§.", ""));
         while (m.find()) hex.add(m.group());
      }
      if (hex.isEmpty()) return "";
      return hex.size() == 1 ? hex.get(0) : hex.get(0) + "-" + hex.get(1);
   }

   @Override
   protected void init() {
      super.init();
      this.items.clear();
      var p = Minecraft.getInstance().player;
      if (p != null) {
         var inv = p.getInventory();
         // 36-39 armour from the boots up, 40 offhand; the horse armour and saddle slots behind them are never yours.
         for (int i = 39; i >= 36; i--) this.items.add(inv.getItem(i));
         this.items.add(inv.getItem(40));
         for (int i = 9; i < 36; i++) this.items.add(inv.getItem(i));
         for (int i = 0; i < 9; i++) this.items.add(inv.getItem(i));
      }
      if (ItemRepo.all().isEmpty()) {
         Thread t = new Thread(() -> ItemRepo.load(false), "fluffy-skins");
         t.setDaemon(true);
         t.start();
      }
      String[] now = this.kept != null || this.name == null ? this.kept
         : new String[]{this.name.getValue(), this.dye.getValue(), this.model.getValue(), this.skin.getValue()};
      this.name = this.box("Its own name", "", 128, s -> { });
      this.dye = this.box("#ff66cc", "", 15, s -> { });
      this.model = this.box("Its own model", "", 64, s -> { });
      this.skin = this.box("Username or texture", "", 32767, s -> { });
      if (now != null) {
         this.name.setValue(now[0]);
         this.dye.setValue(now[1]);
         this.model.setValue(now[2]);
         this.skin.setValue(now[3]);
         this.kept = null;
      } else if (p != null && this.selected < 0) {
         // Start with what's in your hand.
         int hand = 32 + p.getInventory().getSelectedSlot();
         if (!this.items.get(hand).isEmpty()) this.select(hand);
      }
   }

   // ---- what the buttons do

   private void say(String s, int color) {
      this.status = s;
      this.statusColor = color;
   }

   private void select(int i) {
      this.selected = i;
      this.status = "";
      this.load();
   }

   void pick(PickerScreen.Mode mode) {
      this.kept = new String[]{this.name.getValue(), this.dye.getValue(), this.model.getValue(), this.skin.getValue()};
      this.minecraft.gui.setScreen(new PickerScreen(this, mode));
   }

   /** Called by the picker with the chosen value. */
   void picked(PickerScreen.Mode mode, String value, String label) {
      if (this.kept == null) return;
      int i = switch (mode) { case DYES -> 1; case MODELS -> 2; case SKINS -> 3; };
      this.kept[i] = value;
      this.say("Picked " + label.replaceAll("§.", "") + ". Press Save to keep it.", Ui.OK);
   }

   private ItemStack sel() {
      return this.selected >= 0 && this.selected < this.items.size() ? this.items.get(this.selected) : ItemStack.EMPTY;
   }

   private void load() {
      ItemRename.Look l = ItemRename.look(this.sel());
      this.name.setValue(l == null ? "" : l.name);
      this.dye.setValue(l == null ? "" : l.dye);
      this.model.setValue(l == null ? "" : l.model);
      this.skin.setValue(l == null ? "" : l.skin);
   }

   private ItemRename.Look typed() {
      ItemRename.Look l = new ItemRename.Look();
      l.name = this.name.getValue();
      l.dye = this.dye.getValue();
      l.model = this.model.getValue();
      l.skin = this.skin.getValue();
      return l;
   }

   private void saveItem() {
      ItemStack st = this.sel();
      if (st.isEmpty()) {
         this.say("Pick an item first", Ui.BAD);
      } else if (ItemRename.key(st) == null) {
         this.say("Only SkyBlock items can be changed", Ui.BAD);
      } else if (!this.dye.getValue().isBlank() && ItemRename.dyeNow(this.dye.getValue()) < 0) {
         this.say("The dye must be a hex color like #ff66cc (or #aa0000-#0000aa)", Ui.BAD);
      } else if (!this.model.getValue().isBlank() && ItemRename.modelId(this.model.getValue()) == null) {
         this.say("No item model is called that", Ui.BAD);
      } else {
         ItemRename.restoreNow(ItemRename.key(st));
         ItemRename.put(st, this.typed());
         ItemRename.apply(st);
         this.say("Saved", Ui.OK);
      }
   }

   private void resetItem() {
      ItemStack st = this.sel();
      if (st.isEmpty()) return;
      String k = ItemRename.key(st);
      ItemRename.put(st, null);
      ItemRename.restoreNow(k);
      this.load();
      this.say("Back to how it was", Ui.OK);
   }

   private void code(char c) {
      this.name.insertText("&" + c);
      this.setFocused(this.name);
      this.name.setFocused(true);
   }

   // ---- drawing

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      boolean wide = this.w >= 480;
      boolean roomy = this.h >= 290;
      int rb = this.buttonW("Reset item", PixelIcons.UNDO);
      int hx = this.headRight - rb;
      this.button(g, hx, this.y + 9, rb, 19, "Reset item", PixelIcons.UNDO, false, this::resetItem);
      int save = this.buttonW("Save", null) + 8;
      if (!wide) {
         this.button(g, hx - save - 4, this.y + 9, save, 19, "Save", null, true, this::saveItem);
      }
      int cell = wide ? 21 : 19;
      int lx = this.left();
      int mw = wide ? 165 : this.right() - lx - 9 * cell - 10;
      int px = lx + 9 * cell + 12 + mw + 12;
      this.drawItems(g, lx, this.top() + 2, cell);
      this.drawFields(g, lx + 9 * cell + (wide ? 12 : 10), this.top() + 2, mw, roomy);
      if (wide) {
         int pw = this.right() - px;
         this.drawPreview(g, px, this.top() + 2, pw, this.bottom() - this.top() - 28);
         this.button(g, px, this.bottom() - 20, pw, 20, "Save", null, true, this::saveItem);
      }
   }

   private void drawItems(GuiGraphicsExtractor g, int x, int y, int cell) {
      this.text(g, "Worn", x, y, FluffyScreen.TEXT_DIM);
      this.text(g, "Inventory", x, y + 16 + cell, FluffyScreen.TEXT_DIM);
      int bottom = y;
      for (int i = 0; i < this.items.size(); i++) {
         int col = i < 5 ? i : (i - 5) % 9;
         int row = i < 5 ? 0 : (i - 5) / 9;
         int cx = x + col * cell;
         int cy = i < 5 ? y + 11 : y + 27 + cell + row * cell + (row == 3 ? 4 : 0);
         int s = cell - 2;
         boolean over = this.over(cx, cy, s, s);
         ItemStack st = this.items.get(i);
         Draw.roundFill(g, cx, cy, s, s, Math.min(Theme.radius(), 4), i == this.selected ? Theme.raised() : over && !st.isEmpty() ? Theme.cardHover() : Theme.card());
         if (i == this.selected) {
            Draw.roundOutline(g, cx - 1, cy - 1, s + 2, s + 2, Math.min(Theme.radius(), 5), Theme.accent());
         }
         bottom = cy + s;
         if (st.isEmpty()) {
            continue;
         }
         int in = (s - 16) / 2;
         g.item(st, cx + in, cy + in);
         g.itemDecorations(this.font, st, cx + in, cy + in);
         if (ItemRename.look(st) != null) {
            Draw.roundFill(g, cx + s - 5, cy + 1, 4, 4, 2, Ui.OK);
         }
         int at = i;
         this.hit(cx, cy, s, s, () -> this.select(at));
         if (over) {
            g.setTooltipForNextFrame(this.font, st, this.mx, this.my);
         }
      }
      boolean told = !this.status.isEmpty();
      int ly = bottom + 8;
      for (String line : Ui.wrap(this.font, told ? this.status : "Click an item, then change it on the right. Only you see the changes.", 9 * cell - 4, 4)) {
         this.text(g, line, x, ly, told ? this.statusColor : FluffyScreen.TEXT_DIM);
         ly += 11;
      }
   }

   private void drawFields(GuiGraphicsExtractor g, int x, int y, int w, boolean roomy) {
      int fh = roomy ? 20 : 17;
      int gap = roomy ? 11 : 5;
      this.text(g, "Name", x, y, FluffyScreen.TEXT_DIM);
      y += 11;
      this.field(g, this.name, x, y, w, fh);
      y += fh + 4;
      int cw = (w - 7 * 3) / 8;
      int ch = roomy ? 12 : 11;
      for (int i = 0; i < 16; i++) {
         int cx = x + i % 8 * (cw + 3);
         int cy = y + i / 8 * (ch + 3);
         boolean over = this.over(cx, cy, cw, ch);
         Draw.roundFill(g, cx, cy, cw, ch, Math.min(Theme.radius(), 3), 0xFF000000 | COLORS[i]);
         if (over) {
            Draw.roundOutline(g, cx - 1, cy - 1, cw + 2, ch + 2, Math.min(Theme.radius(), 4), 0xFFFFFFFF);
            this.tip(COLOR_NAMES[i] + " (&" + CODES.charAt(i) + ")");
         } else if (i == 0) {
            Draw.roundOutline(g, cx, cy, cw, ch, Math.min(Theme.radius(), 3), Theme.groove());
         }
         char c = CODES.charAt(i);
         this.hit(cx, cy, cw, ch, () -> this.code(c));
      }
      y += 2 * (ch + 3) + 1;
      int bw = (w - 5 * 3) / 6;
      for (int i = 0; i < 6; i++) {
         int bx = x + i * (bw + 3);
         int by = y;
         boolean over = this.over(bx, by, bw, fh - 3);
         Theme.button(g, bx, by, bw, fh - 3, over ? 1.0F : 0.0F, false);
         g.text(this.font, FORMAT_LABELS[i], bx + (bw - this.font.width(FORMAT_LABELS[i])) / 2, by + (fh - 10) / 2, FluffyScreen.TEXT, false);
         if (over) {
            this.tip(FORMAT_NAMES[i] + " (&" + FORMATS.charAt(i) + ")");
         }
         char c = FORMATS.charAt(i);
         this.hit(bx, by, bw, fh - 3, () -> this.code(c));
      }
      y += fh - 3 + gap;
      y = this.browse(g, "Item model", this.model, x, y, w, fh, 0, PickerScreen.Mode.MODELS) + gap;
      // A username turns into that player's head; the button says so while one is typed.
      boolean user = this.skin.getValue().trim().matches("[A-Za-z0-9_]{1,16}");
      int copy = this.buttonW("Browse", null);
      this.text(g, "Head skin", x, y, FluffyScreen.TEXT_DIM);
      this.field(g, this.skin, x, y + 11, w - copy - 4, fh);
      this.button(g, x + w - copy, y + 11, copy, fh, user ? "Copy" : "Browse", null, user, user ? this::copyHead : () -> this.pick(PickerScreen.Mode.SKINS));
      y += 11 + fh + gap;
      this.browse(g, "Leather dye", this.dye, x, y, w, fh, fh + 4, PickerScreen.Mode.DYES);
      String[] ends = this.dye.getValue().split("-");
      int a = ItemRename.dye(ends[0]);
      int b = ends.length > 1 ? ItemRename.dye(ends[1]) : a;
      if (a < 0 || b < 0) {
         Draw.roundFill(g, x, y + 11, fh, fh, Math.min(Theme.radius(), 4), Theme.sunken());
         PixelIcons.PLUS.centered(g, x, y + 11, fh, fh, FluffyScreen.TEXT_DIM);
      } else {
         Draw.roundGradient(g, x, y + 11, fh, fh, Math.min(Theme.radius(), 4), 0xFF000000 | a, 0xFF000000 | b);
      }
      int dy = y + 11;
      this.hit(x, dy, fh, fh, () -> this.openColor(x + 186, dy + fh + 3, false, () -> Palette.custom(Math.max(0, ItemRename.dye(this.dye.getValue().split("-")[0]))),
         v -> this.dye.setValue(Palette.hex(Palette.rgb(v)))));
   }

   private int browse(GuiGraphicsExtractor g, String label, EditBox box, int x, int y, int w, int h, int inset, PickerScreen.Mode mode) {
      int bw = this.buttonW("Browse", null);
      this.text(g, label, x, y, FluffyScreen.TEXT_DIM);
      this.field(g, box, x + inset, y + 11, w - inset - bw - 4, h);
      this.button(g, x + w - bw, y + 11, bw, h, "Browse", null, false, () -> this.pick(mode));
      return y + 11 + h;
   }

   private void drawPreview(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      Draw.roundFill(g, x, y, w, h, Math.min(Theme.radius(), 8), Theme.sunken());
      ItemStack st = this.sel();
      if (st.isEmpty()) {
         this.centerText(g, "Pick an item", x + 6, y + h / 2 - 4, w - 12, FluffyScreen.TEXT_DIM);
         return;
      }
      ItemRename.Look l = this.typed();
      String from = this.selected + "|" + l.name + "|" + l.dye + "|" + l.model + "|" + l.skin;
      if (!from.equals(this.previewOf)) {
         this.previewOf = from;
         this.preview = st.copy();
         ItemRename.paint(this.preview, l);
         this.previewLines = Screen.getTooltipFromItem(this.minecraft, this.preview);
      } else if (l.dye.contains("-")) {
         ItemRename.paint(this.preview, l);
      }
      int lines = Math.min(this.previewLines.size(), Math.max(1, (h - 96) / 10));
      int th = lines * 10 + 10;
      int gap = Math.max(6, (h - 64 - th) / 3);
      g.pose().pushMatrix();
      g.pose().translate(x + w / 2.0F - 32, y + gap);
      g.pose().scale(4.0F, 4.0F);
      g.item(this.preview, 0, 0);
      g.pose().popMatrix();
      int ty = y + 64 + 2 * gap;
      int tw = 0;
      for (int i = 0; i < lines; i++) {
         tw = Math.max(tw, this.font.width(this.previewLines.get(i)));
      }
      tw = Math.min(w - 12, tw + 14);
      int tx = x + (w - tw) / 2;
      Draw.roundFill(g, tx, ty, tw, th, Math.min(Theme.radius(), 6), Theme.card());
      g.enableScissor(tx, ty, tx + tw - 4, ty + th);
      for (int i = 0; i < lines; i++) {
         g.text(this.font, this.previewLines.get(i), tx + 7, ty + 6 + i * 10, 0xFFFFFFFF, false);
      }
      g.disableScissor();
   }

   /** Looks up the typed username on Mojang and puts that player's skin texture in the head skin box. */
   private void copyHead() {
      String n = this.skin.getValue().trim();
      this.say("Looking up " + n + "...", FluffyScreen.TEXT_DIM);
      Thread t = new Thread(() -> {
         String res;
         String msg;
         try {
            var http = com.fluffyaddons.core.util.Http.CLIENT;
            var r1 = http.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create("https://api.mojang.com/users/profiles/minecraft/" + n)).build(), java.net.http.HttpResponse.BodyHandlers.ofString());
            if (r1.statusCode() != 200) throw new IllegalStateException("No player is called " + n);
            String id = com.google.gson.JsonParser.parseString(r1.body()).getAsJsonObject().get("id").getAsString();
            var r2 = http.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create("https://sessionserver.mojang.com/session/minecraft/profile/" + id)).build(), java.net.http.HttpResponse.BodyHandlers.ofString());
            String tex = null;
            for (var e : com.google.gson.JsonParser.parseString(r2.body()).getAsJsonObject().getAsJsonArray("properties"))
               if ("textures".equals(e.getAsJsonObject().get("name").getAsString())) tex = e.getAsJsonObject().get("value").getAsString();
            if (tex == null) throw new IllegalStateException("No skin found for " + n);
            res = tex;
            msg = "Copied " + n + "'s head. Press Save to keep it.";
         } catch (Exception e) {
            res = null;
            msg = e instanceof IllegalStateException ? e.getMessage() : "Could not look up the skin. Try again.";
         }
         String fr = res;
         String fm = msg;
         Minecraft.getInstance().execute(() -> {
            if (fr != null) this.skin.setValue(fr);
            this.say(fm, fr != null ? Ui.OK : Ui.BAD);
         });
      }, "fluffy-copy-head");
      t.setDaemon(true);
      t.start();
   }
}
