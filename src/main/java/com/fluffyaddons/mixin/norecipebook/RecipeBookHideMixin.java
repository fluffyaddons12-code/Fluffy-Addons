package com.fluffyaddons.mixin.norecipebook;

import com.fluffyaddons.features.norecipebook.NoRecipeBook;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No Recipe Book: closes the book before the screen is laid out, and never adds its button. */
@Mixin(AbstractRecipeBookScreen.class)
public abstract class RecipeBookHideMixin {
   @Shadow
   @Final
   private RecipeBookComponent<?> recipeBookComponent;

   @Inject(method = "init", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/recipebook/RecipeBookComponent;updateScreenPosition(II)I"))
   private void fluffy$closeBook(CallbackInfo ci) {
      if (NoRecipeBook.INSTANCE.isEnabled() && this.recipeBookComponent.isVisible()) {
         this.recipeBookComponent.toggleVisibility();
      }
   }

   @Inject(method = "initButton", at = @At("HEAD"), cancellable = true)
   private void fluffy$noButton(CallbackInfo ci) {
      if (NoRecipeBook.INSTANCE.isEnabled()) {
         ci.cancel();
      }
   }
}
