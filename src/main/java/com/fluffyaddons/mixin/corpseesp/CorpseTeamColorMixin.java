package com.fluffyaddons.mixin.corpseesp;

import com.fluffyaddons.features.corpseesp.CorpseEsp;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Entity.class})
public class CorpseTeamColorMixin {
   @Inject(
      method = {"getTeamColor"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void fluffy$corpseColor(CallbackInfoReturnable<Integer> var1) {
      int var2 = CorpseEsp.glowColor((Entity)(Object)this);
      if (var2 != -1) {
         var1.setReturnValue(var2);
      }
   }
}
