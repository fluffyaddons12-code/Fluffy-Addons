package com.fluffyaddons.mixin.customweather;

import com.fluffyaddons.features.customweather.CustomWeather;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game's rain splashes and rain sounds, replaced by Custom Weather's own. */
@Mixin(ClientLevel.class)
public class VanillaSplashMixin {
   @Inject(method = "tickWeatherEffects", at = @At("HEAD"), cancellable = true, require = 0)
   private void fluffy$noVanillaSplashes(CallbackInfo ci) {
      if (CustomWeather.hidesVanilla()) ci.cancel();
   }
}
