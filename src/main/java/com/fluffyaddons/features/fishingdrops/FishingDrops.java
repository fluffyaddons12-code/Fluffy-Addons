package com.fluffyaddons.features.fishingdrops;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The rare fishing drops and the chat lines that tell about them. Drop list and message formats follow Feesh (Apache-2.0). */
final class FishingDrops {
   enum Kind { ITEM, BOOK, PET, DYE }

   /** @param id price-list key (see ItemValue.unitPrice); a pet's lacks its rarity, null when there is no fixed price. */
   record Info(String name, String id, Kind kind, char color) {
   }

   /**
    * One drop read from chat.
    * @param label the drop's name, with the rarity behind a pet's
    * @param color its colour code in chat
    * @param key price-list key, or null
    * @param magicFind the digits of the magic find, or null
    */
   record Drop(Info info, String label, char color, String key, String magicFind, int amount) {
      Drop times(int n) {
         return new Drop(this.info, this.label, this.color, this.key, this.magicFind, this.amount * n);
      }
   }

   private static final Map<String, Info> BY_NAME = new HashMap<>();
   private static final String TIER_COLORS = "fa956d";
   private static final String[] TIERS = {"Common", "Uncommon", "Rare", "Epic", "Legendary", "Mythic"};

   private static final Pattern DROP = Pattern.compile("^(?:[A-Z]+ )*DROP! (.+?)(?: \\(\\+(\\d[\\d,]*)[^)]*Magic Find\\))?$");
   private static final Pattern DYE = Pattern.compile(
      "^(?:SUPER )?WOW! (?:\\[[^]]+] )?(\\w{1,16}) (?:found|lootshared) (?:an? )?(.+? Dye)(?: #[\\d,]+)?!.*$");
   private static final Pattern PHOENIX = Pattern.compile("^Wow! (?:\\[[^]]+] )?(\\w{1,16}) found a Phoenix pet!.*$");
   private static final Pattern GAMBLED = Pattern.compile("^(?:WOMP WOMP|JACKPOT)! You just (DELETED|DOUBLED) .+$");
   private static final Pattern BOOK = Pattern.compile("^Enchanted Book \\((.+)\\)$");
   private static final Pattern AMOUNT = Pattern.compile("^(?:([\\d,]{1,7})x )?(.+?)(?: x([\\d,]{1,7}))?$");
   private static final Pattern PET_RARITY = Pattern.compile("^(.+) \\((Common|Uncommon|Rare|Epic|Legendary|Mythic)\\)$", Pattern.CASE_INSENSITIVE);
   private static final Pattern PARTY = Pattern.compile("^Party > (?:\\[[^]]*] ?)?(\\w{1,16})[^:]{0,4}: (.+)$");
   /** What this mod sends. */
   private static final Pattern SHARED = Pattern.compile("^RARE DROP! (.+?)(?: \\(\\+(\\d+) Magic Find\\))?(?: worth [\\d.]+[KMBT]?)?$");
   /** What Feesh users send: "--> A Deep Sea Orb has dropped (#3, +200✯ Magic Find) <--". */
   private static final Pattern SHARED_FEESH = Pattern.compile("^--> (?:An? )?(.+?) has dropped(?: \\((?:#\\d+)?(?:, )?(?:\\+(\\d+)[^)]*)?\\))? <--.*$");

   static {
      item("Deep Sea Orb", "DEEP_SEA_ORB", '5');
      item("Radioactive Vial", "RADIOACTIVE_VIAL", 'd');
      item("Magma Core", "MAGMA_CORE", '9');
      item("Tiki Mask", "TIKI_MASK", '6');
      item("Titanoboa Shed", "TITANOBOA_SHED", '6');
      item("Snake Eyes", "SNAKE_EYES", '5');
      item("Octopus Tendril", "OCTOPUS_TENDRIL", '9');
      item("Troubled Bubble", "TROUBLED_BUBBLE", '9');
      item("Scuttler Shell", "SCUTTLER_SHELL", '6');
      item("Burnt Texts", "BURNT_TEXTS", '5');
      item("Vibrant Coral", "VIBRANT_CORAL", '9');
      item("True Ice", "HILT_OF_TRUE_ICE", '6');
      item("Prince's Crown Jewel", "PRINCE_CROWN_JEWEL", '6');
      item("Distant Echo", "DISTANT_ECHO", '9');
      item("Reinforced Netting", "REINFORCED_NETTING", '9');
      item("Water Hyacinth", "WATER_HYACINTH", '9');
      item("Severed Pincer", "SEVERED_PINCER", '9');
      item("Chain of the End Times", "CHAIN_END_TIMES", '5');
      item("Brimstone Handle", "BRIMSTONE_HANDLE", '5');
      item("Mound of Seagrass", "MOUND_OF_SEAGRASS", '9');
      item("Isopod Husk", "ISOPOD_HUSK", '9');
      item("Lucky Clover Core", "PET_ITEM_LUCKY_CLOVER_DROP", '5');
      add("Flash I", "ENCHANTMENT_ULTIMATE_FLASH_1", Kind.BOOK, 'd');
      add("Pyroclasm VI", "ENCHANTMENT_MAGMARIZER_6", Kind.BOOK, '9');
      add("Piscary VI", "ENCHANTMENT_PISCARY_6", Kind.BOOK, '9');
      add("Baby Yeti", "BABY_YETI", Kind.PET, 'f');
      add("Flying Fish", "FLYING_FISH", Kind.PET, 'f');
      add("Megalodon", "MEGALODON", Kind.PET, 'f');
      add("Squid", "SQUID", Kind.PET, 'f');
      add("Phoenix", null, Kind.PET, 'c');
      add("Carmine Dye", "DYE_CARMINE", Kind.DYE, '4');
      add("Aquamarine Dye", "DYE_AQUAMARINE", Kind.DYE, 'b');
      add("Iceberg Dye", "DYE_ICEBERG", Kind.DYE, '3');
      add("Midnight Dye", "DYE_MIDNIGHT", Kind.DYE, '5');
      add("Treasure Dye", "DYE_TREASURE", Kind.DYE, '6');
      add("Periwinkle Dye", "DYE_PERIWINKLE", Kind.DYE, '9');
      add("Bone Dye", "DYE_BONE", Kind.DYE, 'f');
   }

