package com.fluffyaddons.mixin.breakticks;

import com.fluffyaddons.features.breakticks.BreakTicks;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tells Break Ticks the moment you start (or switch to) breaking a block: that's when the server starts counting. */
@Mixin(MultiPlayerGameMode.class)
public class StartDestroyMixin {
   @Inject(method = "startDestroyBlock", at = @At("HEAD"))
   private void fluffy$start(BlockPos pos, Direction face, CallbackInfoReturnable<Boolean> cir) {
      BreakTicks.onStartBreaking(pos);
   }

   @Inject(method = "stopDestroyBlock", at = @At("HEAD"))
   private void fluffy$stop(CallbackInfo ci) {
      BreakTicks.onStopBreaking();
   }
}
