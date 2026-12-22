package com.fluffyaddons.mixin.mogslayers;

import com.fluffyaddons.features.mogslayers.Mogslayers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mogslayers: tilts the picture a little in mog mode. Only the drawing moves, never where you aim. */
@Mixin(GameRenderer.class)
public class CameraShakeMixin {
   @Inject(method = "bobHurt", at = @At("HEAD"))
   private void fluffy$mogShake(CameraRenderState camera, PoseStack pose, CallbackInfo ci) {
      float roll = Mogslayers.roll();
      if (roll != 0.0F) {
         pose.rotateDegrees(Axis.ZP, roll);
      }
   }
}
