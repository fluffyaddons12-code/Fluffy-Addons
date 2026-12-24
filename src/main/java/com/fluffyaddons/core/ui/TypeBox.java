package com.fluffyaddons.core.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;

/** A one-line text box for things drawn over a container menu, where the game's own text boxes can't be added. */
public final class TypeBox {
   public String value = "";
   private boolean focused;
   private final int max;

   public TypeBox(int max) {
      this.max = max;
   }

   public boolean focused() {
      return this.focused;
   }

   /** Minecraft 26.3 only sends typed characters while text input is started. */
   public void focus(boolean on) {
      if (this.focused == on) {
         return;
      }
      this.focused = on;
      if (on) {
         Minecraft.getInstance().textInputManager().startTextInput(this);
      } else {
         Minecraft.getInstance().textInputManager().stopTextInput(this);
      }
   }

   public void draw(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, String hint, boolean search) {
      if (search) {
         Ui.search(g, x, y, w, h, this.focused);
      } else {
         FluffyScreen.field(g, x, y, w, h, this.focused);
      }
      int tx = x + (search ? 20 : 5);
      int room = x + w - 6 - tx;
      int ty = y + (h - 7) / 2;
      if (this.value.isEmpty() && !this.focused) {
         Fonts.text(g, font, FluffyScreen.fit(font, hint, room), tx, ty, FluffyScreen.TEXT_DIM, false);
         return;
      }
      String s = this.value;
      while (!s.isEmpty() && Fonts.width(font, s) > room) {
         s = s.substring(1);
      }
      Fonts.text(g, font, s, tx, ty, FluffyScreen.TEXT, false);
      if (this.focused && System.currentTimeMillis() / 500L % 2L == 0L) {
         int cx = tx + Fonts.width(font, s);
         g.fill(cx, ty - 1, cx + 1, ty + 8, FluffyScreen.TEXT);
      }
   }

   /** Backspace; Ctrl clears it all. True when the text changed. */
   public boolean erase(KeyEvent e) {
      if (e.key() != GLFW.GLFW_KEY_BACKSPACE || this.value.isEmpty()) {
         return false;
      }
      boolean all = (e.modifiers() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0;
      this.value = all ? "" : this.value.substring(0, this.value.offsetByCodePoints(this.value.length(), -1));
      return true;
   }

   public boolean type(CharacterEvent e) {
      if (!e.isAllowedChatCharacter() || this.value.length() >= this.max) {
         return false;
      }
      this.value += e.codepointAsString();
      return true;
   }
}
