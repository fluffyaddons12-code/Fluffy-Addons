package com.fluffyaddons.mixin.customnames;

import com.fluffyaddons.features.customnames.NameReplacer;
import net.minecraft.client.gui.Font;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Every piece of text (chat, tab, scoreboard, menus, name tags) is laid out here before drawing. */
@Mixin(Font.class)
public class FontNamesMixin {
   @ModifyVariable(
      method = "prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;",
      at = @At("HEAD"),
      argsOnly = true
   )
   private FormattedCharSequence fluffy$customNames(FormattedCharSequence text) {
      return NameReplacer.replace(text);
   }
}
