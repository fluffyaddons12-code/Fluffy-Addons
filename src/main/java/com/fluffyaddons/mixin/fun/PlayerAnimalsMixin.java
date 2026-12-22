package com.fluffyaddons.mixin.fun;

import com.fluffyaddons.features.fun.PlayerAnimals;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Player Animals: swaps a player's finished render state for an animal's, only for the entities drawn in the world. The
 * game also asks for your own state to draw your hand, and crashes when that isn't a player's.
 */
@Mixin(LevelExtractor.class)
public class PlayerAnimalsMixin {
   @WrapOperation(method = "extractVisibleEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/extract/LevelExtractor;extractEntity(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;"))
   private EntityRenderState fluffy$animal(LevelExtractor self, Entity entity, float partialTicks, Operation<EntityRenderState> original) {
      return PlayerAnimals.INSTANCE.swap(entity, original.call(self, entity, partialTicks));
   }
}
