package com.fluffyaddons.mixin.renderoptimiser;

import com.fluffyaddons.features.renderoptimiser.RenderOptimiser;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public class FogRendererMixin {
   /** The game has its own switch for fog, only read here: off means that nothing fades. */
   @ModifyExpressionValue(method = "getBuffer", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/fog/FogRenderer;fogEnabled:Z"))
   private boolean fluffy$fogSwitch(boolean on) {
      return on && !RenderOptimiser.should(RenderOptimiser.c().disableFog);
   }

   /**
    * The fog distances themselves. The Nether (Crimson Isle) sets a very close environmental fog, and renderers that read
    * FogData directly (Sodium and friends) ignore the empty fog buffer above, so push every distance out of sight.
    */
   @Inject(method = "setupFog", at = @At("RETURN"), require = 0)
   private void fluffy$noFogDistances(CallbackInfoReturnable<FogData> cir) {
      FogData d = cir.getReturnValue();
      if (d != null && RenderOptimiser.should(RenderOptimiser.c().disableFog)) {
         float far = 1.0E7F;
         d.environmentalStart = far;
         d.environmentalEnd = far;
         d.renderDistanceStart = far;
         d.renderDistanceEnd = far;
         d.skyEnd = far;
         d.cloudEnd = far;
      }
   }
}
