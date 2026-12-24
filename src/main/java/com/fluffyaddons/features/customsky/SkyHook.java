package com.fluffyaddons.features.customsky;

import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.world.level.dimension.DimensionType;

/** What the sky mixins hand over to {@link SkyDraw}. */
public final class SkyHook {
   public static CameraRenderState camera;

   private SkyHook() {
   }

   /** Before the sky pass opens. */
   public static void prepare(SkyRenderState state) {
      try {
         if (state.skybox != DimensionType.Skybox.END || CustomSky.drawsEnd()) CustomSky.draw().prepare(state, camera);
      } catch (Throwable t) {
         CustomSky.failed(t);
      }
   }

   public static void draw(RenderPass pass) {
      try {
         CustomSky.draw().render(pass);
      } catch (Throwable t) {
         CustomSky.failed(t);
      }
   }
}
