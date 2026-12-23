package com.fluffyaddons.mixin.itemanimations;

import com.fluffyaddons.features.itemanimations.ItemAnimations;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Your own hands and what they hold, in first person. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class ItemInHandRendererMixin {
   /** Hands lag behind a little when you look around: two small turns that can be left out. */
   @WrapWithCondition(method = "submitHandsWithItems", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;rotateDegrees(Lcom/mojang/math/Axis;F)V"))
   private boolean fluffy$sway(PoseStack pose, Axis axis, float degrees) {
      return !ItemAnimations.steadyHands();
   }

   @ModifyExpressionValue(method = "submitHandsWithItems", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;swingAnimation:F"))
   private float fluffy$swingProgress(float vanilla, @Local(argsOnly = true) float partialTick, @Local(argsOnly = true) FirstPersonHandsAndItemsRenderState hands) {
      return ItemAnimations.firstPersonSwing(vanilla, hands.attackHand, partialTick);
   }

   /** How far the item is lowered while it's being swapped. 0 is all the way up. */
   @ModifyVariable(method = "applyItemArmTransform", at = @At("HEAD"), argsOnly = true)
   private float fluffy$lowered(float lowered, @Local(argsOnly = true) HumanoidArm arm) {
      return ItemAnimations.staysUp(arm) ? 0.0F : lowered;
   }

   @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER))
   private void fluffy$place(CallbackInfo ci, @Local(argsOnly = true) ItemStack held, @Local(argsOnly = true) PoseStack pose) {
      if (!held.isEmpty()) ItemAnimations.place(pose, held);
   }

   @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
   private void fluffy$size(CallbackInfo ci, @Local(argsOnly = true) ItemStack held, @Local(argsOnly = true) PoseStack pose) {
      ItemAnimations.size(pose, held);
   }

   /** The three sines before the first move carry an empty hand forward in a swing. */
   @ModifyExpressionValue(method = "renderPlayerArm", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;sin(D)F"),
      slice = @Slice(to = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V", ordinal = 0)))
   private float fluffy$handReach(float sine, @Local(argsOnly = true) HumanoidArm arm) {
      return ItemAnimations.swingsInPlace(arm) ? 0.0F : sine;
   }

   /** The same for a held item. */
   @WrapWithCondition(method = "swingArm", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"))
   private boolean fluffy$itemReach(PoseStack pose, float x, float y, float z, @Local(argsOnly = true) HumanoidArm arm) {
      return !ItemAnimations.swingsInPlace(arm);
   }

   @WrapOperation(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;applyItemArmTransform(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/HumanoidArm;F)V"))
   private void fluffy$swordBlock(FirstPersonHandsAndItemsRenderer self, PoseStack pose, HumanoidArm arm, float lowered, Operation<Void> original, @Local(argsOnly = true) InteractionHand hand) {
      original.call(self, pose, arm, lowered);
      if (ItemAnimations.swordBlocking(hand)) ItemAnimations.applySwordBlock(pose, arm);
   }
}
