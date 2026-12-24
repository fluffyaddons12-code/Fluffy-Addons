package com.fluffyaddons.mixin.witherborn;

import com.fluffyaddons.features.witherborn.HideWitherborn;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A hidden Witherborn leaves no smoke or swirls behind: the game makes them itself, not the server. */
@Mixin(WitherBoss.class)
public class WitherParticlesMixin {
   @WrapWithCondition(method = "aiStep", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
   private boolean fluffy$unlessHidden(Level level, ParticleOptions particle, double x, double y, double z, double dx, double dy, double dz) {
      return !HideWitherborn.hides((WitherBoss) (Object) this);
   }
}
