package com.fluffyaddons.features.waypoints;

import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.tunnelmaps.Area;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;

/** The islands routes belong to: the id a route is saved with, the name you see, and where you are now. */
final class Zones {
   static final String UNKNOWN = "unknown";
   static final String ALONE = "private_world";
   static final String SHAFT = "mineshaft_unknown";
   private static final String CRYSTAL_SHAFT = "mineshaft_crystal";

   private static final Map<String, String> NAMES = new LinkedHashMap<>();
   /** What the tab list or other mods call them, in lower case. */
   private static final Map<String, String> BY_NAME = new HashMap<>();
   /** Mineshaft codes in the sidebar, like TOPA_1. */
   private static final Map<String, String> SHAFT_CODES = new HashMap<>();
   /** Short names in route ids ("@dm1"). */
   private static final Map<String, String> SHORT = new HashMap<>();

   static {
      add("hub", "hub", "Hub");
      add("private_island", "pi", "Private Island", "Your Island");
      add("dungeon_hub", "dh", "Dungeon Hub");
      add("the_park", "park", "The Park");
      add("the_farming_isles", "fi", "The Farming Islands", "The Farming Island");
      add("spiders_den", "sd", "Spider's Den");
      add("the_end", "te", "The End");
      add("crimson_isle", "ci", "Crimson Isle");
      add("kuudra", "kuu", "Kuudra's Hollow", "Kuudra");
      add("gold_mine", "gm", "Gold Mine");
      add("deep_caverns", "dc", "Deep Caverns");
      add("dwarven_mines", "dm", "Dwarven Mines", "Great Glacite Lake", "Glacite Tunnels", "Dwarven Base Camp");
      add("crystal_hollows", "ch", "Crystal Hollows");
      add(SHAFT, "ms", "Unknown Mineshaft", "Glacite Mineshafts", "Mineshaft");
      add(CRYSTAL_SHAFT, "msc", "Mineshaft: Crystal");
      shafts("topaz", "Topaz", "TOPA", "mstop", 2);
      shafts("sapphire", "Sapphire", "SAPP", "mssap", 2);
      shafts("amethyst", "Amethyst", "AMET", "msame", 2);
      shafts("amber", "Amber", "AMBE", "msamb", 2);
      shafts("jade", "Jade", "JADE", "msjade", 2);
      shafts("ruby", "Ruby", "RUBY", "msruby", 2);
      shafts("onyx", "Onyx", "ONYX", "msonyx", 2);
      shafts("aquamarine", "Aquamarine", "AQUA", "msaqua", 2);
      shafts("citrine", "Citrine", "CITR", "mscit", 2);
      shafts("peridot", "Peridot", "PERI", "msper", 2);
      shaft("jasper", "Jasper", "JASP_1", "msjas");
      shaft("opal", "Opal", "OPAL_1", "msopal");
      shaft("titanium", "Titanium", "TITA_1", "mstit");
      shaft("umber", "Umber", "UMBE_1", "msumb");
      shaft("tungsten", "Tungsten", "TUNG_1", "mstung");
      shaft("vanguard", "Vanguard", "FAIR_1", "msvan");
      shaft("littlefoots_den", "Littlefoot's Den", "LITT_L", "mslfd");
      for (String code : "RUBY_C ONYX_C AQUA_C CITR_C PERI_C JASP_C OPAL_C".split(" ")) {
         SHAFT_CODES.put(code, CRYSTAL_SHAFT);
      }
      add("backwater_bayou", "bb", "Backwater Bayou");
      add("lotus_atoll", "la", "Lotus Atoll");
      add("garden", "gdn", "Garden", "The Garden");
      add("rift", "rift", "The Rift", "Rift");
      add("winter", "jw", "Jerry's Workshop", "Winter Island");
      add("dark_auction", "da", "Dark Auction");
      add("galatea", "gal", "Galatea");
      add("torrhus_canyon", "tc", "Torrhus Canyon");
      add("safari", "saf", "Safari", "Safari Zone");
      add("dungeon", "cata", "Catacombs", "Dungeon", "The Catacombs");
      for (int floor = 1; floor <= 7; floor++) {
         add("dungeon_f" + floor, "f" + floor, "Floor " + floor + " (Boss)");
      }
      for (int floor = 1; floor <= 7; floor++) {
         add("dungeon_m" + floor, "m" + floor, "Master Floor " + floor + " (Boss)");
      }
      add(ALONE, "pw", "Private World");
      add(UNKNOWN, "unk", "Unknown");
   }

   private Zones() {
   }

   private static void add(String id, String code, String name, String... more) {
      NAMES.put(id, name);
      SHORT.put(id, code);
      BY_NAME.put(name.toLowerCase(Locale.ROOT), id);
      for (String other : more) {
         BY_NAME.put(other.toLowerCase(Locale.ROOT), id);
      }
   }

