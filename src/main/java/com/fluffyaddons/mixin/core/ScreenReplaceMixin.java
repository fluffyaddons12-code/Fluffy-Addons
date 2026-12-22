package com.fluffyaddons.mixin.core;

import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.ScreenLayer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets a feature draw a container screen entirely itself (Terminal Solvers' custom menu), and feeds ScreenLayer. */
@Mixin(Screen.class)
public abstract class ScreenReplaceMixin {
   @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("HEAD"), cancellable = true, require = 0)
   private void fluffy$replace(GuiGraphicsExtractor g, int mouseX, int mouseY, float a, CallbackInfo ci) {
      if ((Object)this instanceof AbstractContainerScreen<?> s && ContainerHooks.replace(s, g, mouseX, mouseY)) {
         ScreenLayer.draw(s, g, mouseX, mouseY);
         ci.cancel();
      }
   }

   /** The screen is drawn, its tooltip is not yet. */
   @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;extractDeferredElements(IIF)V"))
   private void fluffy$belowTooltip(GuiGraphicsExtractor g, int mouseX, int mouseY, float a, CallbackInfo ci) {
      ScreenLayer.draw((Screen)(Object)this, g, mouseX, mouseY);
   }
}
