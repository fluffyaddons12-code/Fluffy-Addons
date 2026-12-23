package com.fluffyaddons.mixin.renderoptimiser;

import com.fluffyaddons.features.renderoptimiser.RenderOptimiser;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Menu and HUD text: decides over the shadow the caller asked for. */
@Mixin(GuiGraphicsExtractor.class)
public class GuiTextShadowMixin {
   @ModifyVariable(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V", at = @At("HEAD"), argsOnly = true)
   private boolean fluffy$shadow(boolean asked) {
      return RenderOptimiser.textShadow(asked);
   }
}
