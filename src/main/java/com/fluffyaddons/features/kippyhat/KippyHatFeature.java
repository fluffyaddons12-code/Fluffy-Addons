package com.fluffyaddons.features.kippyhat;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;

public final class KippyHatFeature extends Feature {
   public static final KippyHatFeature INSTANCE = new KippyHatFeature();

   private KippyHatFeature() {
      super("kippy_hat", "Kippy Hat", "Puts a woven straw hat on your head (F5). Other Fluffy-Addons users see it too.", Category.COSMETICS, true);
   }

   public void init() {
      com.fluffyaddons.core.CosmeticFlags.init();
      LivingEntityRenderLayerRegistrationCallback.EVENT.register((LivingEntityRenderLayerRegistrationCallback)(var0, var1, var2, var3) -> {
         if (var1 instanceof AvatarRenderer var4) {
            var2.register(new KippyHatLayer(var4));
         }
      });
   }

   @Override
   protected void onToggle(boolean enabled) {
      com.fluffyaddons.core.CosmeticFlags.share();
   }

   public String icon() {
      return "▲";
   }

   public int iconColor() {
      return -2576286;
   }
}
