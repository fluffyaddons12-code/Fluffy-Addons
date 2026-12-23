package com.fluffyaddons.mixin.core;

import com.fluffyaddons.core.util.PacketHooks;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Every queued packet runs through here on the main thread: a packet from the server only counts when no module took it. */
@Mixin(targets = "net.minecraft.network.PacketProcessor$ListenerAndPacket")
public abstract class PacketProcessorMixin {
   @WrapWithCondition(method = "handle", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/Packet;handle(Lnet/minecraft/network/PacketListener;)V"))
   private boolean fluffy$nobodyTook(Packet<?> packet, PacketListener receiver) {
      return receiver.flow() == PacketFlow.SERVERBOUND || !PacketHooks.cancel(packet);
   }
}
