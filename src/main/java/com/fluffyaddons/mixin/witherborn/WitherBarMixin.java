package com.fluffyaddons.mixin.witherborn;

import com.fluffyaddons.features.witherborn.HideWitherborn;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Collection;

/** Leaves the Witherborn's boss bar out, so the bars under it move up. */
@Mixin(BossHealthOverlay.class)
public class WitherBarMixin {
   @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE", target = "Ljava/util/Map;values()Ljava/util/Collection;"))
   private Collection<LerpingBossEvent> fluffy$withoutWitherborn(Collection<LerpingBossEvent> bars) {
      return HideWitherborn.withoutMinions(bars);
   }
}
