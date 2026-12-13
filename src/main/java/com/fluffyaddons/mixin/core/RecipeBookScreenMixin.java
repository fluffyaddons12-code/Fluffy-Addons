package com.fluffyaddons.mixin.core;

import com.fluffyaddons.core.util.ContainerHooks;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws container overlays (e.g. slot binding lines) above the slots but below tooltips. */
@Mixin(AbstractRecipeBookScreen.class)
public abstract class RecipeBookScreenMixin {
   @Inject(
      method = "extractRenderState",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;nextStratum()V", ordinal = 0, shift = At.Shift.AFTER)
   )
   private void fluffy$overlay(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
      ContainerHooks.overlay((AbstractContainerScreen<?>)(Object)this, g, mouseX, mouseY);
   }
}
