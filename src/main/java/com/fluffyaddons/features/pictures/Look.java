package com.fluffyaddons.features.pictures;

import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.Colors;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** How one background is drawn: the file plus every adjustment, saved as part of a module's config. */
public final class Look {
   static final String[] FIT = {"Fill (crop)", "Stretch", "Fit inside", "Actual size", "Tile"};
   static final String[] MOTION = {"None", "Slow zoom", "Slow drift", "Follow mouse"};

   public String file = "";
   public int fit = 0;
   public int opacity = 100;
   public int dim = 0;
   public int blur = 0;
   public int zoom = 100;
   public int moveX = 0;
   public int moveY = 0;
   public boolean flipX = false;
   public boolean flipY = false;
   public int speed = 100;
   public int tint = 0;
   public int tintStrength = 0;
   public int shading = 0;
   public int motion = 0;
   public int motionStrength = 40;

   /** Draws the picture over x,y,w,h. fade 0-1 is on top of the opacity. False while there is nothing to show. */
   boolean draw(GuiGraphicsExtractor g, String name, int x, int y, int w, int h, float fade) {
      Pictures.Picture p = Pictures.get(name, this.blur);
      if (p == null || !p.ready() || w <= 0 || h <= 0) {
         return false;
      }
      int alpha = Math.round(Math.max(0, Math.min(100, this.opacity)) * 2.55F * fade);
      if (alpha <= 0) {
         return true;
      }
      Identifier id = p.frame(this.speed / 100.0F);
      int tw = p.width();
      int th = p.height();
      float z = this.zoom / 100.0F;
      float mx = this.moveX / 100.0F * w;
      float my = this.moveY / 100.0F * h;
      float m = this.motionStrength / 100.0F;
      long now = System.currentTimeMillis();
      if (this.motion == 1) {
         z *= 1.0F + 0.25F * m * (0.5F - 0.5F * (float)Math.cos(now % 24000L / 24000.0 * Math.PI * 2));
      } else if (this.motion == 2) {
         z *= 1.0F + 0.2F * m;
         mx += (float)Math.sin(now % 30000L / 30000.0 * Math.PI * 2) * w * 0.09F * m;
         my += (float)Math.cos(now % 41000L / 41000.0 * Math.PI * 2) * h * 0.09F * m;
      } else if (this.motion == 3) {
         Minecraft mc = Minecraft.getInstance();
         float cx = (float)(mc.mouseHandler.xpos() / Math.max(1, mc.getWindow().getScreenWidth())) - 0.5F;
         float cy = (float)(mc.mouseHandler.ypos() / Math.max(1, mc.getWindow().getScreenHeight())) - 0.5F;
         z *= 1.0F + 0.12F * m;
         mx -= Math.max(-0.5F, Math.min(0.5F, cx)) * w * 0.1F * m;
         my -= Math.max(-0.5F, Math.min(0.5F, cy)) * h * 0.1F * m;
      }
      int color = alpha << 24 | 0xFFFFFF;
      g.enableScissor(x, y, x + w, y + h);
      if (this.fit == 4) {
         // Never smaller than 16 pixels a tile, so a tiny picture can't turn into thousands of draws.
         int cw = Math.max(16, Math.round(tw * z / 2.0F));
         int ch = Math.max(16, Math.round(th * z / 2.0F));
         int sx = x + Math.floorMod(Math.round(mx), cw) - cw;
         int sy = y + Math.floorMod(Math.round(my), ch) - ch;
         for (int ty = sy; ty < y + h; ty += ch) {
            for (int tx = sx; tx < x + w; tx += cw) {
               this.blit(g, id, tx, ty, cw, ch, tw, th, color);
            }
         }
      } else {
         float sx = (float)w / tw;
         float sy = (float)h / th;
         if (this.fit == 0) {
            sx = sy = Math.max(sx, sy);
         } else if (this.fit == 2) {
            sx = sy = Math.min(sx, sy);
         } else if (this.fit == 3) {
            sx = sy = 1.0F / Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
         }
         int dw = Math.max(1, Math.round(tw * sx * z));
         int dh = Math.max(1, Math.round(th * sy * z));
         this.blit(g, id, x + Math.round((w - dw) / 2.0F + mx), y + Math.round((h - dh) / 2.0F + my), dw, dh, tw, th, color);
      }
      if (this.tintStrength > 0) {
         g.fill(x, y, x + w, y + h, Math.round(this.tintStrength * alpha / 100.0F) << 24 | Colors.argb(this.tint) & 0xFFFFFF);
      }
      if (this.dim > 0) {
         g.fill(x, y, x + w, y + h, Math.round(this.dim * alpha / 100.0F) << 24);
      }
      if (this.shading > 0) {
         int edge = Math.round(this.shading * alpha / 100.0F) << 24;
         g.fillGradient(x, y, x + w, y + h / 3, edge, 0);
         g.fillGradient(x, y + h - h / 3, x + w, y + h, 0, edge);
      }
      g.disableScissor();
      return true;
   }

