package com.fluffyaddons.mixin.darkmode;

import com.fluffyaddons.features.darkmode.DarkMode;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public class HudDarkModeMixin {
   @Inject(method = "extractRenderState", at = @At("HEAD"))
   private void fluffy$darkPre(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
      DarkMode.draw(g, false);
   }

   @Inject(method = "extractRenderState", at = @At("TAIL"))
   private void fluffy$darkPost(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
      DarkMode.draw(g, true);
   }
}
