package com.fluffyaddons.features.playeresp;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import net.minecraft.client.gui.screens.Screen;

public class PlayerEspScreen extends FluffyScreen {
   public PlayerEspScreen(Screen parent) {
      super("Player ESP", parent);
   }


   @Override
   protected void buildRows() {
      PlayerEspConfig c = PlayerEspConfig.get();
      this.rows.add(new Toggle("Enabled", PlayerEspFeature.INSTANCE::isEnabled, PlayerEspFeature.INSTANCE::setEnabled));
      this.rows.add(new Header("Targets"));
      this.rows.add(new TextInput("Player name", "All players", 64, () -> c.names, v -> c.names = v));
      this.rows.add(new Toggle("Party ESP", () -> c.partyEsp, v -> {
         c.partyEsp = v;
         // Refresh the party list so members show up straight away.
         if (v && this.minecraft != null && this.minecraft.getConnection() != null) {
            this.minecraft.getConnection().sendCommand("party list");
         }
      }));
      this.rows.add(new Header("Style"));
      this.rows.add(new ColorPicker("Color", c::palette, v -> c.colour = v));
      this.rows.add(new Toggle("Glow outline", () -> c.glow, v -> c.glow = v));
      this.rows.add(new Toggle("Model fill", () -> c.modelFill, v -> c.modelFill = v));
      this.rows.add(new Toggle("Box", () -> c.box, v -> c.box = v));
      this.rows.add(new Toggle("Fill box", () -> c.boxFill, v -> c.boxFill = v));
      this.rows.add(new Slider("Box line width", 1.0, 6.0, 0.5, () -> c.boxLineWidth, v -> c.boxLineWidth = (float)v, v -> String.format("%.1f", v)));
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      JsonConfig.assign(PlayerEspConfig.get(), new PlayerEspConfig());
      this.rebuild();
      return true;
   }

   @Override
   protected void save() {
      PlayerEspConfig.get().save();
   }
}
