package com.fluffyaddons.features.pickobulus;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import net.minecraft.client.gui.screens.Screen;

public class PickobulusScreen extends FluffyScreen {
   public PickobulusScreen(Screen parent) {
      super("Pickobulus Outline", parent);
   }

   @Override
   protected void buildRows() {
      PickobulusConfig c = PickobulusConfig.get();
      PickobulusOutline f = PickobulusOutline.INSTANCE;
      this.rows.add(new Toggle("Enabled", f::isEnabled, f::setEnabled));
      String core = c.coreLevel < 0 ? "open /hotm once" : "Level " + c.coreLevel;
      this.rows.add(new Header("Core of the Mountain: " + core + "  |  Pickobulus " + f.abilityLevel()));
      this.rows.add(new Slider("Radius", 0.0, 6.0, 1.0, () -> c.radiusOverride, v -> c.radiusOverride = (int)Math.round(v),
         v -> Math.round(v) == 0 ? "Auto (" + f.autoRadius() + ")" : String.valueOf(Math.round(v))));
      this.rows.add(new Slider("Throw range", 5.0, 40.0, 1.0, () -> c.range, v -> c.range = (int)Math.round(v), v -> Math.round(v) + " blocks"));
      this.rows.add(new Toggle("Only when Pickobulus is selected", () -> c.onlyWhenSelected, v -> c.onlyWhenSelected = v));
      this.rows.add(new Toggle("Only when off cooldown", () -> c.onlyWhenReady, v -> c.onlyWhenReady = v));
      this.rows.add(new Toggle("Include Hard Stone", () -> c.includeHardStone, v -> c.includeHardStone = v));
      this.rows.add(new Header("Look"));
      this.rows.add(new ColorPicker("Color", () -> c.color, v -> c.color = v));
      this.rows.add(new Dropdown("Style", PickobulusOutline.STYLES, () -> c.style, v -> c.style = v));
      this.rows.add(new Slider("Fill opacity", 0.0, 100.0, 1.0, () -> c.fillOpacity, v -> c.fillOpacity = (int)Math.round(v), v -> Math.round(v) + "%"));
      this.rows.add(new Slider("Outline width", 0.5, 8.0, 0.5, () -> c.lineWidth, v -> c.lineWidth = (float)v, v -> String.format("%.1f", v)));
      this.rows.add(new Toggle("Mark impact block", () -> c.centerMarker, v -> c.centerMarker = v));
      this.rows.add(new Toggle("Show through walls", () -> c.throughWalls, v -> c.throughWalls = v));
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      int core = PickobulusConfig.get().coreLevel;
      JsonConfig.assign(PickobulusConfig.get(), new PickobulusConfig());
      PickobulusConfig.get().coreLevel = core;
      this.rebuild();
      return true;
   }

   @Override
   protected void save() {
      PickobulusConfig.get().save();
   }
}
