package com.fluffyaddons.mixin.core;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Servers send a new entity's packets as one bundle. {@link PacketProcessorMixin} only sees the bundle, this sees what is in it. */
@Mixin(ClientPacketListener.class)
public abstract class BundlePacketMixin {
   @WrapOperation(method = "handleBundlePacket", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/Packet;handle(Lnet/minecraft/network/PacketListener;)V"))
   private void fluffy$handleBundled(Packet<?> packet, PacketListener listener, Operation<Void> original) {
      if (!com.fluffyaddons.core.util.PacketHooks.cancel(packet)) {
         original.call(packet, listener);
      }
   }
}
