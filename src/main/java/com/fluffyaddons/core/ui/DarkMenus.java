package com.fluffyaddons.core.ui;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.features.custominventory.CustomInventory;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.FormattedCharSequence;

/** Light menu titles while a resource pack with dark menus is on (Fluffy Pack marks itself with a file). */
public final class DarkMenus {
   private static final int LABEL = 0xFFD5DEF2;
   private static boolean on;
   private static Style lastDark;
   private static Style lastLight;

   private DarkMenus() {
   }

   public static void register() {
      ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(FluffyAddons.id("dark_menus"),
         (ResourceManagerReloadListener)manager -> on = manager.getResource(FluffyAddons.id("dark_menus.txt")).isPresent());
   }

   /** The game's dark gray label color, swapped for a light one on this pack's menus. */
   public static int color(int color) {
      return on && (color & 0xFFFFFF) == 0x404040 && here() ? LABEL : color;
   }

   /** Servers color some titles dark gray or black themselves; those turn light as well. */
   public static FormattedCharSequence title(FormattedCharSequence text) {
      return !on || !here() ? text : sink -> text.accept((pos, style, point) -> sink.accept(pos, light(style), point));
   }

   private static Style light(Style style) {
      TextColor c = style.getColor();
      if (c == null) {
         return style;
      }
      int v = c.getValue();
      int brightness = (v >> 16 & 255) * 3 + (v >> 8 & 255) * 6 + (v & 255);
      if (brightness > 1000) {
         return style;
      }
      if (style != lastDark) {
         lastDark = style;
         // Dark blue, dark red and the like keep their hue.
         int lift = brightness < 60 || brightness == 850 ? LABEL & 0xFFFFFF : lift(v);
         lastLight = style.withColor(lift);
      }
      return lastLight;
   }

   private static int lift(int v) {
      int r = 110 + (v >> 16 & 255) * 145 / 255;
      int g = 110 + (v >> 8 & 255) * 145 / 255;
      int b = 110 + (v & 255) * 145 / 255;
      return r << 16 | g << 8 | b;
   }

   private static boolean here() {
      Screen s = Minecraft.getInstance().gui.screen();
      return s instanceof AdvancementsScreen
         || s instanceof AbstractContainerScreen<?> && !CustomInventory.active(s) && !CustomInventory.takenOver(s);
   }
}
