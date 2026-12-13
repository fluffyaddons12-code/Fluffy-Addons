package com.fluffyaddons.mixin.protectitem;

import com.mojang.blaze3d.platform.InputConstants;
import com.fluffyaddons.features.protectitem.ProtectItem;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public class KeyboardHandlerMixin {
   @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
   private void fluffy$protectDrop(long window, int action, KeyEvent e, CallbackInfo ci) {
      if (action == InputConstants.RELEASE) {
         return;
      }
      if (ProtectItem.onWorldKey(e)) {
         ci.cancel();
      }
   }
}
