package com.fluffyaddons.mixin.custominventory;

import com.fluffyaddons.features.custominventory.CustomInventory;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Container screens call super.extractBackground (this) and then blit their texture: the custom panel goes in
 * between, and the texture blit itself is skipped by {@link GuiBlitMixin}.
 */
@Mixin(Screen.class)
public class ScreenBackgroundMixin {
   @Inject(method = "extractBackground", at = @At("TAIL"))
   private void fluffy$customPanel(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
      Screen self = (Screen)(Object)this;
      if (CustomInventory.takenOver(self)) {
         return; // Leap Menu / Storage Overlay draw the whole screen themselves
      }
      var pictures = com.fluffyaddons.features.pictures.InventoryBackgrounds.INSTANCE;
      if (self instanceof AbstractContainerScreen<?> s && pictures.active(self)) {
         pictures.draw(s, g); // your own picture takes the panel's place
      } else if (CustomInventory.active(self) && self instanceof AbstractContainerScreen<?> s) {
         CustomInventory.drawPanel(s, g);
      }
   }
}
