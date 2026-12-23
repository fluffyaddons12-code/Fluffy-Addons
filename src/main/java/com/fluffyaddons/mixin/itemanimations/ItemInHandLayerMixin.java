package com.fluffyaddons.mixin.itemanimations;

import com.fluffyaddons.features.itemanimations.ItemAnimations;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Items in the hands of players seen from outside. */
@Mixin(ItemInHandLayer.class)
public class ItemInHandLayerMixin {
   @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
      target = "Lnet/minecraft/client/model/ArmedModel;translateToHand(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V"))
   private void fluffy$inHand(CallbackInfo ci, @Local(argsOnly = true) ArmedEntityRenderState holder, @Local(argsOnly = true) ItemStack held, @Local(argsOnly = true) PoseStack pose) {
      if (holder instanceof AvatarRenderState player && !held.isEmpty()) ItemAnimations.placeThirdPerson(pose, player.id, held);
   }
}
