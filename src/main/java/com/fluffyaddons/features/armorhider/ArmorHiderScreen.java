package com.fluffyaddons.features.armorhider;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import net.minecraft.client.gui.screens.Screen;

public class ArmorHiderScreen extends FluffyScreen {
   public ArmorHiderScreen(Screen parent) {
      super("Armor Hider", parent);
   }

   @Override
   protected void buildRows() {
      ArmorHiderConfig c = ArmorHiderConfig.get();
      this.rows.add(new Toggle("Enabled", ArmorHider.INSTANCE::isEnabled, ArmorHider.INSTANCE::setEnabled));
      this.rows.add(new Header("Whose armor"));
      this.rows.add(new Toggle("Hide your armor", () -> c.self, v -> c.self = v));
      this.rows.add(new Toggle("Hide other players' armor", () -> c.others, v -> c.others = v));
      this.rows.add(new Header("Pieces"));
      this.rows.add(new Toggle("Helmet", () -> c.helmet, v -> c.helmet = v));
      this.rows.add(new Toggle("Chestplate", () -> c.chestplate, v -> c.chestplate = v));
      this.rows.add(new Toggle("Leggings", () -> c.leggings, v -> c.leggings = v));
      this.rows.add(new Toggle("Boots", () -> c.boots, v -> c.boots = v));
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      JsonConfig.assign(ArmorHiderConfig.get(), new ArmorHiderConfig());
      this.rebuild();
      return true;
   }

   @Override
   protected void save() {
      ArmorHiderConfig.get().save();
   }
}
