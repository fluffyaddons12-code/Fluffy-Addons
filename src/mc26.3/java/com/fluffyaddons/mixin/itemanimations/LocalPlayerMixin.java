package com.fluffyaddons.mixin.itemanimations;

import com.fluffyaddons.features.itemanimations.ItemAnimations;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Follows your own swings. */
@Mixin(LivingEntity.class)
public class LocalPlayerMixin {
   /** The swing on screen. The game forgets its own after the normal length, while a slowed one is still going. */
   @Unique
   private static LivingEntity.SwingDescription fluffy$onScreen;

   @Inject(method = "swing(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/component/SwingAnimation;Z)Z", at = @At("HEAD"))
   private void fluffy$swung(InteractionHand hand, SwingAnimation how, boolean send, CallbackInfoReturnable<Boolean> cir) {
      if ((Object)this instanceof LocalPlayer && ItemAnimations.startSwing()) {
         fluffy$onScreen = new LivingEntity.SwingDescription(hand, how, how.duration());
      }
   }

   /** Both renderers only draw a swing while there is one here, so a slowed swing stays until it's over. */
   @ModifyReturnValue(method = "getCurrentSwing", at = @At("RETURN"))
   private LivingEntity.SwingDescription fluffy$keepSwing(LivingEntity.SwingDescription vanilla) {
      return (Object)this instanceof LocalPlayer && fluffy$onScreen != null && ItemAnimations.isSwinging() ? fluffy$onScreen : vanilla;
   }
}
