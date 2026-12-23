package com.fluffyaddons.core.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** The main button of one of our screens: filled with the accent colour. */
public final class PrimaryButton extends Button {
   public PrimaryButton(int x, int y, int w, int h, String label, Runnable run) {
      super(x, y, w, h, Component.literal(label), b -> run.run(), DEFAULT_NARRATION);
   }

   @Override
   protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float dt) {
      Theme.button(g, this.getX(), this.getY(), this.width, this.height, this.active && this.isHoveredOrFocused() ? 1.0F : 0.0F, this.active);
      Font f = Minecraft.getInstance().font;
      String s = this.getMessage().getString();
      Fonts.text(g, f, s, this.getX() + (this.width - Fonts.width(f, s)) / 2, this.getY() + (this.height - 8) / 2, this.active ? Theme.onAccent() : 0xFF857D99, false);
   }
}
