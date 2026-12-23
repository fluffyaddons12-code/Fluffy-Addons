package com.fluffyaddons.mixin.itemanimations;

import com.fluffyaddons.features.itemanimations.ItemAnimations;
import net.minecraft.client.renderer.entity.FishingHookRenderer;
import net.minecraft.client.renderer.entity.state.FishingHookRenderState;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The fishing line has to start at the rod, wherever that was moved. */
@Mixin(FishingHookRenderer.class)
public class FishingHookRendererMixin {
   @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/projectile/FishingHook;Lnet/minecraft/client/renderer/entity/state/FishingHookRenderState;F)V", at = @At("TAIL"))
   private void fluffy$lineStart(FishingHook bobber, FishingHookRenderState line, float partialTick, CallbackInfo ci) {
      line.lineOriginOffset = line.lineOriginOffset.add(ItemAnimations.rodMoved(bobber));
   }
}
