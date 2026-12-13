package com.fluffyaddons.features.commandkeybinds;

import com.mojang.blaze3d.platform.InputConstants;
import com.fluffyaddons.core.ui.FluffyScreen;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;

public class CommandKeybindsScreen extends FluffyScreen {
   public CommandKeybindsScreen(Screen parent) {
      super("Command Keybinds", parent);
   }

   @Override
   protected String headerHint() {
      return "Esc Clears A Key";
   }

   @Override
   protected void buildRows() {
      this.rows.add(new Toggle("Enabled", CommandKeybinds.INSTANCE::isEnabled, CommandKeybinds.INSTANCE::setEnabled));
      this.rows.add(new Header("Keys (SkyBlock only)"));
      for (CommandKeybinds.Bind b : CommandKeybinds.BINDS) {
         this.rows.add(new Keybind(b.name(), b.key()));
      }
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      for (CommandKeybinds.Bind b : CommandKeybinds.BINDS) {
         b.key().setKey(InputConstants.UNKNOWN);
      }
      KeyMapping.resetMapping();
      this.minecraft.options.save();
      return true;
   }
}
