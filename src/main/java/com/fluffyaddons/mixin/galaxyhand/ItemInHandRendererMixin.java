package com.fluffyaddons.mixin.galaxyhand;

import com.fluffyaddons.features.galaxyhand.GalaxyHandFeature;
import com.fluffyaddons.features.galaxyhand.GalaxyTag;
import com.fluffyaddons.features.galaxyhand.GalaxyWhitelist;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin({ItemInHandRenderer.class})
public class ItemInHandRendererMixin {
   @ModifyVariable(
      method = {"submitHandsWithItems"},
      at = {@At("HEAD")},
      argsOnly = true
   )
   private int galaxyhand$tagHandLight(int packedLight) {
      return GalaxyHandFeature.INSTANCE.isEnabled() ? GalaxyTag.tagHand(packedLight, true) : packedLight;
   }

   @ModifyVariable(
      method = {"renderItem"},
      at = {@At("HEAD")},
      argsOnly = true
   )
   private int galaxyhand$untagWhitelisted(int packedLight, @Local(argsOnly = true) ItemStack stack) {
      return GalaxyWhitelist.isWhitelisted(stack) ? GalaxyTag.untag(packedLight) : packedLight;
   }
}
