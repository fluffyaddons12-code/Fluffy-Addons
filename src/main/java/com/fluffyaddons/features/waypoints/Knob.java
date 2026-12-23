package com.fluffyaddons.features.waypoints;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

/** Every button of these menus: text with an icon, a colour, a tick box or a small arrow. */
final class Knob extends Button {
   Icon icon;
   /** Colour of the text, or 0 for the usual one. */
   int ink;
   /** Shows this colour: as the whole button when there is no text, else as a chip in front of it. */
   private java.util.function.IntSupplier chip;
   private BooleanSupplier ticked;
   private boolean select;
   private boolean flat;

   Knob(int x, int y, int w, int h, Component label, Runnable run) {
      super(x, y, w, h, label, b -> run.run(), DEFAULT_NARRATION);
   }

   Knob(int x, int y, int w, String label, Runnable run) {
      this(x, y, w, Menu.BUTTON, Component.literal(label), run);
   }

   Knob icon(Icon icon) {
      this.icon = icon;
      return this;
   }

   Knob ink(int color) {
      this.ink = color;
      return this;
   }

   Knob hint(String text) {
      this.setTooltip(text == null || text.isEmpty() ? null : Tooltip.create(Component.literal(text)));
      return this;
   }

   Knob on(boolean active) {
      this.active = active;
      return this;
   }

   Knob chip(java.util.function.IntSupplier color) {
      this.chip = color;
      return this;
   }

   Knob tick(BooleanSupplier ticked) {
      this.ticked = ticked;
      return this;
   }

   /** Opens a list: text on the left side of an arrow. */
   Knob select() {
      this.select = true;
      return this;
   }

   /** Without the frame, like the undo buttons. */
   Knob flat() {
      this.flat = true;
      return this;
   }

   void label(String text) {
      this.setMessage(Component.literal(text));
   }

   @Override
   protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float dt) {
      Font font = Minecraft.getInstance().font;
      int x = this.getX();
      int y = this.getY();
      int w = this.width;
      int h = this.height;
      boolean hot = this.active && this.isHoveredOrFocused();
      if (this.active && this.isHovered()) {
         g.requestCursor(CursorTypes.POINTING_HAND);
      }
      if (this.flat) {
         g.fill(x, y, x + w, y + h, hot ? Menu.HOVER : Menu.SUBTLE);
         this.icon.draw(g, x, y, w, h, !this.active ? Menu.MUTED : hot ? Menu.accent() : Menu.TEXT);
         return;
      }
      if (this.chip != null && w < 40) {
         g.fill(x, y, x + w, y + h, 0xFF000000 | this.chip.getAsInt());
         g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x33FFFFFF);
         g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, 0x66000000);
         g.outline(x, y, w, h, this.isFocused() ? 0xFFFFD35A : this.isHovered() ? 0xFFFFFFFF : 0xFF000000);
         return;
      }
      Menu.frame(g, x, y, w, h, this.active, hot, false);
      int color = !this.active ? Menu.MUTED : this.ink != 0 ? this.ink : Menu.TEXT;
      int textY = y + (h - 8) / 2;
      if (this.ticked != null) {
         if (this.ticked.getAsBoolean()) {
            Icon.CHECK.draw(g, x, y, w, h, this.active ? Menu.accent() : Menu.MUTED);
         }
         return;
      }
      Component label = this.getMessage();
      int textW = font.width(label);
      if (this.select) {
         var shown = Language.getInstance().getVisualOrder(font.substrByWidth(label, w - 24));
         g.text(font, shown, x + (w - 14 - font.width(shown)) / 2, textY, color, false);
         Menu.arrow(g, x + w - 11, y + h / 2, 2, this.active, hot);
         return;
      }
      int lead = this.chip != null ? 12 : this.icon != null ? Icon.SIZE : 0;
      boolean showLead = lead > 0 && (textW == 0 || textW + lead + 4 <= w - 6);
      int all = textW + (showLead ? lead + (textW > 0 ? 4 : 0) : 0);
      int at = x + Math.max(4, (w - all) / 2);
      if (showLead) {
         if (this.chip != null) {
            g.fill(at, y + (h - 12) / 2, at + 12, y + (h - 12) / 2 + 12, 0xFF000000);
            g.fill(at + 1, y + (h - 12) / 2 + 1, at + 11, y + (h - 12) / 2 + 11, 0xFF000000 | this.chip.getAsInt());
         } else {
            this.icon.draw(g, at, y, Icon.SIZE, h, hot && this.ink == 0 ? Menu.accent() : color);
         }
         at += lead + 4;
      }
      if (textW > 0) {
         g.text(font, Language.getInstance().getVisualOrder(font.substrByWidth(label, w - 10 - (showLead ? lead + 4 : 0))), at, textY, color, false);
      }
   }
}
