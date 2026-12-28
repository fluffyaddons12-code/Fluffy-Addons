package com.fluffyaddons.features.galaxyhand;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.ui.Palette;
import com.mojang.blaze3d.buffers.Std140Builder;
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
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.MappableRingBuffer;
import org.slf4j.LoggerFactory;

/**
 * Moving pictures of the designs for menus, drawn by the same shader code as the hand. A picture is only made while a
 * menu asks for it, at most 30 times a second.
 */
public final class HandPreview {
   private static final int CONFIG_SIZE = (6 + GalaxySettings.DESIGN_NAMES.length) * 16;
   private static final RenderPipeline PIPELINE = RenderPipeline.builder()
      .withLocation(FluffyAddons.id("pipeline/hand_preview"))
      .withVertexShader("core/screenquad")
      .withFragmentShader(FluffyAddons.id("core/hand_preview"))
      .withBindGroupLayout(BindGroupLayout.builder().withUniform("PreviewConfig", UniformType.UNIFORM_BUFFER).build())
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .withColorTargetState(ColorTargetState.DEFAULT)
      .build();
   private static final float[] NORMAL = {1, 1, 1};
   private static final int ACROSS = 4;
   private static final int DOWN = (GalaxySettings.DESIGN_NAMES.length + ACROSS - 1) / ACROSS;
   private static final int TILE_W = 160;
   private static final int TILE_H = 68;

   /** A whole-window backdrop, every design as a tile, and a hand for when there is no world. */
   private static final HandPreview BACKDROP = new HandPreview(0, 384, 216);
   private static final HandPreview TILES = new HandPreview(1, ACROSS * TILE_W, DOWN * TILE_H);
   private static final HandPreview HAND = new HandPreview(2, 280, 360);
   private static final HandPreview[] ALL = {BACKDROP, TILES, HAND};
   private static boolean broken;

   private final int kind;
   private final int w;
   private final int h;
   private RenderTarget target;
   private MappableRingBuffer config;
   private GalaxySettings wanted;
   private long askedAt;
   private long drawnAt;
   private double time;
   private boolean ready;

   private HandPreview(int kind, int w, int h) {
      this.kind = kind;
      this.w = w;
      this.h = h;
   }

   /** Draws a moving backdrop over the box. False until the first picture is there. */
   public static boolean backdrop(GuiGraphicsExtractor g, GalaxySettings s, int x, int y, int w, int h) {
      return BACKDROP.ask(s) && BACKDROP.blit(g, x, y, w, h, 0, 1, 1, 0);
   }

   /** Draws one design in the colors of s. */
   static void tile(GuiGraphicsExtractor g, GalaxySettings s, int design, int x, int y, int w, int h) {
      if (!TILES.ask(s)) return;
      float left = (float)(design % ACROSS) / ACROSS;
      float top = 1 - (float)(design / ACROSS) / DOWN;
      // Half a pixel in from each side, and only as much of the height as fits the box's shape.
      float inX = 0.5F / TILES.w;
      float inY = Math.max(0.5F, (TILE_H - (float)TILE_W * h / w) / 2) / TILES.h;
      TILES.blit(g, x, y, w, h, left + inX, left + 1F / ACROSS - inX, top - inY, top - 1F / DOWN + inY);
   }

   static void hand(GuiGraphicsExtractor g, GalaxySettings s, int x, int y, int w, int h) {
      if (HAND.ask(s)) HAND.blit(g, x, y, w, h, 0, 1, 1, 0);
   }

   private boolean ask(GalaxySettings s) {
      this.wanted = s;
      this.askedAt = System.nanoTime();
      return this.ready;
   }

   private boolean blit(GuiGraphicsExtractor g, int x, int y, int w, int h, float u0, float u1, float v0, float v1) {
      g.blit(this.target.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), x, y, x + w, y + h, u0, u1, v0, v1);
      return true;
   }

   /** Called before the frame is drawn, outside of any other drawing. */
   static void render() {
      if (broken) return;
      long now = System.nanoTime();
      for (HandPreview p : ALL) {
         if (p.wanted == null) continue;
         try {
            if (now - p.askedAt > 2_000_000_000L) {
               p.free();
            } else if (now - p.drawnAt >= 32_000_000L) {
               p.draw(now);
            }
         } catch (RuntimeException e) {
            LoggerFactory.getLogger("fluffyaddons").error("Hand previews stopped until the game restarts", e);
            broken = true;
            return;
         }
      }
   }

   private void draw(long now) {
      GalaxySettings s = this.wanted;
      this.time = (this.time + Math.min(0.1, (now - this.drawnAt) / 1.0E9) * s.vaporSpeed) % 600.0;
      this.drawnAt = now;
      if (this.target == null) {
         this.target = new TextureTarget("Fluffy hand preview", this.w, this.h, GpuFormat.RGBA8_UNORM, null);
         this.config = new MappableRingBuffer(() -> "Fluffy hand preview", 130, CONFIG_SIZE);
      }
      boolean tiles = this.kind == 1;
      float aspect = tiles ? (float)TILE_W / TILE_H : (float)this.w / this.h;
      float yaw = this.kind == 0 ? (float)(this.time / 600.0) : 0.3F;
      try (MappedView view = this.config.currentBuffer().map(false, true)) {
         Std140Builder to = Std140Builder.intoBuffer(view.data())
            .putVec4(HandMotion.look(s), tiles ? 1 : s.brightness, (float)this.time + 20, s.vaporOpacity)
            .putVec4(1, yaw, 0.5F, s.effects ? 1 : 0)
            .putVec4(s.starDensity, (float)GalaxyData.vaporAngle01(s), s.outline ? 1 : 0, 1)
            .putVec4(s.twinkle ? s.twinkleBrightness : 0, tiles ? 1 : s.patternSize, s.starDrift, s.outlineBrightness)
            .putVec4(Palette.rgb(s.color1) & 0xFFFFFF, Palette.rgb(s.color2) & 0xFFFFFF, Palette.rgb(s.color3) & 0xFFFFFF, s.light())
            .putVec4(this.kind, aspect, ACROSS, DOWN);
         for (int i = 0; i < GalaxySettings.DESIGN_NAMES.length; i++) {
            float[] o = i < s.options.length ? s.options[i] : NORMAL;
            to.putVec4(o[0], o[1], o[2], s.outlineWidth);
         }
      }
      try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
            .createRenderPass(() -> "Fluffy hand preview", this.target.getColorTextureView(), Optional.empty())) {
         pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
         pass.setUniform("PreviewConfig", this.config.currentBuffer());
         pass.draw(3, 1, 0, 0);
      }
      this.config.rotate();
      this.ready = true;
   }

   private void free() {
      this.wanted = null;
      this.ready = false;
      if (this.target != null) {
         this.target.destroyBuffers();
         this.config.close();
         this.target = null;
      }
   }
}
