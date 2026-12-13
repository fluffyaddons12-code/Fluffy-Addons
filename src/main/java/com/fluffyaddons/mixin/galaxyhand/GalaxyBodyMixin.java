package com.fluffyaddons.mixin.galaxyhand;

import com.fluffyaddons.features.galaxyhand.GalaxyHandFeature;
import com.fluffyaddons.features.galaxyhand.GalaxySettings;
import com.fluffyaddons.features.galaxyhand.GalaxySync;
import com.fluffyaddons.features.galaxyhand.GalaxyTag;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Galaxy Body: tags your own player (and synced Fluffy users)'s light so the whole model (skin, armor, layers) gets the galaxy shader. */
@Mixin(AvatarRenderer.class)
public class GalaxyBodyMixin {
   @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("RETURN"))
   private void fluffy$galaxyBody(Avatar avatar, AvatarRenderState state, float pt, CallbackInfo ci) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && avatar.getId() == mc.player.getId()) {
         if (GalaxyHandFeature.INSTANCE.isEnabled() && GalaxySettings.get().wholeBody) {
            state.lightCoords = GalaxyTag.tagBody(state.lightCoords);
         }
      } else {
         state.lightCoords = GalaxySync.tagFor(avatar.getId(), true, state.lightCoords);
      }
   }
}
