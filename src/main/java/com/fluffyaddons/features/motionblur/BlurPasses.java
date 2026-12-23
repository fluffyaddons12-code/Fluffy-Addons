package com.fluffyaddons.features.motionblur;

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
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** The drawing of {@link MotionBlur}: one full-screen pass into a spare picture, then a copy back. */
final class BlurPasses implements AutoCloseable {
   /** A longer pause than this (loading, alt-tab) starts over instead of mixing in an old picture. */
   private static final double MAX_GAP = 0.25;
   /** Farther than this in one frame is a teleport, not movement. */
   private static final double TELEPORT = 6;
   private static final double FRAME = 1.0 / 60;
   private static final int CONFIG_SIZE = new Std140SizeCalculator().putMat4f().putVec4().get();

   private static final RenderPipeline TRAIL = pipeline("motion_trail", "OldSampler");
   private static final RenderPipeline CAMERA = pipeline("motion_camera", "DepthSampler");

   private final MappableRingBuffer config = new MappableRingBuffer(() -> "Fluffy motion blur", 130, CONFIG_SIZE);
   private RenderTarget out;
   private RenderTarget old;
   /** old holds the last picture shown. */
   private boolean haveOld;
   private boolean haveCamera;
   private long lastTime;
   private Vec3 lastPos = Vec3.ZERO;
   private final Matrix4f lastView = new Matrix4f();
   private final Matrix4f view = new Matrix4f();
   private final Matrix4f move = new Matrix4f();

   private static RenderPipeline pipeline(String shader, String second) {
      return RenderPipeline.builder()
         .withLocation(FluffyAddons.id("pipeline/" + shader))
         .withVertexShader("core/screenquad")
         .withFragmentShader(FluffyAddons.id("core/" + shader))
         .withBindGroupLayout(
            BindGroupLayout.builder()
               .withUniform("InSampler", UniformType.COMBINED_IMAGE_SAMPLER)
               .withUniform(second, UniformType.COMBINED_IMAGE_SAMPLER)
               .withUniform("BlurConfig", UniformType.UNIFORM_BUFFER)
               .build()
         )
         .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
         .withColorTargetState(ColorTargetState.DEFAULT)
         .build();
   }

   /** The next picture starts fresh. */
   void forget() {
      this.haveOld = false;
      this.haveCamera = false;
   }

   /** Mixes the picture with the last one; keep = the share of the last one per 1/60 s, the same look at any FPS. */
   void trail(RenderTarget main, CameraRenderState camera, double keep) {
      double dt = this.step(camera);
      this.haveCamera = false;
      this.out = sized(this.out, main);
      if (this.old == null || this.old.width != main.width || this.old.height != main.height) {
         this.old = sized(this.old, main);
         this.haveOld = false;
      }
      if (dt < 0 || !this.haveOld) {
         this.old.copyColorFrom(main);
         this.haveOld = true;
         return;
      }
      this.draw(TRAIL, main, "OldSampler", this.old.getColorTextureView(), this.move.identity(), (float)Math.pow(keep, dt / FRAME), 0);
      main.copyColorFrom(this.out);
      RenderTarget t = this.old;
      this.old = this.out;
      this.out = t;
   }

   /** Smears every pixel along its way since the last frame; shutter = how many 1/60 s frames of movement it covers. */
   void camera(RenderTarget main, CameraRenderState camera, double shutter, int samples) {
      Vec3 from = this.lastPos;
      double dt = this.step(camera);
      this.haveOld = false;
      if (this.old != null) {
         this.old.destroyBuffers();
         this.old = null;
      }
      this.view.set(camera.projectionMatrix).mul(camera.viewRotationMatrix);
      boolean usable = dt > 0 && this.haveCamera;
      this.haveCamera = true;
      // From this frame's screen, through the world, to where it was on the last frame's screen.
      Vec3 by = camera.pos.subtract(from);
      this.move.set(this.lastView).translate((float)by.x, (float)by.y, (float)by.z).mul(this.view.invert(new Matrix4f()));
      boolean still = by.lengthSqr() < 1.0E-8 && this.view.equals(this.lastView, 1.0E-6F);
      this.lastView.set(this.view);
      if (!usable || still) return;
      if (!RenderSystem.getDevice().getDeviceInfo().isZZeroToOne()) {
         this.move.translate(0, 0, -1).scale(1, 1, 2);
      }
      this.out = sized(this.out, main);
      this.draw(CAMERA, main, "DepthSampler", main.getDepthTextureView(), this.move, (float)Math.min(shutter * FRAME / dt, 16), samples);
      main.copyColorFrom(this.out);
   }

   /** Seconds since the last frame, or -1 if this one doesn't follow on from it. */
   private double step(CameraRenderState camera) {
      long now = System.nanoTime();
      double dt = (now - this.lastTime) / 1.0E9;
      boolean jumped = camera.pos.distanceToSqr(this.lastPos) > TELEPORT * TELEPORT;
      this.lastTime = now;
      this.lastPos = camera.pos;
      return dt > MAX_GAP || jumped ? -1 : Math.max(dt, 1.0E-4);
   }

   private static RenderTarget sized(RenderTarget t, RenderTarget main) {
      if (t == null) return new TextureTarget("Fluffy motion blur", main.width, main.height, GpuFormat.RGBA8_UNORM, null);
      if (t.width != main.width || t.height != main.height) t.resize(main.width, main.height);
      return t;
   }

   private void draw(
      RenderPipeline pipeline, RenderTarget main, String second, com.mojang.renderpearl.api.textures.GpuTextureView view, Matrix4f matrix, float amount, int samples
   ) {
      try (MappedView data = this.config.currentBuffer().map(false, true)) {
         Std140Builder.intoBuffer(data.data()).putMat4f(matrix).putVec4(amount, samples, main.width, main.height);
      }
      var samplers = RenderSystem.getSamplerCache();
      try (RenderPass pass = RenderSystem.getDevice()
            .createCommandEncoder()
            .createRenderPass(() -> "Fluffy motion blur", this.out.getColorTextureView(), Optional.empty())) {
         pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
         pass.setUniform("BlurConfig", this.config.currentBuffer());
         pass.setUniform("InSampler", main.getColorTextureView(), samplers.getClampToEdge(samples > 0 ? FilterMode.LINEAR : FilterMode.NEAREST));
         pass.setUniform(second, view, samplers.getClampToEdge(FilterMode.NEAREST));
         pass.draw(3, 1, 0, 0);
      }
      this.config.rotate();
   }

   @Override
   public void close() {
      this.config.close();
      if (this.out != null) this.out.destroyBuffers();
      if (this.old != null) this.old.destroyBuffers();
      this.out = this.old = null;
   }
}
