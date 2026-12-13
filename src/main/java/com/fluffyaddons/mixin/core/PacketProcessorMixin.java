// Packet hook based on NoammAddons (https://github.com/Noamm9/NoammAddons) as used by quoi! (jcnlk), GPL-3.0.
package com.fluffyaddons.mixin.core;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.network.PacketProcessor$ListenerAndPacket")
public abstract class PacketProcessorMixin {
   @WrapOperation(method = "handle", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/Packet;handle(Lnet/minecraft/network/PacketListener;)V"))
   private void fluffy$handle(Packet<?> packet, PacketListener listener, Operation<Void> original) {
      if (listener.flow() == PacketFlow.CLIENTBOUND && com.fluffyaddons.core.util.PacketHooks.cancel(packet)) {
         return;
      }
      original.call(packet, listener);
   }
}
