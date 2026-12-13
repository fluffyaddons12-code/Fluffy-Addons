package com.fluffyaddons.mixin.playerscale;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.fluffyaddons.features.playerscale.PlayerScale;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Applies Player Scale right after the renderer's own model scale, where the pose origin is at the player's feet. */
@Mixin(LivingEntityRenderer.class)
public class LivingEntityRendererMixin {
   @WrapOperation(method = "submit", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;scale(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V"))
   private void fluffy$playerScale(LivingEntityRenderer<?, ?, ?> self, LivingEntityRenderState state, PoseStack pose, Operation<Void> original) {
      original.call(self, state, pose);
      if (state instanceof AvatarRenderState s) {
         PlayerScale.INSTANCE.apply(s, pose);
      }
   }
}
