package com.fluffyaddons.features.itemlist;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import net.minecraft.client.gui.screens.Screen;

/** Item List: every SkyBlock item beside your inventory, with search, recipes, usages, favorites and a calculator. */
public final class ItemList extends Feature {
   public static final ItemList INSTANCE = new ItemList();

   private ItemList() {
      super("itemlist", "Item List", "Every SkyBlock item beside your inventory: search, recipes (R), usages (U), favorites (F), calculator and inventory search", Category.INVENTORY, true);
   }

   @Override
   public String icon() {
      return "▦";
   }

   @Override
   public int iconColor() {
      return 0xFF8FD3FF;
   }

   @Override
   public void init() {
      ItemListConfig.get();
      ItemListOverlay.register();
      if (this.isEnabled()) {
         ItemRepo.load(false);
      }
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (enabled && !ItemRepo.ready()) {
         ItemRepo.load(false);
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new ItemListScreen(parent);
   }
}
