package com.fluffyaddons.mixin.tweaks;

import com.fluffyaddons.features.tweaks.InstantSneak;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Instant Sneak: the camera uses the real eye height instead of the eased one (both float lerps here are the eye height). */
@Mixin(Camera.class)
public abstract class InstantSneakMixin {
   @Shadow
   private Entity entity;

   @ModifyExpressionValue(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;lerp(FFF)F"), require = 0)
   private float fluffyaddons$instantEyeHeight(float eased) {
      return this.entity != null && InstantSneak.INSTANCE.isEnabled() ? this.entity.getEyeHeight() : eased;
   }
}
