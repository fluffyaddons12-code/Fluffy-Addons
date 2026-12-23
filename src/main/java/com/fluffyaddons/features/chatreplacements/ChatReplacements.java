package com.fluffyaddons.features.chatreplacements;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.PlainText;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import org.slf4j.LoggerFactory;

/**
 * Chat Replacements: hides or shortens what Hypixel writes in dungeons, in the Party Finder and as plain spam.
 * The lines themselves are in assets/fluffyaddons/chatreplacements.txt.
 */
public final class ChatReplacements extends Feature {
   public static final ChatReplacements INSTANCE = new ChatReplacements();
   private static final String LIST = "/assets/fluffyaddons/chatreplacements.txt";
   private static final String MICROSOFT_WARNING = "You should NEVER enter your Microsoft account details anywhere but on official Microsoft services!";
   private static final String DISCORD_WARNING = "Please be mindful of Discord links in chat as they may pose a security risk";

   private record Swap(LinePattern line, String with) {
   }

   /** What the list file says. Read when the first message comes in. */
   private static final class Lists {
      static final Lists ALL = read();
      final List<Swap> shorten = new ArrayList<>();
      final List<Swap> partyFinder = new ArrayList<>();
      final List<LinePattern> dungeon = new ArrayList<>();
      final List<LinePattern> spam = new ArrayList<>();
      final List<LinePattern> colouredSpam = new ArrayList<>();

      private static Lists read() {
         Lists lists = new Lists();
         try (InputStream file = ChatReplacements.class.getResourceAsStream(LIST)) {
            String section = "";
            for (String row : new String(file.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
               if (row.startsWith("== ")) section = row.substring(3);
               else if (!row.isEmpty() && !row.startsWith("#")) lists.add(section, row);
            }
         } catch (Exception e) {
            LoggerFactory.getLogger("fluffyaddons").warn("[Fluffy-Addons] Chat Replacements could not read its list", e);
         }
         return lists;
      }

      private void add(String section, String row) {
         switch (section) {
            case "shorten" -> swaps(row, "", this.shorten);
            case "party finder" -> swaps(row, "^", this.partyFinder);
            case "dungeon" -> this.dungeon.addAll(LinePattern.of(row));
            case "spam" -> this.spam.addAll(LinePattern.of(row));
            case "coloured spam" -> this.colouredSpam.addAll(LinePattern.of(row));
            default -> throw new IllegalArgumentException(section);
         }
      }

      private static void swaps(String row, String before, List<Swap> to) {
         int arrow = row.indexOf(" => ");
         String line = before + row.substring(0, arrow) + (before.isEmpty() ? "" : "$");
         for (LinePattern p : LinePattern.of(line)) to.add(new Swap(p, row.substring(arrow + 4)));
      }
   }

   private ChatReplacements() {
      super("chatreplacements", "Chat Replacements", "Hides dungeon spam, shortens Party Finder messages and hides chat spam", Category.CHAT, false);
   }

   @Override
   public String icon() {
      return "✎";
   }

