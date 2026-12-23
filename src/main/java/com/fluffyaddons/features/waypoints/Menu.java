package com.fluffyaddons.features.waypoints;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.QuadBatch;
import com.fluffyaddons.core.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** What all the waypoint menus share: colours, the row of buttons at the bottom, the right-click list and dialogs. */
abstract class Menu extends Screen {
   static final int BUTTON = 20;
   static final int GAP = 8;
   static final int EDGE = 16;
   static final int FOOTER = 28;

   static final int SURFACE = 0xE6161222;
   static final int SUBTLE = 0x66100D19;
   static final int BORDER = 0xFF332C45;
   static final int BORDER_STRONG = 0xFF6F6390;
   static final int HOVER = 0x18E4DCFF;
   static final int SELECTED = 0x30E4DCFF;
   static final int TEXT = 0xFFF2EEF9;
   static final int DIM = 0xFFA9A1BA;
   static final int MUTED = 0xFF857D99;
   static final int YELLOW = 0xFFFFF080;
   static final int GREEN = 0xFF7ACB89;
   static final int ORANGE = 0xFFFFB060;
   static final int RED = 0xFFE47B7B;

   final Screen parent;
   final Popup popup = new Popup();
   final Waypoints feature = Waypoints.INSTANCE;
   final Library library = this.feature.library;
   final Prefs prefs = this.feature.prefs;

   /** A dialog draws its panel here; other menus leave the width at 0. */
   int px;
   int py;
   int pw;
   int ph;

   private String status = "";
   private int statusColor;
   private long statusUntil;

   Menu(String title, Screen parent) {
      super(Component.literal(title));
      this.parent = parent;
   }

   // ----- drawing -----

   static int accent() {
      return Theme.mix(Theme.accent(), 0xFFFFFFFF, 0.2F);
   }

   /** A panel's colour with the "Menu opacity" setting. */
   static int faded(int argb) {
      return (int)((argb >>> 24) * Waypoints.INSTANCE.prefs.all.menuOpacity) << 24 | argb & 0xFFFFFF;
   }

   static void click() {
      Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
   }

