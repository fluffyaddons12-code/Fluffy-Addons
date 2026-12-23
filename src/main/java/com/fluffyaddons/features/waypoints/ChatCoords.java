package com.fluffyaddons.features.waypoints;

import com.fluffyaddons.core.util.ItemData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/** Makes coordinates and shared routes in chat clickable. */
final class ChatCoords {
   private static final Pattern PLAIN = Pattern.compile("(?<![\\w.\\-])(-?\\d{1,5})([\\s,;/]+)(-?\\d{1,4})([\\s,;/]+)(-?\\d{1,5})(?![\\w.\\-])");
   private static final Pattern NAMED = Pattern.compile("(?i)(?<![\\w.\\-])x\\s*:\\s*(-?\\d{1,5})\\s*,\\s*y\\s*:\\s*(-?\\d{1,4})\\s*,\\s*z\\s*:\\s*(-?\\d{1,5})(?![\\w.\\-])");
   private static final Pattern PLAYER = Pattern.compile("\\b[A-Za-z0-9_]{3,16}\\b");
   private static final int MOST = 5;
   private static final long SAME_MS = 15_000L;
   private static final long BURST_MS = 30_000L;

   record Place(int start, int end, int x, int y, int z) {
   }

   /** A part of a line that is replaced by something clickable. */
   private record Swap(int start, int end, Function<Style, Component> with) {
   }

   private final Waypoints feature;
   /** What was added by itself lately, so a repeated message doesn't add it twice and a spammer can't fill the world. */
   private final Map<String, Long> added = new HashMap<>();
   private final List<String> codes = new ArrayList<>();

   ChatCoords(Waypoints feature) {
      this.feature = feature;
   }

   /** All coordinates in a text, in order. */
   static List<Place> find(String text) {
      List<Place> out = new ArrayList<>();
      Matcher m = NAMED.matcher(text);
      while (m.find()) {
         put(out, m, 1, 2, 3);
      }
      m = PLAIN.matcher(text);
      while (m.find()) {
         if (!number(m.group(1), m.group(2), m.group(3), m.group(4), m.group(5))) {
            put(out, m, 1, 3, 5);
         }
      }
      out.sort(java.util.Comparator.comparingInt(Place::start));
      return out.size() > MOST ? out.subList(0, MOST) : out;
   }

   private static void put(List<Place> out, Matcher m, int gx, int gy, int gz) {
      int x = Integer.parseInt(m.group(gx));
      int y = Integer.parseInt(m.group(gy));
      int z = Integer.parseInt(m.group(gz));
      if (y >= -64 && y <= 320 && Math.abs(x) <= 30000 && Math.abs(z) <= 30000
         && out.stream().noneMatch(p -> m.start() < p.end && p.start < m.end())) {
         out.add(new Place(m.start(), m.end(), x, y, z));
      }
   }

   /** "1,234,567", "3/5 20" and "12/24/2026" are no places. */
   private static boolean number(String a, String gap1, String b, String gap2, String c) {
      if (gap1.equals(",") && gap2.equals(",") && b.matches("\\d{3}")) {
         return true;
      }
      if (!gap1.contains("/") && !gap2.contains("/")) {
         return false;
      }
      if (!gap1.equals("/") || !gap2.equals("/")) {
         return true;
      }
      return b.matches("0?[1-9]|[12]\\d|3[01]") && (year(c) && a.matches("0?[1-9]|[12]\\d|3[01]") || year(a) && c.matches("0?[1-9]|[12]\\d|3[01]"));
   }

   private static boolean year(String s) {
      return s.matches("19\\d\\d|2[01]\\d\\d");
   }

   /** Where the name of who wrote a line ends (the colon after it), or -1. */
   private static int colon(String text, int before) {
      int depth = 0;
      for (int i = 0; i < before; i++) {
         char c = text.charAt(i);
         if (c == '[') {
            depth++;
         } else if (c == ']') {
            depth = Math.max(0, depth - 1);
         } else if (c == ':' && depth == 0 && !text.substring(0, i).stripTrailing().matches("(?is)(.*[^a-z0-9])?[xyz]")) {
            return i;
         }
      }
      return -1;
   }

