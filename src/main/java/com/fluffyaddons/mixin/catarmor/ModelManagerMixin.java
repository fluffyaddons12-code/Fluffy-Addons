package com.fluffyaddons.mixin.catarmor;

import com.fluffyaddons.core.ui.CatArmor;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ModelManager.class)
public abstract class ModelManagerMixin {
   @Inject(method = "reload", at = @At("HEAD"))
   private void fluffyaddons$catArmor(PreparableReloadListener.SharedState state, Executor prepare,
      PreparableReloadListener.PreparationBarrier barrier, Executor apply, CallbackInfoReturnable<CompletableFuture<Void>> cir) {
      CatArmor.reload(state.resourceManager());
   }
}
