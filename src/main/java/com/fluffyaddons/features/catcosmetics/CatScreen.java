package com.fluffyaddons.features.catcosmetics;

import com.fluffyaddons.core.CosmeticFlags;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.ui.WardrobeScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

/** Cat ears and cat tail in the wardrobe; the settings beside them belong to the one picked last. */
public class CatScreen extends WardrobeScreen {
   private boolean ears;

   public CatScreen(Screen parent, boolean ears) {
      super(ears ? CatEars.INSTANCE : CatTail.INSTANCE, "cat_ears", parent);
      this.ears = ears;
   }

   private Feature part(int i) {
      return i == 0 ? CatEars.INSTANCE : CatTail.INSTANCE;
   }

   @Override
   protected int count() {
      return 2;
   }

   @Override
   protected String name(int i) {
      return i == 0 ? "Cat Ears" : "Cat Tail";
   }

   @Override
   protected boolean selected(int i) {
      return this.part(i).isEnabled();
   }

   /** Shows a part's settings and puts it on; a second click takes it off again. */
   @Override
   protected void select(int i) {
      boolean same = this.ears == (i == 0);
      this.ears = i == 0;
      Feature part = this.part(i);
      part.setEnabled(!same || !part.isEnabled());
      this.of(part);
   }

   @Override
   protected String dress(int i, AvatarRenderState s) {
      s.setData(CatSync.PREVIEW, i == 0 ? CatSync.EARS : CatSync.TAIL);
      if (i == 0) {
         s.setData(com.fluffyaddons.features.hats.HatsLayer.PREVIEW, 0);
         s.headEquipment = net.minecraft.world.item.ItemStack.EMPTY;
         s.headItem.clear();
         s.wornHeadType = null;
      }
      s.showCape = false;
      s.bodyRot += i == 0 ? 180.0F : 0.0F;
      return null;
   }

   @Override
   protected void takeOff() {
      this.part(this.ears ? 0 : 1).setEnabled(false);
   }

   @Override
   protected boolean wearing() {
      return this.part(this.ears ? 0 : 1).isEnabled();
   }

   private static String pct(double v) {
      return Math.round(v * 100.0) + "%";
   }

   @Override
   protected void buildRows() {
      CatConfig c = CatConfig.get();
      if (this.ears) {
         this.rows.add(new Toggle("Enabled", CatEars.INSTANCE::isEnabled, CatEars.INSTANCE::setEnabled));
         this.rows.add(new Header(this.name(this.ears ? 0 : 1)));
         this.rows.add(new ColorPicker("Color", () -> c.earColor, v -> c.earColor = v));
         this.rows.add(new ColorPicker("Inner color", () -> c.earInnerColor, v -> c.earInnerColor = v));
         this.rows.add(new Slider("Size", 0.5, 1.5, 0.05, () -> c.earSize, v -> c.earSize = (float)v, CatScreen::pct));
         this.rows.add(new Header("Movement"));
         this.rows.add(new Toggle("Physics", () -> c.earPhysics, v -> c.earPhysics = v));
         this.rows.add(new Slider("Bounciness", 0.0, 1.0, 0.05, () -> c.earBounce, v -> c.earBounce = (float)v, CatScreen::pct));
         this.rows.add(new Toggle("Random twitches", () -> c.earTwitch, v -> c.earTwitch = v));
         this.rows.add(new Header("Sharing"));
         this.rows.add(new Toggle("Show other players' ears", () -> c.earShowOthers, v -> c.earShowOthers = v));
      } else {
         this.rows.add(new Toggle("Enabled", CatTail.INSTANCE::isEnabled, CatTail.INSTANCE::setEnabled));
         this.rows.add(new Header(this.name(this.ears ? 0 : 1)));
         this.rows.add(new ColorPicker("Color", () -> c.tailColor, v -> c.tailColor = v));
         this.rows.add(new Toggle("Colored tip", () -> c.tailTip, v -> c.tailTip = v));
         this.rows.add(new ColorPicker("Tip color", () -> c.tailTipColor, v -> c.tailTipColor = v));
         this.rows.add(new Slider("Length", 0.5, 1.5, 0.05, () -> c.tailLength, v -> c.tailLength = (float)v, CatScreen::pct));
         this.rows.add(new Slider("Thickness", 0.5, 1.5, 0.05, () -> c.tailThickness, v -> c.tailThickness = (float)v, CatScreen::pct));
         this.rows.add(new Header("Movement"));
         this.rows.add(new Toggle("Physics", () -> c.tailPhysics, v -> c.tailPhysics = v));
         this.rows.add(new Slider("Flow", 0.0, 1.0, 0.05, () -> c.tailFlow, v -> c.tailFlow = (float)v, CatScreen::pct));
         this.rows.add(new Header("Sharing"));
         this.rows.add(new Toggle("Show other players' tails", () -> c.tailShowOthers, v -> c.tailShowOthers = v));
      }
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      CatConfig c = CatConfig.get();
      CatConfig d = new CatConfig();
      if (this.ears) {
         c.earColor = d.earColor;
         c.earInnerColor = d.earInnerColor;
         c.earSize = d.earSize;
         c.earBounce = d.earBounce;
         c.earPhysics = d.earPhysics;
         c.earTwitch = d.earTwitch;
         c.earShowOthers = d.earShowOthers;
      } else {
         c.tailColor = d.tailColor;
         c.tailTip = d.tailTip;
         c.tailTipColor = d.tailTipColor;
         c.tailLength = d.tailLength;
         c.tailThickness = d.tailThickness;
         c.tailFlow = d.tailFlow;
         c.tailPhysics = d.tailPhysics;
         c.tailShowOthers = d.tailShowOthers;
      }
      return true;
   }

   @Override
   protected void save() {
      CatConfig.get().save();
      CosmeticFlags.share();
   }
}
