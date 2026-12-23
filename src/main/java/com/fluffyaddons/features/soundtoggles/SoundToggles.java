package com.fluffyaddons.features.soundtoggles;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

/** Sound Toggles: mute or set the volume of every sound at once, whole groups (blocks, mobs, music...), or single sounds from a searchable list. */
public final class SoundToggles extends Feature {
   public static final SoundToggles INSTANCE = new SoundToggles();
   private static final int MAX_ROWS = 250;
   private static Set<String> mutedCache;
   /** muted() per sound id for the current muted set, so no id/group strings are built for every sound played. */
   private static final java.util.Map<Identifier, Boolean> ID_CACHE = new java.util.concurrent.ConcurrentHashMap<>();
   private static Set<String> idCacheFor;
   private static final float MAX_GAIN = 2.0F;
   /** Group volume times own volume per sound id; emptied when a slider moves. */
   private static final java.util.Map<Identifier, Float> GAIN_CACHE = new java.util.concurrent.ConcurrentHashMap<>();

   private SoundToggles() {
      super("soundtoggles", "Sound Toggles", "Turn Minecraft sounds off or set their volume all at once, by group, or one by one (with search)", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "♪";
   }

   @Override
   public int iconColor() {
      return 0xFF7FD8FF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
   }

   private static Set<String> mutedSet() {
      if (mutedCache == null) {
         mutedCache = new HashSet<>(c().muted);
      }
      return mutedCache;
   }

   private static String group(Identifier id) {
      String p = id.getPath();
      int dot = p.indexOf('.');
      String g = dot < 0 ? p : p.substring(0, dot);
      return "minecraft".equals(id.getNamespace()) ? g : id.getNamespace();
   }

   /** True when this sound should not play. */
   public static boolean muted(SoundInstance sound) {
      if (!INSTANCE.isEnabled() || sound == null) {
         return false;
      }
      if (c().muteAll) {
         return true;
      }
      Identifier id = sound.getIdentifier();
      if (id == null) {
         return false;
      }
      Set<String> m = mutedSet();
      if (m.isEmpty()) {
         return false;
      }
      if (m != idCacheFor) {
         ID_CACHE.clear();
         idCacheFor = m;
      }
      Boolean hit = ID_CACHE.get(id);
      if (hit == null) {
         hit = m.contains(id.toString()) || m.contains("group:" + group(id));
         if (ID_CACHE.size() > 4096) {
            ID_CACHE.clear();
         }
         ID_CACHE.put(id, hit);
      }
      return hit;
   }

   /** For the mod's own sounds: they follow "Mute ALL" and their own switches, not the switch of the game sound they use. */
   public static boolean mutesOwn(SoundInstance sound) {
      return INSTANCE.isEnabled() && (c().muteAll || FluffyAddons.MOD_ID.equals(sound.getIdentifier().getNamespace()) && muted(sound));
   }

   /**
    * Times the volume of this sound, at most 2: the sliders for all sounds, its group and itself multiplied. The mod's own
    * sounds ({@code own}) follow the slider for all sounds and their own ones, not those of the game sound they use.
    */
   public static float volume(SoundInstance sound, boolean own) {
      if (!INSTANCE.isEnabled()) {
         return 1.0F;
      }
      Config c = c();
      float all = c.volumeAll / 100.0F;
      Identifier id = sound.getIdentifier();
      if (c.volumes.isEmpty() || id == null || own && !FluffyAddons.MOD_ID.equals(id.getNamespace())) {
         return all;
      }
      Float gain = GAIN_CACHE.get(id);
      if (gain == null) {
         gain = c.volume(id.toString()) / 100.0F * c.volume("group:" + group(id)) / 100.0F;
         if (GAIN_CACHE.size() > 4096) {
            GAIN_CACHE.clear();
         }
         GAIN_CACHE.put(id, gain);
      }
      return Math.min(MAX_GAIN, all * gain);
   }

   /** Call after a volume changed; sounds that are playing follow at once. */
   private static void volumesChanged() {
      GAIN_CACHE.clear();
      Minecraft.getInstance().getSoundManager().refreshCategoryVolume(SoundSource.MASTER);
   }

   /** Every sound the game knows: built-in ones plus resource-pack (server pack) sounds. */
   static List<Identifier> allSounds() {
      Set<Identifier> out = new TreeSet<>();
      out.addAll(BuiltInRegistries.SOUND_EVENT.keySet());
      try {
         out.addAll(Minecraft.getInstance().getSoundManager().getAvailableSounds());
      } catch (Throwable ignored) {
      }
      return new ArrayList<>(out);
   }

   public static final class Config {
      private static Config instance;
      public boolean muteAll = false;
      /** Sound ids ("minecraft:block.stone.break") and groups ("group:block"). */
      public List<String> muted = new ArrayList<>();
      /** Volume of every sound in percent, 0-200. */
      public int volumeAll = 100;
      /** Volume in percent (0-200) by sound id or group, like {@link #muted}; 100 is left out. */
      public Map<String, Integer> volumes = new TreeMap<>();

      int volume(String key) {
         Integer v = this.volumes.get(key);
         return v == null ? 100 : v;
      }

      void volume(String key, int percent) {
         if (percent == 100) {
            this.volumes.remove(key);
         } else {
            this.volumes.put(key, percent);
         }
         volumesChanged();
      }

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("soundtoggles", Config.class, Config::new);
            if (instance.muted == null) instance.muted = new ArrayList<>();
            if (instance.volumes == null) instance.volumes = new TreeMap<>();
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("soundtoggles", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      private String query = "";
      private TextInput search;

      SettingsScreen(Screen parent) {
         super("Sound Toggles", parent);
      }

      private static String pretty(Identifier id) {
         String s = "minecraft".equals(id.getNamespace()) ? id.getPath() : id.toString();
         return s.replace('_', ' ').replace('.', ' ');
      }

      private Row sound(String label, String key) {
         Config c = Config.get();
         return new SwitchSlider(label, () -> !c.muted.contains(key), v -> {
            c.muted.remove(key);
            if (!v) {
               c.muted.add(key);
            }
            mutedCache = null;
         }, 0.0, 200.0, 5.0, () -> c.volume(key), v -> c.volume(key, (int)Math.round(v)), v -> Math.round(v) + "%");
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         List<Identifier> sounds = allSounds();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Mute ALL sounds", () -> c.muteAll, v -> c.muteAll = v));
         this.rows.add(new Slider("Volume of ALL sounds", 0.0, 200.0, 5.0, () -> c.volumeAll, v -> {
            c.volumeAll = (int)Math.round(v);
            volumesChanged();
         }, v -> Math.round(v) + "%"));
         this.rows.add(new Link("Unmute everything", () -> c.muted.size() + " muted", () -> {
            c.muted.clear();
            mutedCache = null;
            this.rebuild();
            return null;
         }));
         this.rows.add(new Link("All volumes back to 100%", () -> (c.volumes.size() + (c.volumeAll == 100 ? 0 : 1)) + " changed", () -> {
            c.volumeAll = 100;
            c.volumes.clear();
            volumesChanged();
            return null;
         }));
         this.rows.add(new Header("Groups (on = plays)"));
         Set<String> groups = new TreeSet<>();
         for (Identifier id : sounds) {
            groups.add(group(id));
         }
         for (String g : groups) {
            this.rows.add(this.sound(g.replace('_', ' '), "group:" + g));
         }
         this.search = new TextInput("Search", "e.g. stone break, villager, rain", 40, () -> this.query, v -> {
            this.query = v;
            this.rebuild();
            this.typing = this.search;
         });
         this.rows.add(new Header("Single sounds (on = plays)"));
         this.rows.add(this.search);
         String[] words = this.query.toLowerCase(Locale.ROOT).trim().split("\\s+");
         int shown = 0;
         int matched = 0;
         for (Identifier id : sounds) {
            String name = pretty(id);
            String full = id.toString();
            boolean ok = true;
            for (String w : words) {
               if (!w.isEmpty() && !name.contains(w) && !full.contains(w)) {
                  ok = false;
                  break;
               }
            }
            if (!ok) {
               continue;
            }
            matched++;
            if (shown < MAX_ROWS) {
               this.rows.add(this.sound(name, full));
               shown++;
            }
         }
         if (matched > shown) {
            this.rows.add(new Header((matched - shown) + " more - type in Search to narrow it down"));
         }
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         mutedCache = null;
         volumesChanged();
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
         mutedCache = null;
      }
   }
}
