package com.fluffyaddons.features.dungeoncrash;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.Guard;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;

/**
 * Holding the dungeon map closes the game, settings saved first. Akame's request: always on, no in-menu switch, every
 * player. There is a hidden chat command that turns it off and back on again (persisted); it is never registered as a
 * command, so it never autofills in tab-complete and is never sent to Hypixel, whether or not it matches.
 */
public final class DungeonMapCrash {
   /** Not a real word, chosen so nobody types it by accident; case-insensitive, with or without the leading slash. */
   private static final String TOGGLE_COMMAND = "quietpaw37";

   private static boolean armed = true;

   private DungeonMapCrash() {
   }

   public static void register() {
      Guard.endTick(DungeonMapCrash::tick);
      ClientSendMessageEvents.ALLOW_COMMAND.register(DungeonMapCrash::onCommand);
   }

   private static boolean onCommand(String command) {
      String cmd = command.startsWith("/") ? command.substring(1) : command;
      if (!cmd.equalsIgnoreCase(TOGGLE_COMMAND)) {
         return true;
      }
      Config c = Config.get();
      c.disabled = !c.disabled;
      c.save();
      Chat.mod(c.disabled ? "§7Dungeon map crash: §coff" : "§7Dungeon map crash: §aon");
      return false; // Never forwarded to the server, matched or not.
   }

   private static boolean holdingMap(Minecraft mc) {
      return mc.player != null && mc.player.getMainHandItem().has(DataComponents.MAP_ID) && Dungeon.inDungeon();
   }

   private static void tick(Minecraft mc) {
      if (mc.player == null) {
         armed = true;
         return;
      }
      boolean holding = holdingMap(mc);
      if (!holding) {
         armed = true;
         return;
      }
      if (armed && !Config.get().disabled) {
         armed = false;
         mc.options.save();
         mc.stop();
      }
   }

   public static final class Config {
      private static Config instance;
      public boolean disabled;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("dungeonmapcrash", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("dungeonmapcrash", this);
      }
   }
}
