package com.fluffyaddons.mixin.core;

import com.fluffyaddons.core.ui.VanillaRound;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Minecraft's sliders match the rounded buttons while Smooth edges is on. */
@Mixin(AbstractSliderButton.class)
public abstract class SliderLookMixin {
   @WrapOperation(method = "extractWidgetRenderState", at = @At(value = "INVOKE", ordinal = 0,
      target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V"))
   private void fluffy$track(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, int color, Operation<Void> original) {
      if (VanillaRound.on()) {
         AbstractSliderButton s = (AbstractSliderButton) (Object) this;
         VanillaRound.box(g, x, y, w, h, s.active, s.isHoveredOrFocused(), color);
      } else {
         original.call(g, pipeline, sprite, x, y, w, h, color);
      }
   }

   @WrapOperation(method = "extractWidgetRenderState", at = @At(value = "INVOKE", ordinal = 1,
      target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V"))
   private void fluffy$knob(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, int color, Operation<Void> original) {
      if (VanillaRound.on()) {
         AbstractSliderButton s = (AbstractSliderButton) (Object) this;
         VanillaRound.knob(g, x, y, w, h, s.active, s.isHoveredOrFocused(), color);
      } else {
         original.call(g, pipeline, sprite, x, y, w, h, color);
      }
   }
}
