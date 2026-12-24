package com.fluffyaddons.mixin.core;

import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Keeps the chat and sent messages through a disconnect. F3+D still clears the chat. */
@Mixin(Hud.class)
public class KeepChatMixin {
   @Redirect(method = "onDisconnected", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;clearMessages(Z)V"))
   private void fluffy$keepChat(ChatComponent chat, boolean history) {
   }
}
