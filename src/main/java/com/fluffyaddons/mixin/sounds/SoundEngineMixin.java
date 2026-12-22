package com.fluffyaddons.mixin.sounds;

import com.fluffyaddons.core.util.ModSounds;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The mod's own sounds take their volume and pitch sliders after the game has limited them, so 200% is twice as loud. */
@Mixin(SoundEngine.class)
public class SoundEngineMixin {
   @ModifyExpressionValue(method = "play", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/sounds/SoundEngine;calculateVolume(FLnet/minecraft/sounds/SoundSource;)F"))
   private float fluffy$gain(float volume, @Local(argsOnly = true) SoundInstance sound) {
      return sound instanceof ModSounds.Tuned t ? volume * t.gain() : volume;
   }

   @ModifyReturnValue(method = "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F", at = @At("RETURN"))
   private float fluffy$gainAgain(float volume, SoundInstance sound) {
      return sound instanceof ModSounds.Tuned t ? volume * t.gain() : volume;
   }

   @ModifyReturnValue(method = "calculatePitch", at = @At("RETURN"))
   private float fluffy$pitch(float pitch, SoundInstance sound) {
      return sound instanceof ModSounds.Tuned t ? pitch * t.rate() : pitch;
   }
}
