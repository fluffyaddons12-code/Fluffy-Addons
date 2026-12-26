package com.fluffyaddons.mixin.motionblur;

import com.fluffyaddons.features.mogslayers.MogWarp;
import com.fluffyaddons.features.motionblur.MotionBlur;
import com.fluffyaddons.features.shaders.Shaders;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Motion Blur, Fluffy Shaders and Mogblock's screen warp: the two moments it can work at, with and without the hand in the picture. */
@Mixin(GameRenderer.class)
public abstract class WorldDrawnMixin {
   @Shadow
   @Final
   private GameRenderState gameRenderState;

   @Inject(method = "render3dHud", at = @At("HEAD"))
   private void fluffy$beforeHand(CallbackInfo ci) {
      MotionBlur.INSTANCE.beforeHand(this.gameRenderState.levelRenderState.cameraRenderState);
   }

   @Inject(method = "applyPostEffects", at = @At("TAIL"))
   private void fluffy$afterHand(CallbackInfo ci) {
      MotionBlur.INSTANCE.afterHand(this.gameRenderState.levelRenderState.cameraRenderState);
      Shaders.INSTANCE.afterHand(this.gameRenderState.levelRenderState.cameraRenderState);
      if (!this.gameRenderState.levelRenderState.cameraRenderState.isPanoramicMode) MogWarp.afterHand();
   }
}
