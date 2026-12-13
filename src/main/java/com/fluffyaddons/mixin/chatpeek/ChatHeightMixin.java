package com.fluffyaddons.mixin.chatpeek;

import com.fluffyaddons.features.chatpeek.ChatPeek;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Chat Peek: while peeking the chat is as tall as the Peek height setting (100% = up to the top of the screen). */
@Mixin(ChatComponent.class)
public class ChatHeightMixin {
   @Inject(method = "getHeight()I", at = @At("RETURN"), cancellable = true)
   private void fluffy$fullHeight(CallbackInfoReturnable<Integer> cir) {
      if (ChatPeek.peeking() && ChatPeek.fullHeight()) {
         Minecraft mc = Minecraft.getInstance();
         double scale = Math.max(0.1, mc.options.chatScale().get());
         int usable = mc.getWindow().getGuiScaledHeight() - 52;
         // Peek height is a share of the screen; it replaces the normal height (so it can also be shorter).
         int target = (int)Math.floor(usable * ChatPeek.heightPercent() / 100.0 / scale);
         cir.setReturnValue(Math.max(20, target));
      }
   }
}
