package com.fluffyaddons.mixin.tweaks;

import com.fluffyaddons.features.tweaks.NoConfirmScreen;
import com.fluffyaddons.features.tweaks.NoLoadingScreen;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No Loading Screen and No Confirm Screen. */
@Mixin(ClientPacketListener.class)
public abstract class SkipScreensMixin {
   @Unique
   private boolean fluffyaddons$skippedLoading;

   @WrapOperation(method = "startWaitingForNewLevel", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/Minecraft;setScreenAndShow(Lnet/minecraft/client/gui/screens/Screen;)V"), require = 0)
   private void fluffyaddons$skipLoading(Minecraft mc, Screen screen, Operation<Void> original) {
      if (NoLoadingScreen.skip()) {
         this.fluffyaddons$skippedLoading = true;
      } else {
         original.call(mc, screen);
      }
   }

   /** The old screen closes only here: during a respawn the game still holds the old, maybe dead, player until the end. */
   @Inject(method = {"handleLogin", "handleRespawn"}, at = @At("TAIL"), require = 0)
   private void fluffyaddons$closeOldScreen(CallbackInfo ci) {
      if (this.fluffyaddons$skippedLoading) {
         this.fluffyaddons$skippedLoading = false;
         Minecraft mc = Minecraft.getInstance();
         if (mc.gui.screen() != null) {
            mc.gui.setScreen(null);
         }
      }
   }

   /** Commands that need a chat signature keep the vanilla screen, because they can't be sent this way. */
   @WrapOperation(method = "sendUnattendedCommand", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;openCommandSendConfirmationWindow(Ljava/lang/String;Ljava/lang/String;Lnet/minecraft/client/gui/screens/Screen;)V"), require = 0)
   private void fluffyaddons$skipConfirm(ClientPacketListener self, String command, String reason, Screen after, Operation<Void> original) {
      if (NoConfirmScreen.skip()) {
         self.send(new ServerboundChatCommandPacket(command));
         Minecraft.getInstance().gui.setScreen(after);
      } else {
         original.call(self, command, reason, after);
      }
   }
}
