package com.fluffyaddons.mixin.customsky;

import com.fluffyaddons.features.customsky.CustomSky;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Custom Sky: the fog colour matches the sky. After Custom Weather, which sets the fog distances. */
@Mixin(value = FogRenderer.class, priority = 950)
public class SkyFogMixin {
   @Inject(method = "setupFog", at = @At("RETURN"), require = 0)
   private void fluffy$skyFog(CallbackInfoReturnable<FogData> cir) {
      CustomSky.fog(cir.getReturnValue());
   }
}
