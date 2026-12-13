package com.fluffyaddons.mixin.fonts;

import com.fluffyaddons.core.ui.Fonts;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** "Use font everywhere": text that would use the default Minecraft font uses the chosen menu font instead. */
@Mixin(Style.class)
public class StyleFontMixin {
   @Inject(method = "getFont", at = @At("RETURN"), cancellable = true)
   private void fluffy$font(CallbackInfoReturnable<FontDescription> cir) {
      FontDescription swap = Fonts.everywhereFont();
      if (swap != null && Fonts.isDefault(cir.getReturnValue())) {
         cir.setReturnValue(swap);
      }
   }
}
