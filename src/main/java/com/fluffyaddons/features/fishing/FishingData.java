package com.fluffyaddons.features.fishing;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/** Everything the fishing trackers keep between games (fishing_trackers.json). */
public final class FishingData {
   /** Sea creature name to {catches, of those Double Hooks, cocooned}. */
   public Map<String, int[]> creatures = new TreeMap<>();
   /** Rare creature or drop to how long it has been. */
   public Map<String, Since> since = new HashMap<>();
   public Treasure treasure = new Treasure();
   public Cores cores = new Cores();
   public Dice dice = new Dice();
   public Profit profit = new Profit();
   /** Tracker id to its view: 0 session, 1 total. */
   public Map<String, Integer> views = new HashMap<>();
   public int mobyDucks;

   /** One "catches since the last" counter. */
   public static final class Since {
      public int catches;
      public long lastAt;
      /** How many times, and the sum of catches it took, for the average. */
      public int times;
      public long sum;
   }

   public static final class Treasure {
      public int good, great, outstanding, dyes;
      /** Junk catches by the same three tiers. */
      public int goodJunk, greatJunk, outstandingJunk;
      /** Catches toward the Treasure Dye meter since the last one. */
      public int meterGood, meterGreat, meterOutstanding;
   }

   public static final class Cores {
      public int creatures, cores;
      public long seconds;
   }

   public static final class Dice {
      /** Rolls, sixes, sevens for the normal dice, then the High Class one. */
      public int[] n = new int[6];
      public double[] profit = new double[2];
   }

   public static final class Profit {
      /** Item id to amount. */
      public Map<String, Integer> items = new HashMap<>();
      public Map<String, Integer> costs = new HashMap<>();
      public long coins, seconds;
      public int catches;

      boolean empty() {
         return this.items.isEmpty() && this.costs.isEmpty() && this.coins == 0 && this.catches == 0;
      }
   }

   void fix() {
      if (this.creatures == null) this.creatures = new TreeMap<>();
      if (this.since == null) this.since = new HashMap<>();
      if (this.treasure == null) this.treasure = new Treasure();
      if (this.cores == null) this.cores = new Cores();
      if (this.dice == null || this.dice.n == null || this.dice.n.length != 6 || this.dice.profit == null || this.dice.profit.length != 2) this.dice = new Dice();
      if (this.profit == null) this.profit = new Profit();
      if (this.profit.items == null) this.profit.items = new HashMap<>();
      if (this.profit.costs == null) this.profit.costs = new HashMap<>();
      if (this.views == null) this.views = new HashMap<>();
   }

   boolean total(String tracker) {
      return this.views.getOrDefault(tracker, 0) == 1;
   }

   void flip(String tracker) {
      this.views.put(tracker, this.total(tracker) ? 0 : 1);
   }
}
