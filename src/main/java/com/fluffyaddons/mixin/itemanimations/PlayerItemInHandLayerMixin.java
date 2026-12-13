// Ported from quoi! 1.6.0 (Item Animations by Kyleen; quoi by jcnlk, https://github.com/jcnlk/quoi), GPL-3.0.
package com.fluffyaddons.mixin.itemanimations;

import com.mojang.blaze3d.vertex.PoseStack;
import com.fluffyaddons.features.itemanimations.ItemAnimations;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerItemInHandLayer.class)
public class PlayerItemInHandLayerMixin {
   @Inject(method = "renderItemHeldToEye", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
   private void fluffy$eyeItem(AvatarRenderState state, HumanoidArm arm, PoseStack pose, SubmitNodeCollector out, int light, CallbackInfo ci) {
      ItemAnimations.applyThirdPerson(pose, state.id, null);
   }
}
