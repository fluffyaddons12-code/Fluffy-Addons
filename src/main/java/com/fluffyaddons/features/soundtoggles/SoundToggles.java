package com.fluffyaddons.features.soundtoggles;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.Ui;
import com.fluffyaddons.core.util.ModSounds;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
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

   /** A sound played from the list: it is heard however the switches are set, at the volume given here. */
   private static final class Preview extends SimpleSoundInstance implements ModSounds.Tuned {
      private final float gain;

      Preview(Identifier id, float gain) {
         super(id, SoundSource.MASTER, 1.0F, 1.0F, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0.0, 0.0, 0.0, true);
         this.gain = gain;
      }

      @Override
      public float gain() {
         return this.gain;
      }
   }

   /** The preview that was started last; only one plays at a time. */
   private static Preview preview;

   private static boolean previewing(Identifier id) {
      return preview != null && preview.getIdentifier().equals(id) && Minecraft.getInstance().getSoundManager().isActive(preview);
   }

   private static void stopPreview() {
      if (preview != null) {
         Minecraft.getInstance().getSoundManager().stop(preview);
         preview = null;
      }
   }

   /** Plays the sound, or stops it if it is playing. It uses the sliders' volume, or 100% when that would be silent. */
   private static void togglePreview(Identifier id) {
      boolean stop = previewing(id);
      stopPreview();
      if (stop) {
         return;
      }
      Config c = c();
      float gain = INSTANCE.isEnabled() ? c.volumeAll / 100.0F * c.volume(id.toString()) / 100.0F * c.volume("group:" + group(id)) / 100.0F : 1.0F;
      preview = new Preview(id, gain <= 0.0F ? 1.0F : Math.min(MAX_GAIN, gain));
      ModSounds.play(preview);
   }

   /** For the mod's own sounds: they follow "Mute ALL" and their own switches, not the switch of the game sound they use. */
   public static boolean mutesOwn(SoundInstance sound) {
      return !(sound instanceof Preview) && INSTANCE.isEnabled() && (c().muteAll || FluffyAddons.MOD_ID.equals(sound.getIdentifier().getNamespace()) && muted(sound));
   }

   /**
    * Times the volume of this sound, at most 2: the sliders for all sounds, its group and itself multiplied. The mod's own
    * sounds ({@code own}) follow the slider for all sounds and their own ones, not those of the game sound they use.
    */
   public static float volume(SoundInstance sound, boolean own) {
      if (!INSTANCE.isEnabled() || sound instanceof Preview) {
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

      /** Switch and volume of a group, or of one sound ({@code play} set), which also gets a play button. */
      private final class SoundRow extends SwitchSlider {
         private static final int BUTTON = 14;
         private final Identifier play;

         SoundRow(String label, String key, Identifier play) {
            super(label, () -> !Config.get().muted.contains(key), v -> {
               List<String> muted = Config.get().muted;
               muted.remove(key);
               if (!v) {
                  muted.add(key);
               }
               mutedCache = null;
            }, 0.0, 200.0, 5.0, () -> Config.get().volume(key), v -> Config.get().volume(key, (int)Math.round(v)), v -> Math.round(v) + "%");
            this.play = play;
         }

         private int buttonX() {
            return this.x + this.w - 8 - Theme.SWITCH_W - 6 - BUTTON;
         }

         @Override
         protected int endSpace() {
            return super.endSpace() + (this.play == null ? 0 : BUTTON + 6);
         }

         @Override
         protected void click(double mx, double my) {
            if (this.play != null && my < this.y + 16 && mx >= this.buttonX() - 2 && mx < this.buttonX() + BUTTON + 2) {
               togglePreview(this.play);
            } else {
               super.click(mx, my);
            }
         }

         @Override
         protected void draw(GuiGraphicsExtractor g) {
            super.draw(g);
            if (this.play != null) {
               boolean on = previewing(this.play);
               Ui.iconButton(g, this.buttonX(), this.y + 2, BUTTON, on ? PixelIcons.STOP : PixelIcons.PLAY, on, true);
            }
         }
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
            this.rows.add(new SoundRow(g.replace('_', ' '), "group:" + g, null));
         }
         this.search = new TextInput("Search", "e.g. stone break, villager, rain", 40, () -> this.query, v -> {
            this.query = v;
            this.rebuild();
            this.typing = this.search;
         });
         this.rows.add(new Header("Single sounds (on = plays, arrow = listen)"));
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
               this.rows.add(new SoundRow(name, full, id));
               shown++;
            }
         }
         if (matched > shown) {
            this.rows.add(new Header((matched - shown) + " more - type in Search to narrow it down"));
         }
      }

      @Override
      protected void closed() {
         stopPreview();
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
