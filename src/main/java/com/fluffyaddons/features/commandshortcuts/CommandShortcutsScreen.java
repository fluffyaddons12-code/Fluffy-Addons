package com.fluffyaddons.features.commandshortcuts;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import java.util.Map;
import net.minecraft.client.gui.screens.Screen;

/** Add / edit your own shortcuts (shortcut, command, optional key) and turn presets on and off. */
public class CommandShortcutsScreen extends FluffyScreen {
   private boolean showPresets = true;

   public CommandShortcutsScreen(Screen parent) {
      super("Command Shortcuts", parent);
   }

   @Override
   protected void buildRows() {
      CommandShortcuts.Config c = CommandShortcuts.c();
      this.rows.add(new Toggle("Enabled", CommandShortcuts.INSTANCE::isEnabled, CommandShortcuts.INSTANCE::setEnabled));
      this.rows.add(new Header("Your shortcuts"));
      for (int i = 0; i < c.custom.size(); i++) {
         CommandShortcuts.Shortcut s = c.custom.get(i);
         int n = i + 1;
         this.rows.add(new Toggle("#" + n + " on", () -> s.enabled, v -> s.enabled = v));
         this.rows.add(new TextInput("  Type", "d", 24, () -> s.alias, v -> s.alias = v.replace("/", "").replace(" ", "")));
         this.rows.add(new TextInput("  Runs", "warp dungeon_hub", 120, () -> s.command, v -> s.command = v));
         this.rows.add(new KeyCapture("  Key (optional)", () -> s.key, v -> s.key = v));
         this.rows.add(new Link("  Remove #" + n, () -> "Delete", () -> {
            c.custom.remove(s);
            this.rebuild();
            return null;
         }));
      }
      this.rows.add(new Link("Add a shortcut", () -> "+", () -> {
         c.custom.add(new CommandShortcuts.Shortcut());
         this.rebuild();
         return null;
      }));
      this.rows.add(new Header("Presets (custom ones override them)"));
      this.rows.add(new Toggle("Show presets", () -> this.showPresets, v -> {
         this.showPresets = v;
         this.rebuild();
      }));
      if (this.showPresets) {
         this.rows.add(new Toggle("All presets on", () -> c.disabledPresets.isEmpty(), v -> {
            c.disabledPresets.clear();
            if (!v) {
               c.disabledPresets.addAll(CommandShortcuts.PRESETS.keySet());
            }
         }));
         for (Map.Entry<String, String> e : CommandShortcuts.PRESETS.entrySet()) {
            String key = e.getKey();
            String shown = "/" + key + " = /" + e.getValue().replace("joininstance ", "").replace("catacombs_floor_", "floor ").replace("master_", "M ");
            if (shown.length() > 30) {
               shown = shown.substring(0, 28) + "..";
            }
            this.rows.add(new Toggle(shown, () -> !c.disabledPresets.contains(key), v -> {
               c.disabledPresets.remove(key);
               if (!v) {
                  c.disabledPresets.add(key);
               }
            }));
         }
      }
   }

   @Override
   protected String headerHint() {
      return "Type the shortcut in chat, e.g. /d";
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      JsonConfig.assign(CommandShortcuts.c(), new CommandShortcuts.Config());
      this.rebuild();
      return true;
   }

   @Override
   protected void save() {
      CommandShortcuts.c().save();
   }
}
