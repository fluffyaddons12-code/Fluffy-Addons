package com.fluffyaddons.mixin.fonts;

import com.mojang.blaze3d.font.GlyphProvider;
import com.fluffyaddons.core.font.FluffyTtfProvider;
import net.minecraft.client.gui.font.providers.TrueTypeGlyphProviderDefinition;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The mod's own TTF fonts load through {@link FluffyTtfProvider}; everything else stays vanilla. */
@Mixin(TrueTypeGlyphProviderDefinition.class)
public abstract class TrueTypeLoadMixin {
   @Inject(method = "load", at = @At("HEAD"), cancellable = true, require = 0)
   private void fluffy$load(ResourceManager rm, CallbackInfoReturnable<GlyphProvider> cir) {
      TrueTypeGlyphProviderDefinition def = (TrueTypeGlyphProviderDefinition)(Object)this;
      if ("fluffyaddons".equals(def.location().getNamespace())) {
         GlyphProvider p = FluffyTtfProvider.tryLoad(rm, def);
         if (p != null) {
            cir.setReturnValue(p);
         }
      }
   }
}
