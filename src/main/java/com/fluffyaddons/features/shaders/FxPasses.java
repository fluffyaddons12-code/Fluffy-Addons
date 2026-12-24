package com.fluffyaddons.features.shaders;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.features.shaders.ShaderConfig.Layer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice.MappedView;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.renderer.MappableRingBuffer;

/**
 * Draws the stack with as few full-screen passes as it can: filters that only change a pixel's own colour run
 * together, and one that reads the pixels around it starts the next pass.
 */
final class FxPasses implements AutoCloseable {
   /** vec4 info, then two vec4 per filter. */
   private static final int SIZE;
   static {
      Std140SizeCalculator size = new Std140SizeCalculator();
      for (int i = 0; i < 1 + 2 * ShaderConfig.MAX_LAYERS; i++) size.putVec4();
      SIZE = size.get();
   }

   private static final RenderPipeline FX = pipeline("fx", "BloomSampler");
   private static final RenderPipeline BLOOM = pipeline("fx_bloom", null);

   private final List<MappableRingBuffer> buffers = new ArrayList<>();
   private final Layer[] pass = new Layer[ShaderConfig.MAX_LAYERS];
   private final float[] data = new float[8 * ShaderConfig.MAX_LAYERS];
   private int used;
   private int count;
   private RenderTarget a;
   private RenderTarget b;
   private RenderTarget bright;
   private RenderTarget bloom;

   private static RenderPipeline pipeline(String shader, String second) {
      BindGroupLayout.Builder layout = BindGroupLayout.builder()
         .withUniform("InSampler", UniformType.COMBINED_IMAGE_SAMPLER)
         .withUniform("FxConfig", UniformType.UNIFORM_BUFFER);
      if (second != null) layout.withUniform(second, UniformType.COMBINED_IMAGE_SAMPLER);
      return RenderPipeline.builder()
         .withLocation(FluffyAddons.id("pipeline/" + shader))
         .withVertexShader("core/screenquad")
         .withFragmentShader(FluffyAddons.id("core/" + shader))
         .withBindGroupLayout(layout.build())
         .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
         .withColorTargetState(ColorTargetState.DEFAULT)
         .build();
   }

   static boolean anyOn(List<Layer> layers) {
      for (int i = 0; i < layers.size(); i++) {
         Layer l = layers.get(i);
         if (l.on && l.strength > 0) return true;
      }
      return false;
   }

   void draw(RenderTarget main, List<Layer> layers) {
      this.used = 0;
      this.count = 0;
      GpuTextureView in = main.getColorTextureView();
      RenderTarget last = null;
      for (int i = 0; i < layers.size(); i++) {
         Layer l = layers.get(i);
         if (!l.on || l.strength <= 0) continue;
         if (l.filter.readsAround && this.count > 0) {
            last = this.flush(main, in, last);
            in = last.getColorTextureView();
         }
         this.pass[this.count++] = l;
      }
      if (this.count > 0) last = this.flush(main, in, last);
      if (last != null) main.copyColorFrom(last);
   }

   /** Runs the collected filters into whichever spare picture isn't being read, and returns it. */
   private RenderTarget flush(RenderTarget main, GpuTextureView in, RenderTarget reading) {
      GpuTextureView glow = in;
      Layer first = this.pass[0];
      if (first.filter == Filter.BLOOM) {
         // Bright parts are cut out and blurred at a quarter of the size, which costs a sixteenth of doing it full size.
         int w = Math.max(1, main.width / 4);
         int h = Math.max(1, main.height / 4);
         this.bright = sized(this.bright, w, h);
         this.bloom = sized(this.bloom, w, h);
         float threshold = first.values[1] / 100;
         float spread = first.values[2] / 100;
         this.data[0] = 0;
         this.data[1] = threshold;
         this.data[2] = spread;
         this.run(BLOOM, this.bright, in, null, 1, main.width, main.height);
         this.data[0] = 1;
         this.run(BLOOM, this.bloom, this.bright.getColorTextureView(), null, 1, w, h);
         glow = this.bloom.getColorTextureView();
      }
      RenderTarget out;
      if (reading == null || reading == this.b) {
         out = this.a = sized(this.a, main.width, main.height);
      } else {
         out = this.b = sized(this.b, main.width, main.height);
      }
      for (int i = 0; i < this.count; i++) {
         Layer l = this.pass[i];
         int at = i * 8;
         this.data[at] = l.filter.ordinal();
         this.data[at + 1] = l.strength / 100;
         for (int p = 0; p < 6; p++) {
            this.data[at + 2 + p] = p < l.values.length ? l.values[p] : 0;
         }
      }
      this.run(FX, out, in, glow, this.count, main.width, main.height);
      this.count = 0;
      return out;
   }

   private void run(RenderPipeline pipeline, RenderTarget out, GpuTextureView in, GpuTextureView second, int layers, int width, int height) {
      if (this.used == this.buffers.size()) {
         this.buffers.add(new MappableRingBuffer(() -> "Fluffy shaders", 130, SIZE));
      }
      MappableRingBuffer config = this.buffers.get(this.used++);
      try (MappedView view = config.currentBuffer().map(false, true)) {
         Std140Builder builder = Std140Builder.intoBuffer(view.data());
         builder.putVec4(layers, System.nanoTime() / 1_000_000L % 100_000L / 1000.0F, width, height);
         for (int i = 0; i < layers * 8; i += 4) {
            builder.putVec4(this.data[i], this.data[i + 1], this.data[i + 2], this.data[i + 3]);
         }
      }
      var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
      try (RenderPass pass = RenderSystem.getDevice()
            .createCommandEncoder()
            .createRenderPass(() -> "Fluffy shaders", out.getColorTextureView(), Optional.empty())) {
         pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
         pass.setUniform("FxConfig", config.currentBuffer());
         pass.setUniform("InSampler", in, sampler);
         if (second != null) pass.setUniform("BloomSampler", second, sampler);
         pass.draw(3, 1, 0, 0);
      }
      config.rotate();
   }

   private static RenderTarget sized(RenderTarget t, int width, int height) {
      if (t == null) return new TextureTarget("Fluffy shaders", width, height, GpuFormat.RGBA8_UNORM, null);
      if (t.width != width || t.height != height) t.resize(width, height);
      return t;
   }

   @Override
   public void close() {
      this.buffers.forEach(MappableRingBuffer::close);
      this.buffers.clear();
      for (RenderTarget t : new RenderTarget[] {this.a, this.b, this.bright, this.bloom}) {
         if (t != null) t.destroyBuffers();
      }
      this.a = this.b = this.bright = this.bloom = null;
   }
}
