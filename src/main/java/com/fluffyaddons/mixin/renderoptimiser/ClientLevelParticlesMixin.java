package com.fluffyaddons.mixin.renderoptimiser;

import com.fluffyaddons.features.renderoptimiser.RenderOptimiser;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** All the ways to add a particle end in this one method. */
@Mixin(ClientLevel.class)
public class ClientLevelParticlesMixin {
   @Inject(method = "doAddParticle", at = @At("HEAD"), cancellable = true)
   private void fluffy$skipParticle(ParticleOptions particle, boolean force, boolean decreased, double x, double y, double z, double dx, double dy, double dz, CallbackInfo ci) {
      if (RenderOptimiser.hides(particle)) ci.cancel();
   }
}
