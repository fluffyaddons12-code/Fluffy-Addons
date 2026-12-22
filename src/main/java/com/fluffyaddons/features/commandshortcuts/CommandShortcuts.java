package com.fluffyaddons.features.commandshortcuts;

import com.fluffyaddons.core.util.Guard;
import com.mojang.blaze3d.platform.InputConstants;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.PartyTracker;
import com.fluffyaddons.core.util.Ticks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Command Shortcuts: short commands that expand into long ones (/d = /warp dungeon_hub), anything typed after the
 * shortcut is passed along (/pt Steve = /party transfer Steve). Any shortcut can also have a key (G = /storage).
 * Comes with SkyBlock presets you can turn on and off one by one.
 */
public final class CommandShortcuts extends Feature {
   public static final CommandShortcuts INSTANCE = new CommandShortcuts();

   /** Preset shortcut → command. Order is how they're listed. */
   static final Map<String, String> PRESETS = new LinkedHashMap<>();

   static {
      // Warps
      PRESETS.put("d", "warp dungeon_hub");
      PRESETS.put("dm", "warp mines");
      PRESETS.put("dc", "warp deep");
      PRESETS.put("ch", "warp crystals");
      PRESETS.put("gt", "warp basecamp");
      PRESETS.put("ci", "warp crimson");
      PRESETS.put("end", "warp end");
      PRESETS.put("park", "warp park");
      PRESETS.put("barn", "warp barn");
      PRESETS.put("gd", "warp garden");
      PRESETS.put("mu", "warp museum");
      PRESETS.put("jer", "warp jerry");
      // Menus
      PRESETS.put("wd", "wardrobe");
      PRESETS.put("eq", "equipment");
      PRESETS.put("st", "storage");
      PRESETS.put("sbm", "sbmenu");
      PRESETS.put("acc", "accessories");
      PRESETS.put("pb", "potionbag");
      PRESETS.put("trd", "trades");
      // Party
      PRESETS.put("pw", "party warp");
      PRESETS.put("pt", "party transfer");
      PRESETS.put("pk", "party kick");
      PRESETS.put("pl", "party list");
      PRESETS.put("pd", "party disband");
      PRESETS.put("pa", "party accept");
      PRESETS.put("rp", "reparty");
      // Dungeons and Kuudra
      String[] floors = {"one", "two", "three", "four", "five", "six", "seven"};
      for (int i = 0; i < 7; i++) {
         PRESETS.put("f" + (i + 1), "joininstance catacombs_floor_" + floors[i]);
      }
      for (int i = 0; i < 7; i++) {
         PRESETS.put("m" + (i + 1), "joininstance master_catacombs_floor_" + floors[i]);
      }
      String[] tiers = {"normal", "hot", "burning", "fiery", "infernal"};
      for (int i = 0; i < 5; i++) {
         PRESETS.put("t" + (i + 1), "joininstance kuudra_" + tiers[i]);
      }
   }

   private final Map<Integer, Boolean> wasDown = new HashMap<>();

   private CommandShortcuts() {
      super("commandshortcuts", "Command Shortcuts", "Short commands (/d = /warp dungeon_hub) and keys for commands (G = /storage), with SkyBlock presets", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⌘";
   }

   @Override
   public int iconColor() {
      return 0xFF7FD4FF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new CommandShortcutsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      PartyTracker.register();
      ClientSendMessageEvents.ALLOW_COMMAND.register(cmd -> {
         // Hypixel has no /reparty of its own.
         if (!this.isEnabled() || !expand(cmd).equals("reparty")) return true;
         reparty();
         return false;
      });
      ClientSendMessageEvents.MODIFY_COMMAND.register(cmd -> this.isEnabled() ? expand(cmd) : cmd);
      Guard.endTick(this::tickKeys);
   }

   /** Disbands the party and invites everyone again. /party list first, so the member list is right. */
   private static void reparty() {
      Chat.command("party list");
      Ticks.later(20, () -> {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player == null) return;
         String me = mc.player.getName().getString();
         List<String> others = new ArrayList<>(PartyTracker.MEMBERS);
         others.removeIf(n -> n.equalsIgnoreCase(me));
         if (others.isEmpty() || !PartyTracker.isLeader()) {
            Chat.mod(others.isEmpty() ? "§cReparty: there is nobody in your party." : "§cReparty: only the party leader can do this.");
            return;
         }
         Chat.command("party disband");
         Ticks.later(20, () -> Chat.command("party invite " + String.join(" ", others)));
      });
   }

