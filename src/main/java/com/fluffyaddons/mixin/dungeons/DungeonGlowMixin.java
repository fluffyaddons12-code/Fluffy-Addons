package com.fluffyaddons.mixin.dungeons;

import com.fluffyaddons.features.dungeons.StarMobHighlight;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Glow outline for Star Mob Highlight. */
@Mixin({Entity.class})
public class DungeonGlowMixin {
   @Inject(method = {"isCurrentlyGlowing"}, at = {@At("HEAD")}, cancellable = true)
   private void fluffy$dungeonGlow(CallbackInfoReturnable<Boolean> cir) {
      if (StarMobHighlight.glowColor((Entity)(Object)this) != -1
         || com.fluffyaddons.features.mobhighlight.MobHighlight.glowColor((Entity)(Object)this) != -1
         || com.fluffyaddons.features.diana.RareMobAlert.glowColor((Entity)(Object)this) != -1
         || com.fluffyaddons.features.foraging.ForestGlow.glowColor((Entity)(Object)this) != -1
         || com.fluffyaddons.features.fishing.SeaCreatureView.Glow.glowColor((Entity)(Object)this) != -1) {
         cir.setReturnValue(true);
      }
   }

   @Inject(method = {"getTeamColor"}, at = {@At("HEAD")}, cancellable = true)
   private void fluffy$dungeonGlowColor(CallbackInfoReturnable<Integer> cir) {
      int c = StarMobHighlight.glowColor((Entity)(Object)this);
      if (c == -1) {
         c = com.fluffyaddons.features.mobhighlight.MobHighlight.glowColor((Entity)(Object)this);
      }
      if (c == -1) {
         c = com.fluffyaddons.features.diana.RareMobAlert.glowColor((Entity)(Object)this);
      }
      if (c == -1) {
         c = com.fluffyaddons.features.foraging.ForestGlow.glowColor((Entity)(Object)this);
      }
      if (c == -1) {
         c = com.fluffyaddons.features.fishing.SeaCreatureView.Glow.glowColor((Entity)(Object)this);
      }
      if (c != -1) {
         cir.setReturnValue(c);
      }
   }
}
