package com.fluffyaddons.mixin.catarmor;

import com.fluffyaddons.core.ui.CatArmor;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.model.geom.LayerDefinitions;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(LayerDefinitions.class)
public abstract class LayerDefinitionsMixin {
   @ModifyExpressionValue(method = "createRoots", at = @At(value = "FIELD",
      target = "Lnet/minecraft/client/model/geom/LayerDefinitions;OUTER_ARMOR_DEFORMATION:Lnet/minecraft/client/model/geom/builders/CubeDeformation;"))
   private static CubeDeformation fluffyaddons$slimOuter(CubeDeformation vanilla) {
      return CatArmor.outer(vanilla);
   }

   // The wither's shield, further down, uses the same value and keeps it.
   @ModifyExpressionValue(method = "createRoots", at = @At(value = "FIELD",
      target = "Lnet/minecraft/client/model/geom/LayerDefinitions;INNER_ARMOR_DEFORMATION:Lnet/minecraft/client/model/geom/builders/CubeDeformation;"),
      slice = @Slice(to = @At(value = "FIELD",
         target = "Lnet/minecraft/client/model/geom/ModelLayers;WITHER_ARMOR:Lnet/minecraft/client/model/geom/ModelLayerLocation;")))
   private static CubeDeformation fluffyaddons$slimInner(CubeDeformation vanilla) {
      return CatArmor.inner(vanilla);
   }
}
