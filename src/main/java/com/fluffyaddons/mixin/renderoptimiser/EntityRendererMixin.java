// Ported from quoi! 1.6.0 by jcnlk (https://github.com/jcnlk/quoi), GPL-3.0.
package com.fluffyaddons.mixin.renderoptimiser;

import com.fluffyaddons.features.renderoptimiser.RenderOptimiser;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public class EntityRendererMixin<T extends Entity> {
   @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
   //#if MC >= 26.3
   //$$ private void fluffy$hideEntity(T entity, Frustum frustum, double x, double y, double z, float pt, CallbackInfoReturnable<Boolean> cir) {
   //#else
   private void fluffy$hideEntity(T entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
   //#endif
      if (RenderOptimiser.hideEntity(entity)) {
         cir.setReturnValue(false);
      }
   }
}
