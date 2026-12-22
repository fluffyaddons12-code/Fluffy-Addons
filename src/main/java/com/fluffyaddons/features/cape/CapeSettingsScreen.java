package com.fluffyaddons.features.cape;

import net.minecraft.client.gui.screens.Screen;

/** The settings behind the gear of the cape wardrobe. */
final class CapeSettingsScreen extends CapeBaseScreen {
   CapeSettingsScreen(Screen parent) {
      super("Cape Settings", parent);
   }

   @Override
   protected void buildRows() {
      CapeConfig c = CapeConfig.get();
      this.rows.add(new Toggle("Enabled", CapeFeature.INSTANCE::isEnabled, CapeFeature.INSTANCE::setEnabled));
      this.rows.add(new Action("Cape", CapeSettingsScreen::status, () -> {
         if (!c.url.isEmpty()) {
            CapeFeature.INSTANCE.retry(c.url);
         }
      }));
      this.rows.add(new Action("Sharing", () -> CapeFeature.INSTANCE.syncStatus.isEmpty() ? "-" : CapeFeature.INSTANCE.syncStatus, () -> {
      }));
      this.rows.add(new Header("Display"));
      this.rows.add(new Toggle("Show other players' capes", () -> c.showOthers, v -> c.showOthers = v));
      this.rows.add(new Toggle("Wavey Capes support (if installed)", () -> c.waveyCapes, v -> c.waveyCapes = v));
      this.rows.add(new Toggle("Animate GIFs", () -> c.animate, v -> c.animate = v));
      this.rows.add(new Slider("GIF speed", 0.25, 3.0, 0.25, () -> c.speed, v -> c.speed = (float)v, v -> String.format("%.2fx", v)));
   }

   private static String status() {
      CapeImage img = CapeFeature.INSTANCE.own();
      return img == null ? "None" : img.describe();
   }

   @Override
   protected void save() {
      CapeConfig.get().save();
   }
}