   static String sender(String text, int before) {
      int colon = colon(text, before);
      String name = "";
      if (colon >= 0) {
         Matcher m = PLAYER.matcher(text.substring(0, colon).replaceAll("\\[[^\\]]*\\]", " "));
         while (m.find()) {
            name = m.group();
         }
      }
      return name;
   }

   /** The sender with rank and colours, as the name of a waypoint. */
   private static String label(Component line, String text, int before) {
      int colon = colon(text, before);
      if (colon < 0) {
         return "";
      }
      int start = -1;
      Matcher m = PLAYER.matcher(text.substring(0, colon));
      while (m.find()) {
         start = m.start();
      }
      if (start < 0) {
         return "";
      }
      Matcher rank = Pattern.compile("\\[([^\\[\\]]*[A-Za-z][^\\[\\]]*)\\]\\s*$").matcher(text.substring(0, start));
      if (rank.find() && !rank.group(1).strip().equalsIgnoreCase("chat")) {
         start = rank.start();
      }
      return ItemData.formatted(cut(line, start, colon)).strip();
   }

   private static MutableComponent cut(Component line, int from, int to) {
      MutableComponent out = Component.empty();
      int at = 0;
      for (Component part : line.toFlatList()) {
         String s = part.getString();
         int a = Math.max(from - at, 0);
         int b = Math.min(to - at, s.length());
         if (a < b) {
            out.append(Component.literal(s.substring(a, b)).setStyle(part.getStyle()));
         }
         at += s.length();
      }
      return out;
   }

   Component change(Component line, boolean overlay) {
      Look look = this.feature.prefs.all;
      if (overlay || !look.chatCoordDetection && !look.chatCodecDetection) {
         return line;
      }
      String text = line.getString();
      List<Swap> swaps = new ArrayList<>();
      if (look.chatCodecDetection) {
         this.shares(text, swaps);
      }
      if (look.chatCoordDetection) {
         this.places(line, text, swaps);
      }
      if (swaps.isEmpty()) {
         return line;
      }
      swaps.sort(java.util.Comparator.comparingInt(Swap::start));
      MutableComponent out = Component.empty();
      int at = 0;
      for (Swap s : swaps) {
         if (s.start < at) {
            continue;
         }
         out.append(cut(line, at, s.start));
         List<Component> under = cut(line, s.start, s.end).getSiblings();
         out.append(s.with.apply(under.isEmpty() ? Style.EMPTY : under.getFirst().getStyle()));
         at = s.end;
      }
      return out.append(cut(line, at, text.length()));
   }

   private void places(Component line, String text, List<Swap> swaps) {
      Look look = this.feature.prefs.all;
      for (Place p : find(text)) {
         String sender = sender(text, p.start);
         if (!sender.isEmpty() && look.chatCoordSenderBlacklist.stream().anyMatch(sender::equalsIgnoreCase)) {
            continue;
         }
         String label = label(line, text, p.start);
         if (look.autoAddChatTempWaypoints) {
            this.addOnce(p, label, sender);
         }
         MutableComponent hover = Component.literal("Temporary waypoint at ").withStyle(ChatFormatting.GRAY)
            .append(Component.literal("(" + p.x + " " + p.y + " " + p.z + ")").withStyle(ChatFormatting.YELLOW))
            .append(Component.literal("\nClick to " + (look.autoAddChatTempWaypoints ? "use this" : "add a") + " temporary waypoint.").withStyle(ChatFormatting.AQUA));
         String command = "/wp chattemp " + p.x + " " + p.y + " " + p.z + " " + (sender.isEmpty() ? "-" : sender) + " "
            + java.util.HexFormat.of().formatHex(label.getBytes(java.nio.charset.StandardCharsets.UTF_8));
         swaps.add(new Swap(p.start, p.end, style -> {
            MutableComponent c = Component.empty().append(Component.literal(text.substring(p.start, p.end)).setStyle(style.withColor(ChatFormatting.AQUA)
               .withUnderlined(true).withClickEvent(new ClickEvent.RunCommand(command.strip())).withHoverEvent(new HoverEvent.ShowText(hover))));
            if (look.showChatCoordBlockButton && !sender.isEmpty()) {
               c.append(Component.literal(" [Block]").withStyle(s -> s.withColor(ChatFormatting.RED)
                  .withClickEvent(new ClickEvent.RunCommand("/wp blacklist add " + sender))
                  .withHoverEvent(new HoverEvent.ShowText(Component.literal("Ignore chat coordinates from " + sender).withStyle(ChatFormatting.RED)))));
            }
            return c;
         }));
      }
   }

