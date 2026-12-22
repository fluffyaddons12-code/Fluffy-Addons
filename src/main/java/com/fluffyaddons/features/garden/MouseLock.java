package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.ui.HudMessage;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;

/** Mouse Lock: a key that stops or slows the camera, so a bump of the mouse doesn't ruin your farming angle. */
public final class MouseLock extends Feature {
   public static final MouseLock INSTANCE = new MouseLock();
   private static final String ID = "mouselock";
   private static KeyMapping key;
   private static boolean locked;
   /** Read for every mouse move, so it is worked out ahead of time. */
   private static double factor = 1.0;
   private static boolean held;

   private MouseLock() {
      super(ID, "Mouse Lock", "Locks or slows your camera with a key, or by itself while you hold a farming tool in the Garden", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "⌖";
   }

   @Override
   public int iconColor() {
      return 0xFFFF7B7B;
   }

   public static double factor() {
      return factor;
   }

   private static void set(boolean on, boolean tell) {
      if (locked == on) return;
      locked = on;
      if (tell && Opts.b(ID, "message", true)) HudMessage.show(on ? "§aMouse locked" : "§cMouse unlocked", 1500L);
   }

   @Override
   public void onToggle(boolean on) {
      locked = false;
      factor = 1.0;
   }

   @Override
   public void init() {
      Garden.use(this);
      key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.fluffyaddons.mouselock", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), FluffyAddons.KEY_CATEGORY));
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         boolean pressed = false;
         while (key.consumeClick()) pressed = !pressed;
         if (!this.isEnabled() || mc.player == null) {
            factor = 1.0;
            locked = false;
            return;
         }
         if (pressed) set(!locked, true);
         boolean tool = Garden.here && Garden.crop != null;
         boolean auto = Opts.b(ID, "auto", false) && tool && (!Opts.b(ID, "ground", true) || mc.player.onGround());
         // Swapping to something else always lets go of the camera again.
         if (held && !tool && Opts.b(ID, "release", true)) set(false, true);
         held = tool;
         factor = locked || auto ? Opts.i(ID, "mode", 0) == 0 ? 0.0 : Opts.n(ID, "slow", 10) / 100.0 : 1.0;
      });
      ChatBus.listen((message, overlay) -> {
         if (overlay || !this.isEnabled()) return;
         String text = PlainText.trimmed(message);
         if (locked && (text.startsWith("Teleported you to ") || text.startsWith("Warping"))) set(false, true);
         else if (!locked && Opts.b(ID, "mousemat", false) && text.startsWith("Snapped to squeaky mousemat")) set(true, true);
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.key("Lock key", key)
         .dropdown("mode", "What it does", new String[]{"Lock the camera", "Slow the camera"}, 0)
         .slider("slow", "Speed when slowed", 1, 90, 1, 10, v -> Math.round(v) + "%")
         .toggle("mousemat", "Lock after using the Squeaky Mousemat", false)
         .toggle("release", "Unlock when you put the farming tool away", true)
         .toggle("auto", "Always on with a farming tool in hand", false)
         .toggle("ground", "Not while in the air", true)
         .toggle("message", "Say when it locks", true));
   }
}
