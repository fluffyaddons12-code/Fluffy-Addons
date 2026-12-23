package com.fluffyaddons.mixin.tweaks;

import com.fluffyaddons.features.tweaks.InstantSneak;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Instant Sneak: the camera eases from an old to a new eye height, so with both at the real one there is nothing to ease. */
@Mixin(Camera.class)
public abstract class InstantSneakMixin {
   @Shadow
   private Entity entity;
   @Shadow
   private float eyeHeight;
   @Shadow
   private float eyeHeightOld;

   @Inject(method = "alignWithEntity", at = @At("HEAD"), require = 0)
   private void fluffyaddons$skipEyeHeightEasing(CallbackInfo ci) {
      if (this.entity == null || !InstantSneak.INSTANCE.isEnabled()) return;
      this.eyeHeight = this.eyeHeightOld = this.entity.getEyeHeight();
   }
}
