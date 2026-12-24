package com.fluffyaddons.features.chatsearch;

import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.PixelIcons;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.network.chat.Component;

/** The search box, in the gap between the chat and the line you type in. */
final class SearchBox extends EditBox {
   private static final int H = 18, TEXT = 150, LEFT = 20, RIGHT = 40;
   private final Font font;

   SearchBox(Font font, int screenHeight) {
      super(font, 4 + LEFT, screenHeight - 36 + (H - 8) / 2, TEXT, 8, Component.literal("Search chat"));
      this.font = font;
      this.setBordered(false);
      this.setMaxLength(100);
      this.setTooltip(Tooltip.create(Component.literal("Right-click a message to see it in the whole chat. Esc closes the search.")));
      this.visible = false;
   }

   /** Only a click or Ctrl+F selects it, never the arrow keys or Tab from the chat line. */
   @Override
   public ComponentPath nextFocusPath(FocusNavigationEvent event) {
      return null;
   }

   @Override
   public void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
      ChatSearch.frame();
      int x = this.getX() - LEFT, y = this.getY() - (H - 8) / 2, w = LEFT + TEXT + RIGHT;
      FluffyScreen.field(g, x, y, w, H, this.isFocused());
      PixelIcons.SEARCH.centered(g, x + 1, y, LEFT - 3, H, 0xFFA9A1BA);
      super.extractWidgetRenderState(g, mx, my, dt);
      if (this.getValue().isEmpty()) { // vanilla's own hint goes away as soon as the box can be typed in
         Fonts.text(g, this.font, "Search chat...", this.getX() + 4, this.getY(), 0xFF857D99, false);
      }
      String n = ChatSearch.count();
      if (!n.isEmpty()) {
         Fonts.text(g, this.font, n, x + w - 6 - Fonts.width(this.font, n), y + (H - 8) / 2, 0xFFA9A1BA, false);
      }
   }
}
