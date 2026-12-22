package com.fluffyaddons.mixin.fun;

import com.fluffyaddons.features.fun.HubMapPicture;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.state.TextDisplayEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hub Map Picture: draws your picture where the Hub's big map would be. */
@Mixin(DisplayRenderer.TextDisplayRenderer.class)
public class HubMapPictureMixin {
   @Inject(method = "submitInner(Lnet/minecraft/client/renderer/entity/state/TextDisplayEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IF)V", at = @At("HEAD"), cancellable = true)
   private void fluffy$hubMap(TextDisplayEntityRenderState state, PoseStack pose, SubmitNodeCollector collector, int light, float progress, CallbackInfo ci) {
      if (HubMapPicture.INSTANCE.submit(state, pose, collector, light)) ci.cancel();
   }
}
