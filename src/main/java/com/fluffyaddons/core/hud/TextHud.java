package com.fluffyaddons.core.hud;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.Ticks;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * A movable HUD of text lines in the mod's HUD style (Fluffy or Wabi box from Menu Settings). The lines function gets
 * true for the Edit GUI preview and returns an empty list to hide.
 */
public final class TextHud {
   private final Function<Boolean, List<String>> lines;
   private final BooleanSupplier boxed;
   private final IntSupplier opacity;
   /** Lines and box size of the current tick: a fast PC draws many frames in between, and nothing changes there. */
   private List<String> built = List.of();
   private int[] builtSize = {};
   private long builtTick = -1L;

   private TextHud(Supplier<HudPos> pos, Function<Boolean, List<String>> lines, BooleanSupplier boxed, IntSupplier opacity) {
      this.lines = lines;
      this.boxed = boxed;
      this.opacity = opacity;
   }

   public static TextHud register(String name, String id, Supplier<HudPos> pos, HudPos defaults, BooleanSupplier enabled, Runnable save,
      BooleanSupplier boxed, IntSupplier opacity, Function<Boolean, List<String>> lines) {
      TextHud t = new TextHud(pos, lines, boxed, opacity);
      HudLayout.register(new PosElement(name, pos, defaults, () -> t.size(true)[0], () -> t.size(true)[1], g -> t.draw(g, true), save, enabled));
      Guard.hudAfter(VanillaHudElements.OVERLAY_MESSAGE, FluffyAddons.id(id), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!enabled.getAsBoolean() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         HudPos p = pos.get();
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(p.x(w), p.y(h));
         g.pose().scale(p.scale, p.scale);
         t.draw(g, false);
         g.pose().popMatrix();
      });
      return t;
   }

   /** Extra space under a title line, for the hairline. */
   private static final int TITLE_GAP = 5;

   private boolean heading;

   /** The first line is a heading over the rest: a hairline goes under it. Only for HUDs that make no sense without one. */
   public TextHud headed() {
      this.heading = true;
      return this;
   }

   private boolean titled(List<String> l) {
      return this.heading && l.size() >= 3;
   }

   int[] size(boolean preview) {
      return this.size(this.safe(preview));
   }

   /** Size of already-built lines, so drawing builds them once per frame instead of twice. */
   private int[] size(List<String> l) {
      Font f = Minecraft.getInstance().font;
      int w = 0;
      for (String s : l) {
         w = Math.max(w, f.width(s));
      }
      boolean b = this.boxed.getAsBoolean();
      int h = Math.max(1, l.size()) * 10 - 2 + (b && titled(l) ? TITLE_GAP : 0);
      return new int[]{Math.max(20, w + (b ? HudStyle.padX() * 2 : 0)), h + (b ? HudStyle.padY() * 2 : 0)};
   }

   private List<String> safe(boolean preview) {
      try {
         List<String> l = this.lines.apply(preview);
         return l == null ? List.of() : l;
      } catch (Throwable t) {
         return List.of();
      }
   }

   void draw(GuiGraphicsExtractor g, boolean preview) {
      long tick = Ticks.now();
      if (preview) {
         this.built = this.safe(true);
         this.builtSize = this.size(this.built);
         this.builtTick = -1L;
      } else if (tick != this.builtTick) {
         this.built = this.safe(false);
         this.builtSize = this.built.isEmpty() ? null : this.size(this.built);
         this.builtTick = tick;
      }
      List<String> l = this.built;
      if (l.isEmpty()) {
         return;
      }
      Font f = Minecraft.getInstance().font;
      boolean b = this.boxed.getAsBoolean();
      int[] sz = this.builtSize;
      int px = 0;
      int py = 0;
      if (b) {
         HudStyle.box(g, sz[0], sz[1], this.opacity.getAsInt(), true);
         px = HudStyle.padX();
         py = HudStyle.padY();
      }
      int y = py;
      boolean title = b && titled(l);
      for (String s : l) {
         g.text(f, s, px, y, 0xFFFFFFFF, HudStyle.shadow(true));
         y += 10;
         if (title) {
            title = false;
            g.fill(px, y + 1, sz[0] - px, y + 2, 0x24E4DCFF);
            y += TITLE_GAP;
         }
      }
   }
}
