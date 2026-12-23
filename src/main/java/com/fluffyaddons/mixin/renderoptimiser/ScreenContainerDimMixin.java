package com.fluffyaddons.mixin.renderoptimiser;

import com.fluffyaddons.features.renderoptimiser.RenderOptimiser;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The dark layer behind menus with items in them: its two colours get the chosen strength. */
@Mixin(Screen.class)
public class ScreenContainerDimMixin {
   @ModifyArg(method = "extractTransparentBackground", index = 4, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fillGradient(IIIIII)V"))
   private int fluffy$top(int argb) {
      return this.fluffy$dimmed(argb);
   }

   @ModifyArg(method = "extractTransparentBackground", index = 5, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fillGradient(IIIIII)V"))
   private int fluffy$bottom(int argb) {
      return this.fluffy$dimmed(argb);
   }

   @Unique
   private int fluffy$dimmed(int argb) {
      if (!((Object)this instanceof AbstractContainerScreen<?>) || !RenderOptimiser.INSTANCE.isEnabled()) return argb;
      int alpha = Math.round((argb >>> 24) * (RenderOptimiser.c().containerDim / 100.0F));
      return argb & 0x00FFFFFF | alpha << 24;
   }
}
