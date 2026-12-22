package com.fluffyaddons.features.arrowhit;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Arrow Hit Sound: swaps the ding you hear when your arrow hits something for a sound you pick, or mutes it. */
public final class ArrowHitSound extends Feature {
   public static final ArrowHitSound INSTANCE = new ArrowHitSound();
   private static final String ID = "arrowhitsound";
   private static final Identifier HIT = Identifier.withDefaultNamespace("entity.arrow.hit_player");
   /** Saved picks are positions in this list: only add at the end, and keep IDS in step. */
   private static final String[] SOUNDS = {
      "Normal ding", "Pling", "Chime", "Bell", "Amethyst", "XP orb", "Level up", "Bit", "Cow bell", "Blaze hurt", "Critical hit",
      "Anvil", "Cat meow", "Item pickup", "Custom ID", "None (mute)"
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
   private static boolean playing;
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

   /** True while this module plays its own sound, which other sound modules leave alone. */
   public static boolean playing() {
      return playing;
   }

   /** Called for every sound about to play; true = the original is dropped. */
   public static boolean intercept(SoundInstance sound) {
      // Relative = a menu-style sound from another module that uses the same ding, not a real hit.
      if (playing || sound == null || !HIT.equals(sound.getIdentifier()) || sound.isRelative() || !INSTANCE.isEnabled()) {
         return false;
      }
      int choice = choice();
      if (choice == MUTE) {
         return true;
      }
      Identifier id = target(choice);
      if (id == null) {
         return false;
      }
      long now = System.currentTimeMillis();
      if (now - INSTANCE.lastPlayed < SAME_SHOT_MS && Opts.b(ID, "oncePerShot", false)) {
         return true;
      }
      INSTANCE.lastPlayed = now;
      play(id);
      return true;
   }

   private static int choice() {
      return Math.max(0, Math.min(IDS.length - 1, Opts.i(ID, "sound", DEFAULT_SOUND)));
   }

   /** The picked sound; null when the custom ID isn't valid. */
   private static Identifier target(int choice) {
      String name = choice == CUSTOM ? Cfg.get().customId.trim().toLowerCase(Locale.ROOT) : IDS[choice];
      Identifier id = name == null ? null : Identifier.tryParse(name);
      return id == null || id.getPath().isEmpty() ? null : id;
   }

   private static void play(Identifier id) {
      float pitch = (float)Opts.n(ID, "pitch", DEFAULT_PITCH);
      float volume = (float)(Opts.n(ID, "volume", 100) / 100.0);
      playing = true;
      try {
         Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(id), pitch, volume));
      } finally {
         playing = false;
      }
   }

   private static void test() {
      Identifier id = target(choice());
      if (id != null) {
         play(id);
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .dropdown("sound", "Sound", SOUNDS, DEFAULT_SOUND)
         .text("Custom sound ID", "block.note_block.pling", 120, () -> Cfg.get().customId, v -> Cfg.get().customId = v)
         .slider("pitch", "Pitch", 0.5, 2.0, 0.1, DEFAULT_PITCH, v -> String.format(Locale.ROOT, "%.1f", v))
         .slider("volume", "Volume", 10, 100, 10, 100, v -> Math.round(v) + "%")
         .toggle("oncePerShot", "One sound per shot (Terminator, multishot)", false)
         .button("Test sound", "Play", ArrowHitSound::test))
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
