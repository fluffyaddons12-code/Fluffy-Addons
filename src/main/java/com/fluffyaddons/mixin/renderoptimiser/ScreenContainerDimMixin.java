// Ported from quoi! 1.6.0 by jcnlk (https://github.com/jcnlk/quoi), GPL-3.0.
package com.fluffyaddons.mixin.renderoptimiser;

import com.fluffyaddons.features.renderoptimiser.RenderOptimiser;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(Screen.class)
public class ScreenContainerDimMixin {
   @ModifyArgs(
      method = "extractTransparentBackground",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fillGradient(IIIIII)V")
   )
   private void fluffy$containerDim(Args args) {
      if (!((Object) this instanceof AbstractContainerScreen<?>) || !RenderOptimiser.INSTANCE.isEnabled()) {
         return;
      }
      float opacity = RenderOptimiser.c().containerDim / 100.0F;
      for (int i = 4; i <= 5; i++) {
         int colour = args.get(i);
         int alpha = Math.round((colour >>> 24) * opacity);
         args.set(i, alpha << 24 | colour & 0xFFFFFF);
      }
   }
}
