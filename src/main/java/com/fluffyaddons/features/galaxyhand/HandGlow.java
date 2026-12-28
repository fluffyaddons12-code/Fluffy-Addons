package com.fluffyaddons.features.galaxyhand;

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
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.lang.reflect.Method;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.slf4j.LoggerFactory;

/**
 * The glowing outline around your own first-person hand and items. The game clears the depth picture just before it
 * draws the hand, so that picture is the hand's shape: a small copy is turned into the distance to the
 * nearest edge, which keeps every pixel corner of any texture pack, and the light is laid over the screen from that.
 * Only the last step is full size, and every step stops early away from the hand.
 */
public final class HandGlow {
   private static final int CONFIG_SIZE = new Std140SizeCalculator().putVec4().putVec4().putVec4().putVec4().putVec4().putVec4().get();
   /** Most rows in the small picture; the light is soft, so more would cost time without showing. */
   private static final int ROWS = 360;
   /** The light's reach as a part of the screen's height, and the most small pixels it may span. */
   private static final float REACH = 0.045F;
   private static final float REACH_PIXELS = 20;

   private static final RenderPipeline MASK = pipeline("hand_glow_mask", "hand_glow_mask", null, "DepthSampler");
   private static final RenderPipeline NEAR = pipeline("hand_glow_near", "hand_glow_near", null, "InSampler");
   private static final RenderPipeline SPREAD = pipeline("hand_glow_spread", "hand_glow_near", "SPREAD", "InSampler");
   private static final RenderPipeline ACROSS = pipeline("hand_glow_across", "hand_glow_distance", null, "InSampler", "NearSampler");
   private static final RenderPipeline UPWARDS = pipeline("hand_glow_upwards", "hand_glow_distance", "UPWARDS", "InSampler", "NearSampler");
   private static final RenderPipeline GLOW = pipeline("hand_glow", "hand_glow", null, "GlowSampler", "NearSampler", "DepthSampler");

   private static MappableRingBuffer config;
   private static RenderTarget a;
   private static RenderTarget b;
   private static RenderTarget cells;
   private static RenderTarget near;
   private static boolean broken;
   private static Method irisInUse;
   private static Object iris;

