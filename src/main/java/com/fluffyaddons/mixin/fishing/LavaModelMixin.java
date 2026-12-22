package com.fluffyaddons.mixin.fishing;

import com.fluffyaddons.features.fishing.FishingView;
import java.util.Map;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidStateModelSet;
import net.minecraft.client.resources.model.sprite.MaterialBaker;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lava to Water: hands out a water model for lava. Based on Feesh (Apache-2.0). */
@Mixin(FluidStateModelSet.class)
public abstract class LavaModelMixin {
   @Inject(method = "bake", at = @At("RETURN"))
   private static void fluffy$bakeLava(MaterialBaker materials, CallbackInfoReturnable<Map<Fluid, FluidModel>> cir) {
      FishingView.Lava.bake(materials);
   }

   @Inject(method = "get", at = @At("HEAD"), cancellable = true)
   private void fluffy$lavaModel(FluidState state, CallbackInfoReturnable<FluidModel> cir) {
      if (!FishingView.Lava.active()) return;
      Fluid f = state.getType();
      if (f != Fluids.LAVA && f != Fluids.FLOWING_LAVA) return;
      FluidModel m = FishingView.Lava.model();
      if (m != null) cir.setReturnValue(m);
   }
}
