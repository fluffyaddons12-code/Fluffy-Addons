package com.fluffyaddons.mixin.core;

import com.fluffyaddons.core.ui.SharpItems;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Item icons are drawn once into a shared picture; on screens that ask for it, that picture has twice the detail. */
@Mixin(GuiRenderer.class)
public class SharpItemsMixin {
   @ModifyExpressionValue(method = "getGuiScaleInvalidatingItemAtlasIfChanged", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/state/WindowRenderState;guiScale:I"))
   private int fluffyaddons$detail(int scale) {
      return SharpItems.on(scale) ? scale * 2 : scale;
   }

   @ModifyExpressionValue(method = "submitBlitFromItemAtlas", at = @At(value = "FIELD", target = "Lcom/mojang/renderpearl/api/textures/FilterMode;NEAREST:Lcom/mojang/renderpearl/api/textures/FilterMode;"))
   private FilterMode fluffyaddons$smooth(FilterMode mode) {
      return SharpItems.active() ? FilterMode.LINEAR : mode;
   }
}
