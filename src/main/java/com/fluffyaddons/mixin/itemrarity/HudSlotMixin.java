package com.fluffyaddons.mixin.itemrarity;

import com.fluffyaddons.features.fishing.FishingSlotInfo;
import com.fluffyaddons.features.itemrarity.ItemRarityFeature;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public class HudSlotMixin {
   @Inject(method = "extractSlot", at = @At("HEAD"))
   private void fluffy$hotbarRarity(GuiGraphicsExtractor g, int x, int y, DeltaTracker delta, Player player, ItemStack stack, int seed, CallbackInfo ci) {
      ItemRarityFeature.drawHotbar(g, stack, x, y);
   }

   @Inject(method = "extractSlot", at = @At("TAIL"))
   private void fluffy$hotbarFishing(GuiGraphicsExtractor g, int x, int y, DeltaTracker delta, Player player, ItemStack stack, int seed, CallbackInfo ci) {
      FishingSlotInfo.drawHotbar(g, stack, x, y);
   }
}
