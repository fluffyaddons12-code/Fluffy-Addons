package com.fluffyaddons.features.tunnelmaps;

import com.fluffyaddons.core.util.Skyblock;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import net.minecraft.world.phys.Vec3;

/**
 * The walkable Glacite Tunnels: numbered points, some with a name, and what it costs to walk from one to the next. A name can
 * stand at many points (every Ruby spot has the same one).
 */
final class TunnelNet {
   /** Gemstones in the order the list shows them. */
   private static final String[] GEMS = {"Aquamarine", "Onyx", "Citrine", "Peridot", "Ruby", "Amethyst", "Jade", "Sapphire", "Amber", "Topaz"};
   /** The first few stand above the rest, each group in the order of the map. */
   private static final int UPPER_GEMS = 4;

   final Vec3[] at;
   final String[] name;
   private final int[][] to;
   private final double[][] cost;
   /** Every name with its points. */
   final Map<String, int[]> places = new LinkedHashMap<>();
   final List<String> fairies = new ArrayList<>(), gems = new ArrayList<>(), others = new ArrayList<>();
   /** The base camp's campfire, or -1. */
   int campfire = -1;

   TunnelNet(JsonObject file) {
      int n = file.size();
      this.at = new Vec3[n];
      this.name = new String[n];
      this.to = new int[n][];
      this.cost = new double[n][];
      Map<String, Integer> number = new HashMap<>();
      for (String key : file.keySet()) number.put(key, number.size());
      for (Map.Entry<String, JsonElement> e : file.entrySet()) this.read(number.get(e.getKey()), e.getValue().getAsJsonObject(), number);
      this.sort();
   }

   private void read(int i, JsonObject point, Map<String, Integer> number) {
      String[] xyz = point.get("Position").getAsString().split(":");
      this.at[i] = new Vec3(Double.parseDouble(xyz[0]), Double.parseDouble(xyz[1]), Double.parseDouble(xyz[2]));
      if (point.get("Name") instanceof JsonElement e && !e.isJsonNull()) {
         this.name[i] = e.getAsString();
         int[] same = this.places.getOrDefault(this.name[i], new int[0]);
         same = Arrays.copyOf(same, same.length + 1);
         same[same.length - 1] = i;
         this.places.put(this.name[i], same);
      }
      JsonObject ways = point.has("Neighbours") ? point.getAsJsonObject("Neighbours") : new JsonObject();
      this.to[i] = ways.keySet().stream().filter(number::containsKey).mapToInt(number::get).toArray();
      this.cost[i] = ways.entrySet().stream().filter(e -> number.containsKey(e.getKey())).mapToDouble(e -> e.getValue().getAsDouble()).toArray();
   }

   private void sort() {
      List<String> lower = new ArrayList<>();
      this.places.forEach((full, points) -> {
         int gem = 0;
         while (gem < GEMS.length && !full.contains(GEMS[gem])) gem++;
         if (full.contains("Campfire")) this.campfire = points[0];
         else if (full.contains("Fairy")) this.fairies.add(full);
         else if (gem < GEMS.length) (gem < UPPER_GEMS ? this.gems : lower).add(full);
         else if (full.indexOf('§') >= 0) this.others.add(full); // names without a colour are people, doors and areas
      });
      this.gems.addAll(lower);
   }

   /** The full (coloured) name of what a commission calls "Ruby Gemstone", or null if it isn't on the map. */
   String find(String words) {
      String want = words.toUpperCase(Locale.ROOT);
      for (String full : this.places.keySet()) {
         if (Skyblock.strip(full).toUpperCase(Locale.ROOT).contains(want)) return full;
      }
      return null;
   }

   int nearest(double x, double y, double z) {
      int best = -1;
      double least = Double.MAX_VALUE;
      for (int i = 0; i < this.at.length; i++) {
         double d = this.at[i].distanceToSqr(x, y, z);
         if (d < least) {
            least = d;
            best = i;
         }
      }
      return best;
   }

   /** The way to everywhere from one point, worked out once for all destinations. */
   final class Ways {
      final int from;
      /** Walking distance to each point; infinite where no way leads. */
      final double[] distance;
      private final int[] before;

      private record Visit(int point, double distance) {
      }

      Ways(int from) {
         int n = TunnelNet.this.at.length;
         this.from = from;
         this.distance = new double[n];
         this.before = new int[n];
         Arrays.fill(this.distance, Double.POSITIVE_INFINITY);
         Arrays.fill(this.before, -1);
         PriorityQueue<Visit> open = new PriorityQueue<>((a, b) -> Double.compare(a.distance, b.distance));
         this.distance[from] = 0.0;
         for (Visit v = new Visit(from, 0.0); v != null; v = open.poll()) {
            if (v.distance > this.distance[v.point]) continue;
            int[] next = TunnelNet.this.to[v.point];
            for (int k = 0; k < next.length; k++) {
               double d = v.distance + TunnelNet.this.cost[v.point][k];
               if (d >= this.distance[next[k]]) continue;
               this.distance[next[k]] = d;
               this.before[next[k]] = v.point;
               open.add(new Visit(next[k], d));
            }
         }
      }

      /** The points from here to there, both included. */
      int[] to(int goal) {
         int steps = 1;
         for (int p = goal; p != this.from; p = this.before[p]) steps++;
         int[] out = new int[steps];
         for (int p = goal; steps > 0; p = this.before[p]) out[--steps] = p;
         return out;
      }
   }
}
