package com.fluffyaddons.features.shaders;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.Guard;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fluffy Shaders: a stack of screen filters over the world and hand. The HUD and menus are never touched.
 * Off, or with no filter switched on, it holds no graphics memory and draws nothing.
 */
public final class Shaders extends Feature {
   public static final Shaders INSTANCE = new Shaders();
   private static final Logger LOG = LoggerFactory.getLogger("Fluffy-Addons/Shaders");

   private FxPasses passes;
   private boolean broken;
   private boolean lowFps;
   /** Held down in the menu to see the picture without filters. */
   boolean compare;

   private Shaders() {
      super("shaders", "Fluffy Shaders", "Stack and tune screen filters like bloom, sharpen and color grading", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "✦";
   }

   @Override
   public int iconColor() {
      return 0xFFFFC9F0;
   }

   @Override
   public void init() {
      KeyMapping open = KeyMappingHelper.registerKeyMapping(new KeyMapping(
         "key.fluffyaddons.shaders", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), FluffyAddons.KEY_CATEGORY));
      KeyMapping toggle = KeyMappingHelper.registerKeyMapping(new KeyMapping(
         "key.fluffyaddons.shaders_toggle", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), FluffyAddons.KEY_CATEGORY));
      Guard.endTick(mc -> {
         while (open.consumeClick()) {
            if (mc.gui.screen() == null) mc.gui.setScreen(new ShaderScreen(null));
         }
         while (toggle.consumeClick()) {
            this.setEnabled(!this.isEnabled());
         }
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new ShaderScreen(parent);
   }

   /** World and hand are drawn, the HUD is not yet. */
   public void afterHand(CameraRenderState camera) {
      if (!this.isEnabled()) {
         this.free();
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (this.broken || this.compare || camera.isPanoramicMode || this.tooSlow(mc)) return;
      try {
         ShaderConfig config = ShaderConfig.get();
         if (!FxPasses.anyOn(config.layers)) {
            this.free();
            return;
         }
         if (this.passes == null) this.passes = new FxPasses();
         this.passes.draw(mc.gameRenderer.mainRenderTarget(), config.layers);
      } catch (RuntimeException e) {
         LOG.error("Fluffy Shaders stopped until the game restarts", e);
         this.broken = true;
         this.free();
      }
   }

   boolean broken() {
      return this.broken;
   }

   /** Below the chosen FPS the filters rest, and come back a little above it so they don't flicker. */
   private boolean tooSlow(Minecraft mc) {
      int min = ShaderConfig.get().minFps;
      // Not while the menu is open, or a slow PC could never see what it is changing.
      if (mc.gui.screen() instanceof ShaderScreen) return false;
      this.lowFps = min > 0 && mc.getFps() < (this.lowFps ? min * 1.25 : min);
      return this.lowFps;
   }

   private void free() {
      if (this.passes != null) {
         this.passes.close();
         this.passes = null;
      }
   }
}