   /** "pt Steve" → "party transfer Steve" when "pt" is a shortcut; otherwise unchanged. */
   static String expand(String cmd) {
      String trimmed = cmd.trim();
      int sp = trimmed.indexOf(' ');
      String head = (sp < 0 ? trimmed : trimmed.substring(0, sp)).toLowerCase(Locale.ROOT);
      String rest = sp < 0 ? "" : trimmed.substring(sp);
      String target = lookup(head);
      if (target == null) {
         return cmd;
      }
      target = strip(target);
      return target + rest;
   }

   private static String strip(String s) {
      s = s.trim();
      return s.startsWith("/") ? s.substring(1) : s;
   }

   /** Custom shortcuts win over presets. */
   private static String lookup(String head) {
      Config c = c();
      for (Shortcut s : c.custom) {
         if (s.enabled && s.alias != null && !s.alias.isBlank() && s.command != null && !s.command.isBlank()
            && strip(s.alias).equalsIgnoreCase(head)) {
            return s.command;
         }
      }
      if (PRESETS.containsKey(head) && !c.disabledPresets.contains(head)) {
         return PRESETS.get(head);
      }
      return null;
   }

   private void tickKeys(Minecraft mc) {
      if (!this.isEnabled() || mc.player == null) {
         this.wasDown.clear();
         return;
      }
      boolean free = mc.gui.screen() == null;
      for (Shortcut s : c().custom) {
         if (!s.enabled || s.key < 0 || s.command == null || s.command.isBlank()) {
            continue;
         }
         //#if MC >= 26.3
         //$$ boolean down = free && InputConstants.isKeyDown(s.key);
         //#else
         boolean down = free && InputConstants.isKeyDown(mc.getWindow(), s.key);
         //#endif
         boolean before = this.wasDown.getOrDefault(s.key, false);
         if (down && !before) {
            Chat.command(expand(strip(s.command)));
         }
         this.wasDown.put(s.key, down);
      }
   }

   public static final class Shortcut {
      /** Name shown in the menu; blank = shown as its /shortcut. */
      public String name = "";
      /** Id of the {@link Folder} it sits in, 0 = no folder. */
      public int folder = 0;
      public String alias = "";
      public String command = "";
      /** GLFW key code, -1 = no key. */
      public int key = -1;
      public boolean enabled = true;
   }

   /** A folder for grouping your own shortcuts in the menu. Shortcuts point at it by id, so renaming keeps them in. */
   public static final class Folder {
      public int id;
      public String name = "";
      public boolean open = true;
   }

   public static final class Config {
      private static Config instance;
      public List<Shortcut> custom = new ArrayList<>();
      public List<Folder> folders = new ArrayList<>();
      public int nextFolderId = 1;
      public List<String> disabledPresets = new ArrayList<>();

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("commandshortcuts", Config.class, Config::new);
            if (instance.custom == null) instance.custom = new ArrayList<>();
            if (instance.disabledPresets == null) instance.disabledPresets = new ArrayList<>();
            if (instance.folders == null) instance.folders = new ArrayList<>();
            for (Folder f : instance.folders) {
               instance.nextFolderId = Math.max(instance.nextFolderId, f.id + 1);
            }
            for (Shortcut s : instance.custom) {
               if (s.name == null) s.name = "";
               if (s.folder != 0 && instance.folder(s.folder) == null) s.folder = 0;
            }
         }
         return instance;
      }

      public Folder folder(int id) {
         for (Folder f : this.folders) {
            if (f.id == id) {
               return f;
            }
         }
         return null;
      }

      public void save() {
         JsonConfig.save("commandshortcuts", this);
      }
   }
}
