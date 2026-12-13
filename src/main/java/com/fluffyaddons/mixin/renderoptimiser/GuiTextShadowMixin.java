// Ported from quoi! 1.6.0 by jcnlk (https://github.com/jcnlk/quoi), GPL-3.0.
package com.fluffyaddons.mixin.renderoptimiser;

import com.fluffyaddons.features.renderoptimiser.RenderOptimiser;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(GuiGraphicsExtractor.class)
public class GuiTextShadowMixin {
   @Redirect(
      method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V",
      at = @At(value = "NEW", target = "Lnet/minecraft/client/renderer/state/gui/GuiTextRenderState;")
   )
   private GuiTextRenderState fluffy$textShadow(Font font, FormattedCharSequence text, Matrix3x2fc matrix, int x, int y, int color, int backgroundColor, boolean shadow, boolean includeEmpty, ScreenRectangle clipBounds) {
      return new GuiTextRenderState(font, text, matrix, x, y, color, backgroundColor, RenderOptimiser.textShadow(shadow), includeEmpty, clipBounds);
   }
}
