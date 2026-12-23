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

/** Scrollable Tooltips: wraps the tooltip positioner so oversized tooltips are drawn at the scrolled offset. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class TooltipPositionMixin {
   @ModifyVariable(method = "tooltip", at = @At("HEAD"), argsOnly = true)
   private ClientTooltipPositioner fluffy$scrollTooltip(ClientTooltipPositioner original, Font font, List<ClientTooltipComponent> lines) {
      if (!ScrollableTooltips.INSTANCE.isEnabled()) {
         return original;
      }
      return (sw, sh, mx, my, tw, th) -> ScrollableTooltips.position(original.positionTooltip(sw, sh, mx, my, tw, th), sh, th, lines);
   }
}
