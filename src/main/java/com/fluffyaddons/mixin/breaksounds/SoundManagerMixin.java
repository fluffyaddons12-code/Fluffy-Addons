package com.fluffyaddons.mixin.breaksounds;

import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.core.util.SoundLog;
import com.fluffyaddons.features.arrowhit.ArrowHitSound;
import com.fluffyaddons.features.breaksounds.BreakSounds;
import com.fluffyaddons.features.organdonor.OrganDonorMute;
import com.fluffyaddons.features.soundtoggles.SoundToggles;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundManager.class)
public class SoundManagerMixin {
   @Inject(method = "play", at = @At("HEAD"), cancellable = true)
   private void fluffy$breakSound(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
      if (ModSounds.playing()) {
         if (SoundToggles.mutesOwn(sound)) {
            cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
         }
         return;
      }
      SoundLog.record(sound);
      com.fluffyaddons.features.endermanferocity.EndermanFerocity.onSound(sound);
      if (SoundToggles.muted(sound) || OrganDonorMute.muted(sound) || com.fluffyaddons.features.diana.BurrowGuesser.muted(sound)
         || ArrowHitSound.intercept(sound) || BreakSounds.intercept(sound)) {
         cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
      }
   }

   @Inject(method = "playDelayed", at = @At("HEAD"), cancellable = true)
   private void fluffy$breakSoundDelayed(SoundInstance sound, int delay, CallbackInfo ci) {
      SoundLog.record(sound);
      com.fluffyaddons.features.endermanferocity.EndermanFerocity.onSound(sound);
      if (SoundToggles.muted(sound) || OrganDonorMute.muted(sound) || com.fluffyaddons.features.diana.BurrowGuesser.muted(sound)
         || ArrowHitSound.intercept(sound) || BreakSounds.intercept(sound)) {
         ci.cancel();
      }
   }
}