   static {
      if (FabricLoader.getInstance().isModLoaded("iris")) {
         try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            iris = api.getMethod("getInstance").invoke(null);
            irisInUse = api.getMethod("isShaderPackInUse");
         } catch (ReflectiveOperationException | LinkageError e) {
            irisInUse = null;
         }
      }
   }

   private HandGlow() {
   }

   private static RenderPipeline pipeline(String name, String shader, String define, String... samplers) {
      BindGroupLayout.Builder layout = BindGroupLayout.builder().withUniform("GlowConfig", UniformType.UNIFORM_BUFFER);
      for (String s : samplers) layout.withUniform(s, UniformType.COMBINED_IMAGE_SAMPLER);
      RenderPipeline.Builder p = RenderPipeline.builder()
         .withLocation(FluffyAddons.id("pipeline/" + name))
         .withVertexShader("core/screenquad")
         .withFragmentShader(FluffyAddons.id("core/" + shader))
         .withBindGroupLayout(layout.build())
         .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
         .withColorTargetState(samplers.length > 2 ? new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA) : ColorTargetState.DEFAULT);
      if (define != null) p.withShaderDefine(define);
      return p.build();
   }

   /** False when the outline has to be drawn on the hand itself: a shader pack draws the hand its own way. */
   static boolean usable() {
      if (broken) return false;
      if (irisInUse == null) return true;
      try {
         return !(boolean)irisInUse.invoke(iris);
      } catch (ReflectiveOperationException e) {
         irisInUse = null;
         return true;
      }
   }

   /** Called right after the hand is drawn, when the depth picture holds nothing else. */
   public static void afterHand(GpuTextureView depth) {
      GalaxySettings s = GalaxySettings.get();
      Minecraft mc = Minecraft.getInstance();
      if (!GalaxyHandFeature.INSTANCE.isEnabled() || !s.outline || s.glow <= 0 && s.outlineBrightness <= 0 || mc.player == null || !usable()) {
         return;
      }
      // An item on the whitelist keeps its normal look, so its side of the screen gets no glow.
      boolean main = glows(mc.player.getMainHandItem());
      boolean off = glows(mc.player.getOffhandItem());
      if (!main && (!off || mc.player.getOffhandItem().isEmpty())) return;
      boolean rightHanded = mc.player.getMainArm() == HumanoidArm.RIGHT;
      try {
         draw(mc.gameRenderer.mainRenderTarget(), depth, s, rightHanded ? off : main, rightHanded ? main : off);
      } catch (RuntimeException e) {
         LoggerFactory.getLogger("fluffyaddons").error("The hand's glow stopped until the game restarts", e);
         broken = true;
      }
   }

   private static boolean glows(ItemStack stack) {
      return !GalaxyWhitelist.isWhitelisted(stack);
   }

   private static void draw(RenderTarget main, GpuTextureView depth, GalaxySettings s, boolean left, boolean right) {
      int h = Math.min(Math.min(ROWS, main.height), (int)(REACH_PIXELS / (REACH * s.glowSize)));
      int w = Math.max(1, Math.round((float)main.width * h / main.height));
      a = sized(a, w, h);
      b = sized(b, w, h);
      cells = sized(cells, (w + 7) / 8, (h + 7) / 8);
      near = sized(near, (w + 7) / 8, (h + 7) / 8);
      if (config == null) config = new MappableRingBuffer(() -> "Fluffy hand glow", 130, CONFIG_SIZE);
      double[][] c = HandMotion.COLORS;
      if (c[0] == null) return;
      boolean ink = !s.customColors && s.style == GalaxyColors.VOID_THEME;
      float power = s.glow * (1 + 0.55F * (float)HandMotion.energy * Math.min(1, s.reaction));
      try (MappedView view = config.currentBuffer().map(false, true)) {
         Std140Builder.intoBuffer(view.data())
            .putVec4(main.width, main.height, 1.0F / main.width, 1.0F / main.height)
            .putVec4((float)c[0][0], (float)c[0][1], (float)c[0][2], power)
            .putVec4((float)c[1][0], (float)c[1][1], (float)c[1][2], (float)HandMotion.time)
            .putVec4((float)c[2][0], (float)c[2][1], (float)c[2][2], Math.min(s.outlineBrightness, 1.0F))
            .putVec4(left ? 1 : 0, right ? 1 : 0, ink ? 1 : 0, Math.max(2, REACH * s.glowSize * h))
            .putVec4(s.sparks ? 1 : 0, (float)HandMotion.energy, s.glowSize, 0);
      }
      GpuTextureView small = a.getColorTextureView();
      GpuTextureView close = near.getColorTextureView();
      run(MASK, a, "DepthSampler", depth);
      run(NEAR, cells, "InSampler", small);
      run(SPREAD, near, "InSampler", cells.getColorTextureView());
      run(ACROSS, b, "InSampler", small, "NearSampler", close);
      run(UPWARDS, a, "InSampler", b.getColorTextureView(), "NearSampler", close);
      run(GLOW, main, "GlowSampler", small, "NearSampler", close, "DepthSampler", depth);
      config.rotate();
   }

   /** Draws one step; {@code in} is a list of names and the pictures they read. */
   private static void run(RenderPipeline pipeline, RenderTarget out, Object... in) {
      var samplers = RenderSystem.getSamplerCache();
      try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Fluffy hand glow", out.getColorTextureView(), Optional.empty())) {
         pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
         pass.setUniform("GlowConfig", config.currentBuffer());
         for (int i = 0; i < in.length; i += 2) {
            boolean smooth = in[i].equals("GlowSampler") || pipeline == NEAR;
            pass.setUniform((String)in[i], (GpuTextureView)in[i + 1], samplers.getClampToEdge(smooth ? FilterMode.LINEAR : FilterMode.NEAREST));
         }
         pass.draw(3, 1, 0, 0);
      }
   }

   private static RenderTarget sized(RenderTarget t, int width, int height) {
      if (t == null) return new TextureTarget("Fluffy hand glow", width, height, GpuFormat.RGBA8_UNORM, null);
      if (t.width != width || t.height != height) t.resize(width, height);
      return t;
   }
}
