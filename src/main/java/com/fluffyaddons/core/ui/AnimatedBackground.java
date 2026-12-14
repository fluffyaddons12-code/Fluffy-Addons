package com.fluffyaddons.core.ui;

import com.mojang.blaze3d.platform.NativeImage;
import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.features.galaxyhand.GalaxyPreview;
import com.fluffyaddons.features.galaxyhand.GalaxySettings;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Animated backdrop for Fluffy-Addons screens: a drifting galaxy (Galaxy Hand's renderer) with a randomly
 * picked colour style, star drift and vapour direction. A new look is rolled each time the menu is opened.
 * Rendered at low resolution on a background thread, like the Galaxy Hand preview.
 */
public final class AnimatedBackground {
   private static final int W = 256;
   private static final int H = 144;
   private static final Identifier ID = FluffyAddons.id("dynamic/menu_background");
   private static DynamicTexture tex;
   private static Worker worker;
   private static int users;

   private AnimatedBackground() {
   }

   /** Picks a new random look. Called when the menu is opened fresh (not when moving between Fluffy screens). */
   public static void reroll() {
      GalaxySettings s = new GalaxySettings();
      ThreadLocalRandom r = ThreadLocalRandom.current();
      s.style = r.nextInt(GalaxySettings.STYLE_NAMES.length);
      s.vaporDirection = r.nextInt(8);
      s.starDrift = r.nextInt(8);
      s.starDensity = 0.08F + r.nextFloat() * 0.2F;
      s.twinkle = true;
      s.twinkleBrightness = 0.5F + r.nextFloat() * 0.5F;
      s.vaporOpacity = 0.25F + r.nextFloat() * 0.35F;
      s.vaporSpeed = 0.5F + r.nextFloat();
      s.brightness = 0.8F + r.nextFloat() * 0.5F;
      s.clamp();
      Worker w = worker;
      if (w != null) {
         w.settings = s;
      } else {
         pending = s;
      }
   }

   private static GalaxySettings pending;

   static void acquire() {
      if (tex == null) {
         tex = new DynamicTexture(() -> "fluffyaddons menu background", W, H, false);
         Minecraft.getInstance().getTextureManager().register(ID, tex);
      }
      if (users++ == 0) {
         worker = new Worker(pending != null ? pending : randomDefault());
         pending = null;
         Thread th = new Thread(worker, "Fluffy-Addons background");
         th.setDaemon(true);
         th.setPriority(Thread.MIN_PRIORITY + 1);
         th.start();
      }
   }

   static void release() {
      if (users > 0 && --users == 0 && worker != null) {
         pending = worker.settings;
         worker.running = false;
         worker = null;
      }
   }

   private static GalaxySettings randomDefault() {
      reroll();
      GalaxySettings s = pending;
      pending = null;
      return s;
   }

   /** Draws the animated galaxy stretched over a rectangle, then a darkening overlay on top. */
   public static void drawIn(GuiGraphicsExtractor g, int x, int y, int w, int h, int overlay) {
      Worker wk = worker;
      if (wk != null) {
         wk.upload();
      }
      if (wk != null && wk.haveFrame) {
         g.blit(RenderPipelines.GUI_TEXTURED, ID, x, y, 0.0F, 0.0F, w, h, W, H, W, H);
         g.fill(x, y, x + w, y + h, overlay);
      } else {
         g.fill(x, y, x + w, y + h, 0xF0050A0C);
      }
   }

   private static final class Worker implements Runnable {
      volatile GalaxySettings settings;
      volatile boolean running = true;
      private final long start = System.nanoTime();
      private int[] back = new int[W * H];
      private int[] front = new int[W * H];
      private boolean fresh;
      boolean haveFrame;

      Worker(GalaxySettings s) {
         this.settings = s;
      }

      @Override
      public void run() {
         while (this.running) {
            long begin = System.nanoTime();
            GalaxySettings s = this.settings;
            double t = (begin - this.start) / 1.0E9;
            try {
               GalaxyPreview.renderBackground(this.back, W, H, s, t, t * s.vaporSpeed % 600.0, s.vaporDirection / 8.0, t * 0.01 % 1.0, 0.5);
            } catch (Throwable ignored) {
            }
            synchronized (this) {
               int[] a = this.front;
               this.front = this.back;
               this.back = a;
               this.fresh = true;
            }
            long sleep = 33_333_333L - (System.nanoTime() - begin);
            if (sleep > 0L) {
               try {
                  Thread.sleep(sleep / 1_000_000L, (int)(sleep % 1_000_000L));
               } catch (InterruptedException e) {
                  return;
               }
            }
         }
      }

      synchronized void upload() {
         if (!this.fresh) {
            return;
         }
         this.fresh = false;
         NativeImage img = tex.getPixels();
         if (img == null) {
            return;
         }
         for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
               img.setPixelABGR(x, y, this.front[y * W + x]);
            }
         }
         tex.upload();
         this.haveFrame = true;
      }
   }
}
