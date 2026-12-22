package com.fluffyaddons.mixin.zoom;

import com.fluffyaddons.features.mogslayers.Mogslayers;
import com.fluffyaddons.features.zoom.Zoom;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zoom: narrows the world FOV (the hand keeps its own FOV). Mogslayers: a small punch on the beat in mog mode. */
@Mixin(Camera.class)
public class CameraFovMixin {
   @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
   private void fluffy$zoom(float partialTick, CallbackInfoReturnable<Float> cir) {
      float fov = cir.getReturnValueF();
      float zoomed = Zoom.fov(fov) * Mogslayers.fovPunch();
      if (zoomed != fov) {
         cir.setReturnValue(zoomed);
      }
   }
}
