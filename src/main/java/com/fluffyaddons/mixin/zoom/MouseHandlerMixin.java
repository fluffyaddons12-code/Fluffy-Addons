package com.fluffyaddons.mixin.zoom;

import com.fluffyaddons.features.chatpeek.ChatPeek;
import com.fluffyaddons.features.garden.MouseLock;
import com.fluffyaddons.features.scrolltooltips.ScrollableTooltips;
import com.fluffyaddons.features.zoom.Zoom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Scroll wheel for Scrollable Tooltips (in menus), Zoom and Chat Peek (instead of changing hotbar slot), and slower mouse while zoomed. */
@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
   @Shadow @Final private Minecraft minecraft;

   @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
   private void fluffy$scroll(long window, double xOffset, double yOffset, CallbackInfo ci) {
      if (window != this.minecraft.getWindow().handle()) {
         return;
      }
      if (this.minecraft.gui.screen() != null) {
         if (this.minecraft.gui.overlay() == null && ScrollableTooltips.wheel(yOffset)) {
            this.minecraft.getFramerateLimitTracker().onInputReceived();
            ci.cancel();
         }
         return;
      }
      if (this.minecraft.player == null) {
         return;
      }
      if (Zoom.scroll(yOffset) || ChatPeek.scroll(yOffset)) {
         ci.cancel();
      }
   }

   @ModifyArg(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"), index = 0)
   private double fluffy$turnX(double x) {
      return x * Zoom.sensitivity() * MouseLock.factor();
   }

   @ModifyArg(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"), index = 1)
   private double fluffy$turnY(double y) {
      return y * Zoom.sensitivity() * MouseLock.factor();
   }
}
