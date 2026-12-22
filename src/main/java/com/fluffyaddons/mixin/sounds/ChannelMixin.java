package com.fluffyaddons.mixin.sounds;

import com.mojang.blaze3d.audio.Channel;
import org.lwjgl.openal.AL10;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** OpenAL caps every source at 100% unless its limit is raised (extension AL_SOFT_gain_clamp_ex, part of the game's OpenAL). */
@Mixin(Channel.class)
public class ChannelMixin {
   @Shadow
   @Final
   private int source;

   @Inject(method = "setVolume", at = @At("HEAD"))
   private void fluffy$raiseLimit(float volume, CallbackInfo ci) {
      if (volume > 1.0F && AL10.alIsExtensionPresent("AL_SOFT_gain_clamp_ex")) {
         AL10.alSourcef(this.source, AL10.AL_MAX_GAIN, volume);
      }
   }
}
