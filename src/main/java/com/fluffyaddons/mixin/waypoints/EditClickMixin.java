package com.fluffyaddons.mixin.waypoints;

import com.fluffyaddons.features.waypoints.Waypoints;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** In edit mode a right click places a waypoint instead of using what you hold (or a block). */
@Mixin(Minecraft.class)
public class EditClickMixin {
   @Inject(method = "startUseItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/InteractionHand;values()[Lnet/minecraft/world/InteractionHand;"), cancellable = true)
   private void fluffy$editClick(CallbackInfo ci) {
      if (Waypoints.rightClick((Minecraft)(Object)this)) {
         ci.cancel();
      }
   }
}
