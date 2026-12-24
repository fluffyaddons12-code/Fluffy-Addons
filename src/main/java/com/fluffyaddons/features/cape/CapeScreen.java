package com.fluffyaddons.features.cape;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.WardrobeScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

/** Cape wardrobe: your character from behind in each saved cape, then cards that add one from a copied link or a file. */
public final class CapeScreen extends WardrobeScreen {
   /** You put on another cape here: tell the server once, when the menu closes. */
   private boolean changed;
   /** Cape whose bin was clicked once; a second click deletes it. */
   private CapeConfig.Saved deleting;
   private int known = -1;

   @Override
   protected void buildRows() {
      CapeConfig c = CapeConfig.get();
      this.rows.add(new Toggle("Enabled", CapeFeature.INSTANCE::isEnabled, CapeFeature.INSTANCE::setEnabled));
      int at = c.savedIndex();
      if (at >= 0) {
         CapeConfig.Saved worn = c.saved.get(at);
         this.rows.add(new Header(c.nameOf(at)));
         this.rows.add(new TextInput("Name", "Cape " + (at + 1), 24, () -> worn.name == null ? "" : worn.name, v -> worn.name = v));
         this.action("Fit the picture", "Adjust", () -> this.minecraft.gui.setScreen(new CapeEditScreen(this)));
         this.action("Remove this cape", this.deleting == worn ? "Sure?" : "Delete", () -> this.delete(worn));
         this.action("Picture", status(), () -> CapeFeature.INSTANCE.retry(c.url));
      }
      this.rows.add(new Header("Display"));
      this.rows.add(new Toggle("Show other players' capes", () -> c.showOthers, v -> c.showOthers = v));
      this.rows.add(new Toggle("Wavey Capes support (if installed)", () -> c.waveyCapes, v -> c.waveyCapes = v));
      this.rows.add(new Toggle("Animate GIFs", () -> c.animate, v -> c.animate = v));
      this.rows.add(new Slider("GIF speed", 0.25, 3.0, 0.25, () -> c.speed, v -> c.speed = (float)v, v -> String.format("%.2fx", v)));
      this.action("Sharing", CapeFeature.INSTANCE.syncStatus.isEmpty() ? "-" : CapeFeature.INSTANCE.syncStatus, () -> {
      });
   }

   private void action(String label, String value, Runnable run) {
      this.rows.add(new Action(label, run) {
         @Override
         protected String value() {
            return value;
         }
      });
   }

   private static String status() {
      CapeImage img = CapeFeature.INSTANCE.own();
      return img == null ? "None" : img.describe();
   }

   private void delete(CapeConfig.Saved s) {
      if (this.deleting == s) {
         this.deleting = null;
         this.takeOff();
         CapeFeature.INSTANCE.delete(s);
      } else {
         this.deleting = s;
      }
      this.rebuildSoon();
   }

   public CapeScreen(Screen parent) {
      super(CapeFeature.INSTANCE, "cape", parent);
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

   /** The last card: pick a file from the computer. */
   private static boolean isFile(int i) {
      return i > CapeConfig.get().saved.size();
   }

   @Override
   protected int count() {
      return CapeConfig.get().saved.size() + 2;
   }

   @Override
   protected String name(int i) {
      return isFile(i) ? "Add a file" : isAdd(i) ? "Paste a link" : CapeConfig.get().nameOf(i);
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
   protected void select(int i) {
      this.deleting = null;
      CapeFeature.INSTANCE.setEnabled(true);
      if (isFile(i)) {
         this.known = CapeConfig.get().saved.size();
         com.fluffyaddons.core.util.FilePicker.picture(CapeFeature.INSTANCE::addFile,
            () -> com.fluffyaddons.core.util.Chat.mod("§cCouldn't open the file window."));
         return;
      }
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
      int s = 30;
      int bx = x + (w - s) / 2;
      int by = y + h / 2 - s - 2;
      Draw.roundFill(g, bx, by, s, s, Math.min(Theme.radius() + 2, s / 2), Theme.mix(Theme.sunken(), Theme.accent(), 0.4F * hover));
      PixelIcons.PLUS.centered(g, bx, by, s, s, Theme.mix(TEXT_DIM, TEXT, hover));
      String[] lines = isFile(i) ? new String[]{"Pick a picture", "or GIF on your", "computer"}
         : new String[]{"Copy the link", "of a picture or", "GIF, then click"};
      for (int k = 0; k < lines.length; k++) {
         String t = fit(this.font, lines[k], w);
         Fonts.text(g, this.font, t, x + (w - Fonts.width(this.font, t)) / 2, by + s + 7 + k * 10, TEXT_DIM, false);
      }
      return true;
   }

   @Override
   public void tick() {
      super.tick();
      // A pasted cape has arrived: show its card.
      int n = CapeConfig.get().saved.size();
      if (this.known >= 0 && n > this.known) {
         this.known = -1;
         this.reveal(n - 1);
         this.rebuildSoon();
      }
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
