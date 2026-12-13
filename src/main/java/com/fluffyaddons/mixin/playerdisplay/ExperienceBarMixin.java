// Ported from Odin 0.4.2 by odtheking (https://github.com/odtheking/Odin), BSD-3-Clause.
package com.fluffyaddons.mixin.playerdisplay;

import com.fluffyaddons.features.playerdisplay.PlayerDisplay;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.contextualbar.ExperienceBar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ExperienceBar.class)
public class ExperienceBarMixin {
   @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
   private void fluffy$xpBar(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
      if (PlayerDisplay.cancel(PlayerDisplay.Overlay.XP)) ci.cancel();
   }
}
