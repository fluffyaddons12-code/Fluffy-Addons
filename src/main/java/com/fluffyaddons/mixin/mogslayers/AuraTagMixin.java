package com.fluffyaddons.mixin.mogslayers;

import com.fluffyaddons.features.mogslayers.Aura;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mogblock: a player's title and aura on a line above their name, only when the name itself is drawn. */
@Mixin(AvatarRenderer.class)
public abstract class AuraTagMixin {
   @Inject(method = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At("RETURN"), require = 0)
   private void fluffy$aura(AvatarRenderState state, PoseStack pose, SubmitNodeCollector out, CameraRenderState cam, CallbackInfo ci) {
      if (state.nameTag == null || state.nameTagAttachment == null) {
         return;
      }
      Component aura = Aura.above(state.id);
      if (aura == null) {
         return;
      }
      float line = 9.0F * 1.15F * 0.025F;
      pose.pushPose();
      pose.translate(0.0F, state.scoreText == null ? line : line * 2.0F, 0.0F);
      out.submitNameTag(pose, state.nameTagAttachment, state.showExtraEars ? -10 : 0, aura, !state.isDiscrete, state.lightCoords, cam);
      pose.popPose();
   }
}
