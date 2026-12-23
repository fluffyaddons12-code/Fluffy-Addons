package com.fluffyaddons.mixin.itemanimations;

import com.fluffyaddons.features.itemanimations.ItemAnimations;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The lowering and raising of the held item, worked out every tick. */
@Mixin(FirstPersonHandsAndItems.class)
public abstract class FirstPersonHandsAndItemsMixin {
   /** "Instantly" means that the new item is simply there. */
   @ModifyReturnValue(method = "shouldInstantlyReplaceVisibleItem", at = @At("RETURN"))
   private boolean fluffy$swapAtOnce(boolean instantly, ItemStack before, ItemStack after) {
      return instantly || ItemAnimations.swapsAtOnce(before, after);
   }

   /** An attack lowers the item until it's charged again; 1 is fully charged. */
   @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getItemSwapScale(F)F"))
   private float fluffy$charge(float charge, @Local(ordinal = 0) LocalPlayer me) {
      return ItemAnimations.ignoresCharge(me) ? 1.0F : charge;
   }
}
