package com.fluffyaddons.features.pictures;

import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Scenery;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.Thumbs;
import com.fluffyaddons.core.ui.Ui;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Menu Backgrounds and Inventory Backgrounds in one window: every place that can have a picture at the left, how it
 * looks there in the middle with your pictures below, and the adjustments at the right.
 */
final class BackgroundScreen extends OptsScreen {
   private static final String[] PLACES = {"Main menu", "Other menus", "Loading", "In a world", "My inventory", "Chests"};
   private static final int STRIP = 64;
   private final int place;
   private final Supplier<Look> look;
   /** Stops this place from using another place's picture, before it gets its own. */
   private final Runnable own;
   private Tiles pictures;
   private double strip;

   BackgroundScreen(Screen parent, Feature feature, int place, Supplier<Look> look, Runnable own, Consumer<OptsScreen> rows) {
      super(parent, feature, rows);
      this.place = place;
      this.look = look;
      this.own = own;
   }

   @Override
   protected int stageWidth() {
      return 420;
   }

   @Override
   protected int stageHeight() {
      return 300;
   }

   @Override
   protected void buildRows() {
      super.buildRows();
      this.pictures = new Tiles("", 4, 0.62F, Pictures::choices, () -> Pictures.choiceOf(this.look.get().file), v -> {
            this.own.run();
            this.look.get().file = Pictures.choice(v);
         },
         (g, i, x, y, w, h) -> Pictures.still(g, Pictures.choice(i), x, y, w, h))
         .extra("Add", PixelIcons.PLUS, () -> {
            this.own.run();
            Look target = this.look.get();
            Pictures.add(f -> target.file = f);
         });
   }

   private boolean narrow() {
      return this.stageW < 330;
   }

   private int midX() {
      return this.stageX + (this.narrow() ? 0 : 114);
   }

   private int midW() {
      return this.stageX + this.stageW - this.midX() - 4;
   }

   private int viewY() {
      return this.stageY + (this.narrow() ? 24 : 0);
   }

   private int stripY() {
      return this.stageY + this.stageH - STRIP;
   }

   @Override
   protected int toolsWidth() {
      return Fonts.width(this.font, "Open folder") + 34;
   }

   @Override
   protected int drawTools(GuiGraphicsExtractor g, int right, int y, int mx, int my) {
      int w = this.toolsWidth() - 8;
      this.toolX = right - w;
      this.toolY = y;
      Ui.button(g, this.font, right - w, y, w, 18, "Open folder", PixelIcons.FOLDER, Ui.in(mx, my, right - w, y, w, 18), false);
      return right - w;
   }

   private int toolX;
   private int toolY;

   @Override
   protected boolean clickTools(double mx, double my) {
      if (Ui.in(mx, my, this.toolX, this.toolY, this.toolsWidth() - 8, 18)) {
         Pictures.openFolder();
         return true;
      }
      return false;
   }

   private static String note(int place) {
      return on(place) ? "On" : "Off";
   }

   private static boolean on(int place) {
      if (place < 4) {
         return MenuBackgrounds.INSTANCE.isEnabled() && MenuBackgrounds.Cfg.get().places[place].on;
      }
      return InventoryBackgrounds.INSTANCE.isEnabled() && (place == 4 || InventoryBackgrounds.Cfg.get().menusOn);
   }

   private static void go(Screen parent, int place, Consumer<Screen> open) {
      open.accept(place < 4 ? MenuBackgrounds.INSTANCE.settings(parent, place) : InventoryBackgrounds.INSTANCE.settings(parent, place - 4));
   }

