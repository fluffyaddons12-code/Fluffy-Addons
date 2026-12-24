// Which enchants fit which item and which exclude each other follow the Hypixel SkyBlock wiki (December 2026).
package com.fluffyaddons.features.missingenchants;

import com.mojang.blaze3d.platform.InputConstants;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Missing Enchants: lists, at the bottom of an item's lore, the enchants it can take but does not have. */
public final class MissingEnchants extends Feature {
   public static final MissingEnchants INSTANCE = new MissingEnchants();
   /** The rarity line at the bottom of the lore, e.g. "MYTHIC DUNGEON SWORD". */
   private static final Pattern TYPE = Pattern.compile("(?:COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|SPECIAL|SUPREME|ADMIN) (?:DUNGEON )?"
      + "(SWORD|LONGSWORD|BOW|AXE|PICKAXE|DRILL|GAUNTLET|SHOVEL|HOE|FISHING ROD|FISHING WEAPON|HELMET|CHESTPLATE|LEGGINGS|BOOTS|SHEARS|VACUUM|CARNIVAL MASK|GLOVES|BELT|NECKLACE|BRACELET|CLOAK)\\b");
   /** Farming tools by part of their item id, and the only Turbo enchant each one takes. */
   private static final String[][] CROPS = {{"HOE_WHEAT", "turbo_wheat"}, {"HOE_CARROT", "turbo_carrot"}, {"HOE_POTATO", "turbo_potato"},
      {"HOE_CANE", "turbo_cane"}, {"HOE_WARTS", "turbo_warts"}, {"HOE_SUNFLOWER", "turbo_sunflower"}, {"HOE_WILD_ROSE", "turbo_rose"},
      {"MELON_DICER", "turbo_melon"}, {"PUMPKIN_DICER", "turbo_pumpkin"}, {"COCO_CHOPPER", "turbo_coco"}, {"CACTUS_KNIFE", "turbo_cactus"},
      {"FUNGI_CUTTER", "turbo_mushrooms"}};
   /** Ids whose name in game is not just the id written out. Item data keeps the old ids of renamed enchants. */
   private static final Map<String, String> NAMES = Map.ofEntries(Map.entry("aiming", "Dragon Tracer"), Map.entry("syphon", "Drain"),
      Map.entry("dragon_hunter", "Gravity"), Map.entry("magmarizer", "Pyroclasm"), Map.entry("pristine", "Prismatic"),
      Map.entry("hardened_mana", "Hardened Vitality"), Map.entry("strong_mana", "Strong Vitality"), Map.entry("mana_vampire", "Vampiric Vitality"),
      Map.entry("ferocious_mana", "Vivacious Vitality"), Map.entry("arcane", "Woodsplitter"), Map.entry("turbo_coco", "Turbo-Cocoa"),
      Map.entry("turbo_cactus", "Turbo-Cacti"), Map.entry("counter_strike", "Counter-Strike"), Map.entry("triple_strike", "Triple-Strike"),
      Map.entry("ultimate_reiterate", "Duplex"), Map.entry("ultimate_the_one", "The One"), Map.entry("ultimate_wise", "Ultimate Wise"),
      Map.entry("ultimate_bobbin_time", "Bobbin' Time"), Map.entry("luck_of_the_sea", "Luck of the Sea"));
   /** The enchants each item type can take, and the groups of which an item can only have one. */
   private static final Data DATA = data();
   // The hovered item's lines, so they are worked out once and not every frame.
   private static Object lastLore;
   private static CompoundTag lastTag;
   private static boolean lastUltimates;
   private static List<Component> last = List.of();

   private MissingEnchants() {
      super("missingenchants", "Missing Enchants", "Hover an item to see which enchants it still lacks", Category.LORE, true);
   }

