package com.fluffyaddons.core.ui;

import com.fluffyaddons.core.util.Keys;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Full-screen picker for something you wear: a page of your own character wearing each choice, its name above and a
 * Select button below, page arrows in the middle of the top bar and round-up buttons at its right. Only the page you
 * look at is drawn.
 */
public abstract class WardrobeScreen extends FluffyBaseScreen {
   private static final float DEG = (float)(Math.PI / 180.0);
   private static final int BAR = 20;
   private static final int GAP = 8;
   protected static final int BTN = 18;

   protected final Screen parent;
   private int page;
   private int cols = 4;
   private int rows = 1;
   private int cardW;
   private int cardH;
   private int left;
   private int top;
   /** Page slide: 1 = just turned (new page still off to the side), 0 = settled. */
   private float slide;
   private int slideDir = 1;
   private float[] hover = new float[0];
   /** Extra turn from dragging, shared by all models so they can be compared. */
   private float spin;
   private boolean spinning;
   private long lastFrame = System.nanoTime();
   private float dt;
   private final List<Button> buttons = new ArrayList<>();
   private String tip;
   private int tipX;
   private int tipY;
   private boolean placed;

   private record Button(int x, int y, int w, int h, Runnable run) {
      boolean over(double mx, double my) {
         return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
      }
   }

   protected WardrobeScreen(String title, Screen parent) {
      super(Component.literal(title), parent);
      this.parent = parent;
   }

   // ---------------- what a wardrobe fills in ----------------

   /** How many cards there are, on all pages together. */
   protected abstract int count();

   protected abstract String name(int i);

   /** Whether this is the one you're wearing now. */
   protected abstract boolean selected(int i);

   protected abstract void select(int i);

   /** Puts choice i on the model. Return a short note to show instead of the model (still loading, failed), or null. */
   protected abstract String dress(int i, AvatarRenderState s);

   /** The plain settings list behind the gear. */
   public abstract Screen settings();

   /** Takes off what you're wearing. */
   protected abstract void takeOff();

   protected abstract boolean wearing();

   /** Body turn of an idle model in degrees: 0 = seen from behind, 180 = from the front. */
   protected float facing() {
      return 0.0F;
   }

   /** Shows only the head and shoulders. */
   protected boolean headOnly() {
      return false;
   }

   protected int maxRows() {
      return 1;
   }

   /** Narrowest a card may get, which decides how many fit on a page. */
   protected int minCard() {
      return 118;
   }

   /** Draws the card's own content instead of a model (e.g. an "add" card). */
   protected boolean drawSpecial(GuiGraphicsExtractor g, int i, int x, int y, int w, int h, float hover) {
      return false;
   }

   protected String selectLabel(int i) {
      return this.selected(i) ? "Wearing" : "Select";
   }

   /** Extra square buttons beside Select, right to left, added with {@link #icon}. */
   protected int extras(GuiGraphicsExtractor g, int i, int right, int y, int mx, int my) {
      return 0;
   }

   /** Extra buttons in the top bar, right to left from x. Returns the new x. */
   protected int barIcons(GuiGraphicsExtractor g, int x, int y, int mx, int my) {
      return x;
   }

   protected void save() {
   }

   // ---------------- layout ----------------

   @Override
   protected void init() {
      int w = Math.min(this.width - 24, 760);
      this.cols = Math.max(2, Math.min(5, (w + GAP) / (this.minCard() + GAP)));
      if (this.maxRows() == 1) {
         this.cols = Math.min(4, this.cols);
      }
      this.cardW = Math.min(170, (w - GAP * (this.cols - 1)) / this.cols);
      this.left = (this.width - this.cardW * this.cols - GAP * (this.cols - 1)) / 2;
      int room = this.height - (BAR + 18) - 12;
      this.rows = Math.max(1, Math.min(this.maxRows(), (room + GAP) / (116 + GAP)));
      this.cardH = Math.min(this.maxRows() == 1 ? 300 : 190, (room - GAP * (this.rows - 1)) / this.rows);
      this.top = BAR + 18 + (room - this.cardH * this.rows - GAP * (this.rows - 1)) / 2;
      this.hover = new float[this.perPage()];
      if (!this.placed) {
         // Open on the page with the one you're wearing.
         this.placed = true;
         for (int i = 0; i < this.count(); i++) {
            if (this.selected(i)) {
               this.page = i / this.perPage();
               break;
            }
         }
      }
      this.page = Math.max(0, Math.min(this.page, this.pages() - 1));
   }

