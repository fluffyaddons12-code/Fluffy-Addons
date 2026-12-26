package com.fluffyaddons.features.mogslayers;

import com.fluffyaddons.FluffyAddons;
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
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import org.slf4j.LoggerFactory;

/**
 * Mog mode bending the game's own picture (world and hand, never the HUD): one full-screen pass and a copy back.
 * It holds no graphics memory outside mog mode, and the middle of the screen stays as it is.
 */
public final class MogWarp {
   private static final int SIZE = new Std140SizeCalculator().putVec4().putVec4().putVec4().putVec4().get();
   private static final RenderPipeline PIPELINE = RenderPipeline.builder()
      .withLocation(FluffyAddons.id("pipeline/mog_warp"))
      .withVertexShader("core/screenquad")
      .withFragmentShader(FluffyAddons.id("core/mog_warp"))
      .withBindGroupLayout(
         BindGroupLayout.builder().withUniform("InSampler", UniformType.COMBINED_IMAGE_SAMPLER).withUniform("WarpConfig", UniformType.UNIFORM_BUFFER).build()
      )
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .withColorTargetState(ColorTargetState.DEFAULT)
      .build();

   private static MappableRingBuffer config;
   private static RenderTarget out;
   private static boolean broken;

   private MogWarp() {
   }

   /** World and hand are drawn, the HUD is not yet. */
   public static void afterHand() {
      Mogslayers m = Mogslayers.INSTANCE;
      float k = m.warp();
      if (k <= 0F || broken) {
         if (config != null) free();
         return;
      }
      try {
         draw(Minecraft.getInstance().gameRenderer.mainRenderTarget(), m, k);
      } catch (RuntimeException e) {
         LoggerFactory.getLogger("Fluffy-Addons/Mogblock").error("Mog mode's screen warp stopped until the game restarts", e);
         broken = true;
         free();
      }
   }

   private static void draw(RenderTarget main, Mogslayers m, float k) {
      if (config == null) config = new MappableRingBuffer(() -> "Fluffy mog warp", 130, SIZE);
      if (out == null) out = new TextureTarget("Fluffy mog warp", main.width, main.height, GpuFormat.RGBA8_UNORM, null);
      else if (out.width != main.width || out.height != main.height) out.resize(main.width, main.height);
      int stage = m.stage();
      long beat = m.beat();
      int color = MogFx.hue(stage, 0);
      float shock = m.sinceKill();
      try (MappedView view = config.currentBuffer().map(false, true)) {
         Std140Builder.intoBuffer(view.data())
            .putVec4(System.nanoTime() / 1_000_000L % 1_000_000L / 1000F, m.pulse(), stage, k)
            .putVec4(MogFx.scene(stage, beat), shock, shock < 1F ? 1F - shock : 0F, m.impact())
            .putVec4(main.width, main.height, beat % 512, 0F)
            .putVec4((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, 1F);
      }
      try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Fluffy mog warp", out.getColorTextureView(), Optional.empty())) {
         pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
         pass.setUniform("WarpConfig", config.currentBuffer());
         pass.setUniform("InSampler", main.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
         pass.draw(3, 1, 0, 0);
      }
      config.rotate();
      main.copyColorFrom(out);
   }

   private static void free() {
      if (config != null) config.close();
      if (out != null) out.destroyBuffers();
      config = null;
      out = null;
   }
}