   private FishingDrops() {
   }

   private static void item(String name, String id, char color) {
      add(name, id, Kind.ITEM, color);
   }

   private static void add(String name, String id, Kind kind, char color) {
      BY_NAME.put(name.toLowerCase(Locale.ROOT), new Info(name, id, kind, color));
   }

   private static int number(String s) {
      return s == null ? 1 : Math.max(1, Integer.parseInt(s.replace(",", "")));
   }

   /** The known drop with this name, or null. {@code coloured} is the line with § codes, for a pet's rarity; may be null. */
   private static Drop find(String text, String coloured, String magicFind) {
      Matcher book = BOOK.matcher(text);
      String name = book.matches() ? book.group(1) : text;
      Matcher a = AMOUNT.matcher(name);
      int amount = 1;
      if (a.matches()) {
         amount = number(a.group(1)) * number(a.group(3));
         name = a.group(2);
      }
      if (name.startsWith("[Lvl 1] ")) name = name.substring(8);
      int tier = -1;
      Matcher r = PET_RARITY.matcher(name);
      if (r.matches()) {
         name = r.group(1);
         for (int i = 0; i < TIERS.length; i++) if (TIERS[i].equalsIgnoreCase(r.group(2))) tier = i;
      }
      if (name.endsWith(" Pet")) name = name.substring(0, name.length() - 4);
      Info info = BY_NAME.get(name.toLowerCase(Locale.ROOT));
      if (info == null) return null;
      if (magicFind != null) magicFind = magicFind.replace(",", "");
      if (info.kind != Kind.PET || info.id == null) return new Drop(info, info.name, info.color, info.id, magicFind, amount);
      if (tier < 0 && coloured != null) tier = TIER_COLORS.indexOf(colorBefore(coloured, name));
      if (tier < 0) return new Drop(info, info.name, info.color, null, magicFind, amount);
      return new Drop(info, info.name + " (" + TIERS[tier] + ")", TIER_COLORS.charAt(tier), info.id + ";" + tier, magicFind, amount);
   }

   /** The colour code in effect where {@code name} starts, or a space. */
   private static char colorBefore(String coloured, String name) {
      int at = coloured.lastIndexOf(name);
      for (int i = at - 2; i >= 0; i--) {
         if (coloured.charAt(i) != '§') continue;
         char c = Character.toLowerCase(coloured.charAt(i + 1));
         if (c >= '0' && c <= '9' || c >= 'a' && c <= 'f') return c;
      }
      return ' ';
   }

   /** Your own drop in this line (plain, and with § codes), or null. */
   static Drop own(String plain, String coloured, String self) {
      Matcher m;
      if (plain.contains("DROP! ")) {
         m = DROP.matcher(plain);
         return m.matches() ? find(m.group(1), coloured, m.group(2)) : null;
      }
      if (plain.startsWith("WOW! ") || plain.startsWith("SUPER WOW! ")) {
         m = DYE.matcher(plain);
         return m.matches() && m.group(1).equalsIgnoreCase(self) ? find(m.group(2), null, null) : null;
      }
      if (plain.startsWith("Wow! ")) {
         m = PHOENIX.matcher(plain);
         return m.matches() && m.group(1).equalsIgnoreCase(self) ? find("Phoenix", null, null) : null;
      }
      return null;
   }

   /** What the High Class Archfiend Helmet did to the last drop: 0 deleted it, 2 doubled it, -1 when the line isn't about that. */
   static int gambled(String plain) {
      if (!plain.startsWith("WOMP WOMP!") && !plain.startsWith("JACKPOT!")) return -1;
      Matcher m = GAMBLED.matcher(plain);
      return !m.matches() ? -1 : m.group(1).equals("DELETED") ? 0 : 2;
   }

   /** Who shared a drop in this party chat line. */
   record Shared(String player, Drop drop) {
   }

   /** A drop another player shared in party chat, or null. */
   static Shared shared(String plain) {
      Matcher p = PARTY.matcher(plain);
      if (!p.matches()) return null;
      String text = p.group(2).trim();
      Matcher m = SHARED.matcher(text);
      if (!m.matches()) {
         m = SHARED_FEESH.matcher(text);
         if (!m.matches()) return null;
      }
      Drop d = find(m.group(1), null, m.group(2));
      return d == null ? null : new Shared(p.group(1), d);
   }

   /** The party message for a drop; {@link #shared} reads it back. */
   static String message(Drop d, String price) {
      return "RARE DROP! " + d.label + (d.amount > 1 ? " x" + d.amount : "")
         + (d.magicFind == null ? "" : " (+" + d.magicFind + " Magic Find)") + (price == null ? "" : " worth " + price);
   }
}
