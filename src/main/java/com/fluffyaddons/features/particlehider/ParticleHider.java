package com.fluffyaddons.features.particlehider;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/** Particle Hider: stop drawing every particle, or pick particles one by one (with a search bar). */
public final class ParticleHider extends Feature {
   public static final ParticleHider INSTANCE = new ParticleHider();
   private static Set<String> hiddenCache;
   /** hidden() per particle type for the current hidden set, so no id string is built for every particle spawned. */
   private static final java.util.Map<ParticleType<?>, Boolean> TYPE_CACHE = new java.util.concurrent.ConcurrentHashMap<>();
   private static Set<String> typeCacheFor;

   private ParticleHider() {
      super("particlehider", "Particle Hider", "Hide all particles, or choose which ones to hide (with search)", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "✺";
   }

   @Override
   public int iconColor() {
      return 0xFFFFC0E0;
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

   /** True when this particle type should not be created. */
   public static boolean hidden(ParticleType<?> type) {
      if (!INSTANCE.isEnabled()) {
         return false;
      }
      Config c = c();
      if (c.hideAll) {
         return true;
      }
      Set<String> set = hiddenSet();
      if (set != typeCacheFor) {
         TYPE_CACHE.clear();
         typeCacheFor = set;
      }
      Boolean hide = TYPE_CACHE.get(type);
      if (hide == null) {
         Identifier id = BuiltInRegistries.PARTICLE_TYPE.getKey(type);
         hide = id != null && set.contains(id.toString());
         TYPE_CACHE.put(type, hide);
      }
      return hide;
   }

   public static boolean hideAll() {
      return INSTANCE.isEnabled() && c().hideAll;
   }

   /** Block-breaking bits are made directly, not through a particle type: they follow the "block" entry. */
   public static boolean hideBlockBits() {
      return INSTANCE.isEnabled() && (c().hideAll || hiddenSet().contains("minecraft:block"));
   }

   private static Set<String> hiddenSet() {
      if (hiddenCache == null) {
         hiddenCache = new HashSet<>(c().hidden);
      }
      return hiddenCache;
   }

   static List<String> allTypes() {
      List<String> out = new ArrayList<>();
      for (Identifier id : BuiltInRegistries.PARTICLE_TYPE.keySet()) {
         out.add(id.toString());
      }
      out.sort(String::compareTo);
      return out;
   }

   public static final class Config {
      private static Config instance;
      public boolean hideAll = false;
      public List<String> hidden = new ArrayList<>();

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("particlehider", Config.class, Config::new);
            if (instance.hidden == null) instance.hidden = new ArrayList<>();
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("particlehider", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      private String query = "";
      private TextInput search;

      SettingsScreen(Screen parent) {
         super("Particle Hider", parent);
      }

      private static String pretty(String id) {
         String s = id.startsWith("minecraft:") ? id.substring(10) : id;
         return s.replace('_', ' ');
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Hide ALL particles", () -> c.hideAll, v -> c.hideAll = v));
         this.search = new TextInput("Search", "type to filter", 32, () -> this.query, v -> {
            this.query = v;
            this.rebuild();
            this.typing = this.search;
         });
         this.rows.add(this.search);
         this.rows.add(new Link("Show all / hide none", () -> c.hidden.size() + " hidden", () -> {
            c.hidden.clear();
            hiddenCache = null;
            this.rebuild();
            return null;
         }));
         this.rows.add(new Header("Particles (on = shown)"));
         String q = this.query.toLowerCase(Locale.ROOT).trim();
         for (String id : allTypes()) {
            String name = pretty(id);
            if (!q.isEmpty() && !name.contains(q) && !id.contains(q)) {
               continue;
            }
            this.rows.add(new Toggle(name, () -> !c.hidden.contains(id), v -> {
               c.hidden.remove(id);
               if (!v) {
                  c.hidden.add(id);
               }
               hiddenCache = null;
            }));
         }
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         hiddenCache = null;
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
         hiddenCache = null;
      }
   }
}
