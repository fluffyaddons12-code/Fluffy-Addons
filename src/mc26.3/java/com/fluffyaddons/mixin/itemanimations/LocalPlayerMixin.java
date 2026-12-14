// Ported from quoi! 1.6.0 (Item Animations by Kyleen; quoi by jcnlk, https://github.com/jcnlk/quoi), GPL-3.0.
// Minecraft 26.3: LocalPlayer no longer overrides swing, so this hooks LivingEntity.swing for the local player.
package com.fluffyaddons.mixin.itemanimations;

import com.fluffyaddons.features.itemanimations.ItemAnimations;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public class LocalPlayerMixin {
   /** The swing the modded animation is playing; vanilla forgets its own after the normal swing length. */
   @Unique
   private static LivingEntity.SwingDescription fluffy$ownSwing;

   @Inject(method = "swing(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/component/SwingAnimation;Z)Z", at = @At("HEAD"))
   private void fluffy$onSwing(InteractionHand hand, SwingAnimation animation, boolean force, CallbackInfoReturnable<Boolean> cir) {
      if ((Object)this instanceof LocalPlayer && ItemAnimations.onSwing()) {
         fluffy$ownSwing = new LivingEntity.SwingDescription(hand, animation, animation.duration());
      }
   }

   // In 26.3 the first-person and third-person renderers only draw the swing while getCurrentSwing() is set.
   // Keep it set until the (possibly slower) modded swing has finished, so the item no longer snaps back to rest
   // when the vanilla swing ends and then jumps into the slowed swing again.
   @Inject(method = "getCurrentSwing", at = @At("HEAD"), cancellable = true)
   private void fluffy$holdSwing(CallbackInfoReturnable<LivingEntity.SwingDescription> cir) {
      if ((Object)this instanceof LocalPlayer && fluffy$ownSwing != null && ItemAnimations.ownSwingVisible()) {
         cir.setReturnValue(fluffy$ownSwing);
      }
   }
}
