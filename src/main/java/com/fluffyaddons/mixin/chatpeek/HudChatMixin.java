package com.fluffyaddons.mixin.chatpeek;

import com.fluffyaddons.features.chatpeek.ChatPeek;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Chat Peek: draws chat like the open chat screen (every line, no fading) while the key is held. */
@Mixin(Hud.class)
public class HudChatMixin {
   @ModifyArg(
      method = "extractChat",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V"),
      index = 5
   )
   private ChatComponent.DisplayMode fluffy$peek(ChatComponent.DisplayMode mode) {
      return ChatPeek.peeking() ? ChatComponent.DisplayMode.FOREGROUND : mode;
   }
}
