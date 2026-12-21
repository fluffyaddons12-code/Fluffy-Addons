package com.fluffyaddons.features.diana;

import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** The sounds you can pick for an alert, with pitch, volume and a test button. */
public final class DianaSounds {
   public static final int PLING = 0;
   public static final int ORB = 1;
   public static final int LEVEL = 2;
   public static final int BELL = 3;
   public static final int NONE = 12;
   private static final String[] NAMES = {
      "Pling", "XP orb", "Level up", "Bell", "Chime", "Amethyst", "Firework", "Anvil", "Totem", "Raid horn", "Dragon growl", "Wither spawn", "None"
   };
   private static final SoundEvent[] SOUNDS = {
      SoundEvents.NOTE_BLOCK_PLING.value(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundEvents.PLAYER_LEVELUP, SoundEvents.BELL_BLOCK,
      SoundEvents.NOTE_BLOCK_CHIME.value(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundEvents.ANVIL_LAND,
      SoundEvents.TOTEM_USE, SoundEvents.RAID_HORN.value(), SoundEvents.ENDER_DRAGON_GROWL, SoundEvents.WITHER_SPAWN, null
   };

   private DianaSounds() {
   }

   public static void play(String module, String key, int def, double pitch) {
      SoundEvent s = SOUNDS[Math.max(0, Math.min(SOUNDS.length - 1, Opts.i(module, key, def)))];
      if (s == null) return;
      float p = (float)Opts.n(module, key + "Pitch", pitch);
      float v = (float)(Opts.n(module, key + "Volume", 100) / 100.0);
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> mc.getSoundManager().play(SimpleSoundInstance.forUI(s, p, v)));
   }

   public static void options(OptsScreen s, String module, String key, String label, int def, double pitch) {
      s.dropdown(key, label, NAMES, def)
         .slider(key + "Pitch", label + " pitch", 0.5, 2.0, 0.1, pitch, v -> String.format(Locale.ROOT, "%.1f", v))
         .slider(key + "Volume", label + " volume", 10, 100, 10, 100, v -> Math.round(v) + "%")
         .button("Test " + label.toLowerCase(Locale.ROOT), "Play", () -> play(module, key, def, pitch));
   }
}
