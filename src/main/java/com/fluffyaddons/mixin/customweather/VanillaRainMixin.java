package com.fluffyaddons.mixin.customweather;

import com.fluffyaddons.features.customweather.CustomWeather;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game's own rain and snow are not drawn while Custom Weather draws its own. */
@Mixin(WeatherEffectRenderer.class)
public class VanillaRainMixin {
   @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"), require = 0)
   private float fluffy$noVanillaRain(float level) {
      return CustomWeather.hidesVanilla() ? 0f : level;
   }
}
