package com.fluffyaddons.features.wrapped;

import com.google.gson.Gson;
import com.fluffyaddons.core.FeatureConfig;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** What SkyBlock Wrapped has counted for one Minecraft account: one entry per month, kept forever. */
final class WrappedData {
   private static final Gson GSON = new Gson();

   static final class Drop {
      int count;
      /** Coins it was worth when it dropped; 0 while no price is known. */
      double value;
      /** How many of {@link #count} have no price in {@link #value} yet. */
      int unpriced;
      String key;
      char color = 'f';
   }

   static final class Month {
      /** Day of the month counting started, so a half-counted month says so. */
      int since = 1;
      /** Milliseconds on SkyBlock, per day of the month, per hour of the day and per island. */
      long[] days = new long[31];
      long[] hours = new long[24];
      Map<String, Long> islands = new HashMap<>();
      double earned;
      double spent;
      double biggestGain;
      double[] earnedDays = new double[31];
      Map<String, Drop> drops = new LinkedHashMap<>();
      /** Boss name to bosses killed per tier (I to V). */
      Map<String, int[]> slayers = new LinkedHashMap<>();
      /** "F7", "M5", "E" to runs finished. */
      Map<String, Integer> floors = new HashMap<>();
      int sPlus;
      /** "T5" to runs finished. */
      Map<String, Integer> kuudra = new HashMap<>();
      Map<String, Integer> skillUps = new HashMap<>();
      int commissions;
      int deaths;

      long played() {
         long n = 0L;
         for (long d : this.days) n += d;
         return n;
      }

      int dropCount() {
         int n = 0;
         for (Drop d : this.drops.values()) n += d.count;
         return n;
      }

      double dropValue() {
         double n = 0.0;
         for (Drop d : this.drops.values()) n += d.value;
         return n;
      }

      int bosses() {
         int n = 0;
         for (int[] t : this.slayers.values()) n += sum(t);
         return n;
      }

      static int sum(int[] a) {
         int n = 0;
         for (int v : a) n += v;
         return n;
      }

      static int sum(Map<String, Integer> m) {
         int n = 0;
         for (int v : m.values()) n += v;
         return n;
      }
   }

   /** "2026-12" to that month, oldest first. */
   TreeMap<String, Month> months = new TreeMap<>();
   /** The newest month whose recap was announced in chat. */
   String announced = "";

   private static Path file(String account) {
      return FeatureConfig.dir().resolve("wrapped_" + account + ".json");
   }

   static WrappedData load(String account) {
      Path f = file(account);
      if (!Files.exists(f)) return new WrappedData();
      try {
         WrappedData d = GSON.fromJson(Files.readString(f), WrappedData.class);
         if (d != null && d.months != null) return d;
      } catch (Exception ignored) {
      }
      try {
         // Never write over months of counting because of one bad read.
         Files.move(f, f.resolveSibling(f.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
      } catch (Exception ignored) {
      }
      return new WrappedData();
   }

   /** Written next to the old file and swapped in, so a crash while saving can't lose earlier months. */
   void save(String account) {
      try {
         Files.createDirectories(FeatureConfig.dir());
         Path f = file(account);
         Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
         Files.writeString(tmp, GSON.toJson(this));
         Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
      } catch (Exception ignored) {
      }
   }

   /** Month keys with something in them, newest first. */
   List<String> filled() {
      List<String> out = new ArrayList<>();
      for (String k : this.months.descendingKeySet()) if (this.months.get(k).played() > 0L) out.add(k);
      return out;
   }
}
