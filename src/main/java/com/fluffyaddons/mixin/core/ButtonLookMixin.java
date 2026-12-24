package com.fluffyaddons.mixin.core;

import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.VanillaRound;
import com.fluffyaddons.core.ui.WidgetLook;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Buttons on our own screens use our look; elsewhere they get rounded corners while Smooth edges is on. */
@Mixin(AbstractButton.class)
public abstract class ButtonLookMixin {
   @WrapOperation(method = "extractDefaultSprite", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V"))
   private void fluffy$button(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, int color, Operation<Void> original) {
      if (WidgetLook.ours()) {
         AbstractButton b = (AbstractButton) (Object) this;
         Theme.button(g, x, y, w, h, b.active && b.isHoveredOrFocused() ? 1.0F : 0.0F, false);
      } else if (VanillaRound.on()) {
         AbstractButton b = (AbstractButton) (Object) this;
         VanillaRound.box(g, x, y, w, h, b.active, b.isHoveredOrFocused(), color);
      } else {
         original.call(g, pipeline, sprite, x, y, w, h, color);
      }
   }
}
