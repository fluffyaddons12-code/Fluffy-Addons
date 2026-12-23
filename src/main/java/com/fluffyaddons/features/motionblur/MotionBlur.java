package com.fluffyaddons.features.motionblur;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Motion Blur, in two styles. Trail mixes each picture with the ones before it. Camera smears the world along the
 * way it moved on screen, so it only works (and only costs anything) while the view moves. The HUD is never blurred.
 */
public final class MotionBlur extends Feature {
   public static final MotionBlur INSTANCE = new MotionBlur();
   private static final Logger LOG = LoggerFactory.getLogger("Fluffy-Addons/MotionBlur");
   private static final String[] STYLES = {"Trail", "Camera"};
   private static final int TRAIL = 0;
   /** How much of the last picture is kept per 1/60 s at 100% strength. */
   private static final double MAX_KEEP = 0.9;

   private BlurPasses passes;
   private boolean broken;
   private boolean lowFps;

   private MotionBlur() {
      super("motionblur", "Motion Blur", "Blurs the picture while you turn or move, as a trail or along the camera's movement", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "≋";
   }

   @Override
   public int iconColor() {
      return 0xFF9FC8FF;
   }

   @Override
   public void init() {
   }

   private int style() {
      return Opts.i(this.id, "style", TRAIL);
   }

   private boolean blurHand() {
      return Opts.b(this.id, "hand", true);
   }

   /** The world is drawn, the hand is not yet. */
   public void beforeHand(CameraRenderState camera) {
      if (this.passes == null && !this.isEnabled()) return;
      boolean trail = this.style() == TRAIL;
      if (!trail || !this.blurHand()) this.run(camera, trail);
   }

   /** World and hand are drawn, the HUD is not yet. */
   public void afterHand(CameraRenderState camera) {
      if (this.passes == null && !this.isEnabled()) return;
      if (this.style() == TRAIL && this.blurHand()) this.run(camera, true);
   }

   private void run(CameraRenderState camera, boolean trail) {
      double strength = Opts.n(this.id, "strength", 50) / 100;
      if (this.broken || !this.isEnabled()) {
         this.free();
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (strength <= 0 || camera.isPanoramicMode || this.tooSlow(mc) || mc.gui.screen() != null && Opts.b(this.id, "menus", true)) {
         if (this.passes != null) this.passes.forget();
         return;
      }
      try {
         if (this.passes == null) this.passes = new BlurPasses();
         if (trail) {
            this.passes.trail(mc.gameRenderer.mainRenderTarget(), camera, strength * MAX_KEEP);
         } else {
            this.passes.camera(mc.gameRenderer.mainRenderTarget(), camera, strength * 2, Opts.i(this.id, "samples", 8));
         }
      } catch (RuntimeException e) {
         LOG.error("Motion Blur stopped until the game restarts", e);
         this.broken = true;
         this.free();
      }
   }

   /** Below the chosen FPS the blur rests, and comes back a little above it so it doesn't flicker. */
   private boolean tooSlow(Minecraft mc) {
      int min = Opts.i(this.id, "minfps", 0);
      this.lowFps = min > 0 && mc.getFps() < (this.lowFps ? min * 1.25 : min);
      return this.lowFps;
   }

   private void free() {
      if (this.passes != null) {
         this.passes.close();
         this.passes = null;
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .header("Blur")
         .dropdown("style", "Style", STYLES, TRAIL)
         .slider("strength", "Strength", 5, 100, 5, 50, v -> Math.round(v) + "%")
         .header("Trail")
         .toggle("hand", "Blur your hand and held item", true)
         .header("Camera")
         .slider("samples", "Quality (lower is faster)", 4, 24, 2, 8, v -> Math.round(v) + " samples")
         .header("When")
         .toggle("menus", "Off while a menu is open", true)
         .slider("minfps", "Off below this FPS", 0, 120, 5, 0, v -> v < 1 ? "Never" : Math.round(v) + " FPS"));
   }
}
