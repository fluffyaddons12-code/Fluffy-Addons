package com.fluffyaddons.features.waypoints;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/** Names: what may be in them, and how colour codes in them look. */
final class Texts {
   private Texts() {
   }

   /** One line without control, invisible or direction characters and without a lone half of an emoji. */
   static String clean(String s) {
      if (s == null) {
         return "";
      }
      StringBuilder out = new StringBuilder(s.length());
      s.codePoints().filter(c -> c != 0xA7 && !Character.isISOControl(c) && !hidden(c) && !(c >= 0xD800 && c <= 0xDFFF))
         .forEach(out::appendCodePoint);
      return out.toString().strip();
   }

   private static boolean hidden(int c) {
      return c == 0x61C || c == 0x200B || c == 0x200E || c == 0x200F || c == 0xFEFF
         || c >= 0x202A && c <= 0x202E || c >= 0x2060 && c <= 0x2069;
   }

   /** The colour of "&#RRGGBB" or "<#RRGGBB>" at this place, or -1. */
   private static int hex(String s, int at) {
      boolean tag = s.startsWith("<#", at);
      if (!tag && !s.startsWith("&#", at) || s.length() < at + (tag ? 9 : 8) || tag && s.charAt(at + 8) != '>') {
         return -1;
      }
      int rgb = 0;
      for (int i = at + 2; i < at + 8; i++) {
         int digit = Character.digit(s.charAt(i), 16);
         if (digit < 0) {
            return -1;
         }
         rgb = rgb * 16 + digit;
      }
      return rgb;
   }

   /** The § or & code at this place, or null. */
   private static ChatFormatting code(String s, int at) {
      char c = s.charAt(at);
      return (c == '&' || c == '§') && at + 1 < s.length() ? ChatFormatting.getByCode(Character.toLowerCase(s.charAt(at + 1))) : null;
   }

   static MutableComponent styled(String s) {
      MutableComponent out = Component.empty();
      Style style = Style.EMPTY;
      int from = 0;
      int at = 0;
      while (at <= s.length()) {
         int rgb = at < s.length() ? hex(s, at) : -1;
         ChatFormatting code = at < s.length() && rgb < 0 ? code(s, at) : null;
         if (at < s.length() && rgb < 0 && code == null) {
            at++;
            continue;
         }
         if (at > from) {
            out.append(Component.literal(s.substring(from, at)).withStyle(style));
         }
         if (at == s.length()) {
            break;
         }
         if (rgb >= 0) {
            style = Style.EMPTY.withColor(rgb);
            at += s.charAt(at) == '<' ? 9 : 8;
         } else {
            style = code == ChatFormatting.RESET ? Style.EMPTY : style.applyLegacyFormat(code);
            at += 2;
         }
         from = at;
      }
      return out;
   }

   static String count(int n, String one) {
      return n + " " + (n == 1 ? one : one + "s");
   }

   static String number(double v) {
      return v == Math.rint(v) ? String.valueOf((long)v) : String.valueOf(Math.round(v * 100) / 100.0);
   }

   /** A color as "#4FE05A". */
   static String code(int rgb) {
      return String.format("#%06X", rgb & 0xFFFFFF);
   }

   /** The color of "#4FE05A" or "4fe05a", or -1. */
   static int read(String s) {
      String t = s.strip().replaceFirst("^#", "");
      return t.matches("[0-9a-fA-F]{6}") ? Integer.parseInt(t, 16) : -1;
   }
}
