package com.fluffyaddons.mixin.customsky;

import com.fluffyaddons.features.customsky.CustomSky;
import com.fluffyaddons.features.customsky.SkyHook;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Sky: drawn right after the plain sky, so the sun, moon and land still come on top of it. */
@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
   @Inject(method = "render", at = @At("HEAD"))
   private void fluffy$prepare(com.mojang.renderpearl.api.buffers.GpuBufferSlice fog, SkyRenderState state, CallbackInfo ci) {
      if (CustomSky.INSTANCE.isEnabled()) SkyHook.prepare(state);
   }

   @Inject(method = "renderSkyDisc", at = @At("TAIL"))
   private void fluffy$sky(RenderPass pass, org.joml.Vector3fc colour, CallbackInfo ci) {
      if (CustomSky.INSTANCE.isEnabled()) SkyHook.draw(pass);
   }

   @Inject(method = "renderEndSky", at = @At("TAIL"))
   private void fluffy$end(RenderPass pass, CallbackInfo ci) {
      if (CustomSky.drawsEnd()) SkyHook.draw(pass);
   }

   @Inject(method = "renderDarkDisc", at = @At("HEAD"), cancellable = true)
   private void fluffy$noFloor(CallbackInfo ci) {
      if (CustomSky.hidesDarkDisc()) ci.cancel();
   }

   /** The sky draws its own sunset glow when it follows the time. */
   @Inject(method = "renderSunriseAndSunset", at = @At("HEAD"), cancellable = true)
   private void fluffy$noGlow(CallbackInfo ci) {
      if (CustomSky.hidesSun() || CustomSky.hidesGlow()) ci.cancel();
   }

   @Inject(method = "renderSun", at = @At("HEAD"), cancellable = true)
   private void fluffy$sun(CallbackInfo ci) {
      if (CustomSky.hidesSun() || CustomSky.hidesLowSun()) ci.cancel();
   }

   @Inject(method = "renderMoon", at = @At("HEAD"), cancellable = true)
   private void fluffy$moon(CallbackInfo ci) {
      if (CustomSky.hidesMoon()) ci.cancel();
   }

   @Inject(method = "renderStars", at = @At("HEAD"), cancellable = true)
   private void fluffy$noStars(CallbackInfo ci) {
      if (CustomSky.hidesStars()) ci.cancel();
   }
}
