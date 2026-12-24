package com.fluffyaddons.mixin.core;

import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.WidgetLook;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Text boxes on our own screens use our look and the menu font; every other screen keeps the vanilla ones. */
@Mixin(EditBox.class)
public abstract class EditBoxLookMixin {
   @Shadow
   private boolean textShadow;

   @WrapOperation(method = "extractWidgetRenderState", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
   private void fluffy$box(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, Operation<Void> original) {
      if (WidgetLook.ours()) FluffyScreen.field(g, x, y, w, h, ((EditBox) (Object) this).isFocused());
      else original.call(g, pipeline, sprite, x, y, w, h);
   }

   @WrapMethod(method = "extractWidgetRenderState")
   private void fluffy$draw(GuiGraphicsExtractor g, int mx, int my, float t, Operation<Void> original) {
      if (!WidgetLook.ours()) {
         original.call(g, mx, my, t);
         return;
      }
      this.textShadow = false;
      boolean own = Fonts.ownPass(true);
      try {
         original.call(g, mx, my, t);
      } finally {
         Fonts.ownPass(own);
      }
   }

   /** The hint ends with "..." where it doesn't fit; the game would write on past the box. */
   @WrapOperation(method = "extractWidgetRenderState", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
   private void fluffy$hint(GuiGraphicsExtractor g, Font font, Component hint, int x, int y, int color, Operation<Void> original) {
      if (!WidgetLook.ours()) {
         original.call(g, font, hint, x, y, color);
         return;
      }
      String text = hint.getString();
      String shown = FluffyScreen.fit(font, text, ((EditBox) (Object) this).getInnerWidth());
      original.call(g, font, shown.equals(text) ? hint : Component.literal(shown).withStyle(hint.getStyle()), x, y, color);
   }

   // Everything that measures the text has to use the same font, or the cursor lands beside the letters.

   @WrapMethod(method = "scrollTo")
   private void fluffy$scroll(int pos, Operation<Void> original) {
      boolean own = Fonts.ownPass(WidgetLook.ours());
      try {
         original.call(pos);
      } finally {
         Fonts.ownPass(own);
      }
   }

   @WrapMethod(method = "findClickedPositionInText")
   private int fluffy$click(MouseButtonEvent e, Operation<Integer> original) {
      boolean own = Fonts.ownPass(WidgetLook.ours());
      try {
         return original.call(e);
      } finally {
         Fonts.ownPass(own);
      }
   }
}
