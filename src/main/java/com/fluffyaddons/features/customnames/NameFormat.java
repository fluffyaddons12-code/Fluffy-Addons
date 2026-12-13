package com.fluffyaddons.features.customnames;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/**
 * Parses dashboard names into styled code points.
 * Codes: &0-&f colours, &#RRGGBB hex, &[#RRGGBB:#RRGGBB(:#RRGGBB)] gradient (until the next colour or &r),
 * &l bold, &o italic, &n underline, &m strike, &k obfuscated, &r reset. § works like &.
 */
public final class NameFormat {
   /** One character of a parsed name. color is null when it keeps the colour of the text it replaces. */
   public record Glyph(int codePoint, TextColor color, boolean bold, boolean italic, boolean underlined, boolean strike, boolean obfuscated) {
      public Style apply(Style base) {
         Style s = base;
         if (this.color != null) {
            s = s.withColor(this.color).withBold(this.bold).withItalic(this.italic).withUnderlined(this.underlined).withStrikethrough(this.strike).withObfuscated(this.obfuscated);
         } else {
            if (this.bold) s = s.withBold(true);
            if (this.italic) s = s.withItalic(true);
            if (this.underlined) s = s.withUnderlined(true);
            if (this.strike) s = s.withStrikethrough(true);
            if (this.obfuscated) s = s.withObfuscated(true);
         }
         return s;
      }
   }

   private NameFormat() {
   }

   public static List<Glyph> parse(String in) {
      List<Glyph> out = new ArrayList<>();
      TextColor color = null;
      int[] grad = null;
      int gradStart = 0;
      boolean b = false, i = false, u = false, st = false, ob = false;
      int n = in.length();
      int p = 0;
      while (p < n) {
         char c = in.charAt(p);
         if ((c == '&' || c == '§') && p + 1 < n) {
            char k = Character.toLowerCase(in.charAt(p + 1));
            if (k == '#' && p + 8 <= n && isHex(in, p + 2, 6)) {
               finishGradient(out, grad, gradStart);
               grad = null;
               color = TextColor.fromRgb(Integer.parseInt(in.substring(p + 2, p + 8), 16));
               b = i = u = st = ob = false;
               p += 8;
               continue;
            }
            if (k == '[') {
               int end = in.indexOf(']', p);
               int[] stops = end < 0 ? null : parseStops(in.substring(p + 2, end));
               if (stops != null) {
                  finishGradient(out, grad, gradStart);
                  grad = stops;
                  gradStart = out.size();
                  color = TextColor.fromRgb(stops[0]);
                  b = i = u = st = ob = false;
                  p = end + 1;
                  continue;
               }
            }
            ChatFormatting f = ChatFormatting.getByCode(k);
            if (f != null) {
               TextColor legacy = TextColor.fromLegacyFormat(f);
               if (legacy != null) {
                  finishGradient(out, grad, gradStart);
                  grad = null;
                  color = legacy;
                  b = i = u = st = ob = false;
               } else if (f == ChatFormatting.RESET) {
                  finishGradient(out, grad, gradStart);
                  grad = null;
                  color = null;
                  b = i = u = st = ob = false;
               } else if (f == ChatFormatting.BOLD) {
                  b = true;
               } else if (f == ChatFormatting.ITALIC) {
                  i = true;
               } else if (f == ChatFormatting.UNDERLINE) {
                  u = true;
               } else if (f == ChatFormatting.STRIKETHROUGH) {
                  st = true;
               } else if (f == ChatFormatting.OBFUSCATED) {
                  ob = true;
               }
               p += 2;
               continue;
            }
         }
         int cp = in.codePointAt(p);
         out.add(new Glyph(cp, color, b, i, u, st, ob));
         p += Character.charCount(cp);
      }
      finishGradient(out, grad, gradStart);
      return out;
   }

   private static void finishGradient(List<Glyph> out, int[] stops, int from) {
      if (stops == null) {
         return;
      }
      int count = out.size() - from;
      for (int k = 0; k < count; k++) {
         float t = count <= 1 ? 0.0F : (float)k / (float)(count - 1);
         Glyph g = out.get(from + k);
         out.set(from + k, new Glyph(g.codePoint(), TextColor.fromRgb(lerp(stops, t)), g.bold(), g.italic(), g.underlined(), g.strike(), g.obfuscated()));
      }
   }

   private static int lerp(int[] stops, float t) {
      float pos = t * (stops.length - 1);
      int a = Math.min((int)pos, stops.length - 2);
      float f = pos - a;
      int c1 = stops[a], c2 = stops[a + 1];
      int r = Math.round(((c1 >> 16) & 255) + (((c2 >> 16) & 255) - ((c1 >> 16) & 255)) * f);
      int g = Math.round(((c1 >> 8) & 255) + (((c2 >> 8) & 255) - ((c1 >> 8) & 255)) * f);
      int bl = Math.round((c1 & 255) + ((c2 & 255) - (c1 & 255)) * f);
      return r << 16 | g << 8 | bl;
   }

   private static int[] parseStops(String s) {
      String[] parts = s.split(":");
      if (parts.length < 2 || parts.length > 3) {
         return null;
      }
      int[] out = new int[parts.length];
      for (int k = 0; k < parts.length; k++) {
         String h = parts[k].trim();
         if (h.startsWith("#")) {
            h = h.substring(1);
         }
         if (h.length() != 6 || !isHex(h, 0, 6)) {
            return null;
         }
         out[k] = Integer.parseInt(h, 16);
      }
      return out;
   }

   private static boolean isHex(String s, int from, int len) {
      if (from + len > s.length()) {
         return false;
      }
      for (int k = from; k < from + len; k++) {
         if (Character.digit(s.charAt(k), 16) < 0) {
            return false;
         }
      }
      return true;
   }
}
