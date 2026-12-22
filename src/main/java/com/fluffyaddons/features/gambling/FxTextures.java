package com.fluffyaddons.features.gambling;

import com.fluffyaddons.FluffyAddons;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** Soft white shapes for the gambling effects, made once and tinted when drawn: a round glow, a light ray and a vignette. */
public final class FxTextures {
   public static final Identifier GLOW = FluffyAddons.id("gambling/glow");
   public static final Identifier RAY = FluffyAddons.id("gambling/ray");
   public static final Identifier VIGNETTE = FluffyAddons.id("gambling/vignette");
   public static final int GLOW_SIZE = 128, RAY_W = 256, RAY_H = 32, VIG_SIZE = 128;
   private static boolean made;

   private FxTextures() {
   }

   interface Shape {
      float alpha(float x, float y);
   }

   static void ensure() {
      if (made) return;
      made = true;
      make(GLOW, GLOW_SIZE, GLOW_SIZE, (x, y) -> {
         float d = (float) Math.sqrt((x - 0.5F) * (x - 0.5F) + (y - 0.5F) * (y - 0.5F)) * 2;
         return (float) Math.pow(Math.max(0, 1 - d), 2.2);
      });
      make(RAY, RAY_W, RAY_H, (x, y) -> {
         float along = (float) Math.pow(1 - x, 1.4) * Math.min(1, x * 10);
         float across = (float) Math.exp(-Math.pow((y - 0.5) / 0.2, 2));
         return along * across;
      });
      make(VIGNETTE, VIG_SIZE, VIG_SIZE, (x, y) -> {
         float d = (float) Math.sqrt((x - 0.5F) * (x - 0.5F) + (y - 0.5F) * (y - 0.5F)) * 2 / 1.4142F;
         float v = Math.max(0, (d - 0.45F) / 0.55F);
         return (float) Math.pow(Math.min(1, v), 1.6);
      });
   }

   private static void make(Identifier id, int w, int h, Shape shape) {
      DynamicTexture tex = new DynamicTexture(() -> "fluffyaddons " + id.getPath(), w, h, false);
      NativeImage n = tex.getPixels();
      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            int a = (int) (255 * Math.max(0, Math.min(1, shape.alpha((x + 0.5F) / w, (y + 0.5F) / h))));
            n.setPixelABGR(x, y, a << 24 | 0xFFFFFF);
         }
      }
      tex.upload();
      Minecraft.getInstance().getTextureManager().register(id, tex);
   }

   /** Draws one of the shapes stretched over (x, y, w, h), tinted with an ARGB colour. */
   public static void draw(GuiGraphicsExtractor g, Identifier id, int tw, int th, float x, float y, float w, float h, int color) {
      if ((color >>> 24) < 2 || w <= 0 || h <= 0) return;
      ensure();
      g.pose().pushMatrix();
      g.pose().translate(x, y);
      g.pose().scale(w / tw, h / th);
      g.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0F, 0F, tw, th, tw, th, tw, th, color);
      g.pose().popMatrix();
   }
}
