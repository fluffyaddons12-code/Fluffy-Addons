package com.fluffyaddons.features.diana;

import com.fluffyaddons.features.itemvalue.ItemValue;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Tells other modules (the RNG Drop Totem) whether a chat line is a Diana drop, and which one. */
public final class DianaDrops {
   /** @param name as chat writes it; an enchanted book keeps its "Enchanted Book (Chimera I)" form. */
   public record Drop(String kind, String name, String id) {
   }

   private static final Pattern DROP = Pattern.compile("^((?:[A-Z]+ )*DROP!) (.+?)(?: \\(\\+[^)]*Magic Find\\))?$");
   private static final Pattern DUG = Pattern.compile("^You dug out (?:an? )?(.+?)!$");

   private DianaDrops() {
   }

   /** Worth at least {@code min} coins. Without a price yet, everything but the everyday feathers and fragments counts. */
   public static boolean worth(String id, double min) {
      double price = ItemValue.unitPrice(id, false);
      return price > 0.0 ? price >= min : min <= 0.0 || !(id.endsWith("FEATHER") || id.endsWith("FRAGMENT"));
   }

   /** The Diana drop a plain chat line is about, or null. */
   public static Drop read(String line) {
      if (line.contains("DROP! ")) {
         Matcher m = DROP.matcher(line);
         if (!m.matches()) return null;
         Matcher dug = DUG.matcher(m.group(2));
         String name = dug.matches() ? dug.group(1) : m.group(2);
         String id = DianaStats.dropId(name);
         return id == null ? null : new Drop(m.group(1), name, id);
      }
      if (DianaStats.isMythTheFish(line)) return new Drop("DIANA DROP!", "Myth the Fish", "MYTH_THE_FISH");
      if (DianaStats.isOwnDye(line)) return new Drop("DIANA DROP!", "Mythological Dye", "DYE_MYTHOLOGICAL");
      return null;
   }
}