   private int perPage() {
      return this.cols * this.rows;
   }

   private int pages() {
      return Math.max(1, (this.count() + this.perPage() - 1) / this.perPage());
   }

   private void turn(int dir) {
      int n = this.pages();
      if (n < 2) {
         return;
      }
      this.page = Math.floorMod(this.page + dir, n);
      this.slideDir = dir;
      this.slide = Theme.get().animations ? 1.0F : 0.0F;
   }

   /** Turns to the page with this card. */
   protected void show(int i) {
      int p = Math.max(0, Math.min(this.pages() - 1, i / Math.max(1, this.perPage())));
      if (p != this.page) {
         this.slideDir = p > this.page ? 1 : -1;
         this.page = p;
         this.slide = Theme.get().animations ? 1.0F : 0.0F;
      }
   }

   // ---------------- drawing ----------------

   @Override
   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      long now = System.nanoTime();
      this.dt = Math.min(0.1F, (now - this.lastFrame) / 1.0E9F);
      this.lastFrame = now;
      Theme.refresh();
      Theme.dim(g, this.width, this.height);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      super.extractRenderState(g, mx, my, partialTick);
      this.buttons.clear();
      this.tip = null;
      if (this.page >= this.pages()) {
         this.page = this.pages() - 1;
      }
      this.slide += (0.0F - this.slide) * Theme.lerp(this.dt, 14.0F);
      if (this.slide < 0.004F) {
         this.slide = 0.0F;
      }
      this.drawBar(g, mx, my);
      int shift = Math.round(this.slide * 60.0F) * this.slideDir;
      int first = this.page * this.perPage();
      for (int k = 0; k < this.perPage() && first + k < this.count(); k++) {
         int x = this.left + (k % this.cols) * (this.cardW + GAP) + shift;
         int y = this.top + (k / this.cols) * (this.cardH + GAP);
         boolean over = !this.spinning && mx >= x && mx < x + this.cardW && my >= y && my < y + this.cardH;
         this.hover[k] += ((over ? 1.0F : 0.0F) - this.hover[k]) * Theme.lerp(this.dt, 14.0F);
         this.drawCard(g, first + k, x, y, this.hover[k], mx, my);
      }
      if (this.tip != null) {
         g.nextStratum();
         int w = Fonts.width(this.font, this.tip) + 10;
         int x = Math.max(4, Math.min(this.width - w - 4, this.tipX - w / 2));
         int y = this.tipY + 17 > this.height ? this.tipY - BTN - 18 : this.tipY;
         Theme.popup(g, x, y, w, 15);
         Fonts.text(g, this.font, this.tip, x + 5, y + 4, FluffyScreen.TEXT, false);
      }
   }

   private void drawBar(GuiGraphicsExtractor g, int mx, int my) {
      int y = 10;
      int l = this.left;
      int r = this.left + this.cardW * this.cols + GAP * (this.cols - 1);
      Theme.shadow(g, l, y, r - l, BAR + 6, Theme.radius());
      Draw.roundFill(g, l, y, r - l, BAR + 6, Theme.radius(), Theme.fade(Theme.bg(), 0.95F));
      Draw.roundOutline(g, l, y, r - l, BAR + 6, Theme.radius(), Theme.line());
      int by = y + (BAR + 6 - BTN) / 2;
      this.icon(g, PixelIcons.BACK, l + 4, by, "Back", mx, my, false, this::onClose);
      Fonts.text(g, this.font, this.title.getString(), l + 4 + BTN + 7, y + 9, FluffyScreen.TEXT, false);

      String pages = (this.page + 1) + " / " + this.pages();
      int mid = (l + r) / 2;
      int pw = Math.max(34, Fonts.width(this.font, pages) + 10);
      boolean many = this.pages() > 1;
      Fonts.text(g, this.font, pages, mid - Fonts.width(this.font, pages) / 2, y + 9, many ? FluffyScreen.TEXT : FluffyScreen.TEXT_MUTED, false);
      if (many) {
         this.icon(g, PixelIcons.LEFT, mid - pw / 2 - BTN, by, "Previous page", mx, my, false, () -> this.turn(-1));
         this.icon(g, PixelIcons.NEXT, mid + pw / 2, by, "Next page", mx, my, false, () -> this.turn(1));
      }
      int x = r - 4 - BTN;
      this.icon(g, PixelIcons.GEAR, x, by, "Settings", mx, my, false, () -> this.minecraft.gui.setScreen(this.settings()));
      x -= BTN + 4;
      if (this.wearing()) {
         this.icon(g, PixelIcons.BAN, x, by, "Take off", mx, my, false, this::takeOff);
         x -= BTN + 4;
      }
      this.barIcons(g, x, by, mx, my);
   }

   private void drawCard(GuiGraphicsExtractor g, int i, int x, int y, float hover, int mx, int my) {
      int w = this.cardW;
      int h = this.cardH;
      int r = Theme.radius();
      boolean on = this.selected(i);
      Draw.roundFill(g, x, y, w, h, r, Theme.fade(Theme.mix(Theme.bg(), Theme.cardHover(), 0.35F + 0.5F * hover), 0.90F));
      if (on) {
         Draw.roundFill(g, x, y, w, h, r, Theme.accent(0.12F));
      }
      Draw.roundOutline(g, x, y, w, h, r, on ? Theme.accent() : Theme.mix(Theme.line(), Theme.accent(), 0.6F * hover));
      String name = FluffyScreen.fit(this.font, this.name(i), w - 14);
      Fonts.text(g, this.font, name, x + (w - Fonts.width(this.font, name)) / 2, y + 8, on ? FluffyScreen.ACCENT : FluffyScreen.TEXT, false);

      int by = y + h - BTN - 6;
      int vy = y + 20;
      int vh = by - 4 - vy;
      if (!this.drawSpecial(g, i, x + 4, vy, w - 8, vh, hover)) {
         this.drawModel(g, i, x + 4, vy, w - 8, vh, hover);
      }
      int right = x + w - 6;
      int used = this.extras(g, i, right, by, mx, my);
      int bw = w - 12 - used;
      boolean over = mx >= x + 6 && mx < x + 6 + bw && my >= by && my < by + BTN;
      Theme.button(g, x + 6, by, bw, BTN, over ? 1.0F : 0.0F, !on && (over || hover > 0.5F));
      String label = FluffyScreen.fit(this.font, this.selectLabel(i), bw - 6);
      int lw = Fonts.width(this.font, label);
      boolean filled = !on && (over || hover > 0.5F);
      int tx = x + 6 + (bw - lw) / 2;
      if (on) {
         PixelIcons.CHECK.centered(g, tx - 8, by, 9, BTN, FluffyScreen.ACCENT);
         tx += 5;
      }
      Fonts.text(g, this.font, label, tx, by + 5, on ? FluffyScreen.ACCENT : filled ? Theme.onAccent() : FluffyScreen.TEXT, false);
      this.buttons.add(new Button(x + 6, by, bw, BTN, () -> this.select(i)));
   }

   private void drawModel(GuiGraphicsExtractor g, int i, int x, int y, int w, int h, float hover) {
      LocalPlayer p = this.minecraft.player;
      String note = null;
      if (p == null) {
         note = "Join a world to preview";
      } else {
         try {
            EntityRenderState st = this.minecraft.getEntityRenderDispatcher().getRenderer(p).createRenderState(p, 1.0F);
            if (st instanceof AvatarRenderState a) {
               // Standing still and upright, whatever you were doing when you opened the menu.
               a.nameTag = null;
               a.bodyRot = this.facing() + 18.0F + this.spin - 18.0F * hover;
               a.yRot = 0.0F;
               a.xRot = 0.0F;
               a.walkAnimationSpeed = 0.0F;
               a.isCrouching = false;
               a.swimAmount = 0.0F;
               a.isFallFlying = false;
               a.isVisuallySwimming = false;
               a.isPassenger = false;
               a.pose = net.minecraft.world.entity.Pose.STANDING;
               a.capeFlap = 0.0F;
               a.capeLean = 0.0F;
               a.capeLean2 = 0.0F;
               note = this.dress(i, a);
               float size = h * (this.headOnly() ? 0.66F : 0.40F) * (1.0F + 0.03F * hover);
               float mid = this.headOnly() ? p.getBbHeight() * 1.02F : p.getBbHeight() / 2.0F + 0.14F;
               Quaternionf cam = new Quaternionf().rotateX(8.0F * DEG);
               Quaternionf rot = new Quaternionf().rotateZ((float)Math.PI).mul(cam);
               g.entity(st, size / p.getScale(), new Vector3f(0.0F, mid, 0.0F), rot, cam, x, y, x + w, y + h);
            }
         } catch (Throwable t) {
            note = "No preview";
         }
      }
      if (note != null) {
         String s = FluffyScreen.fit(this.font, note, w - 8);
         int nw = Fonts.width(this.font, s) + 10;
         g.nextStratum();
         Theme.popup(g, x + (w - nw) / 2, y + h / 2 - 8, nw, 15);
         Fonts.text(g, this.font, s, x + (w - nw) / 2 + 5, y + h / 2 - 4, FluffyScreen.TEXT_DIM, false);
      }
   }

   /** Square button with an icon; its label shows while the mouse is on it. */
   protected void icon(GuiGraphicsExtractor g, PixelIcons icon, int x, int y, String label, int mx, int my, boolean primary, Runnable run) {
      Button b = new Button(x, y, BTN, BTN, run);
      boolean over = b.over(mx, my);
      Theme.button(g, x, y, BTN, BTN, over ? 1.0F : 0.0F, primary);
      icon.centered(g, x, y, BTN, BTN, primary ? Theme.onAccent() : over ? FluffyScreen.TEXT : FluffyScreen.TEXT_DIM);
      if (over) {
         this.tip = label;
         this.tipX = x + BTN / 2;
         this.tipY = y + BTN + 3;
      }
      this.buttons.add(b);
   }

   // ---------------- input ----------------

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
      if (Keys.button(e) == 0) {
         for (Button b : List.copyOf(this.buttons)) {
            if (b.over(e.x(), e.y())) {
               b.run.run();
               return true;
            }
         }
         if (e.y() >= this.top) {
            this.spinning = true;
            return true;
         }
      }
      return super.mouseClicked(e, doubleClick);
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      if (this.spinning) {
         this.spin += (float)dx * 2.0F;
         return true;
      }
      return super.mouseDragged(e, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      this.spinning = false;
      return super.mouseReleased(e);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      if (sy != 0.0) {
         this.turn(sy < 0.0 ? 1 : -1);
         return true;
      }
      return super.mouseScrolled(mx, my, sx, sy);
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      if (e.key() == InputConstants.KEY_LEFT || e.key() == InputConstants.KEY_RIGHT) {
         this.turn(e.key() == InputConstants.KEY_LEFT ? -1 : 1);
         return true;
      }
      return super.keyPressed(e);
   }

   @Override
   public void onClose() {
      this.save();
      this.minecraft.gui.setScreen(this.parent);
   }
}
