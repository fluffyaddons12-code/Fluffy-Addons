package com.fluffyaddons.features.chatchannels;

import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.util.Chat;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.network.chat.Component;

/** One channel's button; solid while that channel is the one you talk in. */
final class ChannelButton extends Button {
   private static final int H = 18, PAD = 7;
   private final Font font;
   private final ChatChannels.Channel channel;
   private final int textWidth;

   ChannelButton(Font font, ChatChannels.Channel channel, int screenHeight) {
      super(0, screenHeight - 36, Fonts.width(font, channel.label) + 2 * PAD, H, Component.literal(channel.title),
         b -> Chat.command("chat " + channel.arg), DEFAULT_NARRATION);
      this.font = font;
      this.channel = channel;
      this.textWidth = Fonts.width(font, channel.label);
      this.setTooltip(Tooltip.create(Component.literal(channel.title + " (/chat " + channel.arg + ")")));
   }

   /** The keyboard stays with the chat line, so you can click and go on typing. */
   @Override
   public boolean shouldTakeFocusAfterInteraction() {
      return false;
   }

   /** The arrow keys and Tab never select it: they belong to the chat line. */
   @Override
   public ComponentPath nextFocusPath(FocusNavigationEvent event) {
      return null;
   }

   @Override
   protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float dt) {
      boolean on = ChatChannels.current == this.channel;
      Theme.button(g, this.getX(), this.getY(), this.width, this.height, this.isHovered() ? 1.0F : 0.0F, on);
      Fonts.text(g, this.font, this.channel.label, this.getX() + (this.width - this.textWidth) / 2, this.getY() + (H - 8) / 2,
         on ? Theme.onAccent() : this.channel.color, false);
   }
}
