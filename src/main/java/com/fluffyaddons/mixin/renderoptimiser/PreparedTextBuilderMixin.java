package com.fluffyaddons.mixin.renderoptimiser;

import com.fluffyaddons.features.renderoptimiser.RenderOptimiser;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Text that carries its own shadow colour: colour 0 is no shadow. */
@Mixin(targets = "net.minecraft.client.gui.Font$PreparedTextBuilder")
public class PreparedTextBuilderMixin {
   @ModifyReturnValue(method = "getShadowColor", at = @At("RETURN"))
   private int fluffy$noShadow(int colour) {
      return RenderOptimiser.textShadow(true) ? colour : 0;
   }
}
