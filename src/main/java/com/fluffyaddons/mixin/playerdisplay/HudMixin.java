// Ported from Odin 0.4.2 by odtheking (https://github.com/odtheking/Odin), BSD-3-Clause.
package com.fluffyaddons.mixin.playerdisplay;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.fluffyaddons.features.hidearmorbar.HideArmorBar;
import com.fluffyaddons.features.playerdisplay.PlayerDisplay;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public class HudMixin {
   @Inject(method = "extractArmor", at = @At("HEAD"), cancellable = true)
   private static void fluffy$armor(GuiGraphicsExtractor g, Player player, int a, int b, int c, int d, CallbackInfo ci) {
      if (HideArmorBar.INSTANCE.isEnabled() || PlayerDisplay.cancel(PlayerDisplay.Overlay.ARMOR)) ci.cancel();
   }

   @Inject(method = "extractHearts", at = @At("HEAD"), cancellable = true)
   private void fluffy$hearts(GuiGraphicsExtractor g, Player player, int a, int b, int c, int d, float e, int f, int h, int i, boolean j, CallbackInfo ci) {
      if (PlayerDisplay.cancel(PlayerDisplay.Overlay.HEARTS)) ci.cancel();
   }

   @Inject(method = "extractFood", at = @At("HEAD"), cancellable = true)
   private void fluffy$food(GuiGraphicsExtractor g, Player player, int a, int b, CallbackInfo ci) {
      if (PlayerDisplay.cancel(PlayerDisplay.Overlay.FOOD)) ci.cancel();
   }

   @ModifyExpressionValue(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;hasExperience()Z"))
   private boolean fluffy$xpLevel(boolean original) {
      return original && !PlayerDisplay.cancel(PlayerDisplay.Overlay.XP);
   }
}
