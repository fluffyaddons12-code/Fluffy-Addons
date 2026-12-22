package com.fluffyaddons.features.hats;

import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.ui.WardrobeScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.item.ItemStack;

/** Hat picker: every hat and pet on your own head. */
final class HatsScreen extends WardrobeScreen {
   HatsScreen(Screen parent) {
      super("Hats", parent);
   }

   @Override
   protected int count() {
      return HatModels.NAMES.length;
   }

   @Override
   protected String name(int i) {
      return HatModels.NAMES[i];
   }

   @Override
   protected boolean selected(int i) {
      return this.wearing() && HatsFeature.own() == i + 1;
   }

   @Override
   protected void select(int i) {
      Opts.set("hats", "type", i);
      HatsFeature.INSTANCE.setEnabled(true);
   }

   @Override
   protected String dress(int i, AvatarRenderState s) {
      s.setData(HatsLayer.PREVIEW, i + 1);
      s.headEquipment = ItemStack.EMPTY;
      s.headItem.clear();
      s.wornHeadType = null;
      return null;
   }

   @Override
   public Screen settings() {
      return HatsFeature.INSTANCE.options(this);
   }

   @Override
   protected void takeOff() {
      HatsFeature.INSTANCE.setEnabled(false);
   }

   @Override
   protected boolean wearing() {
      return HatsFeature.INSTANCE.isEnabled();
   }

   @Override
   protected float facing() {
      return 180.0F;
   }

   @Override
   protected boolean headOnly() {
      return true;
   }

   @Override
   protected int maxRows() {
      return 2;
   }

   @Override
   protected int minCard() {
      return 104;
   }
}