   private static void shafts(String id, String name, String sidebar, String code, int count) {
      for (int i = 1; i <= count; i++) {
         shaft(id + "_" + i, name + " " + i, sidebar + "_" + i, code + i);
      }
   }

   private static void shaft(String id, String name, String sidebar, String code) {
      add("mineshaft_" + id, code, "Mineshaft: " + name);
      SHAFT_CODES.put(sidebar, "mineshaft_" + id);
   }

   static String canonical(String id) {
      String s = id == null ? "" : id.strip().toLowerCase(Locale.ROOT);
      return switch (s) {
         case "" -> UNKNOWN;
         case "great_glacite_lake", "glacite_tunnels", "dwarven_base_camp" -> "dwarven_mines";
         case "mineshaft" -> SHAFT;
         case "foraging_3" -> "torrhus_canyon";
         default -> s.startsWith("mineshaft_") && s.endsWith("_crystal") ? CRYSTAL_SHAFT : s;
      };
   }

   static boolean known(String id) {
      return NAMES.containsKey(id);
   }

   static List<String> all() {
      return new ArrayList<>(NAMES.keySet());
   }

   static String name(String id) {
      String name = NAMES.get(id);
      if (name == null) {
         name = RoomRoutes.name(id);
      }
      if (name != null) {
         return name;
      }
      StringBuilder b = new StringBuilder(id.length());
      for (String word : id.replace('-', '_').split("_")) {
         if (!word.isEmpty()) {
            b.append(b.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word, 1, word.length());
         }
      }
      return b.isEmpty() ? id : b.toString();
   }

   /** The id for an island's name; one nobody knows yet gets an id made from its name. */
   static String byName(String name) {
      String s = name == null ? "" : name.strip().toLowerCase(Locale.ROOT);
      if (s.isEmpty()) {
         return UNKNOWN;
      }
      String id = BY_NAME.get(s);
      if (id != null) {
         return id;
      }
      if (NAMES.containsKey(canonical(s))) {
         return canonical(s);
      }
      if (s.startsWith("galatea")) {
         return "galatea";
      }
      if (RoomRoutes.isRoom(RoomRoutes.slug(s))) {
         return RoomRoutes.slug(s);
      }
      String made = s.replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
      return made.isEmpty() ? UNKNOWN : canonical(made);
   }

   /** The Catacombs, or one of its floors (their boss). */
   static boolean isCatacombs(String id) {
      return id.equals("dungeon") || isFloor(id);
   }

   static boolean isFloor(String id) {
      return id.startsWith("dungeon_f") || id.startsWith("dungeon_m");
   }

   /** Master Mode has the same boss rooms, so both floors show each other's routes. */
   static String shared(String id) {
      return id.length() == 10 && id.startsWith("dungeon_m") && Character.isDigit(id.charAt(9)) ? "dungeon_f" + id.charAt(9) : id;
   }

   static boolean same(String routeZone, String here) {
      return routeZone.equals(here) || shared(routeZone).equals(shared(here));
   }

   /** Routes from a share code without a (real) island go to where you are. */
   static boolean moveImported(String from, String here) {
      return !here.equals(UNKNOWN) && (from.equals(UNKNOWN) || from.equals(SHAFT) && here.startsWith("mineshaft_") && !here.equals(SHAFT));
   }

   static String shortName(String id) {
      return SHORT.getOrDefault(id, id);
   }

   static String fromShortName(String s) {
      for (Map.Entry<String, String> e : SHORT.entrySet()) {
         if (e.getValue().equals(s)) {
            return e.getKey();
         }
      }
      return canonical(s);
   }

   // ----- where you are -----

   /** The island you are on now, or null while nothing says so yet. */
   static String here() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) {
         return null;
      }
      if (mc.hasSingleplayerServer()) {
         return ALONE;
      }
      if (Dungeon.inDungeon()) {
         int floor = Dungeon.floor();
         return floor < 1 || floor > 7 ? "dungeon" : (Dungeon.master() ? "dungeon_m" : "dungeon_f") + floor;
      }
      String island = Skyblock.island();
      if (island.isEmpty()) {
         return Skyblock.inSkyblock() ? null : UNKNOWN;
      }
      String id = byName(island);
      if (!id.startsWith("mineshaft")) {
         return id;
      }
      for (String line : Area.sidebarLines()) {
         for (String word : Skyblock.strip(line).split("[^A-Za-z0-9_]+")) {
            String shaft = SHAFT_CODES.get(word);
            if (shaft != null) {
               return shaft;
            }
         }
      }
      return id;
   }
}
