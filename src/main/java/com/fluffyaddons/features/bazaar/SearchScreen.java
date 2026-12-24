package com.fluffyaddons.features.bazaar;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.Ui;
import com.fluffyaddons.core.ui.WindowScreen;
import com.fluffyaddons.core.util.SignInput;
import com.fluffyaddons.features.itemlist.ItemRepo;
import com.fluffyaddons.features.itemvalue.ItemValue;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

/** A text box in place of the search sign, with the items that have similar names below it. What was typed is never changed. */
final class SearchScreen extends WindowScreen {
   /** Letters on one line of a sign. */
   private static final int LINE = 15;
   private static final int ROW = 28, ROWS = 6;
   private final SignInput sign;
   private final MarketItems items;
   private final boolean prices;
   private EditBox box;
   private List<MarketItems.Item> found = List.of();
   /** The row picked with the arrow keys, or -1 while the typed text is what gets searched. */
   private int picked = -1;
   private final Scroll scroll = new Scroll();
   private boolean hadItems, hadRepo, hadPrices;

   private SearchScreen(String title, SignInput sign, MarketItems items, boolean prices) {
      super(title, null, 270, Ui.HEAD + 27 + ROWS * ROW + 24);
      this.sign = sign;
      this.items = items;
      this.prices = prices;
   }

   /** Takes the place of a search sign; other signs are left alone. */
   static void replace(Screen screen, int w, int h, String title, MarketItems items, boolean prices) {
      SignInput sign = SignInput.of(screen);
      if (sign != null && sign.line(3).trim().equalsIgnoreCase("enter query")) {
         sign.replace(new SearchScreen(title, sign, items, prices), w, h);
      }
   }

   /** Splits a search over two sign lines between words; what doesn't fit is left off, the start is enough to find it. */
   private static String[] lines(String s) {
      s = s.trim();
      // Hypixel finds nothing for a search that starts with "null" (Null Ovoid) unless it is quoted.
      if (s.toLowerCase(Locale.ROOT).startsWith("null")) s = '"' + s + '"';
      if (s.length() <= LINE) return new String[]{s, ""};
      int at = s.lastIndexOf(' ', LINE);
      if (at <= 0) return new String[]{s.substring(0, LINE), ""};
      String rest = s.substring(at + 1).trim();
      if (rest.length() > LINE) {
         int cut = rest.lastIndexOf(' ', LINE);
         rest = rest.substring(0, cut > 0 ? cut : LINE);
      }
      return new String[]{s.substring(0, at).trim(), rest};
   }

   @Override
   protected void init() {
      super.init();
      this.box = this.box("Item name", this.box == null ? "" : this.box.getValue(), 50, v -> this.refresh());
      this.setInitialFocus(this.box);
      this.refresh();
   }

   /** The item list may still be loading when the box opens. */
   @Override
   public void tick() {
      if (this.hadItems && this.hadRepo && this.hadPrices) return;
      MarketItems.load();
      if (this.hadItems != this.items.ready() || this.hadRepo != ItemRepo.ready() || this.hadPrices != ItemValue.binsLoaded()) this.refresh();
   }

   private void refresh() {
      this.hadItems = this.items.ready();
      this.hadRepo = ItemRepo.ready();
      this.hadPrices = ItemValue.binsLoaded();
      this.found = this.items.search(this.box.getValue());
      this.picked = -1;
      this.scroll.top();
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      int lx = this.left(), lw = this.right() - lx, top = this.top();
      int bw = this.buttonW("Search", null);
      this.searchField(g, this.box, lx, top, lw - bw - 5, 20);
      this.button(g, this.right() - bw, top, bw, 20, "Search", null, true, () -> {
         if (!this.box.getValue().isBlank()) this.finish(this.box.getValue());
      });
      int ly = top + 27, foot = this.bottom() - 8, h = foot - 5 - ly;
      if (this.found.isEmpty()) {
         String note = this.box.getValue().isBlank() ? "Type an item name" : this.hadItems ? "No item with a name like that" : "Loading the item list...";
         this.centerText(g, note, lx, ly + h / 2 - 4, lw, FluffyScreen.TEXT_DIM);
         return;
      }
      int y0 = this.beginScroll(g, this.scroll, lx - 4, ly, lw + 4, h);
      for (int n = this.scroll.offset() / ROW; n < this.found.size() && n * ROW - this.scroll.offset() < h; n++) {
         int y = y0 + n * ROW;
         MarketItems.Item item = this.found.get(n);
         boolean over = this.over(lx - 4, y, lw + 4, ROW - 2);
         if (n == this.picked || over) Draw.roundFill(g, lx - 4, y, lw + 4, ROW - 2, Math.min(Theme.radius(), 6), n == this.picked ? Theme.raised() : Theme.card());
         item(g, item.icon(), lx + 2, y + 5, 16);
         int room = lw - 32;
         double price = this.prices ? item.price() : 0;
         if (price > 0) {
            String p = ItemValue.shortNum(price);
            this.rightText(g, p, lx + lw - 7, y + 9, Ui.GOLD);
            room -= Fonts.width(this.font, p) + 8;
         }
         this.fit(g, item.name, lx + 26, y + 9, room, FluffyScreen.TEXT);
         this.hit(lx - 4, y, lw + 4, ROW - 2, () -> this.finish(item.search));
      }
      this.endScroll(g, this.scroll, this.found.size() * ROW - 2);
      this.fit(g, "Up and Down to choose, Enter to search", lx, foot, lw, FluffyScreen.TEXT_MUTED);
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      int k = e.key();
      if (k == InputConstants.KEY_DOWN || k == InputConstants.KEY_UP) {
         this.picked = Math.max(-1, Math.min(this.found.size() - 1, this.picked + (k == InputConstants.KEY_DOWN ? 1 : -1)));
         this.scroll.show(Math.max(0, this.picked) * ROW, ROW - 2);
         return true;
      }
      if (this.getFocused() == this.box && (k == InputConstants.KEY_RETURN || k == InputConstants.KEY_NUMPADENTER)) {
         this.finish(this.picked >= 0 ? this.found.get(this.picked).search : this.box.getValue());
         return true;
      }
      return super.keyPressed(e);
   }

   private void finish(String search) {
      if (!search.isBlank()) {
         String[] l = lines(search);
         this.sign.send(l[0], l[1]);
      }
      this.onClose();
   }

   /** Esc, or anything else that closes the box. */
   @Override
   public void removed() {
      super.removed();
      this.sign.cancel();
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }
}
