package com.fluffyaddons.mixin.scrolltooltips;

import com.fluffyaddons.features.scrolltooltips.ScrollableTooltips;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Scrollable Tooltips: draws tooltips at the scrolled place and without the lines scrolled away. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class TooltipPositionMixin {
   @ModifyVariable(method = "tooltip", at = @At("HEAD"), argsOnly = true)
   private List<ClientTooltipComponent> fluffy$scrollLines(List<ClientTooltipComponent> original, Font font) {
      return ScrollableTooltips.INSTANCE.isEnabled() ? ScrollableTooltips.lines(font, original) : original;
   }

   @ModifyVariable(method = "tooltip", at = @At("HEAD"), argsOnly = true)
   private ClientTooltipPositioner fluffy$scrollTooltip(ClientTooltipPositioner original) {
      if (!ScrollableTooltips.INSTANCE.isEnabled()) {
         return original;
      }
      return (sw, sh, mx, my, tw, th) -> ScrollableTooltips.position(original, sw, sh, mx, my, tw, th);
   }
}
