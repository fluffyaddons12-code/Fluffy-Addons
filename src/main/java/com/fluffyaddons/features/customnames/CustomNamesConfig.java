package com.fluffyaddons.features.customnames;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.Palette;

/** Your own custom name and prefix (shared with everyone through the Fluffy server) plus how others' are shown. */
public final class CustomNamesConfig {
   private static CustomNamesConfig instance;

   // ---- your name ("" keeps your Minecraft name) ----
   public String name = "";
   public int nameColor = Palette.custom(0xFF77E9);
   public boolean nameGradient = false;
   public int nameColor2 = Palette.custom(0xA78BFA);
   public boolean nameBold = false;
   public boolean nameItalic = false;
   public boolean nameUnderline = false;
   public boolean nameStrike = false;
   public boolean nameObfuscated = false;

   // ---- your prefix, shown where your Hypixel rank would be ("" keeps your rank) ----
   public String rank = "";
   public boolean rankBrackets = true;
   public int rankColor = Palette.custom(0xFF77E9);
   public boolean rankGradient = false;
   public int rankColor2 = Palette.custom(0xA78BFA);
   public boolean rankBold = true;
   public boolean rankItalic = false;
   public boolean rankUnderline = false;

   /** Name key from the Fluffy Discord (only needed while the server asks for name keys). */
   public String nameKey = "";
   /** What was last accepted by the server, so it isn't sent again on every start. */
   public String synced = "";

   // ---- display ----
   public boolean showNames = true;
   public boolean showPrefixes = true;
   /** Also put the prefix in front of players who have no Hypixel rank. */
   public boolean prefixWithoutRank = true;
   public boolean showOwn = true;

   public static CustomNamesConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("customnames", CustomNamesConfig.class, CustomNamesConfig::new);
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("customnames", this);
   }

   /** Your name as & codes, or "" for none. */
   public String nameCodes() {
      return codes(this.name.trim(), this.nameColor, this.nameGradient, this.nameColor2, this.nameBold, this.nameItalic, this.nameUnderline, this.nameStrike, this.nameObfuscated);
   }

   /** Your prefix as & codes, or "" for none. */
   public String rankCodes() {
      String t = this.rank.trim();
      if (t.isEmpty()) {
         return "";
      }
      if (hasCodes(t)) {
         return t;
      }
      if (this.rankBrackets && !t.startsWith("[")) {
         t = "[" + t + "]";
      }
      return codes(t, this.rankColor, this.rankGradient, this.rankColor2, this.rankBold, this.rankItalic, this.rankUnderline, false, false);
   }

   private static String codes(String text, int color, boolean gradient, int color2, boolean b, boolean i, boolean u, boolean s, boolean k) {
      if (text.isEmpty()) {
         return "";
      }
      // Text with its own & codes is used as typed.
      if (hasCodes(text)) {
         return text;
      }
      StringBuilder sb = new StringBuilder();
      String c1 = Palette.hex(Palette.rgb(color));
      if (gradient) {
         sb.append("&[").append(c1).append(':').append(Palette.hex(Palette.rgb(color2))).append(']');
      } else {
         sb.append('&').append(c1);
      }
      if (b) sb.append("&l");
      if (i) sb.append("&o");
      if (u) sb.append("&n");
      if (s) sb.append("&m");
      if (k) sb.append("&k");
      return sb.append(text).toString();
   }

   /** True when the text already holds & colour/style codes. */
   public static boolean hasCodes(String t) {
      for (int p = 0; p + 1 < t.length(); p++) {
         if (t.charAt(p) == '&' && "0123456789abcdefklmnor#[".indexOf(Character.toLowerCase(t.charAt(p + 1))) >= 0) {
            return true;
         }
      }
      return false;
   }
}
