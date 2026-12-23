package com.fluffyaddons.mixin.renderoptimiser;

import com.fluffyaddons.features.renderoptimiser.RenderOptimiser;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The flames across the screen while you burn. */
@Mixin(ScreenEffectRenderer.class)
public class ScreenEffectRendererMixin {
   @WrapWithCondition(method = "submit", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ScreenEffectRenderer;submitFire(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;)V"))
   private boolean fluffy$fire(PoseStack pose, SubmitNodeCollector out, TextureAtlasSprite flames) {
      return !RenderOptimiser.should(RenderOptimiser.c().hideFire);
   }
}
