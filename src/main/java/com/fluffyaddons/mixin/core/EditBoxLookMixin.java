package com.fluffyaddons.mixin.core;

import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.WidgetLook;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Text boxes on our own screens use our look; every other screen keeps the vanilla one. */
@Mixin(EditBox.class)
public abstract class EditBoxLookMixin {
   @WrapOperation(method = "extractWidgetRenderState", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
   private void fluffy$box(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, Operation<Void> original) {
      if (WidgetLook.ours()) FluffyScreen.field(g, x, y, w, h, ((EditBox) (Object) this).isFocused());
      else original.call(g, pipeline, sprite, x, y, w, h);
   }
}
