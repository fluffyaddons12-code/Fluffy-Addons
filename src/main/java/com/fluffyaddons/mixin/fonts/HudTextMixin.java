package com.fluffyaddons.mixin.fonts;

import com.fluffyaddons.core.ui.Fonts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Text in the mod's HUDs is laid out after the HUD pass, so it is given the chosen font as it is submitted. */
@Mixin(GuiGraphicsExtractor.class)
public class HudTextMixin {
   @ModifyVariable(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V",
      at = @At("HEAD"), argsOnly = true, require = 0)
   private FormattedCharSequence fluffy$hudFont(FormattedCharSequence text) {
      FontDescription font = Fonts.ownFont();
      if (font == null) {
         return text;
      }
      return sink -> text.accept((i, style, codePoint) -> {
         FontDescription now = style.getFont();
         return sink.accept(i, Fonts.isDefault(now) || font.equals(now) ? style.withFont(font) : style, codePoint);
      });
   }
}
