package com.fluffyaddons.mixin.chatsearch;

import com.fluffyaddons.features.chatsearch.ChatSearch;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import java.util.List;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Chat Search: the chat window draws and scrolls the found lines instead of all of them. */
@Mixin(ChatComponent.class)
public abstract class ChatSearchMixin {
   @ModifyExpressionValue(
      method = {
         "forEachLine",
         "scrollChat",
         "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V"
      },
      at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/components/ChatComponent;trimmedMessages:Ljava/util/List;", opcode = Opcodes.GETFIELD)
   )
   private List<GuiMessage.Line> fluffy$found(List<GuiMessage.Line> all) {
      return ChatSearch.lines(all);
   }

   @ModifyExpressionValue(method = "forEachLine", at = @At(value = "INVOKE", target = "Ljava/util/List;get(I)Ljava/lang/Object;"))
   private Object fluffy$colour(Object line) {
      return ChatSearch.drawn((GuiMessage.Line)line);
   }

   @Inject(method = "addMessageToDisplayQueue", at = @At("HEAD"))
   private void fluffy$before(GuiMessage message, CallbackInfo ci, @Share("scroll") LocalIntRef scroll) {
      scroll.set(((ChatComponent)(Object)this).chatScrollbarPos);
   }

   @Inject(method = "addMessageToDisplayQueue", at = @At("RETURN"))
   private void fluffy$added(GuiMessage message, CallbackInfo ci, @Share("scroll") LocalIntRef scroll) {
      ChatSearch.added((ChatComponent)(Object)this, message, scroll.get());
   }

   @Inject(method = "refreshTrimmedMessages", at = @At("HEAD"))
   private void fluffy$refill(CallbackInfo ci) {
      ChatSearch.refill();
   }

   @Inject(method = {"refreshTrimmedMessages", "clearMessages"}, at = @At("RETURN"))
   private void fluffy$refilled(CallbackInfo ci) {
      ChatSearch.refilled();
   }
}
