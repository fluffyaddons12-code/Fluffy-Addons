package com.fluffyaddons.mixin.keepcursor;

import com.fluffyaddons.features.keepcursor.KeepCursor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep Cursor Position: vanilla centres the cursor when it is released for a new screen; put it back where it was. */
@Mixin(MouseHandler.class)
public class MouseReleaseMixin {
   @Shadow @Final private Minecraft minecraft;
   @Shadow private double xpos;
   @Shadow private double ypos;
   private boolean fluffy$wasGrabbed;

   @Inject(method = "releaseMouse", at = @At("HEAD"))
   private void fluffy$head(CallbackInfo ci) {
      this.fluffy$wasGrabbed = ((MouseHandler)(Object)this).isMouseGrabbed();
   }

   @Inject(method = "releaseMouse", at = @At("TAIL"))
   private void fluffy$tail(CallbackInfo ci) {
      if (!this.fluffy$wasGrabbed) {
         return;
      }
      double[] p = KeepCursor.restore();
      if (p != null) {
         this.xpos = p[0];
         this.ypos = p[1];
         //#if MC >= 26.3
         //$$ com.mojang.blaze3d.platform.InputConstants.releaseMouse(this.minecraft.getWindow(), p[0], p[1]);
         //#else
         GLFW.glfwSetCursorPos(this.minecraft.getWindow().handle(), p[0], p[1]);
         //#endif
      }
   }
}