   @Override
   protected void drawStage(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
      if (this.narrow()) {
         boolean over = Ui.in(mx, my, x, y, w - 4, 20);
         Draw.roundFill(g, x, y, w - 4, 20, Math.min(Theme.radius(), 6), over ? Theme.raised() : Theme.cardHover());
         Fonts.text(g, this.font, PLACES[this.place], x + 8, y + 7, TEXT, false);
         PixelIcons.NEXT.centered(g, x + w - 24, y, 20, 20, TEXT_DIM);
      } else {
         String[] notes = new String[PLACES.length];
         for (int i = 0; i < notes.length; i++) {
            notes[i] = note(i);
         }
         this.stageNav(g, PLACES, notes, this.place, x, y, 108, mx, my);
      }
      int vx = this.midX();
      int vy = this.viewY();
      int vw = this.midW();
      int vh = this.stripY() - 6 - vy;
      Look l = this.look.get();
      if (!Thumbs.draw(g, "scenery", vx, vy, vw, vh, () -> new Thumbs.Pixels(Scenery.day(192, 108), 192, 108))) {
         g.fill(vx, vy, vx + vw, vy + vh, Theme.sunken());
      }
      if (this.place < 4) {
         g.fill(vx, vy, vx + vw, vy + vh, 0x60000000);
         l.draw(g, l.file, vx, vy, vw, vh, 1.0F);
         this.menu(g, vx, vy, vw, vh);
      } else {
         this.inventory(g, l, vx, vy, vw, vh);
      }
      if (l.file.isEmpty()) {
         String none = fit(this.font, "Pick a picture below", vw - 12);
         int nw = Fonts.width(this.font, none) + 12;
         Draw.roundFill(g, vx + 6, vy + vh - 22, nw, 16, 5, Theme.fade(Theme.bg(), 0.9F));
         Fonts.text(g, this.font, none, vx + 12, vy + vh - 18, TEXT_DIM, false);
      }
      g.enableScissor(vx - 1, this.stripY(), vx + vw + 1, this.stripY() + STRIP);
      int all = this.stageRow(g, this.pictures, vx - 8, this.stripY() - (int)this.strip, vw + 16, my >= this.stripY() ? mx : -999, my);
      g.disableScissor();
      this.strip = Math.max(0, Math.min(this.strip, all - STRIP));
      Ui.scrollbar(g, vx + vw + 2, this.stripY(), STRIP, all, this.strip);
   }

   /** Roughly where the game's buttons stand. */
   private void menu(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      String[] buttons = switch (this.place) {
         case 0 -> new String[]{"Singleplayer", "Multiplayer", "Options"};
         case 1 -> new String[]{"Video Settings", "Controls", "Done"};
         case 2 -> new String[]{};
         default -> new String[]{"Back to Game", "Options", "Disconnect"};
      };
      if (this.place == 2) {
         String t = "Loading terrain...";
         Fonts.text(g, this.font, t, x + (w - Fonts.width(this.font, t)) / 2, y + h / 2 - 4, TEXT, true);
      }
      int bw = Math.min(110, w - 40);
      for (int i = 0; i < buttons.length; i++) {
         int by = y + h / 2 - 18 + i * 19;
         Draw.roundFill(g, x + (w - bw) / 2, by, bw, 15, 3, 0xB0201C2C);
         Fonts.text(g, this.font, buttons[i], x + (w - Fonts.width(this.font, buttons[i])) / 2, by + 4, TEXT, false);
      }
   }

   /** The picture as the panel of an inventory, with its slots. */
   private void inventory(GuiGraphicsExtractor g, Look l, int x, int y, int w, int h) {
      InventoryBackgrounds.Cfg c = InventoryBackgrounds.Cfg.get();
      float k = Math.min((h - 12) / 166.0F, (w - 12) / 176.0F);
      int pw = Math.round(176 * k);
      int ph = Math.round(166 * k);
      int px = x + (w - pw) / 2;
      int py = y + (h - ph) / 2;
      g.fill(x, y, x + w, y + h, 0x70000000);
      if (!l.draw(g, l.file, px, py, pw, ph, 1.0F)) {
         g.fill(px, py, px + pw, py + ph, 0xFFC6C6C6);
      }
      if (c.outline) {
         Draw.roundOutline(g, px - 1, py - 1, pw + 2, ph + 2, 2, 0xC0000000);
      }
      int shade = Math.round(c.slotShade * 2.55F) << 24;
      int size = Math.max(4, Math.round(16 * k));
      for (int row = 0; row < (this.place == 4 ? 4 : 7); row++) {
         for (int col = 0; col < 9; col++) {
            int sx = px + Math.round((8 + col * 18) * k);
            int sy = py + Math.round((this.place == 4 ? row == 3 ? 142 : 84 + row * 18 : row == 6 ? 142 : row < 3 ? 18 + row * 18 : 84 + (row - 3) * 18) * k);
            g.fill(sx, sy, sx + size, sy + size, shade);
         }
      }
      if (this.place == 4) {
         g.fill(px + Math.round(26 * k), py + Math.round(8 * k), px + Math.round(75 * k), py + Math.round(78 * k), shade);
      }
   }

   @Override
   protected boolean clickStage(double mx, double my, int button) {
      int to = this.narrow() ? Ui.in(mx, my, this.stageX, this.stageY, this.stageW - 4, 20) ? (this.place + 1) % PLACES.length : -1
         : this.stageNavAt(PLACES.length, this.stageX, this.stageY, 108, mx, my);
      if (to >= 0 && to != this.place) {
         go(this.parent, to, this::switchTo);
         return true;
      }
      if (my >= this.stripY() && this.pictures.contains(mx, my)) {
         this.pictures.click(mx, my);
         return true;
      }
      return false;
   }

   @Override
   protected boolean scrollStage(double mx, double my, double by) {
      this.strip -= by * STRIP / 2.0;
      return true;
   }
}