   @Override
   public String icon() {
      return "✎";
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   private record Data(Map<String, List<String>> types, List<List<String>> pools) {
   }

   @Override
   public void init() {
      ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
         try {
            if (!this.isEnabled() || !Skyblock.inSkyblock() || Config.get().shiftOnly && !shift()) {
               return;
            }
            lines.addAll(linesFor(stack));
         } catch (Throwable ignored) {
         }
      });
   }

   private static boolean shift() {
      return InputConstants.isKeyDown(InputConstants.KEY_LSHIFT) || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
   }

   private static List<Component> linesFor(ItemStack stack) {
      CompoundTag tag = ItemData.tag(stack);
      String id = tag.getStringOr("id", "");
      if (id.isEmpty()) {
         return List.of();
      }
      Object lore = stack.get(net.minecraft.core.component.DataComponents.LORE);
      if (lore != lastLore || tag != lastTag || Config.get().ultimates != lastUltimates) {
         last = build(DATA, id, tag, ItemData.lore(stack));
         lastLore = lore;
         lastTag = tag;
         lastUltimates = Config.get().ultimates;
      }
      return last;
   }

   private static List<Component> build(Data d, String id, CompoundTag tag, List<String> lore) {
      String type = null;
      for (int i = lore.size() - 1; i >= 0 && type == null; i--) {
         Matcher m = TYPE.matcher(Skyblock.strip(lore.get(i)));
         if (m.find()) {
            type = m.group(1);
         }
      }
      if (type == null) {
         return List.of();
      }
      String turbo = null;
      for (String[] crop : CROPS) {
         if (id.contains(crop[0])) {
            turbo = crop[1];
         }
      }
      Set<String> fits = new LinkedHashSet<>();
      if (turbo != null || type.equals("HOE")) {
         add(fits, d, "FARMING TOOL");
      }
      add(fits, d, type);
      // The few enchants tied to single items.
      if (id.startsWith("ASPECT_OF_THE_JERRY")) {
         fits.add("ultimate_jerry");
      }
      if (id.contains("SPIDER_QUEENS_STINGER") || id.contains("VENOMS_TOUCH")) {
         fits.remove("aiming");
      }
      Set<String> has = new LinkedHashSet<>();
      for (String e : tag.getCompoundOrEmpty("enchantments").keySet()) {
         has.add(normal(e));
      }
      if (turbo != null) {
         String own = turbo;
         fits.removeIf(e -> e.startsWith("turbo_") && !e.equals(own));
      }
      if (fits.isEmpty()) {
         return List.of();
      }
      // An enchant is not missing when the item has it, or has one that excludes it.
      boolean hasUltimate = has.stream().anyMatch(e -> e.startsWith("ultimate_"));
      fits.removeIf(e -> has.contains(e) || hasUltimate && e.startsWith("ultimate_")
         || d.pools.stream().anyMatch(p -> p.contains(e) && p.stream().anyMatch(has::contains)));
      List<String> normal = new ArrayList<>();
      List<String> ultimate = new ArrayList<>();
      Set<String> done = new LinkedHashSet<>();
      for (String e : fits) {
         if (done.contains(e)) {
            continue;
         }
         if (e.startsWith("ultimate_")) {
            String n = name(e);
            if (!ultimate.contains(n)) {
               ultimate.add(n);
            }
            continue;
         }
         // Enchants that exclude each other are listed as one choice: "Smite/..." style.
         List<String> choice = new ArrayList<>(List.of(e));
         for (List<String> pool : d.pools) {
            if (pool.contains(e) && !pool.contains("ultimate_one_for_all")) {
               for (String other : pool) {
                  if (!other.equals(e) && fits.contains(other) && !done.contains(other)) {
                     choice.add(other);
                  }
               }
            }
         }
         done.addAll(choice);
         normal.add(choice.size() > 1 && e.startsWith("turbo_") ? "a Turbo enchant"
            : String.join("/", choice.stream().map(MissingEnchants::name).toList()));
      }
      List<Component> out = new ArrayList<>();
      wrap(out, "§7Missing enchants: ", "§b", normal);
      if (Config.get().ultimates) {
         wrap(out, "§7Missing ultimate, one of: ", "§d", ultimate);
      }
      if (!out.isEmpty()) {
         out.add(0, Component.empty());
      }
      return out;
   }

   private static void add(Set<String> into, Data d, String type) {
      into.addAll(d.types.getOrDefault(type, List.of()));
   }

   /** A header line, then the names a few to a line so the tooltip stays narrow. */
   private static void wrap(List<Component> out, String header, String colour, List<String> names) {
      if (names.isEmpty()) {
         return;
      }
      out.add(Component.literal(header));
      StringBuilder line = new StringBuilder();
      for (String n : names) {
         if (line.length() > 0 && line.length() + n.length() > 40) {
            out.add(Component.literal(colour + line + ","));
            line.setLength(0);
         } else if (line.length() > 0) {
            line.append(", ");
         }
         line.append(n);
      }
      out.add(Component.literal(colour + line));
   }

   /** Item data and the repo spell a few enchants differently. */
   private static String normal(String e) {
      String k = e.toLowerCase(Locale.ROOT);
      return switch (k) {
         case "dragon_tracer" -> "aiming";
         case "turbo_cocoa" -> "turbo_coco";
         case "turbo_cacti" -> "turbo_cactus";
         case "looting_new" -> "looting";
         default -> k;
      };
   }

   private static String name(String id) {
      String known = NAMES.get(id);
      if (known != null) {
         return known;
      }
      StringBuilder out = new StringBuilder();
      for (String word : id.replaceFirst("^ultimate_", "").split("_")) {
         if (!out.isEmpty()) {
            out.append(id.startsWith("turbo_") ? "-" : " ");
         }
         out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
      }
      return out.toString().replace(" Of ", " of ");
   }

   private static Data data() {
      String sword = "bane_of_arthropods champion cleave critical cubism syphon ender_slayer execute experience fire_aspect first_strike"
         + " giant_killer dragon_hunter impaling knockback lethality life_steal looting mana_steal prosecute magmarizer scavenger sharpness smite"
         + " smoldering tabasco thunderbolt thunderlord titan_killer triple_strike vampirism venomous vicious"
         + " ultimate_chimera ultimate_combo ultimate_fatal_tempo ultimate_inferno ultimate_one_for_all ultimate_soul_eater ultimate_swarm ultimate_wise";
      String bow = "cubism aiming flame dragon_hunter impaling infinite_quiver looting piercing overload power punch smoldering snipe tabasco toxophilite vicious"
         + " ultimate_reiterate ultimate_fatal_tempo ultimate_inferno ultimate_rend ultimate_soul_eater ultimate_wise";
      String rod = "angler blessing caster charm corruption expertise frail impaling looting luck_of_the_sea lure magnet magmarizer piscary quick_bite"
         + " spiked_hook tabasco ultimate_flash ultimate_fatal_tempo ultimate_inferno";
      String armor = "protection blast_protection fire_protection projectile_protection forest_pledge growth hardened_mana strong_mana mana_vampire"
         + " ferocious_mana ice_cold pesterminator rejuvenate respite scuba thorns ultimate_bank ultimate_bobbin_time ultimate_habanero_tactics"
         + " ultimate_last_stand ultimate_legion ultimate_no_pain_no_gain ultimate_refrigerate ultimate_sunset ultimate_wisdom";
      String mining = "compact efficiency experience fortune lapidary paleontologist pristine silk_touch smelting_touch ultimate_flowstate";
      String equipment = "cayenne prosperity green_thumb";
      Map<String, List<String>> types = new HashMap<>();
      put(types, "SWORD LONGSWORD", sword);
      put(types, "BOW", bow);
      put(types, "FISHING ROD", rod);
      put(types, "FISHING WEAPON", sword + " " + rod);
      put(types, "HELMET", armor + " aqua_affinity big_brain hecatomb respiration small_brain transylvanian");
      put(types, "CARNIVAL MASK", armor);
      put(types, "CHESTPLATE", armor + " counter_strike reflection true_protection");
      put(types, "LEGGINGS", armor + " smarty_pants tidal");
      put(types, "BOOTS", armor + " depth_strider feather_falling stealth sugar_rush");
      put(types, "AXE", "absorb efficiency karma petalfall silk_touch smelting_touch arcane ultimate_first_impression ultimate_missile");
      put(types, "PICKAXE DRILL", mining);
      // A gauntlet is a weapon and a mining tool at once, but takes no Experience or Silk Touch from the tool side.
      put(types, "GAUNTLET", sword + " compact efficiency fortune lapidary paleontologist pristine ultimate_flowstate");
      put(types, "SHOVEL", "efficiency silk_touch smelting_touch");
      put(types, "SHEARS", "efficiency rainbow");
      put(types, "VACUUM", "bug_blender");
      put(types, "FARMING TOOL", "cultivating delicate dedication feast harvesting replenish turbo_wheat turbo_cactus turbo_cane turbo_warts"
         + " turbo_carrot turbo_potato turbo_mushrooms turbo_rose turbo_moonflower turbo_sunflower turbo_coco turbo_melon turbo_pumpkin ultimate_crop_fever");
      put(types, "GLOVES", "cayenne prosperity");
      put(types, "BELT BRACELET CLOAK", equipment);
      put(types, "NECKLACE", equipment + " quantum ultimate_the_one");
      List<List<String>> pools = new ArrayList<>();
      for (String pool : new String[]{"protection blast_protection fire_protection projectile_protection", "rejuvenate respite",
         "hardened_mana strong_mana mana_vampire ferocious_mana", "reflection thorns", "big_brain small_brain", "execute prosecute",
         "first_strike triple_strike", "giant_killer titan_killer", "thunderlord thunderbolt", "syphon mana_steal", "life_steal mana_steal",
         "silk_touch fortune", "silk_touch smelting_touch",
         "turbo_wheat turbo_cactus turbo_cane turbo_warts turbo_carrot turbo_potato turbo_mushrooms turbo_rose turbo_moonflower turbo_sunflower turbo_coco turbo_melon turbo_pumpkin"}) {
         pools.add(List.of(pool.split(" ")));
      }
      // One For All excludes the other sword enchants, except these.
      for (String e : sword.split(" ")) {
         if (!e.startsWith("ultimate_") && !e.equals("tabasco") && !e.equals("champion") && !e.equals("magmarizer")) {
            pools.add(List.of("ultimate_one_for_all", e));
         }
      }
      return new Data(types, pools);
   }

   private static void put(Map<String, List<String>> types, String of, String enchants) {
      // Two-word types ("FISHING ROD") are one key; the others may share a list.
      for (String type : of.startsWith("FISHING") || of.startsWith("FARMING") || of.startsWith("CARNIVAL") ? new String[]{of} : of.split(" ")) {
         types.put(type, List.of(enchants.split(" ")));
      }
   }

   public static final class Config {
      private static Config instance;
      public boolean shiftOnly = false;
      public boolean ultimates = true;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("missingenchants", Config.class, Config::new);
         }
         return instance;
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Missing Enchants", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Only while holding Shift", () -> c.shiftOnly, v -> c.shiftOnly = v));
         this.rows.add(new Toggle("Show ultimate enchants", () -> c.ultimates, v -> c.ultimates = v));
      }

      @Override
      protected void save() {
         JsonConfig.save("missingenchants", Config.get());
      }
   }
}
