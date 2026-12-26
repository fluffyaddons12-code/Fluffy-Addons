package com.fluffyaddons.mixin.mapshrink;

import com.fluffyaddons.features.mapshrink.MapShrink;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The window leaves fullscreen while it is shrunk; the player's fullscreen option stays as it was. */
@Mixin(Minecraft.class)
public abstract class FullscreenOptionMixin {
   @Inject(method = "fullscreenStateChanged", at = @At("HEAD"), cancellable = true)
   private void fluffy$keepFullscreenOption(boolean fullscreen, CallbackInfo ci) {
      if (MapShrink.active()) ci.cancel();
   }
}
