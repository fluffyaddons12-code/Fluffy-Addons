package com.fluffyaddons.mixin.renderoptimiser;

import com.fluffyaddons.features.renderoptimiser.RenderOptimiser;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hides the potion effect list beside inventories. */
@Mixin(EffectsInInventory.class)
public class EffectsInInventoryMixin {
   @Inject(method = "canSeeEffects", at = @At("HEAD"), cancellable = true)
   private void fluffy$canSee(CallbackInfoReturnable<Boolean> cir) {
      if (RenderOptimiser.should(RenderOptimiser.c().hideInventoryEffects)) {
         cir.setReturnValue(false);
      }
   }

   @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
   private void fluffy$hide(GuiGraphicsExtractor g, int mouseX, int mouseY, CallbackInfo ci) {
      if (RenderOptimiser.should(RenderOptimiser.c().hideInventoryEffects)) {
         ci.cancel();
      }
   }
}
