package com.fluffyaddons.mixin.cape;

import com.fluffyaddons.features.cape.WaveyCapesCompat;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Wavey Capes support: puts the Fluffy cape in the player's skin so Wavey Capes draws it. */
@Mixin(AvatarRenderer.class)
public class CapeSkinMixin {
   @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("RETURN"))
   private void fluffy$waveyCape(Avatar avatar, AvatarRenderState state, float pt, CallbackInfo ci) {
      try {
         WaveyCapesCompat.apply(state);
      } catch (Throwable ignored) {
      }
   }
}
