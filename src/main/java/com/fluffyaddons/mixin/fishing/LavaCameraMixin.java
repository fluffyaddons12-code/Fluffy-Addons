package com.fluffyaddons.mixin.fishing;

import com.fluffyaddons.features.fishing.FishingView;
import net.minecraft.client.Camera;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lava to Water: no orange fog when your head is in lava that looks like water. Based on Feesh (Apache-2.0). */
@Mixin(Camera.class)
public abstract class LavaCameraMixin {
   @Inject(method = "getFluidInCamera", at = @At("RETURN"), cancellable = true)
   private void fluffy$lavaFog(CallbackInfoReturnable<FogType> cir) {
      if (cir.getReturnValue() == FogType.LAVA && FishingView.Lava.active()) cir.setReturnValue(FogType.WATER);
   }
}
