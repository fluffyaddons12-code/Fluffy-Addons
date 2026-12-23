package com.fluffyaddons.features.bazaar;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.PrimaryButton;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.util.Keys;
import com.fluffyaddons.core.util.SignInput;
import com.fluffyaddons.features.itemlist.ItemRepo;
import com.fluffyaddons.features.itemvalue.ItemValue;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * Bazaar Search: replaces the sign the Bazaar's search opens with a text box. Items with similar names are listed below
 * it with their icon; what was typed is never changed.
 */
public final class BazaarSearch extends Feature {
   public static final BazaarSearch INSTANCE = new BazaarSearch();
   private static final String ID = "bazaarsearch";
   /** Letters on one line of a sign. */
   private static final int LINE = 15;
   /** The last menu was the Bazaar, so a search sign belongs to it and not to the auction house. */
   private static boolean bazaar;

   private BazaarSearch() {
      super(ID, "Bazaar Search", "Search the Bazaar in a text box instead of a sign: items with similar names show in a list below it, with their icon and price", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⌕";
   }

   @Override
   public void init() {
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (!this.isEnabled()) return;
         if (screen instanceof AbstractContainerScreen<?>) {
            bazaar = screen.getTitle().getString().contains("Bazaar");
            if (bazaar) BazaarItems.load(); // so the list is there when the search opens
            return;
         }
         if (!bazaar) return;
         SignInput sign = SignInput.of(screen);
         if (sign != null && sign.line(3).trim().equalsIgnoreCase("enter query")) {
            sign.replace(new SearchScreen(sign), w, h);
         }
      });
   }

   /** Splits a search over two sign lines between words; what doesn't fit is left off, the start is enough to find it. */
   static String[] lines(String s) {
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

   private static final class SearchScreen extends Screen {
      private static final int W = 240, HEAD = 56, ROW = 20, ROWS = 8;
      private final SignInput sign;
      private EditBox box;
      private PrimaryButton go;
      private List<BazaarItems.Item> found = List.of();
      /** The row picked with the arrow keys, or -1 while the typed text is what gets searched. */
      private int picked = -1;
      private int first;
      private boolean hadItems, hadRepo;

      SearchScreen(SignInput sign) {
         super(Component.literal("Bazaar Search"));
         this.sign = sign;
      }

      private int left() {
         return (this.width - W) / 2;
      }

      /** Leaves room for the whole list, so the box stays put while the list grows and shrinks. */
      private int top() {
         return Math.max(8, (this.height - HEAD - ROWS * ROW) / 2);
      }

      private int rows() {
         return Math.min(this.found.size(), Math.max(1, Math.min(ROWS, (this.height - this.top() - HEAD - 8) / ROW)));
      }

      @Override
      protected void init() {
         int x = this.left() + 10, y = this.top() + 24;
         String was = this.box == null ? "" : this.box.getValue(); // the window was resized
         this.box = new EditBox(this.font, x, y, W - 80, 20, Component.literal("Search"));
         this.box.setMaxLength(50);
         this.box.setValue(was);
         this.box.setResponder(v -> this.refresh());
         this.addRenderableWidget(this.box);
         this.setInitialFocus(this.box);
         this.go = new PrimaryButton(x + W - 74, y, 54, 20, "Search", () -> this.finish(this.box.getValue()));
         this.addRenderableWidget(this.go);
         this.refresh();
      }

      /** The item list may still be loading when the box opens. */
      @Override
      public void tick() {
         if (this.hadItems && this.hadRepo) return;
         BazaarItems.load();
         if (this.hadItems != BazaarItems.ready() || this.hadRepo != ItemRepo.ready()) this.refresh();
      }

      private void refresh() {
         this.hadItems = BazaarItems.ready();
         this.hadRepo = ItemRepo.ready();
         this.found = BazaarItems.search(this.box.getValue());
         this.picked = -1;
         this.first = 0;
         this.go.active = !this.box.getValue().isBlank();
      }

      private int rowAt(double mx, double my) {
         int x = this.left() + 6, y = this.top() + HEAD - 4;
         if (mx < x || mx >= x + W - 12 || my < y) return -1;
         int i = (int) ((my - y) / ROW);
         return i < this.rows() ? this.first + i : -1;
      }

      @Override
      public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
         int x = this.left(), y = this.top(), rows = this.rows();
         String note = rows > 0 ? "" : this.box.getValue().isBlank() ? "§7Type an item name" : this.hadItems ? "§7No item with a name like that" : "§7Loading the item list...";
         Theme.panel(g, x, y, W, HEAD + (rows > 0 ? rows * ROW + 2 : 8));
         super.extractRenderState(g, mx, my, dt); // the box and button, on top of the panel
         Fonts.text(g, this.font, "Bazaar Search", x + 11, y + 10, 0xFFF2EEF9, false);
         if (!note.isEmpty()) {
            Fonts.text(g, this.font, note, x + 12, y + HEAD - 6, 0xFFFFFFFF, false);
            return;
         }
         boolean prices = Opts.b(ID, "prices", true);
         int hover = this.rowAt(mx, my);
         for (int i = 0; i < rows; i++) {
            int n = this.first + i, ry = y + HEAD - 4 + i * ROW;
            BazaarItems.Item item = this.found.get(n);
            if (n == this.picked || n == hover) {
               int r = Math.min(Theme.radius(), 5);
               Draw.roundFill(g, x + 6, ry, W - 12, ROW, r, Theme.cardHover());
               if (n == this.picked) Draw.roundOutline(g, x + 6, ry, W - 12, ROW, r, Theme.accent());
            }
            g.item(item.icon(), x + 10, ry + 2);
            int room = W - 46;
            double[] price = prices ? ItemValue.bazaarPrice(item.id) : null;
            if (price != null && price[0] > 0) {
               String p = ItemValue.shortNum(price[0]);
               int pw = Fonts.width(this.font, p);
               Fonts.text(g, this.font, p, x + W - 14 - pw, ry + 6, 0xFF857D99, false);
               room -= pw + 6;
            }
            Fonts.text(g, this.font, FluffyScreen.fit(this.font, item.name, room), x + 32, ry + 6, 0xFFF2EEF9, false);
         }
         if (this.found.size() > rows) {
            int h = rows * ROW, bar = Math.max(8, h * rows / this.found.size());
            int by = y + HEAD - 4 + (h - bar) * this.first / (this.found.size() - rows);
            g.fill(x + W - 4, by, x + W - 2, by + bar, Theme.line());
         }
      }

      @Override
      public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
         int row = Keys.button(e) == 0 ? this.rowAt(e.x(), e.y()) : -1;
         if (row >= 0) {
            this.finish(this.found.get(row).name);
            return true;
         }
         return super.mouseClicked(e, twice);
      }

      @Override
      public boolean mouseScrolled(double mx, double my, double sx, double sy) {
         this.scrollTo(this.first - (int) Math.signum(sy));
         return true;
      }

      private void scrollTo(int row) {
         this.first = Math.max(0, Math.min(this.found.size() - this.rows(), row));
      }

      @Override
      public boolean keyPressed(KeyEvent e) {
         int k = e.key();
         if (k == GLFW.GLFW_KEY_DOWN || k == GLFW.GLFW_KEY_UP) {
            this.picked = Math.max(-1, Math.min(this.found.size() - 1, this.picked + (k == GLFW.GLFW_KEY_DOWN ? 1 : -1)));
            int row = Math.max(0, this.picked);
            if (row < this.first) this.scrollTo(row);
            else if (row >= this.first + this.rows()) this.scrollTo(row - this.rows() + 1);
            return true;
         }
         if (this.getFocused() == this.box && (k == GLFW.GLFW_KEY_ENTER || k == GLFW.GLFW_KEY_KP_ENTER)) {
            this.finish(this.picked >= 0 ? this.found.get(this.picked).name : this.box.getValue());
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
         this.sign.cancel();
      }

      @Override
      public boolean isPauseScreen() {
         return false;
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("prices", "Show prices in the list", true));
   }
}
