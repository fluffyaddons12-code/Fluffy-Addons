// Ported from quoi! 1.6.0 by jcnlk (https://github.com/jcnlk/quoi), GPL-3.0.
package com.fluffyaddons.mixin.renderoptimiser;

import com.fluffyaddons.features.renderoptimiser.RenderOptimiser;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LivingEntity.class)
public class LivingEntityPotionMixin {
   @Redirect(method = "tickEffects", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
   private void fluffy$potionBubbles(Level level, ParticleOptions p, double x, double y, double z, double vx, double vy, double vz) {
      if (!RenderOptimiser.should(RenderOptimiser.c().hidePotionBubbles)) {
         level.addParticle(p, x, y, z, vx, vy, vz);
      }
   }
}
