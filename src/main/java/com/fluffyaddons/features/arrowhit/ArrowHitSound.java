package com.fluffyaddons.features.arrowhit;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ModSounds;
import java.util.Locale;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;

/** Arrow Hit Sound: swaps the ding you hear when your arrow hits something for a sound you pick, or mutes it. */
public final class ArrowHitSound extends Feature {
   public static final ArrowHitSound INSTANCE = new ArrowHitSound();
   private static final String ID = "arrowhitsound";
   private static final Identifier HIT = Identifier.withDefaultNamespace("entity.arrow.hit_player");
   /** Saved picks are positions in this list: only add at the end, and keep IDS in step. */
   private static final String[] SOUNDS = {
      "Normal ding", "Pling", "Chime", "Bell", "Amethyst", "XP orb", "Level up", "Bit", "Cow bell", "Blaze hurt", "Critical hit",
      "Anvil", "Cat meow", "Item pickup", "Custom", "None (mute)"
   };
   private static final String[] IDS = {
      "entity.arrow.hit_player", "block.note_block.pling", "block.note_block.chime", "block.note_block.bell", "block.amethyst_block.chime",
      "entity.experience_orb.pickup", "entity.player.levelup", "block.note_block.bit", "block.note_block.cow_bell", "entity.blaze.hurt",
      "entity.player.attack.crit", "block.anvil.land", "entity.cat.ambient", "entity.item.pickup", null, null
   };
   private static final int CUSTOM = 14;
   private static final int MUTE = 15;
   private static final int DEFAULT_SOUND = 1;
   private static final double DEFAULT_PITCH = 1.5;
   /** Arrows of one shot land within this many milliseconds of each other. */
   private static final long SAME_SHOT_MS = 60L;
   private long lastPlayed;

   private ArrowHitSound() {
      super(ID, "Arrow Hit Sound", "Change (or mute) the ding you hear when your arrow hits", Category.COMBAT, false);
   }

   @Override
   public String icon() {
      return "♪";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAA00;
   }

   @Override
   public void init() {
      Cfg.get();
   }

   /** Called for every sound about to play; true = the original is dropped. */
   public static boolean intercept(SoundInstance sound) {
      // Relative = a menu-style sound from another module that uses the same ding, not a real hit.
      if (sound == null || !HIT.equals(sound.getIdentifier()) || sound.isRelative() || !INSTANCE.isEnabled()) {
         return false;
      }
      int choice = choice();
      if (choice == MUTE) {
         return true;
      }
      long now = System.currentTimeMillis();
      if (now - INSTANCE.lastPlayed < SAME_SHOT_MS && Opts.b(ID, "oncePerShot", false)) {
         return true;
      }
      // A custom sound that isn't one leaves the normal ding.
      if (!play(choice)) {
         return false;
      }
      INSTANCE.lastPlayed = now;
      return true;
   }

   private static int choice() {
      return Math.max(0, Math.min(IDS.length - 1, Opts.i(ID, "sound", DEFAULT_SOUND)));
   }

   private static boolean play(int choice) {
      String name = choice == CUSTOM ? Cfg.get().customId : IDS[choice];
      return name != null && ModSounds.playCustom(name, (float)Opts.n(ID, "pitch", DEFAULT_PITCH), (float)(Opts.n(ID, "volume", 100) / 100.0));
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .dropdown("sound", "Sound", SOUNDS, DEFAULT_SOUND)
         .customSound(() -> Cfg.get().customId, v -> Cfg.get().customId = v)
         .slider("pitch", "Pitch", 0.5, 2.0, 0.1, DEFAULT_PITCH, v -> String.format(Locale.ROOT, "%.1f", v))
         .slider("volume", "Volume", 10, 100, 10, 100, v -> Math.round(v) + "%")
         .toggle("oncePerShot", "One sound per shot (Terminator, multishot)", false)
         .button("Test sound", () -> choice() == CUSTOM ? ModSounds.testLabel(Cfg.get().customId) : choice() == MUTE ? "Muted" : "Play", () -> play(choice())))
         .onSave(() -> Cfg.get().save())
         .onReset(() -> Cfg.get().customId = "");
   }

   public static final class Cfg {
      private static Cfg instance;
      public String customId = "";

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load(ID, Cfg.class, Cfg::new);
            if (instance.customId == null) instance.customId = "";
         }
         return instance;
      }

      void save() {
         JsonConfig.save(ID, this);
      }
   }
}
