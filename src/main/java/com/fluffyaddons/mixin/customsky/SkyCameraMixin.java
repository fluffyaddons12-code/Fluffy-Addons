package com.fluffyaddons.mixin.customsky;

import com.fluffyaddons.features.customsky.SkyHook;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Sky: notes which way the camera looks before the sky is drawn. */
@Mixin(LevelRenderer.class)
public abstract class SkyCameraMixin {
   @Inject(method = "addSkyPass", at = @At("HEAD"))
   private void fluffy$camera(FrameGraphBuilder frame, CameraRenderState camera, GpuBufferSlice fog, CallbackInfo ci) {
      SkyHook.camera = camera;
   }
}
