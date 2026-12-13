package com.fluffyaddons.mixin.renderoptimiser;

import com.fluffyaddons.features.renderoptimiser.RenderOptimiser;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Full bright for the 26.2 lightmap: once vanilla has filled the lightmap state, push the ambient colour far past 1
 * so every light level clamps to full white in lightmap.fsh, and drop the darkening terms (Darkness effect, boss fog,
 * brightness slider) so nothing pulls it back down.
 */
@Mixin(LightmapRenderStateExtractor.class)
public class LightmapMixin {
   @Unique
   private static final Vector3fc FULL = new Vector3f(15.0F);

   // TAIL is the last return, reached only when the state was actually rebuilt (not the early outs).
   @Inject(method = "extract", at = @At("TAIL"))
   private void fluffy$fullBright(LightmapRenderState state, float partialTick, CallbackInfo ci) {
      if (RenderOptimiser.should(RenderOptimiser.c().fullBright)) {
         state.ambientColor = FULL;
         state.darknessEffectScale = 0.0F;
         state.bossOverlayWorldDarkening = 0.0F;
      }
   }
}
