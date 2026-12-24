package com.fluffyaddons.mixin.customweather;

import com.fluffyaddons.features.customweather.CustomWeather;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The sky, clouds and light follow the rain level, so Custom Weather sets it for the client's world only. */
@Mixin(Level.class)
public class WeatherLevelMixin {
   @ModifyReturnValue(method = "getRainLevel", at = @At("RETURN"))
   private float fluffy$rain(float level, float partial) {
      return (Object) this instanceof ClientLevel ? CustomWeather.rainLevel(level, partial) : level;
   }

   @ModifyReturnValue(method = "getThunderLevel", at = @At("RETURN"))
   private float fluffy$thunder(float level, float partial) {
      return (Object) this instanceof ClientLevel ? CustomWeather.thunderLevel(level, partial) : level;
   }
}
