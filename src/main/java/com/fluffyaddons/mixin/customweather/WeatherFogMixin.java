package com.fluffyaddons.mixin.customweather;

import com.fluffyaddons.features.customweather.CustomWeather;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Pulls the fog closer in foggy weather. Runs before Disable Fog, which wins. */
@Mixin(value = FogRenderer.class, priority = 900)
public class WeatherFogMixin {
   @Inject(method = "setupFog", at = @At("RETURN"), require = 0)
   private void fluffy$weatherFog(CallbackInfoReturnable<FogData> cir) {
      CustomWeather.fog(cir.getReturnValue());
   }
}
