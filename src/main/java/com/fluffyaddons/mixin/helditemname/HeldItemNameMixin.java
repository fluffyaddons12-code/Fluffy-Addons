package com.fluffyaddons.mixin.helditemname;

import com.fluffyaddons.features.helditemname.HeldItemName;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Hud.class)
public class HeldItemNameMixin {
   /** 10 ticks left or more is drawn fully visible; the real timer is not touched. */
   @ModifyExpressionValue(method = "extractSelectedItemName", at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/Hud;toolHighlightTimer:I", opcode = Opcodes.GETFIELD))
   private int fluffy$keepShowing(int ticks) {
      return ticks < 10 && HeldItemName.alwaysShow() ? 10 : ticks;
   }

   @WrapOperation(method = "extractSelectedItemName", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;textWithBackdrop(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIII)V"))
   private void fluffy$move(GuiGraphicsExtractor g, Font font, Component name, int x, int y, int width, int color, Operation<Void> original) {
      if (HeldItemName.editing()) {
         return;
      }
      if (!HeldItemName.INSTANCE.isEnabled()) {
         original.call(g, font, name, x, y, width, color);
         return;
      }
      g.pose().pushMatrix();
      HeldItemName.place(g, width);
      original.call(g, font, name, 0, 0, width, color);
      g.pose().popMatrix();
   }
}
