package com.fluffyaddons.mixin.connected;

import com.fluffyaddons.features.connected.JoinedSprites;
import java.util.List;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceList;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds the frameless pictures of Connected Textures to the block atlas. */
@Mixin(SpriteSourceList.class)
public class BlockAtlasMixin {
   @Shadow
   @Final
   private List<SpriteSource> sources;

   @Inject(method = "load", at = @At("RETURN"), require = 0)
   private static void fluffy$joinedSprites(ResourceManager manager, Identifier atlas, CallbackInfoReturnable<SpriteSourceList> cir) {
      if (AtlasIds.BLOCKS.equals(atlas)) {
         ((BlockAtlasMixin) (Object) cir.getReturnValue()).sources.add(new JoinedSprites());
      }
   }
}
