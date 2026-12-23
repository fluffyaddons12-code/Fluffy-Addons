package com.fluffyaddons.mixin.itemanimations;

import com.fluffyaddons.features.itemanimations.ItemAnimations;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Swings and the sword block of players seen from outside. */
@Mixin(AvatarRenderer.class)
public class AvatarRendererMixin {
   /** The last swing of each player whose slowed swing outlasts the normal one. */
   @Unique
   private static final Map<Integer, LivingEntity.SwingDescription> fluffy$swings = new HashMap<>();

   @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("RETURN"))
   private void fluffy$swingAndBlock(Avatar player, AvatarRenderState state, float partialTick, CallbackInfo ci) {
      LivingEntity.SwingDescription swing = state.currentSwing;
      if (!ItemAnimations.isMap(player.getItemInHand(swing == null ? InteractionHand.MAIN_HAND : swing.hand()))) {
         state.swingAnimation = ItemAnimations.thirdPersonSwing(state.swingAnimation, state.id);
         if (swing != null) fluffy$swings.put(state.id, swing);
         else if (ItemAnimations.isSlowed(state.id)) state.currentSwing = fluffy$swings.get(state.id);
         else fluffy$swings.remove(state.id);
      }
      if (player == Minecraft.getInstance().player && ItemAnimations.swordBlockingThirdPerson()) {
         if (state.mainArm == HumanoidArm.LEFT) state.leftArmPose = HumanoidModel.ArmPose.BLOCK;
         else state.rightArmPose = HumanoidModel.ArmPose.BLOCK;
      }
   }
}
