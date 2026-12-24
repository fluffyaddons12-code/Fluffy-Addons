package com.fluffyaddons.core.ui;

import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.FeatureManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

/**
 * The wardrobe: one window for everything you wear. The kinds stand at the left, your own character in each choice in
 * the middle, and what the worn one can be changed about at the right. A click puts a choice on, dragging turns the
 * models. Only the cards in view are drawn.
 */
public abstract class WardrobeScreen extends FluffyScreen {
   private static final String[] TABS = {"hats", "cape", "cat_ears", "galaxyhand"};
   private static final String[] TAB_NAMES = {"Hats", "Capes", "Ears and Tail", "Hand"};
   private static final String[] SHORT_NAMES = {"Hats", "Capes", "Cat", "Hand"};
   private static final int SPACE = 6;

   private final Feature feature;
   private final int tab;
   private int cols = 3;
   private int cardW;
   private int cardH;
   private int left;
   private int top;
   private int viewW;
   private int viewH;
   private double scrollAt;
   private double scrollGoal;
   private boolean placed;
   private float[] hover = new float[0];
   /** Extra turn from dragging, shared by all models so they can be compared. */
   private float spin;
   private boolean spinning;
   private double dragged;
   private int pressed = -1;

   protected WardrobeScreen(Feature feature, String tab, Screen parent) {
      super("Wardrobe", parent);
      this.feature = feature;
      this.tab = java.util.Arrays.asList(TABS).indexOf(tab);
      this.of(feature);
   }

   // ---------------- what a wardrobe fills in ----------------

   protected abstract int count();

   protected abstract String name(int i);

   /** Whether this is the one you're wearing now. */
   protected abstract boolean selected(int i);

   protected abstract void select(int i);

   /** Puts choice i on the model. Return a short note to show instead of the model (still loading, failed), or null. */
   protected abstract String dress(int i, AvatarRenderState s);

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

   /** Draws the card's own content instead of a model (e.g. an "add" card). */
   protected boolean drawSpecial(GuiGraphicsExtractor g, int i, int x, int y, int w, int h, float hover) {
      return false;
   }

   // ---------------- layout ----------------

   @Override
   protected int stageWidth() {
      return 420;
   }

   @Override
   protected int stageHeight() {
      return 300;
   }

   @Override
   protected String soundModule() {
      return null;
   }

   /** Narrow windows show the kinds as a bar on top instead of a list at the side. */
   private boolean narrow() {
      return this.stageW < 330;
   }

   private void measure() {
      boolean narrow = this.narrow();
      this.left = this.stageX + (narrow ? 0 : 96);
      this.top = this.stageY + (narrow ? 26 : 0);
      this.viewW = this.stageX + this.stageW - this.left - 5;
      this.viewH = this.stageY + this.stageH - this.top;
      this.cols = Math.max(2, (this.viewW + SPACE) / (74 + SPACE));
      this.cardW = (this.viewW - SPACE * (this.cols - 1)) / this.cols;
      int lines = this.viewH >= 190 ? 2 : 1;
      this.cardH = Math.max(80, (this.viewH - SPACE * (lines - 1)) / lines);
      if (this.hover.length != this.count()) {
         this.hover = new float[this.count()];
      }
      if (!this.placed) {
         // Open with the one you're wearing in view.
         this.placed = true;
         for (int i = 0; i < this.count(); i++) {
            if (this.selected(i)) {
               this.reveal(i);
               this.scrollAt = this.scrollGoal;
               break;
            }
         }
      }
      this.scrollGoal = Math.max(0, Math.min(this.scrollGoal, this.contentH() - this.viewH));
      this.scrollAt += (this.scrollGoal - this.scrollAt) * (Theme.get().animations ? Theme.lerp(this.dt, 18.0F) : 1.0F);
      if (Math.abs(this.scrollGoal - this.scrollAt) < 0.5) {
         this.scrollAt = this.scrollGoal;
      }
   }

   private int contentH() {
      return (this.count() + this.cols - 1) / this.cols * (this.cardH + SPACE) - SPACE;
   }

   /** Scrolls to this card. */
   protected void reveal(int i) {
      int line = i / this.cols;
      double y = line * (this.cardH + SPACE);
      if (y < this.scrollGoal || y + this.cardH > this.scrollGoal + this.viewH) {
         this.scrollGoal = y - (this.viewH > 2 * this.cardH ? this.cardH + SPACE : 0);
      }
   }

   private int at(double mx, double my) {
      double dx = mx - this.left;
      double dy = my - this.top + this.scrollAt;
      if (dx < 0 || my < this.top || my >= this.top + this.viewH || dx >= this.viewW || dx % (this.cardW + SPACE) >= this.cardW || dy % (this.cardH + SPACE) >= this.cardH) {
         return -1;
      }
      int i = (int)(dy / (this.cardH + SPACE)) * this.cols + (int)(dx / (this.cardW + SPACE));
      return i < this.count() ? i : -1;
   }

