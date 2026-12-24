package com.fluffyaddons.features.customsky;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.opts.Opts;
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
      for (int i = 0; i < 15; i++) size.putVec4();
      CONFIG_SIZE = size.get();
   }

   private static final RenderPipeline PIPELINE = RenderPipeline.builder()
      .withLocation(FluffyAddons.id("pipeline/custom_sky"))
      .withVertexShader(FluffyAddons.id("core/custom_sky"))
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
   /** Horizon colour, opacity and time of the last sky drawn. */
   final float[] fog = new float[3];
   float alpha;
   float sunUp;
   long drawn;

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

      // Everything here is read from the sky the game is about to draw, so it is the time Time Changer shows.
      boolean follow = overworld && CustomSky.flag("followTime", true);
      float sunX = follow ? (float)-Math.sin(sky.sunAngle) : 0;
      float sunY = follow ? (float)Math.cos(sky.sunAngle) : -1;
      float day = smooth((sunY + 0.12F) / 0.37F);
      float starAngle = follow ? sky.starAngle : 0;
      float glow = follow ? sky.sunriseAndSunsetColor.w() : 0;
      // A vector of ARGB parts is (x, y, z, w) = (red, green, blue, alpha).
      float glowR = follow ? sky.sunriseAndSunsetColor.x() : 0;
      float glowG = follow ? sky.sunriseAndSunsetColor.y() : 0;
      float glowB = follow ? sky.sunriseAndSunsetColor.z() : 0;
      float skyR = follow ? sky.skyColor.x() : 0;
      float skyG = follow ? sky.skyColor.y() : 0;
      float skyB = follow ? sky.skyColor.z() : 0;
      this.horizon(style, day, glow, glowR, glowG, glowB, skyR, skyG, skyB);
      this.alpha = alpha;
      this.sunUp = (float)Math.cos(sky.sunAngle);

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
            (float)(CustomSky.num("horizon", 0) / 100), (float)(CustomSky.num("spin", 60) / 100), CustomSky.flag("colourful", true) ? 1 : 0, 0
         );
         out.putVec4(sunX, sunY, day, starAngle);
         out.putVec4(glowR, glowG, glowB, glow);
         out.putVec4(skyR, skyG, skyB, sky.moonPhase != null && CustomSky.flag("moonPhases", true) ? sky.moonPhase.index() : 0);
         int moon = overworld && CustomSky.flag("sun", true) ? CustomSky.moon() : CustomSky.VANILLA_MOON;
         out.putVec4(
            (float)-Math.sin(sky.moonAngle), (float)Math.cos(sky.moonAngle), (float)Math.toRadians(CustomSky.num("moonSize", 5)),
            moon == CustomSky.VANILLA_MOON ? 0 : moon + 1
         );
         int tint = Opts.color(CustomSky.ID, "moonColour", CustomSky.MOON_COLOUR);
         out.putVec4((tint >> 16 & 255) / 255F, (tint >> 8 & 255) / 255F, (tint & 255) / 255F, (float)(CustomSky.num("moonGlow", 50) / 100));
         int sun = overworld && CustomSky.flag("sun", true) ? CustomSky.sun() : CustomSky.VANILLA_SUN;
         out.putVec4(
            (float)-Math.sin(sky.sunAngle), (float)Math.cos(sky.sunAngle), (float)Math.toRadians(CustomSky.num("sunSize", 5)),
            sun == CustomSky.VANILLA_SUN ? 0 : sun + 1
         );
         int warm = Opts.color(CustomSky.ID, "sunColour", CustomSky.SUN_COLOUR);
         out.putVec4((warm >> 16 & 255) / 255F, (warm >> 8 & 255) / 255F, (warm & 255) / 255F, (float)(CustomSky.num("sunGlow", 50) / 100));
      }
      this.ready = true;
   }

   /** The colour the sky has at the horizon, which distant land fades into so no band of fog shows. */
   private void horizon(int style, float day, float glow, float glowR, float glowG, float glowB, float skyR, float skyG, float skyB) {
      int first = CustomSky.colour(0);
      int second = CustomSky.colour(1);
      int back = CustomSky.colour(2);
      float clouds = (float)(CustomSky.clouds() / 100);
      float bright = (float)(CustomSky.num("brightness", 100) / 100);
      float[] sunset = {glowR, glowG, glowB};
      float[] blue = {skyR, skyG, skyB};
      for (int i = 0; i < 3; i++) {
         int shift = 16 - i * 8;
         float a = (first >> shift & 255) / 255F;
         float c = style == CustomSky.GRADIENT ? a
            : (back >> shift & 255) / 255F + (a + (second >> shift & 255) / 255F) * 0.12F * clouds;
         c += (blue[i] * 0.85F + a * 0.15F - c) * day;
         c += (sunset[i] - c) * glow * 0.4F;
         c *= bright;
         // As in the shader, so distant land keeps matching.
         if (bright > 1) c += Math.max(1 - c, 0) * (bright - 1) * 0.12F;
         this.fog[i] = Math.min(1, c);
      }
   }

   private static float smooth(float t) {
      t = Math.clamp(t, 0F, 1F);
      return t * t * (3 - 2 * t);
   }

   void render(RenderPass pass) {
      if (!this.ready || this.broken) return;
      this.ready = false;
      this.drawn = System.nanoTime();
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
