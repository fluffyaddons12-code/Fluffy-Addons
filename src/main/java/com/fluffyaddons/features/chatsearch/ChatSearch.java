package com.fluffyaddons.features.chatsearch;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Keys;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.chatcopier.ChatCopier;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

/**
 * Chat Search: with chat open, Ctrl+F shows only the messages that contain the typed text. The chat's own list is never
 * changed; the chat window is only handed a shorter one to draw, so links, hover texts and new messages keep working.
 */
public final class ChatSearch extends Feature {
   public static final ChatSearch INSTANCE = new ChatSearch();
   /** Messages read ahead per frame while the box is still empty, so the first letter doesn't have to read them all. */
   private static final int READ_AHEAD = 250;

   private static ChatScreen screen;
   private static SearchBox box;
   private static SearchButton button;
   private static boolean open;
   /** What is searched for, in lower case; empty while nothing is. */
   private static String query = "";
   private static List<GuiMessage.Line> found = List.of();
   private static int messages;
   /** The game is making its whole list again; it is searched once at the end instead of per message. */
   private static boolean refilling;
   private static int readTo;
   /** Lower case text per message. Compared by identity: a message's own hashCode reads its whole text. */
   private static final Map<GuiMessage, String> TEXT = new IdentityHashMap<>();
   /** The lines on screen with the found text coloured. */
   private static final Map<GuiMessage.Line, GuiMessage.Line> MARKED = new IdentityHashMap<>();
   private static String markQuery = "";
   /** After a jump: the message that was jumped to stays coloured until chat closes. */
   private static GuiMessage target;

   private ChatSearch() {
      super("chatsearch", "Chat Search", "Press Ctrl+F with chat open to search it: only messages with your text are shown", Category.CHAT, false);
   }

   @Override
   public String icon() {
      return "🔍";
   }

   @Override
   public int iconColor() {
      return 0xFFB9A5FF;
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (!enabled) {
         reset();
      }
   }

   @Override
   public void init() {
      ScreenEvents.AFTER_INIT.register((mc, s, w, h) -> {
         if (!(s instanceof ChatScreen chat) || !this.isEnabled()) {
            return;
         }
         // The same screen again means the window was resized: keep the search.
         String was = screen == chat && box != null ? box.getValue() : "";
         boolean reopen = screen == chat && open;
         if (screen != chat) {
            reset();
         }
         screen = chat;
         box = new SearchBox(mc.font, h);
         button = new SearchButton(h);
         Screens.getWidgets(s).add(box);
         Screens.getWidgets(s).add(button);
         box.setValue(was);
         box.setResponder(ChatSearch::search);
         show(reopen);
         ScreenKeyboardEvents.allowKeyPress(s).register((x, e) -> screen != x || !key(e));
         ScreenMouseEvents.allowMouseClick(s).register((x, e) -> screen != x || query.isEmpty() || Keys.button(e) != 1 || !jump(ChatCopier.lineAt(e.x(), e.y())));
         ScreenEvents.remove(s).register(x -> {
            if (screen == x) {
               reset();
            }
         });
      });
   }

   /** Opens or closes the box. */
   static void show(boolean on) {
      open = on;
      box.visible = on;
      button.visible = !on && Opts.b(INSTANCE.id, "button", true);
      // Vanilla's chat line never gives up the keyboard by itself.
      screen.input.setCanLoseFocus(on);
      screen.setFocused(on ? box : screen.input);
      if (on) {
         target = null;
         search(box.getValue());
      } else {
         box.setValue("");
         TEXT.clear();
      }
   }

   private static void reset() {
      if (screen != null) {
         screen.input.setCanLoseFocus(false);
         if (box != null) {
            box.visible = button.visible = false;
         }
         if (screen.getFocused() == box) {
            screen.setFocused(screen.input);
         }
      }
      screen = null;
      box = null;
      button = null;
      open = false;
      query = markQuery = "";
      found = List.of();
      messages = 0;
      target = null;
      TEXT.clear();
      MARKED.clear();
   }

   /** True if the key was used. */
   private static boolean key(KeyEvent e) {
      int k = e.key();
      if (k == GLFW.GLFW_KEY_F && e.hasControlDownWithQuirk()) {
         if (!open) {
            show(true);
         } else {
            screen.setFocused(box);
            box.moveCursorToEnd(false);
            box.setHighlightPos(0);
         }
         return true;
      }
      if (!open) {
         return false;
      }
      if (k == GLFW.GLFW_KEY_ESCAPE) {
         show(false);
         return true;
      }
      if (screen.getFocused() != box || k == InputConstants.KEY_PAGEUP || k == InputConstants.KEY_PAGEDOWN) {
         return false;
      }
      if (k == GLFW.GLFW_KEY_UP || k == GLFW.GLFW_KEY_DOWN) {
         chat().scrollChat(k == GLFW.GLFW_KEY_UP ? 1 : -1);
         return true;
      }
      // Everything else stays in the box: Enter must not send the half-written chat line, Tab must not complete it.
      box.keyPressed(e);
      return true;
   }

   private static ChatComponent chat() {
      return Minecraft.getInstance().gui.hud.getChat();
   }

   private static String text(GuiMessage m) {
      String s = TEXT.get(m);
      if (s == null) {
         TEXT.put(m, s = Skyblock.strip(m.content().getString()).toLowerCase(Locale.ROOT));
      }
      return s;
   }

