package com.fluffyaddons.core.hud;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.ui.Colors;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.Guard;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Bubble notification: a fully rounded pill with one short line (a second one only when it says something new), that flashes onto its place, waits and fades out. Each feature makes one, registers it, and calls {@link #show}.
 */
public final class Bubble {
   /** Seconds the white flash takes to clear, and the fade at the end. */
   private static final float FLASH = 0.25F;
   public static final float FADE = 0.15F;

   /** Look and timing; embed one in a feature's config. */
   public static final class Style {
      /** The optional second line, for pop-ups that have one ({@link Bubble#detail}). */
      public boolean details = true;
      public float seconds = 3.0F;
      public boolean outline = true;
      public boolean textShadow = true;
      public int opacity = 60;
      public int titleColor = 6;
      public int subColor = 15;
   }

   private final Supplier<Style> style;
   private final Supplier<HudPos> pos;
   private String sampleDetail = "";
   private volatile String top = "";
   private volatile String sub = "";
   private volatile long at = -1L;

   public Bubble(Supplier<Style> style, Supplier<HudPos> pos) {
      this.style = style;
      this.pos = pos;
   }

   /** The example of the optional second line that the Edit GUI shows. */
   public Bubble withDetail(String sample) {
      this.sampleDetail = sample;
      return this;
   }

   private String sample(String sub) {
      return sub.isEmpty() && this.style.get().details ? this.sampleDetail : sub;
   }

   public void show(String top, String sub) {
      this.top = top;
      this.sub = sub == null ? "" : sub;
      this.at = System.nanoTime();
   }

   /** Like {@link #show}, for a second line the player can switch off. */
   public void detail(String top, String sub) {
      this.show(top, this.style.get().details ? sub : "");
   }

   /** Adds the Edit GUI entry and the HUD layer. */
   public void register(String name, String id, BooleanSupplier enabled, Runnable save, String sampleTop, String sampleSub, HudPos defaults) {
      HudLayout.register(new PosElement(name, this.pos, defaults, () -> size(this.style.get(), sampleTop, this.sample(sampleSub))[0],
         () -> size(this.style.get(), sampleTop, this.sample(sampleSub))[1], g -> draw(g, this.style.get(), sampleTop, this.sample(sampleSub), 1.0F), save, enabled).asPopup());
      Guard.hudAfter(VanillaHudElements.OVERLAY_MESSAGE, FluffyAddons.id(id), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (this.at < 0L || !enabled.getAsBoolean() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         Style s = this.style.get();
         float age = (System.nanoTime() - this.at) / 1.0E9F;
         float hold = Math.max(0.5F, s.seconds);
         if (age > hold + FADE) {
            this.at = -1L;
            return;
         }
         int sw = mc.getWindow().getGuiScaledWidth();
         int sh = mc.getWindow().getGuiScaledHeight();
         int[] sz = size(s, this.top, this.sub);
         HudPos p = this.pos.get();
         float sc = p.scale;
         g.pose().pushMatrix();
         g.pose().translate(p.x(sw), p.y(sh));
         g.pose().scale(sc, sc);
         draw(g, s, this.top, this.sub, alpha(age, hold));
         flash(g, sz[0], sz[1], sz[1] / 2, age);
         g.pose().popMatrix();
      });
   }

   /** 1 from the first frame on, then out over the last {@link #FADE} seconds. */
   public static float alpha(float age, float hold) {
      return age <= hold ? 1.0F : Math.max(0.05F, 1.0F - (age - hold) / FADE);
   }

   /** The short white flash over a pop-up that has just appeared at 0,0. */
   public static void flash(GuiGraphicsExtractor g, int w, int h, int radius, float age) {
      if (age >= FLASH) return;
      float left = 1.0F - age / FLASH;
      int color = Math.round(left * left * 200.0F) << 24 | 0xFFFFFF;
      int st = HudStyle.style();
      if (st == HudStyle.NA || st == HudStyle.SKYHANNI) g.fill(0, 0, w, h, color);
      else Draw.roundFill(g, 0, 0, w, h, radius, color);
   }

   public static int[] size(Style s, String top, String sub) {
      Font f = Minecraft.getInstance().font;
      int text = Math.max(textWidth(f, top), sub.isEmpty() ? 0 : textWidth(f, sub));
      int h = sub.isEmpty() ? 20 : 30;
      int pad = Math.max(HudStyle.padX() + 2, h / 2 - 2);
      return new int[]{pad + text + pad, h};
   }

   /** Widest of the custom-font and vanilla measurements, so names with unusual glyphs never spill out. */
   private static int textWidth(Font f, String s) {
      return Math.max(Fonts.width(f, s), f.width(s)) + 2;
   }

   /** Draws the bubble at 0,0. Also used for always-on HUDs that want the bubble look. */
   public static void draw(GuiGraphicsExtractor g, Style s, String top, String sub, float alpha) {
      Font f = Minecraft.getInstance().font;
      int[] sz = size(s, top, sub);
      int w = sz[0];
      int h = sz[1];
      int a = Math.round(alpha * 255.0F);
      // One fully rounded pill, the same at both ends.
      float op = Math.max(0, Math.min(100, Math.round(HudStyle.opacity(s.opacity) * alpha))) / 100.0F;
      int st = HudStyle.style();
      if (st == HudStyle.NA) {
         g.fill(0, 0, w, h, Math.round(Math.min(1.0F, 0.35F + op * 0.6F) * a) << 24 | 0x0B0B0F);
         g.fill(0, 0, w, 1, withAlpha(Theme.accent() | 0xFF000000, a));
      } else if (st == HudStyle.SKYHANNI) {
         if (op > 0.0F) {
            g.fill(0, 0, w, h, Math.round(op * 0.55F * 255.0F) << 24);
         }
      } else {
         Draw.roundFill(g, 0, 0, w, h, h / 2, HudStyle.fill(op));
         if (s.outline) {
            Draw.roundOutline(g, 0, 0, w, h, h / 2, FluffyScreen.alpha(HudStyle.border(op), alpha));
         }
      }
      int x = Math.max(HudStyle.padX() + 2, h / 2 - 2);
      // Text is centred both ways.
      int right = w - Math.max(HudStyle.padX() + 2, h / 2 - 2);
      int area = right - x;
      boolean two = !sub.isEmpty();
      int ty = two ? (h - 19) / 2 + 1 : (h - 7) / 2;
      text(g, f, top, x + (area - Fonts.width(f, top)) / 2, ty, withAlpha(Colors.argb(s.titleColor), a), s.textShadow);
      if (two) {
         text(g, f, sub, x + (area - Fonts.width(f, sub)) / 2, ty + 11, withAlpha(Colors.argb(s.subColor), a), s.textShadow);
      }
   }

   /** Settings rows for a Style, to drop into a FluffyScreen. */
   public static void rows(FluffyScreen screen, List<FluffyScreen.Row> rows, Style s) {
      rows.add(screen.new Slider("Bubble time", 1.0, 10.0, 0.5, () -> s.seconds, v -> s.seconds = (float)v, v -> String.format("%.1fs", v)));
      rows.add(screen.new ColorPicker("Bubble title color", () -> s.titleColor, v -> s.titleColor = v));
      rows.add(screen.new ColorPicker("Bubble text color", () -> s.subColor, v -> s.subColor = v));
      rows.add(screen.new Slider("Bubble opacity", 0.0, 100.0, 5.0, () -> s.opacity, v -> s.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
      rows.add(screen.new Toggle("Bubble outline", () -> s.outline, v -> s.outline = v));
      rows.add(screen.new Toggle("Bubble text shadow", () -> s.textShadow, v -> s.textShadow = v));
   }

   static int withAlpha(int argb, int a) {
      int base = argb >>> 24;
      if (base == 0) {
         base = 255;
      }
      return (Math.max(4, a * base / 255) << 24) | (argb & 0xFFFFFF);
   }

   private static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color, boolean shadow) {
      if (HudStyle.themed()) {
         HudStyle.text(g, f, s, x, y, color);
      } else {
         Fonts.text(g, f, s, x, y, color, shadow);
      }
   }
}