   // ---------------- drawing ----------------

   @Override
   protected void drawStage(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
      this.measure();
      if (this.narrow()) {
         Ui.seg(g, this.font, x, y, w - 5, 20, SHORT_NAMES, this.tab, mx, my);
      } else {
         this.stageNav(g, TAB_NAMES, null, this.tab, x, y, 88, mx, my);
      }
      int over = this.spinning ? this.pressed : this.at(mx, my);
      g.enableScissor(this.left - 1, this.top - 1, this.left + this.viewW + 1, this.top + this.viewH + 1);
      for (int i = 0; i < this.count(); i++) {
         int cx = this.left + i % this.cols * (this.cardW + SPACE);
         int cy = this.top + i / this.cols * (this.cardH + SPACE) - (int)Math.round(this.scrollAt);
         this.hover[i] += ((i == over ? 1.0F : 0.0F) - this.hover[i]) * Theme.lerp(this.dt, 14.0F);
         if (cy + this.cardH > this.top && cy < this.top + this.viewH) {
            this.drawChoice(g, i, cx, cy, this.hover[i]);
         }
      }
      g.disableScissor();
      Ui.scrollbar(g, this.left + this.viewW + 3, this.top, this.viewH, this.contentH(), this.scrollAt);
   }

   private void drawChoice(GuiGraphicsExtractor g, int i, int x, int y, float hover) {
      int w = this.cardW;
      int h = this.cardH;
      int r = Math.min(Theme.radius(), 8);
      boolean on = this.selected(i);
      Draw.roundFill(g, x, y, w, h, r, on ? Theme.raised() : Theme.mix(Theme.card(), Theme.cardHover(), hover));
      if (on) {
         Draw.roundOutline(g, x, y, w, h, r, Theme.accent());
      }
      if (!this.drawSpecial(g, i, x + 3, y + 4, w - 6, h - 24, hover)) {
         this.drawModel(g, i, x + 3, y + 4, w - 6, h - 24, hover);
      }
      String name = fit(this.font, this.name(i), w - 8);
      Fonts.text(g, this.font, name, x + (w - Fonts.width(this.font, name)) / 2, y + h - 14, on ? TEXT : Theme.mix(TEXT_DIM, TEXT, hover), false);
   }

   private void drawModel(GuiGraphicsExtractor g, int i, int x, int y, int w, int h, float hover) {
      Mannequin.draw(g, this.font, x, y, w, h, this.headOnly() ? 0.66F : 0.44F, this.headOnly() ? 1.02F : 0.55F, this.facing() + 18.0F + this.spin - 18.0F * hover, hover,
         s -> this.dress(i, s));
   }

   // ---------------- input ----------------

   @Override
   protected String footerLeft() {
      return this.wearing() ? "Take off" : null;
   }

   @Override
   protected void clickFooterLeft() {
      this.takeOff();
      this.rebuildSoon();
   }

   private void openTab(int i) {
      if (i < 0 || i == this.tab) {
         return;
      }
      for (Feature f : FeatureManager.all()) {
         if (f.id.equals(TABS[i])) {
            this.switchTo(f.createSettingsScreen(this.parent));
            return;
         }
      }
   }

   @Override
   protected boolean clickStage(double mx, double my, int button) {
      if (button != 0) {
         return false;
      }
      if (this.narrow()) {
         this.openTab(Ui.segAt(this.font, this.stageX, this.stageY, this.stageW - 5, 20, SHORT_NAMES, mx, my));
      } else {
         this.openTab(this.stageNavAt(TABS.length, this.stageX, this.stageY, 88, mx, my));
      }
      this.pressed = this.at(mx, my);
      this.spinning = mx >= this.left && my >= this.top;
      this.dragged = 0;
      return true;
   }

   @Override
   protected boolean scrollStage(double mx, double my, double by) {
      this.scrollGoal -= by * (this.cardH + SPACE) / 2.0;
      return true;
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      if (this.spinning) {
         this.dragged += Math.abs(dx) + Math.abs(dy);
         this.spin += (float)dx * 2.0F;
         return true;
      }
      return super.mouseDragged(e, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      if (this.spinning) {
         this.spinning = false;
         // A drag turned the models; only a plain click picks one.
         if (this.dragged < 4 && this.pressed >= 0 && this.pressed == this.at(e.x(), e.y())) {
            this.select(this.pressed);
            this.rebuildSoon();
         }
         return true;
      }
      return super.mouseReleased(e);
   }
}