   private static void search(String typed) {
      String was = query;
      query = typed.isBlank() ? "" : typed.toLowerCase(Locale.ROOT);
      if (query.equals(was)) {
         return;
      }
      ChatComponent chat = chat();
      // A longer version of the same text can only be in what was already found.
      fill(!was.isEmpty() && query.startsWith(was) ? found : chat.trimmedMessages);
      mark(query);
      chat.resetChatScroll();
   }

   private static void fill(List<GuiMessage.Line> from) {
      messages = 0;
      if (query.isEmpty()) {
         found = List.of();
         return;
      }
      List<GuiMessage.Line> out = new ArrayList<>();
      GuiMessage last = null;
      boolean hit = false;
      for (GuiMessage.Line line : from) {
         // A long message has several lines, all in a row.
         if (line.parent() != last) {
            last = line.parent();
            hit = text(last).contains(query);
            if (hit) {
               messages++;
            }
         }
         if (hit) {
            out.add(line);
         }
      }
      found = out;
   }

   private static void mark(String q) {
      markQuery = Opts.b(INSTANCE.id, "highlight", true) ? q : "";
      MARKED.clear();
   }

   /** Closes the search and scrolls the whole chat to the message. */
   private static boolean jump(GuiMessage.Line line) {
      if (line == null) {
         return false;
      }
      String q = query;
      show(false);
      ChatComponent chat = chat();
      int at = 0;
      for (GuiMessage.Line l : chat.trimmedMessages) {
         if (l == line) {
            target = line.parent();
            mark(q);
            chat.scrollChat(at - chat.getLinesPerPage() / 2);
            return true;
         }
         at++;
      }
      return true; // it was pushed out of the chat's history meanwhile
   }

   // ----- called by the box -----

   /** Runs every frame while the box is open. */
   static void frame() {
      if (screen.getFocused() == null) {
         screen.setFocused(box); // a click next to everything
      }
      if (!query.isEmpty()) {
         return;
      }
      List<GuiMessage.Line> all = chat().trimmedMessages;
      if (TEXT.isEmpty()) {
         readTo = 0;
      }
      for (int end = Math.min(all.size(), readTo + READ_AHEAD); readTo < end; readTo++) {
         text(all.get(readTo).parent());
      }
   }

   static String count() {
      return query.isEmpty() ? "" : messages == 0 ? "None" : String.format(Locale.ROOT, "%,d", messages);
   }

   // ----- called by the row of channel buttons, which shares the place above the chat line -----

   public static boolean boxOpen(ChatScreen chat) {
      return screen == chat && open;
   }

   public static boolean buttonShown(ChatScreen chat) {
      return screen == chat && button.visible;
   }

   // ----- called by the chat window -----

   /** The lines the chat window shows. */
   public static List<GuiMessage.Line> lines(List<GuiMessage.Line> all) {
      return query.isEmpty() ? all : found;
   }

   /** A line about to be drawn: the found text gets coloured. */
   public static GuiMessage.Line drawn(GuiMessage.Line line) {
      if (markQuery.isEmpty() || query.isEmpty() && line.parent() != target) {
         return line;
      }
      GuiMessage.Line m = MARKED.get(line);
      if (m == null) {
         if (MARKED.size() > 512) {
            MARKED.clear();
         }
         MARKED.put(line, m = colour(line));
      }
      return m;
   }

   private static GuiMessage.Line colour(GuiMessage.Line line) {
      StringBuilder plain = new StringBuilder();
      line.content().accept((i, style, c) -> {
         // One place per character, so places in the text and in the line stay the same.
         plain.append(Character.isBmpCodePoint(c) ? Character.toLowerCase((char)c) : '\uFFFF');
         return true;
      });
      boolean[] hit = new boolean[plain.length()];
      int at = plain.indexOf(markQuery);
      if (at < 0) {
         return line;
      }
      for (; at >= 0; at = plain.indexOf(markQuery, at + markQuery.length())) {
         java.util.Arrays.fill(hit, at, at + markQuery.length(), true);
      }
      int rgb = Opts.color(INSTANCE.id, "color", 0xFFFFD43B) & 0xFFFFFF;
      FormattedCharSequence was = line.content();
      FormattedCharSequence now = sink -> {
         int[] n = {0};
         return was.accept((i, style, c) -> {
            int k = n[0]++;
            return sink.accept(i, k < hit.length && hit[k] ? style.withColor(rgb).withUnderlined(true) : style, c);
         });
      };
      return new GuiMessage.Line(line.parent(), now, line.endOfEntry());
   }

   /** The game starts making its list again (chat resized, a message removed). */
   public static void refill() {
      refilling = true;
   }

   /** The game's list was replaced or emptied. */
   public static void refilled() {
      refilling = false;
      if (!query.isEmpty()) {
         TEXT.clear();
         MARKED.clear();
         fill(chat().trimmedMessages);
      }
   }

   /** One new message is in the game's list; scroll is where the chat was before. */
   public static void added(ChatComponent chat, GuiMessage m, int scroll) {
      if (query.isEmpty() || refilling) {
         return;
      }
      int n = 0;
      if (text(m).contains(query)) {
         List<GuiMessage.Line> all = chat.trimmedMessages;
         while (n < all.size() && all.get(n).parent() == m) {
            n++;
         }
         found.addAll(0, all.subList(0, n));
         messages++;
      } else {
         TEXT.remove(m);
      }
      // Someone reading further up keeps looking at the same messages.
      chat.chatScrollbarPos = scroll > 0 ? scroll + n : 0;
      chat.scrollChat(0);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("button", "Search button above the chat line", true)
         .toggle("highlight", "Color the found text", true)
         .color("color", "Found text color", 0xFFFFD43B));
   }
}
