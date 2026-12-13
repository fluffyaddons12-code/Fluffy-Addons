package com.fluffyaddons.mixin.galaxyhand;

import com.fluffyaddons.features.galaxyhand.ShaderPatcher;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.preprocessor.GlslPreprocessor;
import java.util.List;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({ShaderManager.class})
public class ShaderManagerMixin {
   @WrapOperation(
      method = {"loadShader"},
      at = {@At(
         value = "INVOKE",
         target = "Lcom/mojang/blaze3d/preprocessor/GlslPreprocessor;process(Ljava/lang/String;)Ljava/util/List;"
      )}
   )
   private static List<String> galaxyhand$patchSource(
      GlslPreprocessor preprocessor, String source, Operation<List<String>> original, @Local(argsOnly = true) Identifier location
   ) {
      String patched = source;

      try {
         patched = ShaderPatcher.patch(location.getPath(), source);
      } catch (Throwable var6) {
      }

      return (List<String>)original.call(new Object[]{preprocessor, patched});
   }
}
