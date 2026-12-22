package com.fluffyaddons.mixin.timechanger;

import com.fluffyaddons.features.timechanger.TimeChanger;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.ClientClockManager;
import net.minecraft.core.Holder;
import net.minecraft.world.clock.ClockManager;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.timeline.AttributeTrackSampler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Time Changer: samples the client's sky and light at the chosen time. The singleplayer server's samplers are left alone. */
@Mixin(AttributeTrackSampler.class)
public abstract class TimelineSamplerMixin {
   @Shadow
   @Final
   private Holder<WorldClock> clock;
   @Shadow
   @Final
   private ClockManager clockManager;

   @ModifyExpressionValue(method = "applyTimeBased", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/clock/ClockInstance;totalTicks()J"))
   private long fluffy$time(long ticks) {
      return this.clockManager instanceof ClientClockManager && this.clock.is(WorldClocks.OVERWORLD) ? TimeChanger.ticks(ticks) : ticks;
   }
}
