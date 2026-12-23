package com.fluffyaddons.features.waypoints;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The item in front of a route: "minecraft:chest", with a * behind it for the shimmer. */
final class ItemIcons {
   private static final List<String> TABS = List.of("tools_and_utilities", "ingredients", "natural_blocks", "combat", "food_and_drinks",
      "functional_blocks", "redstone_blocks", "colored_blocks", "building_blocks", "spawn_eggs");
   private static final Map<String, ItemStack> STACKS = new HashMap<>();

   private ItemIcons() {
   }

   static String of(Route r) {
      return item(r.icon) == null ? of(r.zone()) : r.icon;
   }

   static String of(String zone) {
      String item = RoomRoutes.isRoom(zone) || zone.startsWith("dungeon") ? "wither_skeleton_skull" : zone.startsWith("mineshaft") ? "packed_ice"
         : zone.startsWith("crystal_hollows") ? "amethyst_shard" : switch (zone) {
            case "hub" -> "oak_sapling";
            case "private_island" -> "grass_block";
            case "the_park" -> "birch_log";
            case "the_farming_isles" -> "wheat";
            case "garden" -> "sunflower";
            case "spiders_den" -> "cobweb";
            case "the_end" -> "ender_eye";
            case "crimson_isle" -> "blaze_powder";
            case "kuudra" -> "magma_cream";
            case "gold_mine" -> "gold_ore";
            case "deep_caverns" -> "redstone_ore";
            case "dwarven_mines" -> "iron_pickaxe";
            case "backwater_bayou" -> "fishing_rod";
            case "lotus_atoll" -> "lily_pad";
            case "rift" -> "purple_dye";
            case "winter" -> "snowball";
            case "dark_auction" -> "gold_nugget";
            case "galatea" -> "mangrove_propagule";
            case "torrhus_canyon" -> "dark_oak_sapling";
            case "safari" -> "lead";
            default -> "compass";
         };
      return "minecraft:" + item;
   }

   static String id(String spec) {
      return spec.endsWith("*") ? spec.substring(0, spec.length() - 1) : spec;
   }

   static String id(Item item) {
      return BuiltInRegistries.ITEM.getKey(item).toString();
   }

   static Item item(String spec) {
      Identifier id = spec == null || spec.isEmpty() ? null : Identifier.tryParse(id(spec));
      Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
      return item == Items.AIR ? null : item;
   }

   static ItemStack stack(String spec) {
      return STACKS.computeIfAbsent(spec, s -> {
         Item item = item(s);
         ItemStack stack = new ItemStack(item == null ? Items.COMPASS : item);
         if (s.endsWith("*")) {
            stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
         }
         return stack;
      });
   }

   static void draw(GuiGraphicsExtractor g, String spec, int x, int y) {
      g.fakeItem(stack(spec), x, y);
   }

   /** Every item, in the order of the creative menu. */
   static List<Item> all() {
      LinkedHashSet<Item> out = new LinkedHashSet<>();
      var level = Minecraft.getInstance().level;
      if (level != null) {
         CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), false, level.registryAccess());
         List<CreativeModeTab> tabs = new ArrayList<>();
         for (CreativeModeTab t : CreativeModeTabs.tabs()) {
            if (t.getType() == CreativeModeTab.Type.CATEGORY) {
               tabs.add(t);
            }
         }
         tabs.sort(java.util.Comparator.comparingInt(ItemIcons::rank));
         tabs.forEach(t -> t.getDisplayItems().forEach(s -> out.add(s.getItem())));
      }
      BuiltInRegistries.ITEM.forEach(out::add);
      out.remove(Items.AIR);
      return new ArrayList<>(out);
   }

   private static int rank(CreativeModeTab tab) {
      Identifier key = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
      int i = key == null ? -1 : TABS.indexOf(key.getPath());
      return i < 0 ? TABS.size() : i;
   }
}