   @Override
   public int iconColor() {
      return 0xFFFF77FF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      Config.get();
      ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
         try {
            return overlay || !this.isEnabled() || !swallow(message);
         } catch (Throwable t) {
            return true;
         }
      });
   }

   /** True when the message shouldn't be shown. Its short version, if there is one, has been written by then. */
   private static boolean swallow(Component message) {
      Config c = Config.get();
      String text = PlainText.of(message);
      String[] lines = LinePattern.lines(text);
      if (c.hideNonRankInvites && isInviteWithoutRank(text)) return true;
      if (c.dungeonMode != 2) {
         String brief = brief(Lists.ALL.shorten, lines);
         if (brief != null) {
            if (c.dungeonMode == 1) say("§dDungeon §8» " + brief);
            return true;
         }
         if (LinePattern.any(Lists.ALL.dungeon, lines)) return true;
      }
      if (c.partyFinder) {
         String brief = lines.length > 1 ? null : text.startsWith("Party Finder > ") ? partyFinder(text, lines) : brief(Lists.ALL.partyFinder, lines);
         if (brief != null) {
            say(brief);
            return true;
         }
      }
      return c.hideUseless && isSpam(message, text, lines);
   }

   private static void say(String text) {
      Chat.local(Component.literal(text));
   }

   private static String brief(List<Swap> swaps, String[] lines) {
      for (Swap s : swaps) {
         String[] stars = s.line.match(lines);
         if (stars != null) return s.line.fill(s.with, stars);
      }
      return null;
   }

   private static String partyFinder(String text, String[] lines) {
      String brief = brief(Lists.ALL.partyFinder, lines);
      if (brief != null) return brief;
      String rest = text.substring("Party Finder > ".length());
      Matcher m = SET_CLASS.matcher(rest);
      if (m.matches()) return "§dPF > §b" + m.group(1) + " §echanged to §b" + m.group(2) + " " + m.group(3) + "§e!";
      m = JOINED.matcher(rest);
      return m.matches() ? "§dPF > §b" + m.group(1) + " §ejoined the group! (§b" + m.group(2) + " " + m.group(3) + "§e)" : null;
   }

   private static final Pattern SET_CLASS = Pattern.compile("(.+?) set their class to (\\w+) Level (\\d+)!");
   private static final Pattern JOINED = Pattern.compile("(.+?) joined the dungeon group! \\((\\w+) Level (\\d+)\\)");

   /** A name with a rank has the rank in brackets before it. */
   private static boolean isInviteWithoutRank(String text) {
      int at = text.indexOf(" has invited you to join their party!\nYou have 60 seconds to accept. Click here to join!");
      return at > 0 && text.lastIndexOf('[', at) < 0;
   }

   private static boolean isSpam(Component message, String text, String[] lines) {
      if (text.isBlank() || text.contains(MICROSOFT_WARNING) || LinePattern.any(Lists.ALL.spam, lines)) return true;
      String coloured = coloured(message);
      if (LinePattern.any(Lists.ALL.colouredSpam, LinePattern.lines(coloured))) return true;
      if (!text.contains(DISCORD_WARNING)) return false;
      // Someone's message with the warning glued on: keep the message.
      say(coloured.replace(DISCORD_WARNING, "").trim());
      return true;
   }

   /** The message written with § codes, the way Hypixel does: "§r" between two parts, then the part's colour and looks. */
   private static String coloured(Component message) {
      StringBuilder out = new StringBuilder();
      message.visit((style, part) -> {
         if (!part.isEmpty()) {
            if (!out.isEmpty()) out.append("§r");
            if (style.getColor() != null) out.append(COLOURS.getOrDefault(style.getColor().getValue(), ""));
            out.append(style.isBold() ? "§l" : "").append(style.isItalic() ? "§o" : "").append(style.isUnderlined() ? "§n" : "");
            out.append(style.isStrikethrough() ? "§m" : "").append(style.isObfuscated() ? "§k" : "").append(part);
         }
         return Optional.empty();
      }, Style.EMPTY);
      return out.toString();
   }

   /** RGB to "§6". */
   private static final Map<Integer, String> COLOURS = new HashMap<>();

   static {
      for (ChatFormatting f : ChatFormatting.values()) {
         TextColor colour = TextColor.fromLegacyFormat(f);
         if (colour != null) COLOURS.put(colour.getValue(), f.toString());
      }
   }

   public static final class Config {
      private static Config instance;
      /** Shortened dungeon messages (blessings, essence, keys...): 0 hide, 1 show short version, 2 leave alone. */
      public int dungeonMode = 0;
      public boolean partyFinder = true;
      public boolean hideUseless = false;
      public boolean hideNonRankInvites = false;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("chatreplacements", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("chatreplacements", this);
      }
   }

   static final String[] DUNGEON_MODES = {"Hide", "Shorten", "Show normally"};

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Chat Replacements", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Dropdown("Dungeon spam (blessings, essence, keys)", DUNGEON_MODES, () -> c.dungeonMode, v -> c.dungeonMode = v));
         this.rows.add(new Toggle("Cleaner Party Finder messages", () -> c.partyFinder, v -> c.partyFinder = v));
         this.rows.add(new Toggle("Hide useless messages", () -> c.hideUseless, v -> c.hideUseless = v));
         this.rows.add(new Toggle("Hide invites from players without a rank", () -> c.hideNonRankInvites, v -> c.hideNonRankInvites = v));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
