package com.fluffyaddons.core.ui;

import com.fluffyaddons.core.util.Keys;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Base for the mod's own windows: one panel in the middle of the screen with the shared title bar (see {@link Ui}).
 * A window draws itself in {@link #draw} with the pieces below, and each piece says there what a click on it does, so
 * the place of a button is written down only once.
 */
public abstract class WindowScreen extends FluffyBaseScreen {
   protected final Screen parent;
   private final int wantW;
   private final int wantH;
   /** The window on screen. */
   protected int x;
   protected int y;
   protected int w;
   protected int h;
   /** The mouse, far away while something else is on top. */
   protected int mx;
   protected int my;
   protected float dt;
   private long lastFrame = System.nanoTime();
   private final List<Hit> hits = new ArrayList<>();
   /** Clicks outside this box don't count (the scroll area being drawn). */
   private int[] clip;
   private DoubleConsumer dragX;
   private DoubleConsumer dragY;
   private Popup popup;
   private String tip;
   private final Map<Object, Float> anims = new HashMap<>();
   private final List<Scroll> scrolls = new ArrayList<>();
   private EditBox search;

   private record Hit(int x, int y, int w, int h, IntConsumer run) {
      boolean over(double mx, double my) {
         return Ui.in(mx, my, this.x, this.y, this.w, this.h);
      }
   }

   /** A list or box over the window; a click beside it closes it. */
   protected abstract static class Popup {
      protected int x;
      protected int y;
      protected int w;
      protected int h;

      protected abstract void draw(WindowScreen s, GuiGraphicsExtractor g, int mx, int my);

      protected void click(double mx, double my) {
      }

      protected void drag(double mx, double my) {
      }

      protected void release() {
      }

      protected boolean typing() {
         return false;
      }

      protected void type(CharacterEvent e) {
      }

      protected void key(KeyEvent e) {
      }

      protected void scroll(double by) {
      }
   }

   /** A list that is longer than its box; it glides to where the wheel sends it. */
   public static final class Scroll {
      private double at;
      private double to;
      private int content;
      private int[] box = {0, 0, 0, 0};

      public void top() {
         this.at = this.to = 0.0;
      }

      /** Scrolls so that y to y + h (in the content) is in view. */
      public void show(int y, int h) {
         if (y < this.to) {
            this.to = y;
         } else if (y + h > this.to + this.box[3]) {
            this.to = y + h - this.box[3];
         }
      }

      private void clamp() {
         double max = Math.max(0, this.content - this.box[3]);
         this.to = Math.max(0.0, Math.min(this.to, max));
         this.at = Math.max(0.0, Math.min(this.at, max));
      }

      public int offset() {
         return (int)Math.round(this.at);
      }
   }

   protected WindowScreen(String title, Screen parent, int w, int h) {
      super(Component.literal(title), parent);
      this.parent = parent;
      this.wantW = w;
      this.wantH = h;
   }

   /** What's in the window, under the title bar ({@link #top()}). */
   protected abstract void draw(GuiGraphicsExtractor g);

   /** Small text beside the title, or "". */
   protected String sub() {
      return "";
   }

   protected String heading() {
      return this.title.getString();
   }

   /** Called when the window closes. */
   protected void save() {
   }

   @Override
   protected void init() {
      this.w = Math.min(this.wantW, this.width - 12);
      this.h = Math.min(this.wantH, this.height - 12);
      this.x = (this.width - this.w) / 2;
      this.y = (this.height - this.h) / 2;
      this.popup = null;
   }

   protected int top() {
      return this.y + Ui.HEAD;
   }

   protected int left() {
      return this.x + Ui.PAD;
   }

   protected int right() {
      return this.x + this.w - Ui.PAD;
   }

   protected int bottom() {
      return this.y + this.h - Ui.PAD;
   }

   // ---------------------------------------------------------------- pieces

   protected boolean over(int x, int y, int w, int h) {
      return Ui.in(this.mx, this.my, x, y, w, h) && (this.clip == null || Ui.in(this.mx, this.my, this.clip[0], this.clip[1], this.clip[2], this.clip[3]));
   }

   /** Runs something when this box is clicked with the left button. */
   protected void hit(int x, int y, int w, int h, Runnable run) {
      this.hitAny(x, y, w, h, b -> {
         if (b == 0) {
            run.run();
         }
      });
   }

   /** Keeps clicks on a panel from reaching what lies under it. Call before drawing what's in the panel. */
   protected void block(int x, int y, int w, int h) {
      this.hits.add(new Hit(x, y, w, h, b -> {
      }));
   }

   /** Like {@link #hit} for every mouse button (0 left, 1 right, 2 middle). */
   protected void hitAny(int x, int y, int w, int h, IntConsumer run) {
      if (this.clip != null) {
         int x1 = Math.min(x + w, this.clip[0] + this.clip[2]);
         int y1 = Math.min(y + h, this.clip[1] + this.clip[3]);
         x = Math.max(x, this.clip[0]);
         y = Math.max(y, this.clip[1]);
         w = x1 - x;
         h = y1 - y;
         if (w <= 0 || h <= 0) {
            return;
         }
      }
      this.hits.add(new Hit(x, y, w, h, run));
   }

   /** Moves a value (0-1) toward on (1) or off (0), for fades that belong to key. */
   protected float anim(Object key, boolean on, float speed) {
      Float v = this.anims.get(key);
      float now = v == null ? on ? 1.0F : 0.0F : v;
      float to = on ? 1.0F : 0.0F;
      now += (to - now) * Theme.lerp(this.dt, speed);
      if (Math.abs(to - now) < 0.005F) {
         now = to;
      }
      if (v == null || v != now) {
         this.anims.put(key, now);
      }
      return now;
   }

   protected void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
      Fonts.text(g, this.font, s, x, y, color, false);
   }

   protected void fit(GuiGraphicsExtractor g, String s, int x, int y, int w, int color) {
      Fonts.text(g, this.font, FluffyScreen.fit(this.font, s, w), x, y, color, false);
   }

   protected void rightText(GuiGraphicsExtractor g, String s, int right, int y, int color) {
      Fonts.text(g, this.font, s, right - Fonts.width(this.font, s), y, color, false);
   }

   protected void centerText(GuiGraphicsExtractor g, String s, int x, int y, int w, int color) {
      String t = FluffyScreen.fit(this.font, s, w);
      Fonts.text(g, this.font, t, x + (w - Fonts.width(this.font, t)) / 2, y, color, false);
   }

   /** A small heading over a group. */
   protected void label(GuiGraphicsExtractor g, String s, int x, int y) {
      Fonts.text(g, this.font, s, x, y, FluffyScreen.ACCENT, false);
   }

   protected void card(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      Draw.roundFill(g, x, y, w, h, Theme.radius(), Theme.card());
   }

   /** An item at any size (16 is its own). */
   public static void item(GuiGraphicsExtractor g, ItemStack stack, int x, int y, float size) {
      if (stack.isEmpty()) {
         return;
      }
      g.pose().pushMatrix();
      g.pose().translate(x, y);
      g.pose().scale(size / 16.0F, size / 16.0F);
      g.item(stack, 0, 0);
      g.pose().popMatrix();
   }

   /** A square with an item in it; stack may be null. */
   protected void slot(GuiGraphicsExtractor g, int x, int y, int size, ItemStack stack) {
      boolean over = stack != null && !stack.isEmpty() && this.over(x, y, size, size);
      Draw.roundFill(g, x, y, size, size, Math.min(Theme.radius(), Math.max(3, size / 7)), over ? Theme.raised() : Theme.card());
      if (stack != null) {
         float in = Math.max(16.0F, size * 0.68F);
         int at = Math.round((size - in) / 2.0F);
         item(g, stack, x + at, y + at, in);
      }
   }

   /** Small text beside a value on the right; 13 high. */
   protected void pair(GuiGraphicsExtractor g, int x, int y, int w, String name, String value, int color) {
      this.fit(g, name, x, y, w - Fonts.width(this.font, value) - 6, FluffyScreen.TEXT_DIM);
      this.rightText(g, value, x + w, y, color);
   }

   /** How much of something is done (0-1); 3 high. */
   protected static void progress(GuiGraphicsExtractor g, int x, int y, int w, double part, int color) {
      Draw.roundFill(g, x, y, w, 3, 1, Theme.sunken());
      int f = (int)Math.round(w * Math.max(0.0, Math.min(1.0, part)));
      if (f > 0) {
         Draw.roundFill(g, x, y, f, 3, 1, color);
      }
   }

   protected void button(GuiGraphicsExtractor g, int x, int y, int w, int h, String text, PixelIcons icon, boolean primary, Runnable run) {
      Ui.button(g, this.font, x, y, w, h, text, icon, this.over(x, y, w, h), primary);
      this.hit(x, y, w, h, run);
   }

   /** Width a button needs for its text. */
   protected int buttonW(String text, PixelIcons icon) {
      return Fonts.width(this.font, text) + 18 + (icon == null ? 0 : icon.w + 5);
   }

   protected void icon(GuiGraphicsExtractor g, int x, int y, int size, PixelIcons icon, String tip, boolean filled, Runnable run) {
      boolean over = this.over(x, y, size, size);
      Ui.iconButton(g, x, y, size, icon, over, filled);
      if (over && tip != null) {
         this.tip = tip;
      }
      this.hit(x, y, size, size, run);
   }

   /** Shows a line at the mouse this frame. */
   protected void tip(String s) {
      this.tip = s;
   }

   /** A choice bar at its own width when w is 0. Returns its width. */
   protected int seg(GuiGraphicsExtractor g, int x, int y, int w, int h, String[] options, int selected, IntConsumer pick) {
      int sw = w > 0 ? w : Ui.segWidth(this.font, options);
      boolean over = this.over(x, y, sw, h);
      Ui.seg(g, this.font, x, y, sw, h, options, selected, over ? this.mx : -999, this.my);
      this.hit(x, y, sw, h, () -> {
         int i = Ui.segAt(this.font, x, y, sw, h, options, this.clickX, this.clickY);
         if (i >= 0) {
            pick.accept(i);
         }
      });
      return sw;
   }

   protected void nav(GuiGraphicsExtractor g, int x, int y, int w, int h, String text, boolean selected, Runnable run) {
      Ui.nav(g, this.font, x, y, w, h, text, selected, this.anim("nav" + text, this.over(x, y, w, h), 18.0F));
      this.hit(x, y, w, h, run);
   }

   /** Name on the left, switch on the right; 20 high. */
   protected void toggle(GuiGraphicsExtractor g, int x, int y, int w, String text, boolean on, Consumer<Boolean> set) {
      this.fit(g, text, x, y + 7, w - Theme.SWITCH_W - 8, FluffyScreen.TEXT);
      Theme.toggle(g, x + w - Theme.SWITCH_W, y + 5, this.anim("sw" + text, on, 16.0F));
      this.hit(x, y, w, 20, () -> set.accept(!on));
   }

   /** Name and value over a slider; 26 high. */
   protected void slider(GuiGraphicsExtractor g, int x, int y, int w, String text, String value, double min, double max, double step, DoubleSupplier get, DoubleConsumer set) {
      int vw = Fonts.width(this.font, value);
      this.fit(g, text, x, y + 3, w - vw - 8, FluffyScreen.TEXT);
      Fonts.text(g, this.font, value, x + w - vw, y + 3, FluffyScreen.ACCENT, false);
      Theme.slider(g, x, y + 15, w, (get.getAsDouble() - min) / (max - min), this.over(x, y, w, 26) ? 1.0F : 0.0F);
      this.hit(x, y, w, 25, () -> {
         this.dragX = m -> {
            double v = min + (max - min) * Math.max(0.0, Math.min(1.0, (m - x - 3.5) / (w - 7.0)));
            set.accept(step > 0.0 ? Math.max(min, Math.min(max, Math.round(v / step) * step)) : v);
         };
         this.dragX.accept(this.clickX);
      });
   }

   /** Name on the left, the picked choice in a button on the right that opens the list; 20 high. */
   protected void choice(GuiGraphicsExtractor g, int x, int y, int w, String text, String[] options, int selected, IntConsumer pick) {
      String v = selected >= 0 && selected < options.length ? Draw.title(options[selected]) : "Custom";
      int lw = text.isEmpty() ? 0 : Fonts.width(this.font, text) + 8;
      int bw = text.isEmpty() ? w : Math.min(Math.max(w / 2, w - lw), Fonts.width(this.font, v) + 26);
      if (!text.isEmpty()) {
         this.fit(g, text, x, y + 7, w - bw - 8, FluffyScreen.TEXT);
      }
      int bx = x + w - bw;
      boolean over = this.over(bx, y + 2, bw, 17);
      Theme.button(g, bx, y + 2, bw, 17, over ? 1.0F : 0.0F, false);
      this.fit(g, v, bx + 7, y + 7, bw - 22, FluffyScreen.TEXT);
      PixelIcons.DOWN.draw(g, bx + bw - 12, y + 9, FluffyScreen.TEXT_DIM);
      this.hit(bx, y + 2, bw, 17, () -> this.openList(bx, y + 21, Math.max(bw, 90), options, selected, pick));
   }

   /** A swatch that opens the color picker. */
   protected void color(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean chroma, IntSupplier get, IntConsumer set) {
      Draw.roundFill(g, x, y, w, h, Math.min(Theme.radius(), 4), Palette.argb(get.getAsInt()));
      if (this.over(x, y, w, h)) {
         Draw.roundOutline(g, x - 1, y - 1, w + 2, h + 2, Math.min(Theme.radius(), 4) + 1, 0x90FFFFFF);
      }
      this.hit(x, y, w, h, () -> this.openColor(x + w, y + h + 3, chroma, get, set));
   }

   /** Starts a scroll area; returns the y its content starts at. Finish it with {@link #endScroll}. */
   protected int beginScroll(GuiGraphicsExtractor g, Scroll s, int x, int y, int w, int h) {
      s.box = new int[]{x, y, w, h};
      s.clamp();
      s.at = Math.abs(s.to - s.at) < 0.4 ? s.to : s.at + (s.to - s.at) * Theme.lerp(this.dt, 20.0F);
      this.scrolls.add(s);
      this.clip = s.box;
      g.enableScissor(x, y, x + w, y + h);
      return y - s.offset();
   }

   protected void endScroll(GuiGraphicsExtractor g, Scroll s, int contentH) {
      g.disableScissor();
      this.clip = null;
      s.content = contentH;
      Ui.scrollbar(g, s.box[0] + s.box[2] + 3, s.box[1], s.box[3], contentH, s.at);
   }

   // ---- text boxes

   /** A text box; call in {@link #init}, then show it with {@link #field}. */
   protected EditBox box(String hint, String value, int max, Consumer<String> changed) {
      EditBox b = new EditBox(this.font, 0, 0, 100, 12, Component.literal(hint));
      b.setHint(Component.literal(hint).withStyle(st -> st.withColor(FluffyScreen.TEXT_DIM & 0xFFFFFF)));
      b.setBordered(false);
      b.setMaxLength(max);
      b.setValue(value);
      b.setResponder(changed);
      this.addWidget(b);
      return b;
   }

   /** The search box at the right of the title bar. */
   protected EditBox searchBox(String hint, String value, Consumer<String> changed) {
      this.search = this.box(hint, value, 80, changed);
      return this.search;
   }

   protected void field(GuiGraphicsExtractor g, EditBox b, int x, int y, int w, int h) {
      this.field(g, b, x, y, w, h, false);
   }

   /** A text box with a magnifier, for searches outside the title bar. */
   protected void searchField(GuiGraphicsExtractor g, EditBox b, int x, int y, int w, int h) {
      this.field(g, b, x, y, w, h, true);
   }

   private void field(GuiGraphicsExtractor g, EditBox b, int x, int y, int w, int h, boolean search) {
      if (search) {
         Ui.search(g, x, y, w, h, b.isFocused());
      } else {
         FluffyScreen.field(g, x, y, w, h, b.isFocused());
      }
      int in = search ? 20 : 7;
      b.setX(x + in);
      b.setY(y + (h - 8) / 2 + (h % 2 == 0 ? 0 : 1));
      if (b.getWidth() != w - in - 6) {
         // The box shows the part of the text around the cursor, worked out for its old width.
         b.setWidth(w - in - 6);
         b.setCursorPosition(b.getCursorPosition());
         b.setHighlightPos(b.getCursorPosition());
      }
      b.extractRenderState(g, this.mx, this.my, 0.0F);
      this.hitAny(x, y, w, h, btn -> {
         this.setFocused(b);
         b.setFocused(true);
         if (btn == 1) {
            b.setValue("");
         } else if (this.clickEvent != null) {
            b.mouseClicked(this.clickEvent, this.clickDouble);
         }
      });
   }

   // ---- popups

   protected void open(Popup p) {
      this.popup = p;
   }

   protected void closePopup() {
      if (this.popup != null) {
         this.popup.release();
      }
      this.popup = null;
      this.minecraft.textInputManager().stopTextInput(this);
   }

   protected boolean popupOpen() {
      return this.popup != null;
   }

   protected void openList(int x, int y, int w, String[] options, int selected, IntConsumer pick) {
      int rows = Math.min(options.length, Math.max(4, (this.height - 20) / 16));
      Popup p = new Popup() {
         private int first = Math.max(0, Math.min(options.length - rows, selected - rows / 2));

         @Override
         protected void draw(WindowScreen s, GuiGraphicsExtractor g, int mx, int my) {
            Draw.roundFill(g, this.x, this.y, this.w, this.h, Math.min(Theme.radius(), 7), Theme.card());
            Draw.roundOutline(g, this.x, this.y, this.w, this.h, Math.min(Theme.radius(), 7), Theme.line());
            for (int k = 0; k < rows; k++) {
               int i = this.first + k;
               int iy = this.y + 2 + k * 16;
               boolean over = Ui.in(mx, my, this.x, iy, this.w, 16);
               if (over) {
                  Draw.roundFill(g, this.x + 2, iy, this.w - 4, 16, Math.min(Theme.radius(), 4), Theme.raised());
               }
               s.fit(g, Draw.title(options[i]), this.x + 8, iy + 5, this.w - 26, over || i == selected ? FluffyScreen.TEXT : FluffyScreen.TEXT_DIM);
               if (i == selected) {
                  PixelIcons.CHECK.draw(g, this.x + this.w - 14, iy + 5, FluffyScreen.ACCENT);
               }
            }
         }

         @Override
         protected void click(double mx, double my) {
            int k = (int)Math.floor((my - this.y - 2) / 16);
            if (k >= 0 && k < rows) {
               WindowScreen.this.closePopup();
               pick.accept(this.first + k);
            }
         }

         @Override
         protected void scroll(double by) {
            this.first = Math.max(0, Math.min(options.length - rows, this.first - (int)Math.signum(by) * 2));
         }
      };
      p.w = w;
      p.h = rows * 16 + 4;
      this.putPopup(p, x, y);
   }

   /** Opens the color picker with its right edge at right. */
   protected void openColor(int right, int y, boolean chroma, IntSupplier get, IntConsumer set) {
      ColorPane pane = new ColorPane(chroma, get, set);
      pane.w = 170;
      Popup p = new Popup() {
         @Override
         protected void draw(WindowScreen s, GuiGraphicsExtractor g, int mx, int my) {
            Draw.roundFill(g, this.x, this.y, this.w, this.h, Math.min(Theme.radius(), 8), Theme.card());
            Draw.roundOutline(g, this.x, this.y, this.w, this.h, Math.min(Theme.radius(), 8), Theme.line());
            pane.x = this.x + 8;
            pane.y = this.y + 8;
            pane.draw(g, s.font, mx, my);
         }

         @Override
         protected void click(double mx, double my) {
            pane.click(mx, my);
            if (pane.typing()) {
               WindowScreen.this.minecraft.textInputManager().startTextInput(WindowScreen.this);
            }
         }

         @Override
         protected void drag(double mx, double my) {
            pane.drag(mx, my);
         }

         @Override
         protected void release() {
            pane.release();
         }

         @Override
         protected boolean typing() {
            return pane.typing();
         }

         @Override
         protected void type(CharacterEvent e) {
            pane.type(e.codepoint());
         }

         @Override
         protected void key(KeyEvent e) {
            pane.key(e);
         }
      };
      p.w = pane.w + 16;
      p.h = pane.height() + 16;
      this.putPopup(p, right - p.w, y);
   }

   /** Asks before something that can't be undone. */
   protected void confirm(String title, String text, String yes, Runnable run) {
      int w = Math.min(200, this.width - 20);
      java.util.List<String> lines = Ui.wrap(this.font, text, w - 24, 6);
      Popup p = new Popup() {
         @Override
         protected void draw(WindowScreen s, GuiGraphicsExtractor g, int mx, int my) {
            Theme.shadow(g, this.x, this.y, this.w, this.h, Theme.radius() + 2);
            Draw.roundFill(g, this.x, this.y, this.w, this.h, Theme.radius() + 2, Theme.bg());
            Draw.roundOutline(g, this.x, this.y, this.w, this.h, Theme.radius() + 2, Theme.line());
            Fonts.title(g, s.font, FluffyScreen.fit(s.font, title, this.w - 24), this.x + 12, this.y + 12, 1.1F, FluffyScreen.TEXT);
            for (int i = 0; i < lines.size(); i++) {
               s.text(g, lines.get(i), this.x + 12, this.y + 28 + i * 11, FluffyScreen.TEXT_DIM);
            }
            int bw = (this.w - 28) / 2;
            int by = this.y + this.h - 31;
            Ui.button(g, s.font, this.x + 12, by, bw, 19, "Cancel", null, Ui.in(mx, my, this.x + 12, by, bw, 19), false);
            boolean over = Ui.in(mx, my, this.x + 16 + bw, by, bw, 19);
            Draw.roundFill(g, this.x + 16 + bw, by, bw, 19, Math.min(Theme.radius(), 9), over ? 0xFFD64560 : 0xFFC1354E);
            s.centerText(g, yes, this.x + 16 + bw, by + 6, bw, 0xFFFFFFFF);
         }

         @Override
         protected void click(double mx, double my) {
            int bw = (this.w - 28) / 2;
            int by = this.y + this.h - 31;
            if (Ui.in(mx, my, this.x + 12, by, bw, 19)) {
               WindowScreen.this.closePopup();
            } else if (Ui.in(mx, my, this.x + 16 + bw, by, bw, 19)) {
               WindowScreen.this.closePopup();
               run.run();
            }
         }
      };
      p.w = w;
      p.h = 28 + lines.size() * 11 + 6 + 31;
      this.putPopup(p, (this.width - p.w) / 2, (this.height - p.h) / 2);
   }

   /** Opens a list or box near a place, kept on the screen. */
   protected void putPopup(Popup p, int x, int y, int w, int h) {
      p.w = w;
      p.h = h;
      this.putPopup(p, x, y);
   }

   private void putPopup(Popup p, int x, int y) {
      p.x = Math.max(4, Math.min(x, this.width - 4 - p.w));
      p.y = Math.max(4, Math.min(y, this.height - 4 - p.h));
      this.open(p);
   }

   // ---------------------------------------------------------------- frame

   /** The tint behind the window. */
   protected void drawBehind(GuiGraphicsExtractor g) {
      Theme.dim(g, this.width, this.height);
   }

   @Override
   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      long now = System.nanoTime();
      this.dt = Math.min(0.1F, (now - this.lastFrame) / 1.0E9F);
      this.lastFrame = now;
      Theme.refresh();
      this.drawBehind(g);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
      boolean covered = this.popup != null;
      this.mx = covered || this.dragX != null || this.dragY != null ? -9999 : mouseX;
      this.my = covered || this.dragX != null || this.dragY != null ? -9999 : mouseY;
      this.hits.clear();
      this.scrolls.clear();
      this.clip = null;
      this.tip = null;
      this.drawFrame(g);
      super.extractRenderState(g, this.mx, this.my, partialTick);
      this.draw(g);
      if (this.popup != null) {
         g.nextStratum();
         this.popup.draw(this, g, mouseX, mouseY);
      }
      if (this.tip != null) {
         g.nextStratum();
         int tw = Fonts.width(this.font, this.tip) + 12;
         int tx = Math.max(4, Math.min(this.width - tw - 4, mouseX - tw / 2));
         int ty = mouseY + 30 > this.height ? mouseY - 20 : mouseY + 12;
         Theme.popup(g, tx, ty, tw, 16);
         Fonts.text(g, this.font, this.tip, tx + 6, ty + 5, FluffyScreen.TEXT, false);
      }
   }

   /** Where the title bar's right side ends for a window's own buttons (left of the search box). */
   protected int headRight;

   /** The window and its title bar. */
   protected void drawFrame(GuiGraphicsExtractor g) {
      Theme.panel(g, this.x, this.y, this.w, this.h);
      this.drawHead(g);
   }

   /** Whether the title bar has a back button instead of the cat. */
   protected boolean back() {
      return this.parent != null;
   }

   protected void drawHead(GuiGraphicsExtractor g) {
      boolean back = this.back();
      Ui.head(g, this.font, this.x, this.y, this.heading(), this.sub(), back, this.mx, this.my);
      if (back) {
         this.hit(this.x + Ui.PAD, this.y + 9, Ui.ICON, Ui.ICON, this::onClose);
      }
      this.headRight = this.right();
      if (this.search != null) {
         int sw = Math.min(130, this.w / 3);
         this.field(g, this.search, this.headRight - sw, this.y + 9, sw, 19, true);
         this.headRight -= sw + 6;
      }
   }

   // ---------------------------------------------------------------- input

   protected double clickX;
   protected double clickY;
   private MouseButtonEvent clickEvent;
   private boolean clickDouble;

   protected boolean doubleClick() {
      return this.clickDouble;
   }

   /** Drags follow the mouse up and down until the button is let go. */
   protected void dragVertical(DoubleConsumer d) {
      this.dragY = d;
   }

   protected void dragHorizontal(DoubleConsumer d) {
      this.dragX = d;
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
      this.clickX = e.x();
      this.clickY = e.y();
      this.clickEvent = e;
      this.clickDouble = doubleClick;
      if (this.popup != null) {
         Popup p = this.popup;
         if (Ui.in(e.x(), e.y(), p.x, p.y, p.w, p.h)) {
            p.click(e.x(), e.y());
         } else {
            this.closePopup();
         }
         return true;
      }
      if (this.getFocused() instanceof EditBox b) {
         b.setFocused(false);
         this.setFocused(null);
      }
      for (int i = this.hits.size() - 1; i >= 0; i--) {
         Hit hit = this.hits.get(i);
         if (hit.over(e.x(), e.y())) {
            hit.run.accept(Keys.button(e));
            return true;
         }
      }
      return false;
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      if (this.popup != null) {
         this.popup.drag(e.x(), e.y());
         return true;
      }
      if (this.dragX != null || this.dragY != null) {
         if (this.dragX != null) {
            this.dragX.accept(e.x());
         }
         if (this.dragY != null) {
            this.dragY.accept(e.y());
         }
         return true;
      }
      return super.mouseDragged(e, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      this.dragX = null;
      this.dragY = null;
      if (this.popup != null) {
         this.popup.release();
      }
      return super.mouseReleased(e);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      if (this.popup != null) {
         this.popup.scroll(sy);
         return true;
      }
      for (Scroll s : this.scrolls) {
         if (Ui.in(mx, my, s.box[0], s.box[1], s.box[2] + 6, s.box[3])) {
            s.to -= sy * 28.0;
            s.clamp();
            return true;
         }
      }
      return super.mouseScrolled(mx, my, sx, sy);
   }

   @Override
   public boolean charTyped(CharacterEvent e) {
      if (this.popup != null && this.popup.typing()) {
         this.popup.type(e);
         return true;
      }
      return super.charTyped(e);
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      if (this.popup != null) {
         if (this.popup.typing()) {
            this.popup.key(e);
         } else if (e.key() == InputConstants.KEY_ESCAPE) {
            this.closePopup();
         }
         return true;
      }
      return super.keyPressed(e);
   }

   @Override
   public void removed() {
      this.minecraft.textInputManager().stopTextInput(this);
      this.save();
      super.removed();
   }

   @Override
   public void onClose() {
      this.minecraft.gui.setScreen(this.parent);
   }
}
