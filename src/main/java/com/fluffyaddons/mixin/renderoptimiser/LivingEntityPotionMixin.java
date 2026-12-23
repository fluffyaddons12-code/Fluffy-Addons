package com.fluffyaddons.mixin.renderoptimiser;

import com.fluffyaddons.features.renderoptimiser.RenderOptimiser;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The bubbles around anyone with a potion effect. */
@Mixin(LivingEntity.class)
public class LivingEntityPotionMixin {
   @WrapWithCondition(method = "tickEffects", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
   private boolean fluffy$bubbles(Level level, ParticleOptions particle, double x, double y, double z, double dx, double dy, double dz) {
      return !RenderOptimiser.should(RenderOptimiser.c().hidePotionBubbles);
   }
}
