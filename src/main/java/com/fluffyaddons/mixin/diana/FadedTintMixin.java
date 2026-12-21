package com.fluffyaddons.mixin.diana;

import com.fluffyaddons.features.diana.RareMobHelper;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The opacity of those ghosts. The game's own is a fixed 15%. */
@Mixin(LivingEntityRenderer.class)
public class FadedTintMixin {
   @ModifyExpressionValue(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
      at = @At(value = "CONSTANT", args = "intValue=654311423"), require = 0)
   private int fluffy$fadeTint(int vanilla, @Local(argsOnly = true) LivingEntityRenderState state) {
      return RareMobHelper.fadeTint(state, vanilla);
   }
}
