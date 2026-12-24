package com.fluffyaddons.mixin.shaders;

import com.fluffyaddons.features.shaders.ShaderScreen;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Puts the Fluffy Shaders button at the top of Video Settings. */
@Mixin(VideoSettingsScreen.class)
public abstract class VideoSettingsMixin extends OptionsSubScreen {
   private VideoSettingsMixin(Screen parent, Options options, Component title) {
      super(parent, options, title);
   }

   @Inject(method = "addOptions", at = @At("HEAD"))
   private void fluffy$shaders(CallbackInfo ci) {
      this.list.addBig(Button.builder(Component.literal("Fluffy Shaders..."), b -> this.minecraft.gui.setScreen(new ShaderScreen(this)))
         .width(310)
         .build());
   }
}
