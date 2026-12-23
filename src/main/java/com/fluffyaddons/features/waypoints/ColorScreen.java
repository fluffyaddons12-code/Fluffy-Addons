package com.fluffyaddons.features.waypoints;

import com.fluffyaddons.FluffyAddons;
import com.mojang.blaze3d.platform.NativeImage;
import java.awt.Color;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** Picks a colour: a square for how strong and bright it is, a bar for the hue, and a box for its code. */
final class ColorScreen extends Menu {
   private static final int SIZE = 140;
   private static final int BAR = 18;
   private static final int SWATCH = 48;

   interface Picked {
      void accept(int rgb, boolean withSubs);
   }

   private final Picked picked;
   private final boolean askSubs;
   private boolean subs = true;
   private float hue;
   private float strong;
   private float bright;

   private EditBox hex;
   private boolean filling;
   private int sx;
   private int sy;
   private int hx;
   /** 0 none, 1 the square, 2 the bar. */
   private int drag;

   private static final Identifier SQUARE = FluffyAddons.id("waypoint_colors");
   private static final Identifier HUES = FluffyAddons.id("waypoint_hues");
   private DynamicTexture square;
   private DynamicTexture hues;
   private float drawnHue = -1;

   ColorScreen(Screen parent, String title, int rgb, IntConsumer picked) {
      this(parent, title, rgb, false, (c, subs) -> picked.accept(c));
   }

   ColorScreen(Screen parent, String title, int rgb, boolean askSubs, Picked picked) {
      super(title, parent);
      this.picked = picked;
      this.askSubs = askSubs;
      this.take(rgb);
   }

   private void take(int rgb) {
      float[] c = Color.RGBtoHSB(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, null);
      // Grey has no hue: keep the one the bar shows.
      this.hue = c[1] == 0 || c[2] == 0 ? this.hue : c[0];
      this.strong = c[2] == 0 ? this.strong : c[1];
      this.bright = c[2];
   }

   private int rgb() {
      return Color.HSBtoRGB(this.hue, this.strong, this.bright) & 0xFFFFFF;
   }

   static String code(int rgb) {
      return String.format("#%06X", rgb & 0xFFFFFF);
   }

   /** The colour of "#4FE05A" or "4fe05a", or -1. */
   static int read(String s) {
      String t = s.strip().replaceFirst("^#", "");
      return t.matches("[0-9a-fA-F]{6}") ? Integer.parseInt(t, 16) : -1;
   }

   @Override
   protected void init() {
      this.dialog(280, this.askSubs ? 280 : 252);
      this.sx = this.px + EDGE;
      this.sy = this.py + 32;
      this.hx = this.sx + SIZE + GAP;
      this.hex = this.field(this.sx, this.sy + SIZE + GAP, SIZE, code(this.rgb()), "Hex", 7);
      this.hex.setResponder(s -> {
         int c = read(s);
         if (!this.filling && c >= 0) {
            this.take(c);
         }
      });
      if (this.askSubs) {
         this.add(new Knob(this.sx, this.sy + SIZE + GAP + BUTTON + 4, BUTTON, "Apply to subwaypoints", () -> this.subs = !this.subs).tick(() -> this.subs)
            .hint("Apply this color to all subwaypoints as well"));
      }
      int right = this.px + this.pw - EDGE;
      int y = this.py + this.ph - BUTTON - EDGE;
      this.add(new Knob(right - 148, y, 70, "Cancel", this::onClose));
      this.add(new Knob(right - 70, y, 70, "Save", () -> {
         this.picked.accept(this.rgb(), this.askSubs && this.subs);
         this.onClose();
      }));
      if (this.square == null) {
         this.square = new DynamicTexture(() -> "waypoint colors", SIZE, SIZE, false);
         this.hues = new DynamicTexture(() -> "waypoint hues", BAR, SIZE, false);
         this.minecraft.getTextureManager().register(SQUARE, this.square);
         this.minecraft.getTextureManager().register(HUES, this.hues);
         fill(this.hues, BAR, (x, y1) -> Color.HSBtoRGB(y1, 1, 1));
      }
   }

