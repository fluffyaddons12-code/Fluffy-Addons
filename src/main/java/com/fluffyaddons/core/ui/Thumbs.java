package com.fluffyaddons.core.ui;

import com.fluffyaddons.FluffyAddons;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.slf4j.LoggerFactory;

/**
 * Small pictures for the {@link FluffyScreen.Tiles}, each made once on its own low-priority thread and kept while it is
 * in use. Drawing one costs a single textured rectangle.
 */
public final class Thumbs {
   private static final int MOST = 160;
   private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "Fluffy-Addons thumbnails");
      t.setDaemon(true);
      t.setPriority(Thread.MIN_PRIORITY);
      return t;
   });
   private static final Map<String, Thumb> ALL = new LinkedHashMap<>(16, 0.75F, true);
   private static int made;

   private Thumbs() {
   }

   /** A finished picture, as ARGB. */
   public record Pixels(int[] argb, int w, int h) {
   }

   private static final class Thumb {
      Identifier id;
      int w = 1;
      int h = 1;
      boolean gone;
   }

   /** Draws the picture called key over the box, cropped to its shape; paint makes it the first time. False until it is there. */
   public static boolean draw(GuiGraphicsExtractor g, String key, int x, int y, int w, int h, Supplier<Pixels> paint) {
      Thumb t = ALL.get(key);
      if (t == null) {
         t = new Thumb();
         ALL.put(key, t);
         Thumb into = t;
         POOL.execute(() -> {
            Pixels p;
            try {
               p = paint.get();
            } catch (Throwable e) {
               LoggerFactory.getLogger("fluffyaddons").warn("Couldn't make the picture {}", key, e);
               return;
            }
            if (p != null) {
               Minecraft.getInstance().execute(() -> upload(into, p));
            }
         });
         trim();
      }
      if (t.id == null) {
         return false;
      }
      // The part of the picture with the box's shape.
      float scale = Math.min((float)t.w / w, (float)t.h / h);
      int cw = Math.max(1, Math.round(w * scale));
      int ch = Math.max(1, Math.round(h * scale));
      g.blit(RenderPipelines.GUI_TEXTURED, t.id, x, y, (t.w - cw) / 2, (t.h - ch) / 2, w, h, cw, ch, t.w, t.h);
      return true;
   }

   private static void trim() {
      if (ALL.size() <= MOST) {
         return;
      }
      var it = ALL.values().iterator();
      Thumb old = it.next();
      it.remove();
      old.gone = true;
      if (old.id != null) {
         Minecraft.getInstance().getTextureManager().release(old.id);
      }
   }

   private static void upload(Thumb t, Pixels p) {
      if (t.gone) {
         return;
      }
      DynamicTexture tex = new DynamicTexture(() -> "fluffyaddons thumbnail", p.w, p.h, false);
      NativeImage image = tex.getPixels();
      for (int y = 0; y < p.h; y++) {
         for (int x = 0; x < p.w; x++) {
            int c = p.argb[y * p.w + x];
            image.setPixelABGR(x, y, c & 0xFF00FF00 | (c & 0xFF) << 16 | c >> 16 & 0xFF);
         }
      }
      tex.upload();
      t.id = FluffyAddons.id("thumb/" + made++);
      t.w = p.w;
      t.h = p.h;
      Minecraft.getInstance().getTextureManager().register(t.id, tex);
   }
}
