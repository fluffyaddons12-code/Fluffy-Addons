package com.fluffyaddons.mixin.renderoptimiser;

import com.fluffyaddons.features.renderoptimiser.RenderOptimiser;
import com.fluffyaddons.features.witherborn.HideWitherborn;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Of the entities the game is about to draw, leaves out the hidden ones. */
@Mixin(EntityRenderer.class)
public class EntityRendererMixin<T extends Entity> {
   @ModifyReturnValue(method = "shouldRender", at = @At("RETURN"))
   private boolean fluffy$unlessHidden(boolean drawn, T entity) {
      return drawn && !RenderOptimiser.hides(entity) && !HideWitherborn.hides(entity);
   }
}
