package com.fluffyaddons.core.hud;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A {@link Movable} backed by a {@link HudPos}. */
public final class PosElement implements Movable {
   private final String name;
   private final Supplier<HudPos> pos;
   private final HudPos defaults;
   private final IntSupplier width;
   private final IntSupplier height;
   private final Consumer<GuiGraphicsExtractor> preview;
   private final Runnable save;
   private final BooleanSupplier visible;

   public PosElement(String name, Supplier<HudPos> pos, HudPos defaults, IntSupplier width, IntSupplier height,
                     Consumer<GuiGraphicsExtractor> preview, Runnable save, BooleanSupplier visible) {
      this.name = name;
      this.pos = pos;
      this.defaults = defaults;
      this.width = width;
      this.height = height;
      this.preview = preview;
      this.save = save;
      this.visible = visible;
      this.sized();
   }

   @Override
   public String name() {
      return this.name;
   }

   private boolean popup;

   /** Marks a message that only shows for a moment: it may lie over other HUDs. */
   public PosElement asPopup() {
      this.popup = true;
      return this;
   }

   @Override
   public boolean popup() {
      return this.popup;
   }

   private boolean panel;

   /** Marks a box that makes room for the others while it is drawn. */
   public PosElement asPanel() {
      this.panel = true;
      return this;
   }

   boolean panel() {
      return this.panel;
   }

   /** Still at its default place, and not one of the left-hand panels, which make room for each other themselves. */
   boolean canSettle() {
      return this.defaults.ax != 0 && this.pos.get().same(this.defaults);
   }

   private HudPos sized() {
      HudPos p = this.pos.get();
      if (p != null) {
         p.size(this.width, this.height);
      }
      return p;
   }

   @Override
   public int x(int w, int h) {
      return this.sized().x(w);
   }

   @Override
   public int y(int w, int h) {
      return this.sized().y(h);
   }

   @Override
   public float scale() {
      return this.pos.get().scale;
   }

   @Override
   public int baseWidth() {
      return Math.max(8, this.width.getAsInt());
   }

   @Override
   public int baseHeight() {
      return Math.max(8, this.height.getAsInt());
   }

   @Override
   public void set(int x, int y, float scale, int w, int h) {
      this.pos.get().set(x, y, scale, w, h, this.baseWidth() * scale, this.baseHeight() * scale);
   }

   @Override
   public void drawPreview(GuiGraphicsExtractor g) {
      this.preview.accept(g);
   }

   @Override
   public void reset() {
      this.pos.get().copy(this.defaults);
   }

   @Override
   public void save() {
      this.save.run();
   }

   @Override
   public boolean visible() {
      return this.visible.getAsBoolean();
   }
}
