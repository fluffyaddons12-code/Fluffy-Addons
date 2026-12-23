package com.fluffyaddons.features.chatchannels;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.chatsearch.ChatSearch;
import com.fluffyaddons.features.tweaks.NoConfirmScreen;
import java.util.Locale;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;

/**
 * Chat Channels: a row of buttons above the chat line, one per Hypixel chat channel. Which one is lit follows what the
 * server says, so it is also right after typing /chat or being moved out of a channel.
 */
public final class ChatChannels extends Feature {
   public static final ChatChannels INSTANCE = new ChatChannels();
   private static final int LEFT = 4, GAP = 3;

   enum Channel {
      ALL("All", "a", "All chat", 0xFFF2EEF9),
      PARTY("Party", "p", "Party chat", 0xFF8FA8FF),
      GUILD("Guild", "g", "Guild chat", 0xFF6EDB87),
      OFFICER("Officer", "o", "Guild officer chat", 0xFF4FC3D9),
      COOP("Co-op", "coop", "SkyBlock co-op chat", 0xFF7DE8E3);

      final String label, arg, title;
      final int color;

      Channel(String label, String arg, String title, int color) {
         this.label = label;
         this.arg = arg;
         this.title = title;
         this.color = color;
      }

      String key() {
         return this.name().toLowerCase(Locale.ROOT);
      }

      /** The channel for a /chat argument, or null. */
      static Channel byArg(String s) {
         return switch (s.trim().toLowerCase(Locale.ROOT)) {
            case "a", "all" -> ALL;
            case "p", "party" -> PARTY;
            case "g", "guild" -> GUILD;
            case "o", "officer" -> OFFICER;
            case "coop", "co-op", "skyblock-coop" -> COOP;
            default -> null;
         };
      }
   }

   /** Where typed messages go; null while not known yet, or in a private conversation. */
   static Channel current;
   /** The channel last asked for with /chat: "You're already in this channel!" doesn't name it. */
   private static Channel asked;

   private ChatChannels() {
      super("chatchannels", "Chat Channels", "Buttons above the chat line to switch between all, party, guild, officer and co-op chat", Category.CHAT, false);
   }

   @Override
   public String icon() {
      return "💬";
   }

   @Override
   public int iconColor() {
      return 0xFF8FA8FF;
   }

   @Override
   public void init() {
      // Followed while the module is off too, so the right button is lit as soon as it's turned on.
      ChatBus.listen((message, overlay) -> {
         if (!overlay) {
            read(PlainText.trimmed(message));
         }
      });
      ClientSendMessageEvents.COMMAND.register(command -> {
         if (command.regionMatches(true, 0, "chat ", 0, 5)) {
            asked = Channel.byArg(command.substring(5));
         }
      });
      ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> current = asked = null);
      ScreenEvents.AFTER_INIT.register((mc, s, w, h) -> {
         if (!(s instanceof ChatScreen chat) || !this.isEnabled() || !onServer()) {
            return;
         }
         Channel[] all = Channel.values();
         ChannelButton[] row = new ChannelButton[all.length];
         int n = 0;
         for (Channel c : all) {
            if (Opts.b(this.id, c.key(), true)) {
               Screens.getWidgets(s).add(row[n++] = new ChannelButton(mc.font, c, h));
            }
         }
         int shown = n;
         place(chat, row, shown);
         ScreenEvents.afterTick(s).register(x -> place(chat, row, shown));
      });
   }

   private static boolean onServer() {
      return NoConfirmScreen.onHypixel() || Skyblock.inSkyblock();
   }

   /** Puts the row next to Chat Search's button, and hides it where the search box or command suggestions are. */
   private static void place(ChatScreen chat, ChannelButton[] row, int n) {
      boolean show = !ChatSearch.boxOpen(chat) && !chat.input.getValue().startsWith("/");
      int x = LEFT + (ChatSearch.buttonShown(chat) ? 18 + GAP : 0);
      for (int i = 0; i < n; i++) {
         row[i].visible = show;
         row[i].setX(x);
         x += row[i].getWidth() + GAP;
      }
   }

   /** Reads one chat line. */
   static void read(String s) {
      if (s.startsWith("You are now in the ") && s.endsWith(" channel")) {
         String name = s.substring(19, s.length() - 8).trim();
         current = name.toUpperCase(Locale.ROOT).startsWith("SKYBLOCK") ? Channel.COOP : Channel.byArg(name);
      } else if (s.startsWith("You're already in this channel")) {
         if (asked != null) {
            current = asked;
         }
      } else if (s.startsWith("You are not in a party and were moved to the ALL channel")
         || s.startsWith("The conversation you were in expired and you have been moved back to the ALL channel")) {
         current = Channel.ALL;
      } else if (s.startsWith("Opened a chat conversation with ")) {
         current = null;
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         for (Channel c : Channel.values()) {
            s.toggle(c.key(), c.title + " button", true);
         }
      });
   }
}
