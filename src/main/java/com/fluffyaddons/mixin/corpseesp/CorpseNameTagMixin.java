package com.fluffyaddons.mixin.corpseesp;

import com.mojang.blaze3d.vertex.PoseStack;
import com.fluffyaddons.features.corpseesp.CorpseEsp;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({SubmitNodeCollection.class})
public class CorpseNameTagMixin {
   @Inject(
      method = {"submitNameTag"},
      at = {@At("HEAD")}
   )
   private void fluffy$start(PoseStack var1, Vec3 var2, int var3, Component var4, boolean var5, int var6, CameraRenderState var7, CallbackInfo var8) {
      CorpseEsp.drawingCorpseLabel = CorpseEsp.isCorpseLabel(var4);
   }

   @Inject(
      method = {"submitNameTag"},
      at = {@At("RETURN")}
   )
   private void fluffy$end(PoseStack var1, Vec3 var2, int var3, Component var4, boolean var5, int var6, CameraRenderState var7, CallbackInfo var8) {
      CorpseEsp.drawingCorpseLabel = false;
   }
}
