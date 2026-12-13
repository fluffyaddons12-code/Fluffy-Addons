package com.fluffyaddons.mixin.corpseesp;

import com.fluffyaddons.features.corpseesp.CorpseEsp;
import net.minecraft.client.renderer.state.OptionsRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({OptionsRenderState.class})
public class CorpseLabelBackgroundMixin {
   @Inject(
      method = {"getBackgroundOpacity"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void fluffy$opaque(float var1, CallbackInfoReturnable<Float> var2) {
      if (CorpseEsp.drawingCorpseLabel) {
         var2.setReturnValue(1.0F);
      }
   }
}
