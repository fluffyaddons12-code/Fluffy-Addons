package com.fluffyaddons.features.customsky;

import com.fluffyaddons.FluffyAddons;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice.MappedView;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.Util;
import org.joml.Matrix4f;

/** The drawing of {@link CustomSky}: one triangle over the whole screen, inside the game's own sky pass. */
final class SkyDraw implements AutoCloseable {
   private static final int CONFIG_SIZE;
   static {
      Std140SizeCalculator size = new Std140SizeCalculator().putMat4f();
      for (int i = 0; i < 8; i++) size.putVec4();
      CONFIG_SIZE = size.get();
   }

   private static final RenderPipeline PIPELINE = RenderPipeline.builder()
      .withLocation(FluffyAddons.id("pipeline/custom_sky"))
      .withVertexShader("core/screenquad")
      .withFragmentShader(FluffyAddons.id("core/custom_sky"))
      .withBindGroupLayout(
         BindGroupLayout.builder()
            .withUniform("CloudSampler", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("SkyConfig", UniformType.UNIFORM_BUFFER)
            .build()
      )
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
      .build();

   private final MappableRingBuffer config = new MappableRingBuffer(() -> "Fluffy custom sky", 130, CONFIG_SIZE);
   private final Matrix4f view = new Matrix4f();
   private DynamicTexture clouds;
   private String made = "";
   private String making = "";
   private CompletableFuture<int[]> job;
   private boolean closed;
   private boolean ready;
   boolean broken;

   /** Keeps the cloud picture in step with the settings. It is made off the game thread; the old one stays until then. */
   private void refresh(int style) {
      if (this.job != null) {
         if (!this.job.isDone()) return;
         int[] px = this.job.join();
         this.job = null;
         int width = (int)Math.round(Math.sqrt(px.length * 2.0));
         DynamicTexture texture = new DynamicTexture(() -> "fluffyaddons sky", width, width / 2, false);
         NativeImage image = texture.getPixels();
         for (int i = 0; i < px.length; i++) image.setPixelABGR(i % width, i / width, px[i]);
         texture.upload();
         if (this.clouds != null) this.clouds.close();
         this.clouds = texture;
         this.made = this.making;
      }
      // Styles that share a picture don't make it again.
      int picture = style == CustomSky.GALAXY || style == CustomSky.VOID ? style : CustomSky.NEBULA;
      int width = CustomSky.width();
      double size = CustomSky.num("size", 1);
      int seed = (int)CustomSky.num("seed", 1);
      String key = picture + ":" + width + ":" + size + ":" + seed;
      if (!key.equals(this.made)) {
         this.making = key;
         this.job = CompletableFuture.supplyAsync(() -> SkyTexture.bake(picture, width, size, seed * 101), Util.backgroundExecutor());
      }
   }

   /** Uploads and fills the settings. The graphics card allows neither once the sky pass is open. */
   void prepare(SkyRenderState sky, CameraRenderState camera) {
      this.ready = false;
      if (this.broken || this.closed || camera == null) return;
      int style = CustomSky.style();
      this.refresh(style);
      if (this.clouds == null) return;

      float alpha = (float)(CustomSky.num("opacity", 100) / 100);
      int when = (int)CustomSky.num("when", 0);
      boolean overworld = sky.skybox != net.minecraft.world.level.dimension.DimensionType.Skybox.END;
      if (overworld) {
         float night = Math.min(1, sky.starBrightness * 2);
         if (when == 1) alpha *= 0.4F + 0.6F * night;
         if (when == 2) alpha *= night;
         if (CustomSky.flag("rain", true)) alpha *= 0.2F + 0.8F * sky.rainBrightness;
      }
      if (alpha < 0.01F) return;

      this.view.set(camera.projectionMatrix).mul(camera.viewRotationMatrix).invert();
      double turn = Math.toRadians(CustomSky.num("holeTurn", 200));
      double up = Math.toRadians(CustomSky.num("holeHeight", 35));
      // Seconds, wrapping each hour so they keep their precision as a float.
      float time = System.nanoTime() % 3_600_000_000_000L / 1.0E9F;
      // Here, not after drawing: it makes a fence, which an open pass does not allow.
      this.config.rotate();
      try (MappedView data = this.config.currentBuffer().map(false, true)) {
         Std140Builder out = Std140Builder.intoBuffer(data.data()).putMat4f(this.view);
         out.putVec4(style, time, alpha, (float)(CustomSky.num("brightness", 100) / 100));
         for (int i = 0; i < 3; i++) {
            int c = CustomSky.colour(i);
            out.putVec4((c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F, (float)(CustomSky.clouds() / 100));
         }
         out.putVec4(
            (float)(CustomSky.stars() / 100), (float)(CustomSky.num("starSize", 100) / 100), (float)(CustomSky.num("twinkle", 50) / 100),
            (float)CustomSky.num("shooting", 3)
         );
         out.putVec4(
            (float)(CustomSky.num("turn", 10) / 100), (float)(CustomSky.num("drift", 30) / 100), (float)(CustomSky.num("pulse", 0) / 100),
            (float)Math.toRadians(CustomSky.num("tilt", 60))
         );
         out.putVec4(
            (float)(Math.cos(up) * Math.sin(turn)), (float)Math.sin(up), (float)(-Math.cos(up) * Math.cos(turn)),
            (float)Math.toRadians(CustomSky.num("holeSize", 11))
         );
         out.putVec4(
            (float)(CustomSky.num("horizon", 25) / 100), (float)(CustomSky.num("spin", 60) / 100), CustomSky.flag("colourful", true) ? 1 : 0, 0
         );
      }
      this.ready = true;
   }

   void render(RenderPass pass) {
      if (!this.ready || this.broken) return;
      this.ready = false;
      pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
      pass.setUniform("SkyConfig", this.config.currentBuffer());
      pass.setUniform("CloudSampler", this.clouds.getTextureView(), RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR));
      pass.draw(3, 1, 0, 0);
   }

   @Override
   public void close() {
      this.closed = true;
      this.config.close();
      if (this.clouds != null) this.clouds.close();
      this.clouds = null;
   }
}
