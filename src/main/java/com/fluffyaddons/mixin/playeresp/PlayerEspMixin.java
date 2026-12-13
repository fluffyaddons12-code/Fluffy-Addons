package com.fluffyaddons.mixin.playeresp;

import com.fluffyaddons.features.playeresp.PlayerEspFeature;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Entity.class})
public class PlayerEspMixin {
   @Inject(
      method = {"isCurrentlyGlowing"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void fluffy$espGlow(CallbackInfoReturnable<Boolean> var1) {
      if (PlayerEspFeature.shouldGlow((Entity)(Object)this)) {
         var1.setReturnValue(true);
      }
   }

   @Inject(
      method = {"getTeamColor"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void fluffy$espColour(CallbackInfoReturnable<Integer> var1) {
      if (PlayerEspFeature.shouldGlow((Entity)(Object)this)) {
         var1.setReturnValue(PlayerEspFeature.colour());
      }
   }
}
