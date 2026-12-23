package com.fluffyaddons.mixin.itemanimations;

import com.fluffyaddons.features.itemanimations.ItemAnimations;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A spyglass held to the eye. */
@Mixin(PlayerItemInHandLayer.class)
public class PlayerItemInHandLayerMixin {
   @Inject(method = "renderItemHeldToEye", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
   private void fluffy$atEye(CallbackInfo ci, @Local(argsOnly = true) AvatarRenderState player, @Local(argsOnly = true) PoseStack pose) {
      ItemAnimations.placeThirdPerson(pose, player.id, ItemStack.EMPTY);
   }
}
