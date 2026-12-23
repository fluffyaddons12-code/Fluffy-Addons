package com.fluffyaddons.mixin.zoom;

import com.fluffyaddons.features.chatpeek.ChatPeek;
import com.fluffyaddons.features.garden.MouseLock;
import com.fluffyaddons.features.scrolltooltips.ScrollableTooltips;
import com.fluffyaddons.features.waypoints.Waypoints;
import com.fluffyaddons.features.zoom.Zoom;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Scroll wheel for Scrollable Tooltips (in menus), Waypoints edit mode, Zoom and Chat Peek (instead of changing hotbar slot), and slower mouse while zoomed. */
@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
   @Shadow @Final private Minecraft minecraft;

   @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
   private void fluffy$scroll(long window, double xOffset, double yOffset, CallbackInfo ci) {
      if (window != this.minecraft.getWindow().handle()) {
         return;
      }
      if (this.minecraft.gui.screen() != null) {
         if (this.minecraft.gui.overlay() == null && ScrollableTooltips.wheel(xOffset, yOffset, false)) {
            this.minecraft.getFramerateLimitTracker().onInputReceived();
            ci.cancel();
         }
         return;
      }
      if (this.minecraft.player == null) {
         return;
      }
      if (Waypoints.scroll(yOffset) || Zoom.scroll(yOffset) || ChatPeek.scroll(yOffset)) {
         ci.cancel();
      }
   }

   /** The menu had no use for the wheel: it moves the tooltip. */
   @WrapOperation(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseScrolled(DDDD)Z"))
   private boolean fluffy$scrollTooltip(Screen screen, double mx, double my, double sx, double sy, Operation<Boolean> original, @Local(argsOnly = true, ordinal = 0) double xOffset, @Local(argsOnly = true, ordinal = 1) double yOffset) {
      return original.call(screen, mx, my, sx, sy) || ScrollableTooltips.wheel(xOffset, yOffset, true);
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
