package com.fluffyaddons.features.commandkeybinds;

import com.mojang.blaze3d.platform.InputConstants;
import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;

/**
 * Command Keybinds: keys for common SkyBlock menus and warps. Unbound by default.
 * Ported from Odin 0.4.2 by odtheking (https://github.com/odtheking/Odin), BSD-3-Clause; see LICENSE-BSD-3-Clause.txt.
 */
public final class CommandKeybinds extends Feature {
   public static final CommandKeybinds INSTANCE = new CommandKeybinds();

   public record Bind(String name, String command, KeyMapping key) {
   }

   static final List<Bind> BINDS = new ArrayList<>();

   private CommandKeybinds() {
      super("commandkeybinds", "Command Keybinds", "Keys for pets, storage, wardrobe, loadouts, stats, dungeon hub and potion bag", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⌨";
   }

   @Override
   public int iconColor() {
      return 0xFFFFC46B;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new CommandKeybindsScreen(parent);
   }

   private static void add(String id, String name, String command) {
      KeyMapping key = KeyMappingHelper.registerKeyMapping(
         new KeyMapping("key.fluffyaddons.cmd." + id, InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), FluffyAddons.KEY_CATEGORY)
      );
      BINDS.add(new Bind(name, command, key));
   }

   @Override
   public void init() {
      add("pets", "Pets", "pets");
      add("storage", "Storage", "storage");
      add("armor", "Armor Wardrobe", "armor");
      add("equipment", "Equip Wardrobe", "equipment");
      add("loadout", "Loadouts", "loadout");
      add("stats", "Stats", "stats");
      add("dhub", "Dungeon Hub", "warp dungeon_hub");
      add("potionbag", "Potion Bag", "potionbag");
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         for (Bind b : BINDS) {
            while (b.key().consumeClick()) {
               if (this.isEnabled() && mc.player != null && Skyblock.inSkyblock()) {
                  Chat.command(b.command());
               }
            }
         }
      });
   }
}
