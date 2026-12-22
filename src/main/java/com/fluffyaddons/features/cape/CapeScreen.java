package com.fluffyaddons.features.cape;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.WardrobeScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

/** Cape wardrobe: your character from behind in each saved cape, then a card that adds one from a copied link. */
public final class CapeScreen extends WardrobeScreen {
   /** You put on another cape here: tell the server once, when the menu closes. */
   private boolean changed;
   /** Cape whose bin was clicked once; a second click deletes it. */
   private CapeConfig.Saved deleting;
   private int known = -1;

   public CapeScreen(Screen parent) {
      super("Capes", parent);
   }

   @Override
   protected void init() {
      CapeConfig c = CapeConfig.get();
      // A cape worn before the wardrobe kept everything gets its own card.
      if (!c.url.isEmpty() && c.savedIndex() < 0) {
         CapeFeature.INSTANCE.saveCurrent();
      }
      super.init();
   }

   private static CapeConfig.Saved saved(int i) {
      return CapeConfig.get().saved.get(i);
   }

   private static boolean isAdd(int i) {
      return i >= CapeConfig.get().saved.size();
   }

   @Override
   protected int count() {
      return CapeConfig.get().saved.size() + 1;
   }

   @Override
   protected String name(int i) {
      return isAdd(i) ? "New Cape" : CapeConfig.get().nameOf(i);
   }

   @Override
   protected boolean wearing() {
      return CapeFeature.INSTANCE.isEnabled() && !CapeConfig.get().url.isEmpty();
   }

   @Override
   protected boolean selected(int i) {
      return !isAdd(i) && this.wearing() && CapeConfig.get().savedIndex() == i;
   }

   @Override
   protected String selectLabel(int i) {
      return isAdd(i) ? "Paste Link" : super.selectLabel(i);
   }

   @Override
   protected void select(int i) {
      this.deleting = null;
      CapeFeature.INSTANCE.setEnabled(true);
      if (isAdd(i)) {
         String clip = this.minecraft.keyboardHandler.getClipboard();
         if (clip != null && !clip.isBlank()) {
            this.known = CapeConfig.get().saved.size();
            CapeFeature.INSTANCE.setCape(clip.trim());
            this.changed = false;
         }
         return;
      }
      if (!this.selected(i)) {
         this.wear(i);
      }
   }

   private void wear(int i) {
      CapeFeature.INSTANCE.wear(saved(i));
      this.changed = true;
   }

   @Override
   protected void takeOff() {
      // Only comes off; its card stays in the wardrobe.
      CapeFeature.INSTANCE.wear(new CapeConfig.Saved());
      this.changed = true;
   }

   @Override
   protected String dress(int i, AvatarRenderState s) {
      CapeFeature.View v = CapeFeature.INSTANCE.preview(saved(i));
      s.setData(CapeFeature.PREVIEW, v);
      s.showCape = false;
      return v.img().state == CapeImage.State.READY ? null : v.img().describe();
   }

   @Override
   protected boolean drawSpecial(GuiGraphicsExtractor g, int i, int x, int y, int w, int h, float hover) {
      if (!isAdd(i)) {
         return false;
      }
      int s = 34;
      int bx = x + (w - s) / 2;
      int by = y + h / 2 - s - 4;
      Draw.roundFill(g, bx, by, s, s, Math.min(Theme.radius() + 2, s / 2), Theme.mix(Theme.sunken(), Theme.accent(), 0.25F * hover));
      Draw.roundOutline(g, bx, by, s, s, Math.min(Theme.radius() + 2, s / 2), Theme.mix(Theme.line(), Theme.accent(), hover));
      PixelIcons.PLUS.centered(g, bx, by, s, s, Theme.mix(FluffyScreen.TEXT_DIM, FluffyScreen.ACCENT, hover));
      String[] lines = {"Copy the link of any", "image or GIF, then", "click Paste Link"};
      for (int k = 0; k < lines.length; k++) {
         String t = FluffyScreen.fit(this.font, lines[k], w - 4);
         Fonts.text(g, this.font, t, x + (w - Fonts.width(this.font, t)) / 2, by + s + 10 + k * 11, FluffyScreen.TEXT_DIM, false);
      }
      return true;
   }

   @Override
   protected int extras(GuiGraphicsExtractor g, int i, int right, int y, int mx, int my) {
      if (isAdd(i)) {
         return 0;
      }
      CapeConfig.Saved s = saved(i);
      boolean sure = this.deleting == s;
      this.icon(g, PixelIcons.TRASH, right - BTN, y, sure ? "Click again to delete" : "Delete", mx, my, sure, () -> {
         if (this.deleting == s) {
            this.deleting = null;
            if (CapeConfig.get().savedIndex() == i) {
               this.takeOff();
            }
            CapeFeature.INSTANCE.delete(s);
         } else {
            this.deleting = s;
         }
      });
      this.icon(g, PixelIcons.EDIT, right - 2 * BTN - 3, y, "Name and fit", mx, my, false, () -> {
         this.deleting = null;
         if (CapeConfig.get().savedIndex() != i) {
            this.wear(i);
         }
         this.minecraft.gui.setScreen(new CapeEditScreen(this));
      });
      return 2 * BTN + 6;
   }

   @Override
   public void tick() {
      super.tick();
      // A pasted cape has arrived: show its card.
      int n = CapeConfig.get().saved.size();
      if (this.known >= 0 && n > this.known) {
         this.known = -1;
         this.show(n - 1);
      }
   }

   @Override
   public Screen settings() {
      return new CapeSettingsScreen(this);
   }

   @Override
   protected void save() {
      if (this.changed) {
         this.changed = false;
         CapeFeature.INSTANCE.share();
      }
      CapeConfig.get().save();
   }
}
