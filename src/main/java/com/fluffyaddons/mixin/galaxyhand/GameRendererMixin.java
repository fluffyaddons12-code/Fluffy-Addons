package com.fluffyaddons.mixin.galaxyhand;

import com.fluffyaddons.features.galaxyhand.GalaxyData;
import com.fluffyaddons.features.galaxyhand.HandGlow;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({GameRenderer.class})
public class GameRendererMixin {
   @Inject(
      method = {"render"},
      at = {@At("HEAD")}
   )
   private void galaxyhand$updateData(CallbackInfo ci) {
      GalaxyData.update();
   }

   /** The hand is drawn and nothing else is in the depth picture yet. */
   @Inject(method = "renderItemInHand", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4fStack;popMatrix()Lorg/joml/Matrix4fStack;", remap = false))
   private void galaxyhand$glow(CameraRenderState camera, PlayerRenderState player, GpuTextureView depth, CallbackInfo ci) {
      HandGlow.afterHand(depth);
   }
}
