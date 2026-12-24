package com.fluffyaddons.core.opts;

import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.FeatureManager;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.ModSounds;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/**
 * The volume (0-200%) and pitch every module with a fixed sound gets at the end of its settings. A module that plays through
 * {@link ModSounds#play(String, SoundEvent, float, float)} needs a line in {@link #SAMPLES}, unless it has sliders of its own.
 */
public final class SoundOptions {
   private static final String VOLUME = "soundVolume";
   private static final String PITCH = "soundPitch";
   public static final double MAX_VOLUME = 200;

   /** What a module's Test button plays, before the sliders. */
   private record Sample(SoundEvent sound, float pitch, float volume) {
   }

   private static final Map<String, Sample> SAMPLES = new HashMap<>();

   static {
      SoundEvent pling = SoundEvents.NOTE_BLOCK_PLING.value();
      add(pling, 1.0F, 1.0F, "sharkcounter", "fishingbests", "revenantslayer", "svenslayer", "voidgloomslayer", "vampireslayer", "rifttime",
         "vampirehelper", "witherdragons", "melodyalert", "firefreeze", "puzzlesolvers", "lividsolver", "contesthelper");
      add(pling, 1.0F, 0.6F, "chatcommands", "arrows", "deployables", "twilightpoison", "lassoalert");
      add(pling, 1.0F, 0.5F, "f7titles");
      add(pling, 0.8F, 0.8F, "godpotion", "serverrestart");
      add(pling, 1.5F, 0.6F, "maxorcrystals");
      add(SoundEvents.ANVIL_LAND, 0.5F, 1.0F, "simonsays");
      add(pling, 0.7F, 1.0F, "farmingfortune", "farmingspeed");
      add(pling, 1.2F, 1.0F, "greenhouse", "pestplots");
      add(pling, 0.8F, 1.0F, "spraydisplay");
      add(pling, 0.9F, 1.0F, "pesttraps");
      add(pling, 1.6F, 1.0F, "vengeance");
      add(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F, 0.7F, "limbotimer");
      add(SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("entity.cat.ambient")), 1.0F, 0.6F, "fallingcats");
      add(SoundEvents.ANVIL_PLACE, 1.0F, 1.0F, "golemhelper");
      add(pling, 0.8F, 0.8F, "gummybear");
      add(pling, 1.5F, 0.7F, "skyblockkick");
      add(pling, 1.2F, 0.6F, "crownofavarice");
      add(pling, 1.6F, 0.6F, "dianaburrows", "axecooldown");
      add(pling, 1.4F, 0.6F, "shardtracker");
      add(pling, 1.4F, 0.8F, "roomalerts", "carrycounter", "partyslayer");
      add(SoundEvents.NOTE_BLOCK_HAT.value(), 1.6F, 0.6F, "breakticks");
      add(pling, 0.6F, 0.9F, "lowhealth");
      add(SoundEvents.PLAYER_LEVELUP, 1.0F, 1.0F, "experimentsolver");
      add(SoundEvents.ITEM_PICKUP, 2.0F, 0.6F, "vanguardgambling", "dungeongambling");
      add(SoundEvents.TOTEM_USE, 1.0F, 0.8F, "rngdroptotem");
      add(pling, 1.6F, 0.8F, "blazeslayer");
      add(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.5F, 1.0F, "abilityalert");
      add(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8F, 1.0F, "scorecalculator");
      add(pling, 0.5F, 1.0F, "fullinventory");
      add(SoundEvents.NOTE_BLOCK_HAT.value(), 1.2F, 0.8F, "mirrorverse");
   }

   private SoundOptions() {
   }

   private static void add(SoundEvent sound, float pitch, float volume, String... modules) {
      for (String m : modules) {
         SAMPLES.put(m, new Sample(sound, pitch, volume));
      }
   }

   /** 1 = as made, 2 = twice as loud. */
   public static float volume(String module) {
      return (float)(Opts.n(module, VOLUME, 100) / 100.0);
   }

   /** 1 = as made. */
   public static float pitch(String module) {
      return (float)Opts.n(module, PITCH, 1.0);
   }

   public static String percent(double v) {
      return Math.round(v) == 0 ? "Off" : Math.round(v) + "%";
   }

   public static String times(double v) {
      return String.format(Locale.ROOT, "%.2fx", v);
   }

   /** The id of the module with this name when it gets the shared sliders, else null. */
   public static String byName(String name) {
      for (Feature f : FeatureManager.all()) {
         if (f.name.equals(name)) {
            return has(f.id) ? f.id : null;
         }
      }
      return null;
   }

   public static boolean has(String module) {
      return SAMPLES.containsKey(module);
   }

   public static Iterable<String> modules() {
      return SAMPLES.keySet();
   }

   public static void rows(FluffyScreen screen, List<FluffyScreen.Row> rows, String module) {
      Sample s = SAMPLES.get(module);
      rows.add(screen.new Header("Sound volume and pitch"));
      rows.add(screen.new Slider("Sound volume", 0, MAX_VOLUME, 5, () -> Opts.n(module, VOLUME, 100), v -> Opts.get().nums.put(module + "." + VOLUME, v), SoundOptions::percent));
      rows.add(pitchRow(screen, module));
      rows.add(screen.new Link("Test sound", () -> volume(module) <= 0F ? "Off" : "Play", () -> {
         ModSounds.play(module, s.sound, s.pitch, s.volume);
         return null;
      }));
   }

   /** Only the pitch, for a module that has its own volume slider. */
   public static FluffyScreen.Row pitchRow(FluffyScreen screen, String module) {
      return screen.new Slider("Sound pitch", 0.5, 2.0, 0.05, () -> pitch(module), v -> Opts.get().nums.put(module + "." + PITCH, v), SoundOptions::times);
   }

   public static void save() {
      Opts.save();
   }

   public static void reset(String module) {
      Opts.get().nums.remove(module + "." + VOLUME);
      Opts.get().nums.remove(module + "." + PITCH);
   }
}
