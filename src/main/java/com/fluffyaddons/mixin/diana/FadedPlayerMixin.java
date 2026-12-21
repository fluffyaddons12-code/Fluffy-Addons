package com.fluffyaddons.mixin.diana;

import com.fluffyaddons.features.diana.RareMobHelper;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Turns players next to a rare Diana mob into ghosts, the way the game draws an invisible teammate. */
@Mixin(AvatarRenderer.class)
public class FadedPlayerMixin {
   @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("RETURN"))
   private void fluffy$fade(Avatar avatar, AvatarRenderState state, float pt, CallbackInfo ci) {
      RareMobHelper.fade(avatar, state);
   }
}
