package com.fluffyaddons.mixin.corpseesp;

import com.fluffyaddons.features.corpseesp.CorpseEsp;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Entity.class})
public class CorpseGlowingMixin {
   @Inject(
      method = {"isCurrentlyGlowing"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void fluffy$corpseGlow(CallbackInfoReturnable<Boolean> var1) {
      if (CorpseEsp.isCorpse((Entity)(Object)this)) {
         var1.setReturnValue(true);
      }
   }
}
