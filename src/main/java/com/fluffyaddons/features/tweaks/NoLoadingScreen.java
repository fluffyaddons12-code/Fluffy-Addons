package com.fluffyaddons.features.tweaks;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** No Loading Screen: the world shows right away on an island switch, and fills in as its chunks arrive. */
public final class NoLoadingScreen extends Feature {
   public static final NoLoadingScreen INSTANCE = new NoLoadingScreen();

   private NoLoadingScreen() {
      super("noloadingscreen", "No Loading Screen", "Skips the loading terrain screen when you switch islands or lobbies", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⏩";
   }

   @Override
   public int iconColor() {
      return 0xFF55FFFF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("singleplayer", "Also in singleplayer", false));
   }

   @Override
   public void init() {
   }

   public static boolean skip() {
      return INSTANCE.isEnabled() && (!Minecraft.getInstance().hasSingleplayerServer() || Opts.b(INSTANCE.id, "singleplayer", false));
   }
}
