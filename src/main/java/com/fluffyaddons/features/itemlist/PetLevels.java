package com.fluffyaddons.features.itemlist;

import com.google.gson.JsonObject;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The repo writes a pet's name and lore with placeholders ({LVL}, {STRENGTH}, {0}). This fills them with the pet's
 * lowest and highest level, "+0.5 → +50", from the repo's constants/petnums.json. Done once, when the repo is read.
 */
final class PetLevels {
   private static final String[] TIERS = {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC"};
   /** A placeholder with the sign before it and the unit after it, so both ends of the range get them. */
   private static final Pattern PLACEHOLDER = Pattern.compile("([+-]?)\\{([A-Z0-9_]+)}(%?)");
   private final JsonObject low;
   private final JsonObject high;
   private final String levels;

   private PetLevels(JsonObject low, JsonObject high, String levels) {
      this.low = low;
      this.high = high;
      this.levels = levels;
   }

   /** The range of one pet ("GOLDEN_DRAGON;4"). Without numbers for it, only the level is filled in. */
   static PetLevels of(JsonObject petnums, String id) {
      JsonObject low = null, high = null;
      String levels = "1 → 100";
      try {
         int split = id.indexOf(';');
         JsonObject pet = petnums.getAsJsonObject(id.substring(0, split));
         JsonObject tier = pet.getAsJsonObject(TIERS[Integer.parseInt(id.substring(split + 1))]);
         low = tier.getAsJsonObject("1");
         high = tier.getAsJsonObject("100");
         // "101:200:1": the pets that go to 200 keep their lowest numbers until their perks unlock at level 100.
         if (tier.has("stats_levelling_curve")) {
            levels = "100 → " + tier.get("stats_levelling_curve").getAsString().split(":")[1];
         }
      } catch (RuntimeException ignored) {
      }
      return new PetLevels(low, high, levels);
   }

   String fill(String line) {
      line = line.replace("{LVL}", this.levels);
      if (line.indexOf('{') < 0) {
         return line;
      }
      Matcher m = PLACEHOLDER.matcher(line);
      StringBuilder out = new StringBuilder();
      while (m.find()) {
         String min = number(this.low, m.group(2)), max = number(this.high, m.group(2));
         String text = m.group();
         if (min != null && max != null) {
            text = m.group(1) + min + m.group(3);
            if (!min.equals(max)) {
               // The arrow is gray; the second number gets back the colour the first one had.
               text += " §7→ " + colour(line, m.start()) + m.group(1) + max + m.group(3);
            }
         }
         m.appendReplacement(out, Matcher.quoteReplacement(text));
      }
      return m.appendTail(out).toString();
   }

   void fill(List<String> lore) {
      lore.replaceAll(this::fill);
   }

   private static String colour(String line, int before) {
      for (int i = before - 2; i >= 0; i--) {
         if (line.charAt(i) == '§' && "0123456789abcdef".indexOf(line.charAt(i + 1)) >= 0) {
            return line.substring(i, i + 2);
         }
      }
      return "§7";
   }

   /** A stat by name, or ability number {n}; null when the repo doesn't have it. */
   private static String number(JsonObject level, String key) {
      try {
         double v = Character.isDigit(key.charAt(0))
            ? level.getAsJsonArray("otherNums").get(Integer.parseInt(key)).getAsDouble()
            : level.getAsJsonObject("statNums").get(key).getAsDouble();
         return BigDecimal.valueOf(v).setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
      } catch (RuntimeException e) {
         return null;
      }
   }
}
