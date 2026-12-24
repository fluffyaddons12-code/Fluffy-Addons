package com.fluffyaddons.mixin.dungeons;

import com.fluffyaddons.features.diana.RareMobHelper;
import com.fluffyaddons.features.dungeons.LeapMenu;
import com.fluffyaddons.features.dungeons.LividSolver;
import com.fluffyaddons.features.dungeons.MageBeam;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hides Mage beam sheep, the teammates you landed on after a leap, the wrong Livids, and players in front of a rare Diana mob. */
@Mixin(EntityRenderer.class)
public class DungeonEntityRenderMixin<T extends Entity> {
   @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
   //#if MC >= 26.3
   //$$ private void fluffy$dungeonHide(T entity, Frustum frustum, double x, double y, double z, float pt, CallbackInfoReturnable<Boolean> cir) {
   //#else
   private void fluffy$dungeonHide(T entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
   //#endif
      if (MageBeam.hideEntity(entity) || LeapMenu.hidePlayer(entity) || LividSolver.hides(entity) || RareMobHelper.hides(entity)
         || com.fluffyaddons.features.fishing.FishingView.Declutter.hides(entity)) {
         cir.setReturnValue(false);
      }
   }
}