   private interface Shade {
      int at(float x, float y);
   }

   private static void fill(DynamicTexture texture, int w, Shade shade) {
      NativeImage img = texture.getPixels();
      for (int y = 0; y < SIZE; y++) {
         for (int x = 0; x < w; x++) {
            int c = shade.at((float)x / (w - 1), (float)y / (SIZE - 1));
            img.setPixelABGR(x, y, 0xFF000000 | (c & 255) << 16 | c & 0xFF00 | c >> 16 & 255);
         }
      }
      texture.upload();
   }

   @Override
   public void removed() {
      if (this.square != null) {
         this.minecraft.getTextureManager().release(SQUARE);
         this.minecraft.getTextureManager().release(HUES);
         this.square = this.hues = null;
         this.drawnHue = -1;
      }
      super.removed();
   }

   @Override
   void paint(GuiGraphicsExtractor g, int mx, int my) {
      this.clip(g, this.title.getString(), this.sx, this.py + EDGE, this.pw - EDGE * 2, TEXT);
      if (this.drawnHue != this.hue) {
         this.drawnHue = this.hue;
         fill(this.square, SIZE, (x, y) -> Color.HSBtoRGB(this.hue, x, 1 - y));
      }
      g.blit(RenderPipelines.GUI_TEXTURED, SQUARE, this.sx, this.sy, 0F, 0F, SIZE, SIZE, SIZE, SIZE);
      int x = this.sx + Math.round(this.strong * (SIZE - 1));
      int y = this.sy + Math.round((1 - this.bright) * (SIZE - 1));
      g.fill(x - 4, y, x + 5, y + 1, 0xFF000000);
      g.fill(x, y - 4, x + 1, y + 5, 0xFF000000);
      g.fill(x - 3, y, x + 4, y + 1, 0xFFFFFFFF);
      g.fill(x, y - 3, x + 1, y + 4, 0xFFFFFFFF);
      g.blit(RenderPipelines.GUI_TEXTURED, HUES, this.hx, this.sy, 0F, 0F, BAR, SIZE, BAR, SIZE);
      int hy = this.sy + Math.round(this.hue * (SIZE - 1));
      g.fill(this.hx - 2, hy, this.hx + BAR + 2, hy + 1, 0xFF000000);
      g.fill(this.hx - 2, hy + 1, this.hx + BAR + 2, hy + 2, 0xFFFFFFFF);
      int wx = this.hx + BAR + GAP;
      g.fill(wx - 1, this.sy - 1, wx + SWATCH + 1, this.sy + SWATCH + 1, 0xFF000000);
      g.fill(wx, this.sy, wx + SWATCH, this.sy + SWATCH, 0xFF000000 | this.rgb());
      g.text(this.font, code(this.rgb()), wx, this.sy + SWATCH + 4, DIM, false);
      if (this.askSubs) {
         g.text(this.font, "Apply to subwaypoints", this.sx + BUTTON + 4, this.sy + SIZE + GAP + BUTTON + 10, TEXT, false);
      }
   }

   private void drag(double mx, double my) {
      float y = Math.clamp((float)(my - this.sy) / (SIZE - 1), 0, 1);
      if (this.drag == 1) {
         this.strong = Math.clamp((float)(mx - this.sx) / (SIZE - 1), 0, 1);
         this.bright = 1 - y;
      } else {
         this.hue = y;
      }
      this.filling = true;
      this.hex.setValue(code(this.rgb()));
      this.filling = false;
   }

   @Override
   boolean press(MouseButtonEvent e, boolean twice) {
      this.drag = in(e.x(), e.y(), this.sx, this.sy, SIZE, SIZE) ? 1 : in(e.x(), e.y(), this.hx - 2, this.sy, BAR + 4, SIZE) ? 2 : 0;
      if (this.drag != 0) {
         this.drag(e.x(), e.y());
      }
      return this.drag != 0;
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      if (this.drag != 0) {
         this.drag(e.x(), e.y());
         return true;
      }
      return super.mouseDragged(e, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      this.drag = 0;
      return super.mouseReleased(e);
   }
}
