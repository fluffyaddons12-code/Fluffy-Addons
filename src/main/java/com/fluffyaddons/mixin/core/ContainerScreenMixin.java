package com.fluffyaddons.mixin.core;

import com.fluffyaddons.core.util.ContainerHooks;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin {
   @Shadow
   protected abstract void slotClicked(Slot slot, int slotId, int button, ContainerInput input);

   @Inject(method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V", at = @At("HEAD"), cancellable = true)
   private void fluffy$middleClick(Slot slot, int slotId, int button, ContainerInput input, CallbackInfo ci) {
      if (!com.fluffyaddons.features.middleclick.MiddleClick.INSTANCE.isEnabled() || slot == null) return;
      if ((Object)this instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen) return;
      if (slot.container instanceof net.minecraft.world.entity.player.Inventory) return;
      // Only plain chest menus; real item slots (anvil, crafting, etc.) and placing/swapping a held item stay normal clicks
      if (!((Object)this instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen)) return;
      if (!slot.hasItem() || !((AbstractContainerScreen<?>)(Object)this).getMenu().getCarried().isEmpty()) return;
      String t = ((AbstractContainerScreen<?>)(Object)this).getTitle().getString();
      if (t.contains("Anvil") || t.contains("Enchant") || t.contains("Reforge") || t.contains("Craft") || t.contains("Salvage") || t.contains("Hex") || t.contains("Gemstone") || t.contains("Rune") || t.contains("Upgrade") || t.contains("Combine") || t.contains("Fusion") || t.contains("Trade") || t.contains("Auction") || t.contains("Bazaar") || t.contains("Sack")) return;
      if ((button == 0 || button == 1) && (input == ContainerInput.PICKUP || input == ContainerInput.QUICK_MOVE)) {
         ci.cancel();
         this.slotClicked(slot, slotId, 2, ContainerInput.CLONE);
      }
   }

   private AbstractContainerScreen<?> fluffy$self() {
      return (AbstractContainerScreen<?>)(Object)this;
   }

   @Inject(method = "extractSlot", at = @At("HEAD"))
   private void fluffy$slotPre(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
      ContainerHooks.slot(ContainerHooks.SLOT_PRE, this.fluffy$self(), g, slot);
   }

   @Inject(method = "extractSlot", at = @At("TAIL"))
   private void fluffy$slotPost(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
      ContainerHooks.slot(ContainerHooks.SLOT_POST, this.fluffy$self(), g, slot);
   }

   @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
   private void fluffy$click(MouseButtonEvent e, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
      if (ContainerHooks.click(this.fluffy$self(), e)) {
         cir.setReturnValue(true);
      }
   }

   @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
   private void fluffy$key(KeyEvent e, CallbackInfoReturnable<Boolean> cir) {
      if (ContainerHooks.key(this.fluffy$self(), e)) {
         cir.setReturnValue(true);
      }
   }

   @Inject(method = "removed", at = @At("HEAD"))
   private void fluffy$removed(CallbackInfo ci) {
      ContainerHooks.close();
   }
}
