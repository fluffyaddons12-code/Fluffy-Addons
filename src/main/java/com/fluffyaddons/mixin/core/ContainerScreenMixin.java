package com.fluffyaddons.mixin.core;

import com.fluffyaddons.core.util.ContainerHooks;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin {
   private AbstractContainerScreen<?> fluffy$self() {
      return (AbstractContainerScreen<?>)(Object)this;
   }

   @Inject(method = "extractSlot", at = @At("HEAD"))
   private void fluffy$slotPre(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
      ContainerHooks.slot(ContainerHooks.SLOT_PRE, this.fluffy$self(), g, slot);
   }

   @Inject(method = "extractSlot", at = @At("TAIL"))
   private void fluffy$slotPost(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
      ContainerHooks.slot(ContainerHooks.SLOT_POST, this.fluffy$self(), g, slot);
   }

   @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
   private void fluffy$click(MouseButtonEvent e, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
      if (ContainerHooks.click(this.fluffy$self(), e)) {
         cir.setReturnValue(true);
      }
   }

   @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
   private void fluffy$key(KeyEvent e, CallbackInfoReturnable<Boolean> cir) {
      if (ContainerHooks.key(this.fluffy$self(), e)) {
         cir.setReturnValue(true);
      }
   }

   @Inject(method = "removed", at = @At("HEAD"))
   private void fluffy$removed(CallbackInfo ci) {
      ContainerHooks.close();
   }
}
