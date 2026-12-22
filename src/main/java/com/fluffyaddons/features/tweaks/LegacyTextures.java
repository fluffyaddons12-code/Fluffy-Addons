package com.fluffyaddons.features.tweaks;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.features.packdisabler.PackDisabler;
import net.minecraft.client.gui.screens.Screen;

/**
 * Legacy Textures: the classic item look of {@link PackDisabler}, with the SkyBlock pack still loaded.
 * Items kept on the new look in the Pack Disabler settings stay new here too.
 */
public final class LegacyTextures extends Feature {
   public static final LegacyTextures INSTANCE = new LegacyTextures();

   private LegacyTextures() {
      super("legacytextures", "Legacy Textures", "Gives SkyBlock items their old vanilla look while keeping Hypixel's resource pack", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "⚔";
   }

   @Override
   public int iconColor() {
      return 0xFFC9BCFB;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .toggle("tooltips", "Old tooltip frames", true));
   }

   @Override
   public void init() {
      if (this.isEnabled()) {
         PackDisabler.loadItems();
      }
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (enabled) {
         PackDisabler.loadItems();
      }
   }

   public static boolean tooltips() {
      return INSTANCE.isEnabled() && Opts.b(INSTANCE.id, "tooltips", true);
   }
}
