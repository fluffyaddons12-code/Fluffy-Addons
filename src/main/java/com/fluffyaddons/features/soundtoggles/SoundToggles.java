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
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/** Sound Toggles: mute every sound at once, whole groups (blocks, mobs, music...), or single sounds from a searchable list. */
public final class SoundToggles extends Feature {
   public static final SoundToggles INSTANCE = new SoundToggles();
   private static final int MAX_ROWS = 250;
   private static Set<String> mutedCache;
   /** muted() per sound id for the current muted set, so no id/group strings are built for every sound played. */
   private static final java.util.Map<Identifier, Boolean> ID_CACHE = new java.util.concurrent.ConcurrentHashMap<>();
   private static Set<String> idCacheFor;

   private SoundToggles() {
      super("soundtoggles", "Sound Toggles", "Turn Minecraft sounds off all at once, by group, or one by one (with search)", Category.MISC, false);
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

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("soundtoggles", Config.class, Config::new);
            if (instance.muted == null) instance.muted = new ArrayList<>();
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

      private Toggle toggle(String label, String key) {
         Config c = Config.get();
         return new Toggle(label, () -> !c.muted.contains(key), v -> {
            c.muted.remove(key);
            if (!v) {
               c.muted.add(key);
            }
            mutedCache = null;
         });
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         List<Identifier> sounds = allSounds();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Mute ALL sounds", () -> c.muteAll, v -> c.muteAll = v));
         this.rows.add(new Link("Unmute everything", () -> c.muted.size() + " muted", () -> {
            c.muted.clear();
            mutedCache = null;
            this.rebuild();
            return null;
         }));
         this.rows.add(new Header("Groups (on = plays)"));
         Set<String> groups = new TreeSet<>();
         for (Identifier id : sounds) {
            groups.add(group(id));
         }
         for (String g : groups) {
            this.rows.add(this.toggle(g.replace('_', ' '), "group:" + g));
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
               this.rows.add(this.toggle(name, full));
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
