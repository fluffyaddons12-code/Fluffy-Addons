package com.fluffyaddons.features.profileviewer;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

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
   static int stamp() {
      refresh();
      return builds * 2 + (SkyNetworth.itemsLoaded() ? 1 : 0);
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
