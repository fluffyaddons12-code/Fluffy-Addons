package com.fluffyaddons.features.norecipebook;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;

/** Removes the recipe book (and its green book button) from the inventory, crafting table and furnaces. */
public final class NoRecipeBook extends Feature {
   public static final NoRecipeBook INSTANCE = new NoRecipeBook();

   private NoRecipeBook() {
      super("norecipebook", "No Recipe Book", "Removes the recipe book and its button from your inventory and crafting screens", Category.INVENTORY, false);
   }

   @Override
   public String icon() {
      return "▤";
   }

   @Override
   public int iconColor() {
      return 0xFF55FF55;
   }

   @Override
   public void init() {
   }
}