   private void blit(GuiGraphicsExtractor g, Identifier id, int x, int y, int w, int h, int tw, int th, int color) {
      g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, this.flipX ? tw : 0.0F, this.flipY ? th : 0.0F, w, h,
         this.flipX ? -tw : tw, this.flipY ? -th : th, tw, th, color);
   }

   /** The settings rows for whichever look the screen is editing right now. */
   static void rows(OptsScreen s, Supplier<Look> look) {
      s.dropdown("Picture", Pictures::choices, () -> Pictures.choiceOf(look.get().file), v -> look.get().file = Pictures.choice(v))
         .button("Add a picture or GIF", "Browse", () -> Pictures.add(f -> look.get().file = f))
         .button("Your pictures folder", "Open folder", Pictures::openFolder)
         .header("Size and position")
         .dropdown("Fit", () -> FIT, () -> look.get().fit, v -> look.get().fit = v)
         .slider("Zoom", 25, 300, 5, () -> look.get().zoom, v -> look.get().zoom = (int)Math.round(v), Look::percent)
         .slider("Move left / right", -50, 50, 1, () -> look.get().moveX, v -> look.get().moveX = (int)Math.round(v), Look::percent)
         .slider("Move up / down", -50, 50, 1, () -> look.get().moveY, v -> look.get().moveY = (int)Math.round(v), Look::percent)
         .toggle("Mirror", () -> look.get().flipX, v -> look.get().flipX = v)
         .toggle("Upside down", () -> look.get().flipY, v -> look.get().flipY = v)
         .header("Colour")
         .slider("Opacity", 10, 100, 5, () -> look.get().opacity, v -> look.get().opacity = (int)Math.round(v), Look::percent)
         .slider("Darken", 0, 90, 5, () -> look.get().dim, v -> look.get().dim = (int)Math.round(v), Look::percent)
         .slider("Blur", 0, 10, 1, () -> look.get().blur, v -> look.get().blur = (int)Math.round(v), v -> String.valueOf(Math.round(v)))
         .color("Tint colour", () -> look.get().tint, v -> look.get().tint = v)
         .slider("Tint strength", 0, 80, 5, () -> look.get().tintStrength, v -> look.get().tintStrength = (int)Math.round(v), Look::percent)
         .slider("Edge shading", 0, 90, 5, () -> look.get().shading, v -> look.get().shading = (int)Math.round(v), Look::percent)
         .header("Animation")
         .slider("GIF speed", 0, 300, 10, () -> look.get().speed, v -> look.get().speed = (int)Math.round(v), v -> v <= 0 ? "Paused" : percent(v))
         .dropdown("Movement", () -> MOTION, () -> look.get().motion, v -> look.get().motion = v)
         .slider("Movement strength", 10, 100, 5, () -> look.get().motionStrength, v -> look.get().motionStrength = (int)Math.round(v), Look::percent);
   }

   static String percent(double v) {
      return Math.round(v) + "%";
   }

   static OptsScreen quality(OptsScreen s) {
      // Shared by the three picture modules, so it isn't stored under the module's own id.
      return s.header("Performance").dropdown("Picture quality (all modules)", () -> Pictures.QUALITY,
         () -> com.fluffyaddons.core.opts.Opts.i("pictures", "quality", 1), v -> com.fluffyaddons.core.opts.Opts.set("pictures", "quality", v));
   }
}
