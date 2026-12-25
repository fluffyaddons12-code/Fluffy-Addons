package com.fluffyaddons.mixin.custominventory;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.fluffyaddons.features.custominventory.CustomInventory;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skips vanilla container textures and lightens container labels while Custom Inventory is on. */
@Mixin(GuiGraphicsExtractor.class)
public class GuiBlitMixin {
   @Inject(method = "blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V", at = @At("HEAD"), cancellable = true)
   private void fluffy$blit10(RenderPipeline p, Identifier id, int x, int y, float u, float v, int w, int h, int tw, int th, CallbackInfo ci) {
      if (CustomInventory.skipTexture(id)) ci.cancel();
   }

   @Inject(method = "blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIII)V", at = @At("HEAD"), cancellable = true)
   private void fluffy$blit11(RenderPipeline p, Identifier id, int x, int y, float u, float v, int w, int h, int tw, int th, int c, CallbackInfo ci) {
      if (CustomInventory.skipTexture(id)) ci.cancel();
   }

   @Inject(method = "blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIII)V", at = @At("HEAD"), cancellable = true)
   private void fluffy$blit12(RenderPipeline p, Identifier id, int x, int y, float u, float v, int w, int h, int uw, int vh, int tw, int th, CallbackInfo ci) {
      if (CustomInventory.skipTexture(id)) ci.cancel();
   }

   @Inject(method = "blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V", at = @At("HEAD"), cancellable = true)
   private void fluffy$blit13(RenderPipeline p, Identifier id, int x, int y, float u, float v, int w, int h, int uw, int vh, int tw, int th, int c, CallbackInfo ci) {
      if (CustomInventory.skipTexture(id)) ci.cancel();
   }

   @ModifyVariable(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V", at = @At("HEAD"), argsOnly = true, ordinal = 2)
   private int fluffy$labelColor(int color) {
      return CustomInventory.labelColor(color);
   }

   @ModifyVariable(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V", at = @At("HEAD"), argsOnly = true)
   private FormattedCharSequence fluffy$labelText(FormattedCharSequence text) {
      return CustomInventory.labelText(text);
   }
}