   static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean active, boolean hot, boolean selected) {
      int r = Math.min(Math.min(Theme.radius(), 6), h / 3);
      Draw.roundFill(g, x, y, w, h, r, !active ? 0xB0130F1C : hot ? 0xF02C2540 : 0xF0221D30);
      Draw.roundOutline(g, x, y, w, h, r, hot || selected ? accent() : 0xFF3B3350);
   }

   /** The background of lists that open over the menu. */
   static void box(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      g.fill(x, y, x + w, y + h, 0xFF161222);
      g.outline(x, y, w, h, BORDER);
   }

   static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      int r = Math.min(Theme.radius(), 6);
      Draw.roundFill(g, x, y, w, h, r, faded(SURFACE));
      Draw.roundOutline(g, x, y, w, h, r, BORDER);
   }

   static int clip(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int w, int color) {
      if (w <= 0) {
         return 0;
      }
      var shown = Language.getInstance().getVisualOrder(font.substrByWidth(text, w));
      g.text(font, shown, x, y, color, false);
      return font.width(shown);
   }

   int clip(GuiGraphicsExtractor g, String text, int x, int y, int w, int color) {
      if (w <= 0) {
         return 0;
      }
      String shown = this.font.width(text) <= w ? text : this.font.plainSubstrByWidth(text, Math.max(0, w - this.font.width("…"))) + "…";
      g.text(this.font, shown, x, y, color, false);
      return this.font.width(shown);
   }

   /** A small triangle: 0 up, 1 right, 2 down. */
   static void arrow(GuiGraphicsExtractor g, int cx, int cy, int way, boolean active, boolean hot) {
      arrow(g, cx, cy, way, !active ? MUTED : hot ? accent() : TEXT);
   }

   static void arrow(GuiGraphicsExtractor g, int cx, int cy, int way, int color) {
      QuadBatch b = QuadBatch.begin();
      for (int i = 0; i < 5; i++) {
         if (way == 1) {
            b.fill(cx - 2 + i, cy - 4 + i, cx - 1 + i, cy + 5 - i, color);
         } else {
            int y = way == 0 ? cy + 2 - i : cy - 2 + i;
            b.fill(cx - 4 + i, y, cx + 5 - i, y + 1, color);
         }
      }
      b.submit(g);
   }

   /** The frame around something being dragged, or around where it will land. */
   static void dashes(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, boolean dashed) {
      int color = accent();
      if (!dashed) {
         g.outline(x0, y0, x1 - x0, y1 - y0, color);
         return;
      }
      QuadBatch b = QuadBatch.begin();
      for (int x = x0; x < x1; x += 7) {
         b.fill(x, y0, Math.min(x + 4, x1), y0 + 1, color);
         b.fill(x, y1 - 1, Math.min(x + 4, x1), y1, color);
      }
      for (int y = y0; y < y1; y += 7) {
         b.fill(x0, y, x0 + 1, Math.min(y + 4, y1), color);
         b.fill(x1 - 1, y, x1, Math.min(y + 4, y1), color);
      }
      b.submit(g);
   }

   static boolean in(double mx, double my, int x, int y, int w, int h) {
      return mx >= x && mx < x + w && my >= y && my < y + h;
   }

   /** The small "i": explains the mouse and keys while the cursor is on it. */
   void info(GuiGraphicsExtractor g, int x, int y, int mx, int my, String title, String... rows) {
      boolean hot = in(mx, my, x, y, 11, 11);
      g.fill(x, y, x + 11, y + 11, hot ? 0xFF26343A : 0xFF1A1F24);
      g.outline(x, y, 11, 11, hot ? BORDER_STRONG : BORDER);
      g.text(this.font, "i", x + 5, y + 2, hot ? TEXT : DIM, false);
      if (!hot) {
         return;
      }
      int left = 0;
      int right = 0;
      for (int i = 0; i < rows.length; i += 2) {
         left = Math.max(left, this.font.width(rows[i]));
         right = Math.max(right, this.font.width(rows[i + 1]));
      }
      int w = Math.max(this.font.width(title), left + 12 + right) + 16;
      int h = rows.length / 2 * 12 + 30;
      float scale = Math.min(1, Math.min((this.width - 8F) / w, (this.height - 8F) / h));
      g.nextStratum();
      g.pose().pushMatrix();
      g.pose().translate(Math.clamp(mx + 8F, 4, Math.max(4, this.width - w * scale - 4)), Math.clamp(my + 8F, 4, Math.max(4, this.height - h * scale - 4)));
      g.pose().scale(scale, scale);
      box(g, 0, 0, w, h);
      g.text(this.font, title, 8, 7, accent(), false);
      g.fill(8, 18, w - 8, 19, 0x55FFFFFF);
      for (int i = 0; i < rows.length; i += 2) {
         g.text(this.font, rows[i], 8, 24 + i / 2 * 12, TEXT, false);
         g.text(this.font, rows[i + 1], 8 + left + 12, 24 + i / 2 * 12, DIM, false);
      }
      g.pose().popMatrix();
   }

   // ----- building -----

   Knob add(Knob k) {
      return this.addRenderableWidget(k);
   }

   EditBox field(int x, int y, int w, String value, String hint, int most) {
      EditBox box = new EditBox(this.font, x, y, w, BUTTON, Component.literal(hint));
      box.setMaxLength(most);
      box.setValue(value);
      box.moveCursorToStart(false);
      if (!hint.isEmpty()) {
         box.setHint(Component.literal(hint).withColor(MUTED & 0xFFFFFF));
      }
      return this.addRenderableWidget(box);
   }

   /** One button at the bottom. A width of 0 fits the text. */
   record Foot(Knob knob, int fixed) {
   }

   private int wide(Foot f, boolean icon, boolean tight) {
      int text = this.font.width(f.knob.getMessage());
      return f.fixed > 0 ? f.fixed : tight ? Math.max(36, text + 16) : Math.max(60, text + 16 + (icon && f.knob.icon != null ? 20 : 0));
   }

   private int sum(List<Foot> feet, boolean icon, boolean tight) {
      return feet.stream().mapToInt(f -> this.wide(f, icon, tight) + GAP).sum() - GAP;
   }

   /** Lays the buttons out at the bottom and returns how much room they take: one row, or two on a narrow screen. */
   int footer(List<Foot> feet, Foot last) {
      int lastW = this.wide(last, true, false);
      int room = this.width - EDGE * 2 - lastW - EDGE;
      boolean icon = this.sum(feet, true, false) <= room;
      boolean tight = !icon && this.sum(feet, false, false) > room;
      boolean two = tight && this.sum(feet, false, true) > room;
      int y = this.height - FOOTER;
      last.knob.setRectangle(lastW, BUTTON, this.width - EDGE - lastW, y);
      int x = EDGE;
      int row = two ? y - FOOTER : y;
      for (Foot f : feet) {
         int w = this.wide(f, icon, tight);
         if (row < y && x + w > this.width - EDGE) {
            x = EDGE;
            row = y;
         }
         if (!icon && f.fixed == 0) {
            f.knob.icon = null;
         }
         f.knob.setRectangle(w, BUTTON, x, row);
         this.add(f.knob);
         x += w + GAP;
      }
      this.add(last.knob);
      return two ? FOOTER * 2 : FOOTER;
   }

   static Foot foot(String label, Icon icon, Runnable run) {
      return new Foot(new Knob(0, 0, 0, label, run).icon(icon), 0);
   }

   void dialog(int w, int h) {
      this.pw = Math.min(w, this.width - 8);
      this.ph = h;
      this.px = (this.width - this.pw) / 2;
      this.py = Math.max(0, (this.height - this.ph) / 2);
   }

   /** A line that goes away by itself. */
   void say(String text, int color, long ms) {
      this.status = text;
      this.statusColor = color;
      this.statusUntil = System.currentTimeMillis() + ms;
   }

   String status() {
      return System.currentTimeMillis() < this.statusUntil ? this.status : "";
   }

   int statusColor() {
      return this.statusColor;
   }

   void go(Screen to) {
      this.minecraft.gui.setScreen(to);
   }

   // ----- what a menu fills in -----

   /** Drawn below the buttons. */
   abstract void paint(GuiGraphicsExtractor g, int mx, int my);

   /** Drawn over the buttons. */
   void over(GuiGraphicsExtractor g, int mx, int my) {
   }

   /** Before the buttons get the click. */
   boolean press(MouseButtonEvent e, boolean twice) {
      return false;
   }

   /** Before the buttons and text boxes get the key. */
   boolean key(KeyEvent e, boolean typing) {
      return false;
   }

   // ----- the screen -----

   @Override
   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float dt) {
      if (this.minecraft.level == null) {
         super.extractBackground(g, mx, my, dt);
         return;
      }
      double opacity = this.prefs.all.menuOpacity;
      g.fill(0, 0, this.width, this.height, opacity >= 1 ? 0xE0161222 : (int)(0x50 * opacity) << 24);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
      boolean open = this.popup.isOpen();
      int x = open ? -1 : mx;
      int y = open ? -1 : my;
      if (this.pw > 0) {
         g.fill(0, 0, this.width, this.height, 0x80000000);
         panel(g, this.px, this.py, this.pw, this.ph);
      }
      this.paint(g, x, y);
      super.extractRenderState(g, x, y, dt);
      this.over(g, x, y);
      if (open) {
         g.nextStratum();
         this.popup.draw(g, this.font, mx, my);
      }
   }

   @Override
   public final boolean mouseClicked(MouseButtonEvent e, boolean twice) {
      if (this.popup.isOpen()) {
         this.popup.click(e.x(), e.y());
         return true;
      }
      if (this.press(e, twice)) {
         return true;
      }
      if (super.mouseClicked(e, twice)) {
         return true;
      }
      this.setFocused(null);
      return false;
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      return this.popup.isOpen() ? this.popup.drag(e.y()) : super.mouseDragged(e, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      this.popup.release();
      return super.mouseReleased(e);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      if (this.popup.isOpen()) {
         this.popup.wheel(sy);
         return true;
      }
      return this.wheel(mx, my, sy) || super.mouseScrolled(mx, my, sx, sy);
   }

   boolean wheel(double mx, double my, double by) {
      return false;
   }

   @Override
   public final boolean keyPressed(KeyEvent e) {
      if (this.popup.isOpen()) {
         this.popup.key(e.key());
         return true;
      }
      return this.key(e, Keys.typing(this)) || super.keyPressed(e) || this.feature.putAway(this, e);
   }

   @Override
   public void onClose() {
      this.go(this.parent);
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   static List<Foot> feet(Foot... feet) {
      return new ArrayList<>(List.of(feet));
   }
}
