package com.fluffyaddons.features.fun;

import com.fluffyaddons.FluffyAddons;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Small pictures falling down the screen. Capped, and free when nothing falls. */
final class SpriteRain {
   private static final int MAX = 160;

   private static final class Drop {
      float x, y, vx, vy, rot, spin, scale, age;
      int cell;
   }

   private final Identifier texture;
   private final int cell, cells;
   /** true: the cells are frames of one animation; false: each drop keeps one cell. */
   private final boolean animated;
   private final List<Drop> drops = new ArrayList<>();
   private final Random rnd = new Random();
   private long until;
   private long last;
   private float perSecond, size, due;

   SpriteRain(String texture, int cell, int cells, boolean animated) {
      this.texture = FluffyAddons.id("textures/fun/" + texture + ".png");
      this.cell = cell;
      this.cells = cells;
      this.animated = animated;
   }

   /** Starts (or extends) the shower. */
   void start(double seconds, double perSecond, double size) {
      this.until = System.currentTimeMillis() + Math.round(seconds * 1000);
      this.perSecond = (float) perSecond;
      this.size = (float) size;
   }

   void stop() {
      this.until = 0L;
      this.drops.clear();
   }

   void draw(GuiGraphicsExtractor g) {
      long now = System.currentTimeMillis();
      boolean raining = now < this.until;
      if (!raining && this.drops.isEmpty()) return;
      float dt = Math.min(0.05F, (now - this.last) / 1000F);
      this.last = now;
      int w = g.guiWidth(), h = g.guiHeight();
      if (raining) {
         this.due += dt * this.perSecond;
         while (this.due >= 1F) {
            this.due--;
            if (this.drops.size() < MAX) this.spawn(w, h);
         }
      }
      int sheet = this.cell * this.cells;
      for (int i = this.drops.size() - 1; i >= 0; i--) {
         Drop d = this.drops.get(i);
         d.age += dt;
         d.vy += h * 0.25F * dt;
         d.x += d.vx * dt;
         d.y += d.vy * dt;
         d.rot += d.spin * dt;
         if (d.y > h + this.cell * d.scale) {
            this.drops.set(i, this.drops.getLast());
            this.drops.removeLast();
            continue;
         }
         int c = this.animated ? (d.cell + (int) (d.age * 12)) % this.cells : d.cell;
         g.pose().pushMatrix();
         g.pose().translate(d.x, d.y);
         g.pose().rotate((float) Math.toRadians(d.rot));
         g.pose().scale(d.scale, d.scale);
         g.pose().translate(-this.cell / 2F, -this.cell / 2F);
         g.blit(RenderPipelines.GUI_TEXTURED, this.texture, 0, 0, c * this.cell, 0F, this.cell, this.cell, this.cell, this.cell, sheet, this.cell, 0xFFFFFFFF);
         g.pose().popMatrix();
      }
   }

   private void spawn(int w, int h) {
      Drop d = new Drop();
      d.scale = this.size * (0.7F + this.rnd.nextFloat() * 0.7F);
      d.x = this.rnd.nextFloat() * w;
      d.y = -this.cell * d.scale;
      d.vx = (this.rnd.nextFloat() - 0.5F) * 30F;
      d.vy = h * (0.18F + this.rnd.nextFloat() * 0.2F);
      d.rot = this.animated ? this.rnd.nextInt(40) - 20 : this.rnd.nextInt(360);
      d.spin = (this.rnd.nextFloat() - 0.5F) * (this.animated ? 60F : 240F);
      d.cell = this.rnd.nextInt(this.cells);
      this.drops.add(d);
   }
}
