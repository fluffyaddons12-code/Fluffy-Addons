package com.fluffyaddons.features.profileviewer;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * SkyBlock item models from the loaded resource packs (Hypixel's server pack names its item definitions after the
 * SkyBlock id). Giving viewer items that model makes them look like they do in game with the pack on; with the Pack
 * Disabler on, its model hook turns them back into the classic look, same as real items.
 */
public final class PvModels {
   private static Map<String, Identifier> index;
   private static Set<Identifier> known = Set.of();
   private static Object builtFor;
   private static long checkedAt;
   private static int builds;

   private PvModels() {
   }

   public static Identifier find(String sbId) {
      if (sbId == null || sbId.isEmpty()) {
         return null;
      }
      refresh();
      // The model Hypixel itself lists for the item, if the pack that has it is loaded.
      Identifier official = SkyNetworth.model(sbId);
      if (official != null && ("minecraft".equals(official.getNamespace()) || known.contains(official))) {
         return official;
      }
      String k = sbId.toLowerCase(Locale.ROOT);
      Identifier id = index.get(k);
      if (id == null) {
         id = index.get(k.replace(':', '_').replace('-', '_'));
      }
      return id;
   }

   /** Changes when items may have to be built again to get their right look (other packs, or Hypixel's item list arrived). */
   public static int stamp() {
      refresh();
      return builds * 2 + (SkyNetworth.itemsLoaded() ? 1 : 0);
   }

   /** Whether a loaded pack (or the game itself) can draw this model. */
   static boolean drawable(Identifier model) {
      refresh();
      return model != null && ("minecraft".equals(model.getNamespace()) || known.contains(model));
   }

   /** What an item that only the SkyBlock pack can draw stands for while that pack isn't loaded; without this it would be paper. */
   private static final Object[][] STAND_INS = {{"rune_", Items.MAGMA_CREAM}, {"ruby", Items.REDSTONE}, {"amethyst", Items.AMETHYST_SHARD}, {"jade", Items.EMERALD}, {"peridot", Items.EMERALD},
      {"sapphire", Items.LAPIS_LAZULI}, {"aquamarine", Items.DIAMOND}, {"amber", Items.RAW_GOLD}, {"topaz", Items.GOLD_NUGGET}, {"citrine", Items.GLOWSTONE_DUST},
      {"jasper", Items.MAGMA_CREAM}, {"opal", Items.QUARTZ}, {"onyx", Items.COAL}, {"umber", Items.BRICK}, {"tungsten", Items.IRON_INGOT}, {"glacite", Items.PACKED_ICE},
      {"mithril", Items.PRISMARINE_CRYSTALS}, {"titanium", Items.IRON_NUGGET}, {"sulphur", Items.GLOWSTONE_DUST}, {"lumies", Items.SEA_PICKLE}, {"veilshroom", Items.RED_MUSHROOM},
      {"mushroom", Items.RED_MUSHROOM}, {"vinesap", Items.HONEY_BOTTLE}, {"lushlilac", Items.LILAC}, {"tender_wood", Items.STRIPPED_OAK_LOG}, {"lotus", Items.LILY_PAD},
      {"magma_fish", Items.TROPICAL_FISH}, {"magmafish", Items.TROPICAL_FISH}, {"bait", Items.WHEAT_SEEDS}, {"hook", Items.TRIPWIRE_HOOK}, {"line_", Items.STRING},
      {"sinker", Items.IRON_NUGGET}, {"rod_part", Items.TRIPWIRE_HOOK}, {"net_", Items.COBWEB}, {"abiphone", Items.CLOCK}, {"belt", Items.LEATHER}, {"necklace", Items.STRING}, {"cloak", Items.LEATHER}, {"gloves", Items.LEATHER}, {"booster", Items.EXPERIENCE_BOTTLE},
      {"fossil", Items.BONE_BLOCK}, {"crystal", Items.PRISMARINE_CRYSTALS}, {"key", Items.TRIPWIRE_HOOK}, {"shard", Items.PRISMARINE_SHARD}, {"book", Items.BOOK},
      {"scroll", Items.BOOK}, {"dye", Items.PINK_TULIP}, {"potion", Items.POTION}, {"sword", Items.IRON_SWORD}, {"dagger", Items.IRON_SWORD}, {"pickaxe", Items.IRON_PICKAXE},
      {"drill", Items.IRON_PICKAXE}, {"axe", Items.IRON_AXE}, {"hoe", Items.IRON_HOE}, {"bow_", Items.BOW}, {"rod_", Items.FISHING_ROD}, {"wolf", Items.BONE},
      {"blaze", Items.BLAZE_POWDER}, {"enderman", Items.ENDER_PEARL}, {"spider", Items.SPIDER_EYE}, {"vampire", Items.REDSTONE}, {"log_", Items.OAK_LOG}, {"wood", Items.OAK_LOG},
      {"seed", Items.WHEAT_SEEDS}, {"flower", Items.POPPY}, {"mayor", Items.GOLD_INGOT}, {"garden", Items.WHEAT}, {"farming", Items.WHEAT}, {"winter", Items.SNOWBALL},
      {"crimson", Items.NETHERRACK}, {"rift", Items.ENDER_EYE}, {"dungeon", Items.SKELETON_SKULL}, {"foraging", Items.OAK_LOG}, {"mining", Items.IRON_NUGGET},
      {"fishing", Items.COD}, {"slayer", Items.ROTTEN_FLESH}, {"talisman", Items.GOLD_NUGGET}, {"ring", Items.GOLD_NUGGET},
      {"artifact", Items.GOLD_NUGGET}, {"relic", Items.GOLD_NUGGET}, {"charm", Items.GOLD_NUGGET}, {"gauntlet", Items.LEATHER}, {"bracelet", Items.STRING}, {"vacuum", Items.HOPPER},
      {"lasso", Items.LEAD}, {"feather", Items.FEATHER}, {"shuriken", Items.IRON_NUGGET}, {"accessor", Items.GOLD_NUGGET}, {"equipment", Items.LEATHER}};

