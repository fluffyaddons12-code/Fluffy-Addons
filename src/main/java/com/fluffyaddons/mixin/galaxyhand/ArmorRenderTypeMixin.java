package com.fluffyaddons.mixin.galaxyhand;

import com.fluffyaddons.features.galaxyhand.GalaxyHandFeature;
import com.fluffyaddons.features.galaxyhand.GalaxySettings;
import com.fluffyaddons.features.galaxyhand.GalaxySync;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Armor render types use the NO_OVERLAY shader variant, which can't read the galaxy settings texture,
 * so galaxy armor fell back to the default style. While a galaxy body can be on screen, draw armor
 * with the equivalent entity render types (entityCutout is no-cull in 26.2), which do read it.
 */
@Mixin(RenderTypes.class)
public class ArmorRenderTypeMixin {
   private static boolean fluffy$galaxyBodies() {
      return GalaxyHandFeature.INSTANCE.isEnabled() && GalaxySettings.get().wholeBody || GalaxySync.anyOthers();
   }

   @Inject(method = "armorCutoutNoCull", at = @At("HEAD"), cancellable = true, require = 0)
   private static void fluffy$galaxyArmor(Identifier tex, CallbackInfoReturnable<RenderType> cir) {
      if (fluffy$galaxyBodies()) {
         cir.setReturnValue(RenderTypes.entityCutout(tex));
      }
   }

   @Inject(method = "armorTranslucent", at = @At("HEAD"), cancellable = true, require = 0)
   private static void fluffy$galaxyArmorTranslucent(Identifier tex, CallbackInfoReturnable<RenderType> cir) {
      if (fluffy$galaxyBodies()) {
         cir.setReturnValue(RenderTypes.entityTranslucent(tex));
      }
   }
}
