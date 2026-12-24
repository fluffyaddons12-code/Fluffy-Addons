package com.fluffyaddons.mixin.pictures;

import com.fluffyaddons.features.pictures.MenuBackgrounds;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Menu Backgrounds. Out of a world the picture takes the panorama's place; in a world it takes the place of the dim
 * texture. Whatever vanilla would draw after it (blur, dim) is then left out.
 */
@Mixin(Screen.class)
public class MenuBackgroundMixin {
   @Unique
   private boolean fluffy$drawn;

   @Inject(method = "extractPanorama", at = @At("HEAD"), cancellable = true)
   private void fluffy$panorama(GuiGraphicsExtractor g, float pt, CallbackInfo ci) {
      this.fluffy$drawn = MenuBackgrounds.INSTANCE.draw((Screen)(Object)this, g);
      if (this.fluffy$drawn) {
         ci.cancel();
      }
   }

   @Inject(method = "extractBlurredBackground", at = @At("HEAD"), cancellable = true)
   private void fluffy$blur(GuiGraphicsExtractor g, CallbackInfo ci) {
      Screen self = (Screen)(Object)this;
      net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
      if (mc.level == null) {
         if (this.fluffy$drawn) {
            ci.cancel();
         }
      } else {
         this.fluffy$drawn = MenuBackgrounds.INSTANCE.draw(self, g);
         if (this.fluffy$drawn) {
            ci.cancel();
         }
      }
   }

   @Inject(method = "extractMenuBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"), cancellable = true)
   private void fluffy$dim(GuiGraphicsExtractor g, CallbackInfo ci) {
      if (this.fluffy$drawn) {
         ci.cancel();
      }
   }
}
