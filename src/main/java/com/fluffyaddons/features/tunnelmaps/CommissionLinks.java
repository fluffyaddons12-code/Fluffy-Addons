package com.fluffyaddons.features.tunnelmaps;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Keys;
import com.fluffyaddons.core.util.Skyblock;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The Commissions menu: right-click a "Ruby Gemstone Collector" that pays Glacite Powder to be led to one. */
final class CommissionLinks {
   private static final Pattern PAYS_GLACITE = Pattern.compile("- [0-9,]+ Glacite Powder");
   private static final String COLLECTOR = " Collector";
   private static final Component HINT = Component.literal(Draw.title("§e§lRight Click §r§efor Tunnel Maps."));

   /** Menu slot to the place on the map. */
   private static Map<Integer, String> links = Map.of();

   private CommissionLinks() {
   }

   private static boolean isMenu(Screen screen) {
      return Skyblock.strip(screen.getTitle().getString()).trim().equals("Commissions");
   }

   static void watch(Screen screen) {
      if (!(screen instanceof AbstractContainerScreen<?> menu) || !isMenu(screen)) return;
      links = Map.of();
      Map<Integer, List<String>> seen = new TreeMap<>();
      ScreenEvents.afterTick(screen).register(s -> {
         if (TunnelMapsFeature.INSTANCE.isEnabled()) update(menu, seen);
      });
      ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> {
         Slot slot = Keys.button(click) == 1 && TunnelMapsFeature.INSTANCE.isEnabled() ? menu.hoveredSlot : null;
         String place = slot == null || isMine(slot) ? null : links.get(slot.getContainerSlot());
         if (place != null) TunnelGuide.choose(place, true);
         return true;
      });
      ScreenEvents.remove(screen).register(s -> links = Map.of());
   }

   private static boolean isMine(Slot slot) {
      return slot.container == Minecraft.getInstance().player.getInventory();
   }

   /** Hypixel fills the menu after it opens, and again when a commission changes. */
   private static void update(AbstractContainerScreen<?> menu, Map<Integer, List<String>> seen) {
      Map<Integer, List<String>> now = new TreeMap<>();
      for (Slot slot : menu.getMenu().slots) {
         if (!isMine(slot) && slot.hasItem()) now.put(slot.getContainerSlot(), ItemData.lore(slot.getItem()));
      }
      if (now.isEmpty() || now.equals(seen)) return;
      seen.clear();
      seen.putAll(now);
      read(now);
   }

   static void read(Map<Integer, List<String>> lore) {
      Map<Integer, String> found = new TreeMap<>();
      lore.forEach((slot, lines) -> {
         String wanted = wanted(lines);
         if (wanted == null) return;
         String place = TunnelGuide.net().find(wanted);
         if (place != null) found.put(slot, place);
         else TunnelMapsFeature.LOGGER.warn("The commission for '{}' isn't on the map", wanted);
      });
      links = found;
      if (!TunnelMapsConfig.get().autoCommission) return;
      if (found.isEmpty()) TunnelGuide.noCommission();
      else TunnelGuide.choose(found.values().iterator().next(), true);
   }

   /** What an unfinished Glacite commission wants you to collect, or null. Glacite and Scrap are everywhere. */
   private static String wanted(List<String> lines) {
      boolean pays = false;
      String what = null;
      for (String formatted : lines) {
         String line = Skyblock.strip(formatted);
         if (line.contains("COMPLETED")) return null;
         pays |= PAYS_GLACITE.matcher(line).find();
         if (what == null) what = collected(line);
      }
      return !pays || what == null || what.contains("Glacite") || what.contains("Scrap") ? null : what;
   }

   /** The last one or two words before "Collector". */
   private static String collected(String line) {
      for (int end = line.indexOf(COLLECTOR); end >= 0; end = line.indexOf(COLLECTOR, end + 1)) {
         int word = wordStart(line, end);
         if (word == end) continue;
         int first = word > 0 && line.charAt(word - 1) == ' ' ? wordStart(line, word - 1) : word;
         return line.substring(first == word - 1 ? word : first, end);
      }
      return null;
   }

   private static int wordStart(String line, int end) {
      while (end > 0 && (line.charAt(end - 1) < 128 && Character.isLetterOrDigit(line.charAt(end - 1)) || line.charAt(end - 1) == '_')) end--;
      return end;
   }

   static void tooltip(ItemStack stack, List<Component> lines) {
      if (links.isEmpty() || !(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> menu) || !isMenu(menu)) return;
      Slot slot = menu.hoveredSlot;
      if (slot != null && slot.getItem() == stack && links.containsKey(slot.getContainerSlot())) lines.add(HINT);
   }
}
