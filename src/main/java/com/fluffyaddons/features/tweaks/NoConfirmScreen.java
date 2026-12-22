package com.fluffyaddons.features.tweaks;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;

/** No Confirm Screen: clicked chat commands run without the "Confirm Command Execution" screen. Links still ask first. */
public final class NoConfirmScreen extends Feature {
   public static final NoConfirmScreen INSTANCE = new NoConfirmScreen();

   private NoConfirmScreen() {
      super("noconfirmscreen", "No Confirm Screen", "Runs the command straight away when you click a chat message, without the confirm screen", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "✔";
   }

   @Override
   public int iconColor() {
      return 0xFF55FF55;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("hypixel", "Only on Hypixel", true));
   }

   @Override
   public void init() {
   }

   public static boolean skip() {
      return INSTANCE.isEnabled() && (!Opts.b(INSTANCE.id, "hypixel", true) || onHypixel());
   }

   private static boolean onHypixel() {
      ServerData server = Minecraft.getInstance().getCurrentServer();
      if (server == null) {
         return false;
      }
      String host = server.ip.toLowerCase(Locale.ROOT).replaceFirst(":\\d+$", "");
      return host.equals("hypixel.net") || host.endsWith(".hypixel.net");
   }
}
