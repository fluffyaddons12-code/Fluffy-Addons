package com.fluffyaddons.mixin.catarmor;

import com.fluffyaddons.core.ui.CatArmor;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.world.entity.EquipmentSlot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
   @Shadow
   @Final
   protected static Map<EquipmentSlot, Set<String>> ADULT_ARMOR_PARTS_PER_SLOT;

   @Inject(method = "createArmorMeshSet(Ljava/util/function/Function;Ljava/util/Map;Lnet/minecraft/client/model/geom/builders/CubeDeformation;Lnet/minecraft/client/model/geom/builders/CubeDeformation;)Lnet/minecraft/client/renderer/entity/ArmorModelSet;",
      at = @At("RETURN"))
   private static void fluffyaddons$ears(Function<CubeDeformation, MeshDefinition> mesh, Map<EquipmentSlot, Set<String>> parts,
      CubeDeformation inner, CubeDeformation outer, CallbackInfoReturnable<ArmorModelSet<MeshDefinition>> cir) {
      // Baby armor has its own texture layout, without ears.
      if (parts == ADULT_ARMOR_PARTS_PER_SLOT) {
         CatArmor.addEars(cir.getReturnValue().head());
      }
   }
}
