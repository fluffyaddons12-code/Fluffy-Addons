package com.fluffyaddons.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/** Stores which features are on, in config/fluffyaddons/features.json. */
public final class FeatureConfig {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static FeatureConfig instance;
   /** Marker key: set once the file follows "everything off unless saved on". */
   private static final String DEFAULTS_OFF = "_defaultsOff";
   private final Map<String, Boolean> enabled = new LinkedHashMap<>();

   public static Path dir() {
      return FabricLoader.getInstance().getConfigDir().resolve("fluffyaddons");
   }

   private static Path file() {
      return dir().resolve("features.json");
   }

   /** Goes up with every switch, so a module can remember its own state: it is asked thousands of times a second. */
   static volatile int changes = 1;

   public static FeatureConfig get() {
      if (instance == null) {
         instance = new FeatureConfig();
         try {
            if (Files.exists(file())) {
               Map<String, Boolean> m = GSON.fromJson(Files.readString(file()), new TypeToken<Map<String, Boolean>>() {}.getType());
               if (m != null) {
                  instance.enabled.putAll(m);
               }
            }
         } catch (Exception ignored) {
         }
      }
      return instance;
   }

   /** Whether this module was ever turned on or off here. */
   public boolean knows(String id) {
      return this.enabled.containsKey(id);
   }

   public boolean isEnabled(String id) {
      return this.enabled.getOrDefault(id, false);
   }

   /** Goes up whenever a module is turned on or off. */
   public static int version() {
      return changes;
   }

   /**
    * Fresh installs start with every module off. Configs written before that change get each
    * unsaved module pinned to its old default once, so existing users see no change.
    */
   void migrateDefaults(Iterable<Feature> features) {
      if (this.enabled.containsKey(DEFAULTS_OFF)) {
         return;
      }
      boolean legacy = Files.exists(file());
      if (legacy) {
         for (Feature f : features) {
            this.enabled.putIfAbsent(f.id, f.enabledByDefault());
         }
      }
      this.enabled.put(DEFAULTS_OFF, true);
      changes++;
      this.save();
   }

   public void setEnabled(String id, boolean value) {
      this.enabled.put(id, value);
      changes++;
      this.save();
   }

   public void save() {
      try {
         Files.createDirectories(dir());
         Files.writeString(file(), GSON.toJson(this.enabled));
      } catch (Exception ignored) {
      }
   }
}
