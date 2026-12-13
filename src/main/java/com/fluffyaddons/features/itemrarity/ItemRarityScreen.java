package com.fluffyaddons.features.itemrarity;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import net.minecraft.client.gui.screens.Screen;

public class ItemRarityScreen extends FluffyScreen {
   public ItemRarityScreen(Screen parent) {
      super("Item Rarity", parent);
   }

   @Override
   protected void buildRows() {
      ItemRarityConfig c = ItemRarityConfig.get();
      this.rows.add(new Toggle("Enabled", ItemRarityFeature.INSTANCE::isEnabled, ItemRarityFeature.INSTANCE::setEnabled));
      this.rows.add(new Toggle("Draw on hotbar", () -> c.drawOnHotbar, v -> c.drawOnHotbar = v));
      this.rows.add(new Slider("Opacity", 10.0, 100.0, 1.0, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
      this.rows.add(new Dropdown("Style", ItemRarityFeature.STYLES, () -> c.style, v -> c.style = v));
      this.rows.add(new Dropdown("Colors", ItemRarityFeature.COLOR_STYLES, () -> c.colorStyle, v -> c.colorStyle = v));
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      JsonConfig.assign(ItemRarityConfig.get(), new ItemRarityConfig());
      return true;
   }

   @Override
   protected void save() {
      ItemRarityConfig.get().save();
   }
}
