package com.fluffyaddons.mixin.core;

import com.fluffyaddons.core.util.ServerStats;
import net.minecraft.client.multiplayer.PingDebugMonitor;
import net.minecraft.network.protocol.ping.ClientboundPongResponsePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pong replies are handled right on the network thread (not through the packet queue), so catch them here. */
@Mixin(PingDebugMonitor.class)
public class PingMonitorMixin {
   @Inject(method = "onPongReceived", at = @At("HEAD"))
   private void fluffy$pong(ClientboundPongResponsePacket packet, CallbackInfo ci) {
      ServerStats.onPong(packet.time());
   }
}
