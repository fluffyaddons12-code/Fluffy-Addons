package com.fluffyaddons.features.gambling;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.Theme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Test screen for a gambling animation: plays it once over the game, then goes back to the settings. */
public class GamblingPreview extends Screen {
   public interface Anim {
      void draw(GuiGraphicsExtractor g, Font font, int w, int h, long elapsed);
   }

   private final Screen parent;
   private final Anim anim;
   private final long length;
   private long start = System.currentTimeMillis();
   private final long skipTo;

   /** skipTo: where Esc jumps during the animation (the result), or -1 to close straight away. */
   public GamblingPreview(Screen parent, long length, long skipTo, Anim anim) {
      super(Component.literal("Gambling Test"));
      this.parent = parent;
      this.length = length;
      this.skipTo = skipTo;
      this.anim = anim;
   }

   @Override
   public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
      if (e.key() == GLFW.GLFW_KEY_ESCAPE) {
         long elapsed = System.currentTimeMillis() - this.start;
         if (this.skipTo >= 0 && elapsed < this.skipTo) {
            this.start = System.currentTimeMillis() - this.skipTo;
            return true;
         }
         this.onClose();
         return true;
      }
      return super.keyPressed(e);
   }

   @Override
   public void onClose() {
      this.minecraft.gui.setScreen(this.parent);
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   @Override
   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float dt) {
      // In a world the game stays visible behind the animation, like the real thing.
      if (this.minecraft.level == null) super.extractBackground(g, mx, my, dt);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
      super.extractRenderState(g, mx, my, dt);
      long elapsed = System.currentTimeMillis() - this.start;
      if (elapsed > this.length) {
         this.onClose();
         return;
      }
      this.anim.draw(g, this.font, this.width, this.height, elapsed);
      String hint = "Test, Esc to " + (this.skipTo >= 0 && elapsed < this.skipTo ? "skip" : "close");
      int w = Fonts.width(this.font, hint) + 16;
      Draw.roundFill(g, (this.width - w) / 2, this.height - 22, w, 16, Math.min(Theme.radius(), 6), Theme.fade(Theme.sunken(), 0.8F));
      Fonts.text(g, this.font, hint, (this.width - w) / 2 + 8, this.height - 18, FluffyScreen.TEXT_DIM, false);
   }
}