   private void addOnce(Place p, String label, String sender) {
      long now = System.currentTimeMillis();
      this.added.values().removeIf(t -> now - t >= BURST_MS);
      String key = sender.toLowerCase(Locale.ROOT) + "@" + p.x + "," + p.y + "," + p.z;
      Long before = this.added.get(key);
      if (before != null && now - before <= SAME_MS || this.added.size() >= MOST && before == null) {
         return;
      }
      this.added.put(key, now);
      this.feature.addTemporary(p.x, p.y, p.z, label, sender);
   }

   // ----- shared routes -----

   private void shares(String text, List<Swap> swaps) {
      int found = 0;
      for (Share.Found f : Share.inChat(text)) {
         if (++found > 3) {
            return;
         }
         int id = this.codes.size();
         this.codes.add(f.code());
         swaps.add(new Swap(f.start(), f.end(), style -> f.ok() ? button(f, id) : broken(f)));
      }
   }

   String code(int id) {
      return id >= 0 && id < this.codes.size() ? this.codes.get(id) : null;
   }

   private static MutableComponent bracket(String inside, ChatFormatting bracket, ChatFormatting color, boolean line) {
      MutableComponent c = Component.empty().append(Component.literal("[").withStyle(bracket));
      if (line) {
         c.append(Component.literal("◆ ").withStyle(ChatFormatting.LIGHT_PURPLE));
      }
      return c.append(Component.literal(inside).withStyle(s -> s.withColor(color).withUnderlined(line))).append(Component.literal("]").withStyle(bracket));
   }

   private static Component button(Share.Found f, int id) {
      MutableComponent hover = Component.literal("Waypoint route").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
      MutableComponent all = Component.empty().append(hover);
      if (!f.name().isEmpty()) {
         all.append(Component.literal("\n“").withStyle(ChatFormatting.GRAY)).append(Component.literal(f.name()).withStyle(ChatFormatting.WHITE))
            .append(Component.literal("”").withStyle(ChatFormatting.GRAY));
      }
      all.append(Component.literal("\nSize: " + f.code().length() + " chars").withStyle(ChatFormatting.GRAY))
         .append(Component.literal("\n\nClick to import these waypoints.").withStyle(ChatFormatting.YELLOW));
      return bracket("Click to import Waypoints", ChatFormatting.DARK_AQUA, ChatFormatting.AQUA, true)
         .withStyle(s -> s.withClickEvent(new ClickEvent.RunCommand("/wp importchat " + id)).withHoverEvent(new HoverEvent.ShowText(all)));
   }

   private static Component broken(Share.Found f) {
      MutableComponent hover = Component.empty().append(Component.literal("Invalid waypoint share").withStyle(ChatFormatting.RED, ChatFormatting.BOLD))
         .append(Component.literal("\nThe code is incomplete, damaged, or unsupported.\nSize: " + f.code().length() + " chars").withStyle(ChatFormatting.GRAY));
      return bracket("Invalid waypoint share", ChatFormatting.DARK_RED, ChatFormatting.RED, false).withStyle(s -> s.withHoverEvent(new HoverEvent.ShowText(hover)));
   }
}
