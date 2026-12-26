package com.fluffyaddons.mixin.tweaks;

import com.fluffyaddons.features.tweaks.NoBreakParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skips making the bits at all. Break sounds and the crack overlay are elsewhere and stay. */
@Mixin(ClientLevel.class)
public class NoBreakParticlesMixin {
   @Inject(method = "addDestroyBlockEffect", at = @At("HEAD"), cancellable = true)
   private void fluffy$noDestroyBits(BlockPos pos, BlockState state, CallbackInfo ci) {
      if (NoBreakParticles.INSTANCE.isEnabled()) ci.cancel();
   }

   @Inject(method = "addBreakingParticles", at = @At("HEAD"), cancellable = true)
   private void fluffy$noHitBits(BlockPos pos, Direction side, BlockState state, CallbackInfo ci) {
      if (NoBreakParticles.INSTANCE.isEnabled()) ci.cancel();
   }
}
