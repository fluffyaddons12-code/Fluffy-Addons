package com.fluffyaddons.features.partyblacklist;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.Ticks;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.gui.screens.Screen;

/** Party Blacklist: kicks blacklisted players as soon as they join your party. */
public final class PartyBlacklist extends Feature {
   public static final PartyBlacklist INSTANCE = new PartyBlacklist();
   private static final String ID = "partyblacklist";
   private static final Pattern JOIN = Pattern.compile("^(?:\\[[^]]+] )?(\\w{1,16}) joined the party\\.$");

   public static final class Cfg {
      public List<String> names = new ArrayList<>();
      private static Cfg inst;

      static Cfg get() {
         if (inst == null) {
            inst = JsonConfig.load("partyblacklist", Cfg.class, Cfg::new);
            if (inst.names == null) inst.names = new ArrayList<>();
         }
         return inst;
      }

      void save() {
         JsonConfig.save("partyblacklist", this);
      }
   }

   private PartyBlacklist() {
      super(ID, "Party Blacklist", "Auto-kicks blacklisted players who join your party. /pblacklist add <name>, /pblacklist remove <name>, /pblacklist list", Category.CHAT, false);
   }

   @Override
   public String icon() {
      return "⛔";
   }

   private static boolean listed(String name) {
      for (String n : Cfg.get().names) if (n.equalsIgnoreCase(name)) return true;
      return false;
   }

   @Override
   public void init() {
      ChatBus.listen((message, overlay) -> {
         if (overlay || !this.isEnabled()) return;
         Matcher m = JOIN.matcher(PlainText.trimmed(message));
         if (!m.matches()) return;
         String name = m.group(1);
         if (!listed(name)) return;
         Ticks.later(10, () -> {
            Chat.command("party kick " + name);
            if (Opts.b(ID, "feedback", true)) Chat.mod("§cParty Blacklist §7» §fKicked §e" + name);
         });
      });
      ClientCommandRegistrationCallback.EVENT.register((d, c) -> d.register(ClientCommands.literal("pblacklist")
         .then(ClientCommands.literal("add").then(ClientCommands.argument("name", StringArgumentType.word()).executes(ctx -> {
            String n = StringArgumentType.getString(ctx, "name");
            if (listed(n)) {
               Chat.mod("§e" + n + " §7is already blacklisted.");
               return 0;
            }
            Cfg.get().names.add(n);
            Cfg.get().save();
            Chat.mod("§aBlacklisted §f" + n);
            return 1;
         })))
         .then(ClientCommands.literal("remove").then(ClientCommands.argument("name", StringArgumentType.word()).executes(ctx -> {
            String n = StringArgumentType.getString(ctx, "name").toLowerCase(Locale.ROOT);
            boolean removed = Cfg.get().names.removeIf(x -> x.toLowerCase(Locale.ROOT).equals(n));
            if (removed) Cfg.get().save();
            Chat.mod(removed ? "§aRemoved §f" + n : "§c" + n + " is not on the blacklist.");
            return 1;
         })))
         .then(ClientCommands.literal("list").executes(ctx -> {
            List<String> l = Cfg.get().names;
            Chat.mod(l.isEmpty() ? "§7Blacklist is empty." : "§cBlacklist §7(" + l.size() + "): §f" + String.join(", ", l));
            return 1;
         }))
         .then(ClientCommands.literal("clear").executes(ctx -> {
            Cfg.get().names.clear();
            Cfg.get().save();
            Chat.mod("§aBlacklist cleared.");
            return 1;
         }))));
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("feedback", "Chat message when kicking", true));
   }
}
