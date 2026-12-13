package com.fluffyaddons.mixin.scoreboard;

import com.fluffyaddons.features.scoreboard.CustomScoreboard;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.scores.Objective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hides the vanilla sidebar while Custom Scoreboard draws its own. */
@Mixin(Hud.class)
public class SidebarMixin {
   @Inject(method = "displayScoreboardSidebar", at = @At("HEAD"), cancellable = true)
   private void fluffy$hideSidebar(GuiGraphicsExtractor g, Objective objective, CallbackInfo ci) {
      if (CustomScoreboard.replacesVanilla()) {
         ci.cancel();
      }
   }
}
