package com.fluffyaddons.mixin.particlehider;

import com.fluffyaddons.features.particlehider.ParticleHider;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ParticleEngine.class)
public class ParticleEngineMixin {
   /**
    * Hidden particles are still created and returned, just never added to the engine, so they never tick or
    * render. Returning null instead crashed vanilla callers that use the result, e.g. firework stars calling
    * setTrail on each spark.
    */
   @Unique
   private int fluffy$hiding;

   @Inject(method = "createParticle", at = @At("HEAD"))
   private void fluffy$hideType(ParticleOptions options, double x, double y, double z, double dx, double dy, double dz, CallbackInfoReturnable<Particle> cir) {
      if (this.fluffy$hiding > 0 || ParticleHider.hidden(options.getType()) || com.fluffyaddons.features.blazeslayer.BlazeSlayer.clearView()) {
         this.fluffy$hiding++;
      }
   }

   @Inject(method = "createParticle", at = @At("RETURN"))
   private void fluffy$hideTypeEnd(ParticleOptions options, double x, double y, double z, double dx, double dy, double dz, CallbackInfoReturnable<Particle> cir) {
      if (this.fluffy$hiding > 0) {
         this.fluffy$hiding--;
      }
   }

   /** Safety net: if a provider ever threw mid-create, don't keep hiding everything. */
   @Inject(method = "tick", at = @At("HEAD"))
   private void fluffy$resetHiding(CallbackInfo ci) {
      this.fluffy$hiding = 0;
   }

   @Inject(method = "add", at = @At("HEAD"), cancellable = true)
   private void fluffy$hideAdded(Particle particle, CallbackInfo ci) {
      if (this.fluffy$hiding > 0 || ParticleHider.hideAll() || particle instanceof TerrainParticle && ParticleHider.hideBlockBits()) {
         ci.cancel();
      }
   }
}
