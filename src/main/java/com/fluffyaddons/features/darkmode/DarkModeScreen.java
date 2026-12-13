package com.fluffyaddons.features.darkmode;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import net.minecraft.client.gui.screens.Screen;

public class DarkModeScreen extends FluffyScreen {
   public DarkModeScreen(Screen parent) {
      super("Dark Mode", parent);
   }

   @Override
   protected void buildRows() {
      DarkModeConfig c = DarkModeConfig.get();
      this.rows.add(new Toggle("Enabled", DarkMode.INSTANCE::isEnabled, DarkMode.INSTANCE::setEnabled));
      this.rows.add(new Slider("Opacity", 1.0, 80.0, 1.0, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
      this.rows.add(new Toggle("Tint HUD too", () -> c.tintHud, v -> c.tintHud = v));
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      JsonConfig.assign(DarkModeConfig.get(), new DarkModeConfig());
      return true;
   }

   @Override
   protected void save() {
      DarkModeConfig.get().save();
   }
}
