package com.fluffyaddons.features.chatsearch;

import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.network.chat.Component;

/** The magnifying glass that opens the search. */
final class SearchButton extends Button {
   SearchButton(int screenHeight) {
      super(4, screenHeight - 36, 18, 18, Component.literal("Search chat"), b -> ChatSearch.show(true), DEFAULT_NARRATION);
      this.setTooltip(Tooltip.create(Component.literal("Search chat (Ctrl+F)")));
   }

   /** The arrow keys and Tab never select it: they belong to the chat line. */
   @Override
   public ComponentPath nextFocusPath(FocusNavigationEvent event) {
      return null;
   }

   @Override
   protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float dt) {
      Theme.button(g, this.getX(), this.getY(), this.width, this.height, this.isHovered() ? 1.0F : 0.0F, false);
      PixelIcons.SEARCH.centered(g, this.getX(), this.getY(), this.width, this.height, this.isHovered() ? 0xFFF2EEF9 : 0xFFA9A1BA);
   }
}