   /** The same stack on a recognisable item instead of paper, for an item whose real model isn't loaded. */
   public static ItemStack standIn(ItemStack s, String sbId, String model) {
      Identifier own = model.startsWith("minecraft:") ? Identifier.tryParse(model) : null;
      if (own != null) {
         s.set(net.minecraft.core.component.DataComponents.ITEM_MODEL, own);
         return s;
      }
      String id = "_" + sbId.toLowerCase(Locale.ROOT) + "_", path = model.toLowerCase(Locale.ROOT).replace('/', '_') + "_";
      // The item's own name first, then the pack folder it is in.
      for (String text : new String[]{id, path}) {
         for (Object[] w : STAND_INS) {
            if (text.contains("_" + w[0])) {
               return as(s, (Item) w[1]);
            }
         }
      }
      // Nothing known about it: only an item that names a model is something else than paper.
      return model.isEmpty() && !SkyNetworth.packOnly(sbId) ? s : as(s, Items.NAME_TAG);
   }

   private static ItemStack as(ItemStack s, Item item) {
      ItemStack out = s.transmuteCopy(item);
      out.set(net.minecraft.core.component.DataComponents.ITEM_MODEL, item.components().get(net.minecraft.core.component.DataComponents.ITEM_MODEL));
      return out;
   }

   private static void refresh() {
      long now = System.currentTimeMillis();
      if (index != null && now - checkedAt < 1000L) {
         return;
      }
      checkedAt = now;
      var rm = Minecraft.getInstance().getResourceManager();
      String packs = rm.listPacks().map(net.minecraft.server.packs.PackResources::packId).collect(java.util.stream.Collectors.joining(","));
      if (index == null || !packs.equals(builtFor)) {
         Map<String, Identifier> m = new HashMap<>();
         Set<Identifier> all = new HashSet<>();
         try {
            rm.listResources("items", id -> id.getPath().endsWith(".json")).keySet().forEach(file -> {
               if ("minecraft".equals(file.getNamespace()) || net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded(file.getNamespace())) {
                  return;
               }
               String p = file.getPath().substring("items/".length(), file.getPath().length() - 5);
               Identifier model = Identifier.fromNamespaceAndPath(file.getNamespace(), p);
               all.add(model);
               m.putIfAbsent(p.substring(p.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT), model);
            });
         } catch (Exception ignored) {
         }
         index = m;
         known = all;
         builtFor = packs;
         builds++;
      }
   }
}
