package com.fluffyaddons.mixin.galaxyhand;

import com.fluffyaddons.features.galaxyhand.GalaxyTag;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Armor render types use the NO_OVERLAY shader variant, which can't read the galaxy settings texture, so galaxy armor
 * fell back to the default style. Armor on a galaxy body is drawn with the entity render type instead, which does read
 * it. Everyone else's armor, and its enchantment glint, stays vanilla.
 */
@Mixin(EquipmentLayerRenderer.class)
public class ArmorRenderTypeMixin {
   @WrapOperation(method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)V",
      at = {
         @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;armorCutoutNoCull(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/rendertype/RenderType;"),
         @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;armorCutoutNoCullGlint(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/rendertype/RenderType;")
      })
   private RenderType fluffy$galaxyArmor(Identifier tex, Operation<RenderType> original, @Local(argsOnly = true, ordinal = 0) int light) {
      return GalaxyTag.tagged(light) ? RenderTypes.entityCutout(tex) : original.call(tex);
   }
}
