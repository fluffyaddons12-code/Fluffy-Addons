package com.fluffyaddons.mixin.custominventory;

import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.features.custominventory.CustomInventory;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
public abstract class ContainerLabelsMixin {
   @Inject(method = "extractContents", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;extractLabels(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V"))
   private void fluffy$labelsStart(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
      CustomInventory.setInLabels(true);
   }

   @Inject(method = "extractContents", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;extractLabels(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V", shift = At.Shift.AFTER))
   private void fluffy$labelsEnd(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
      CustomInventory.setInLabels(false);
   }

   /** Storage Overlay: the Storage menu is replaced by the full-screen storage GUI. */
   @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
   private void fluffy$storageTakeover(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
      AbstractContainerScreen<?> self = (AbstractContainerScreen<?>)(Object)this;
      if (com.fluffyaddons.features.storageoverlay.StorageOverlay.INSTANCE.takesOver(self)) {
         com.fluffyaddons.features.storageoverlay.StorageOverlay.INSTANCE.renderFull(self, g, mx, my);
         ci.cancel();
      } else if (com.fluffyaddons.features.dungeons.LeapMenu.INSTANCE.takesOver(self)) {
         com.fluffyaddons.features.dungeons.LeapMenu.INSTANCE.renderFull(self, g, mx, my);
         ci.cancel();
      } else if (com.fluffyaddons.features.partyfinder.PartyFinderHelper.INSTANCE.takesOver(self)) {
         com.fluffyaddons.features.partyfinder.PartyFinderScreen.render(self, g, mx, my);
         ci.cancel();
      } else if (com.fluffyaddons.features.petsmenu.PetsMenu.INSTANCE.takesOver(self)) {
         com.fluffyaddons.features.petsmenu.PetsMenuScreen.render(self, g, mx, my);
         ci.cancel();
      }
   }

   private boolean fluffy$takenOver() {
      AbstractContainerScreen<?> self = (AbstractContainerScreen<?>)(Object)this;
      return com.fluffyaddons.features.storageoverlay.StorageOverlay.INSTANCE.takesOver(self) || com.fluffyaddons.features.dungeons.LeapMenu.INSTANCE.takesOver(self)
         || com.fluffyaddons.features.partyfinder.PartyFinderHelper.INSTANCE.takesOver(self) || com.fluffyaddons.features.petsmenu.PetsMenu.INSTANCE.takesOver(self);
   }

   /** Storage Overlay handles its own slots: vanilla's (hidden) slots must not take drag/release clicks. */
   @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true, require = 0)
   private void fluffy$storageRelease(CallbackInfoReturnable<Boolean> cir) {
      if (this.fluffy$takenOver()) {
         cir.setReturnValue(true);
      }
   }

   @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true, require = 0)
   private void fluffy$storageDrag(CallbackInfoReturnable<Boolean> cir) {
      if (this.fluffy$takenOver()) {
         cir.setReturnValue(true);
      }
   }

   /** Overlays for every other container (chests, SkyBlock menus); recipe-book screens get them from RecipeBookScreenMixin. */
   @Inject(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;extractCarriedItem(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V"))
   private void fluffy$overlay(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
      CustomInventory.setInLabels(false);
      if (!((Object)this instanceof AbstractRecipeBookScreen<?>)) {
         g.nextStratum();
         ContainerHooks.overlay((AbstractContainerScreen<?>)(Object)this, g, mx, my);
      }
   }

   @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
   private void fluffy$scroll(double mx, double my, double sx, double sy, CallbackInfoReturnable<Boolean> cir) {
      if (ContainerHooks.scroll((AbstractContainerScreen<?>)(Object)this, mx, my, sy)) {
         cir.setReturnValue(true);
      }
   }
}
