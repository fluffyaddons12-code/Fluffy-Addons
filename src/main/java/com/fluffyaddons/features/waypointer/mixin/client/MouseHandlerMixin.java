package com.fluffyaddons.features.waypointer.mixin.client;

import com.fluffyaddons.features.waypointer.WaypointerClient;
import com.fluffyaddons.features.waypointer.ClientServices;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void waypointer$editModeScroll(long window, double xOffset, double yOffset, CallbackInfo ci) {
        if (!com.fluffyaddons.features.waypointer.WaypointsFeature.on()) return;

        ClientServices services = WaypointerClient.services();
        if (services != null && services.repositionMode().handleScroll(Minecraft.getInstance(), yOffset)) ci.cancel();
    }
}
