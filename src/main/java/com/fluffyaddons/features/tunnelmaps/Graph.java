package com.fluffyaddons.features.tunnelmaps;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Map.Entry;
import net.minecraft.world.phys.Vec3;

public final class Graph {
   public final List<Graph.Node> nodes = new ArrayList<>();

   public static Graph parse(String json) {
      JsonObject root = JsonParser.parseString(json).getAsJsonObject();
      Graph g = new Graph();
      Map<String, Graph.Node> byId = new HashMap<>();

      for (Entry<String, JsonElement> e : root.entrySet()) {
         JsonObject o = e.getValue().getAsJsonObject();
         String[] p = o.get("Position").getAsString().split(":");
         Vec3 pos = new Vec3(Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]));
         String name = o.has("Name") && !o.get("Name").isJsonNull() ? o.get("Name").getAsString() : null;
         Graph.Node n = new Graph.Node(Integer.parseInt(e.getKey()), pos, name);
         byId.put(e.getKey(), n);
         g.nodes.add(n);
      }

      for (Entry<String, JsonElement> e : root.entrySet()) {
         JsonObject o = e.getValue().getAsJsonObject();
         if (o.has("Neighbours")) {
            Graph.Node n = byId.get(e.getKey());

            for (Entry<String, JsonElement> nb : o.getAsJsonObject("Neighbours").entrySet()) {
               Graph.Node other = byId.get(nb.getKey());
               if (other != null) {
                  n.neighbours.put(other, nb.getValue().getAsDouble());
               }
            }
         }
      }

      return g;
   }

   public Graph.Node nearest(Vec3 p) {
      Graph.Node best = null;
      double bd = Double.MAX_VALUE;

      for (Graph.Node n : this.nodes) {
         double d = n.distanceSq(p);
         if (d < bd) {
            bd = d;
            best = n;
         }
      }

      return best;
   }

   public static Graph.Path shortestPath(Graph.Node start, Graph.Node end) {
      Map<Graph.Node, Double> dist = new HashMap<>();
      Map<Graph.Node, Graph.Node> prev = new HashMap<>();
      PriorityQueue<Entry<Graph.Node, Double>> queue = new PriorityQueue<>(Entry.comparingByValue());
      dist.put(start, 0.0);
      queue.add(Map.entry(start, 0.0));

      while (!queue.isEmpty()) {
         Entry<Graph.Node, Double> cur = queue.poll();
         Graph.Node n = cur.getKey();
         double d = cur.getValue();
         if (!(d > dist.getOrDefault(n, Double.MAX_VALUE))) {
            if (n == end) {
               break;
            }

            for (Entry<Graph.Node, Double> e : n.neighbours.entrySet()) {
               double nd = d + e.getValue();
               if (nd < dist.getOrDefault(e.getKey(), Double.MAX_VALUE)) {
                  dist.put(e.getKey(), nd);
                  prev.put(e.getKey(), n);
                  queue.add(Map.entry(e.getKey(), nd));
               }
            }
         }
      }

      if (!dist.containsKey(end)) {
         return null;
      } else {
         LinkedList<Graph.Node> path = new LinkedList<>();

         for (Graph.Node n = end; n != null; n = prev.get(n)) {
            path.addFirst(n);
         }

         return new Graph.Path(new ArrayList<>(path), dist.get(end));
      }
   }

   public static double shortestDistance(Graph.Node a, Graph.Node b) {
      Graph.Path p = shortestPath(a, b);
      return p == null ? Double.MAX_VALUE : p.distance();
   }

   public static String clean(String s) {
      return com.fluffyaddons.core.util.Skyblock.strip(s);
   }

   public static char firstColorCode(String s) {
      if (s == null) {
         return '\u0000';
      } else {
         for (int i = 0; i + 1 < s.length(); i++) {
            if (s.charAt(i) == 167) {
               char c = Character.toLowerCase(s.charAt(i + 1));
               if (c >= '0' && c <= '9' || c >= 'a' && c <= 'f') {
                  return c;
               }
            }
         }

         return '\u0000';
      }
   }

   public static final class Node {
      public final int id;
      public final Vec3 pos;
      public final String name;
      public final Map<Graph.Node, Double> neighbours = new LinkedHashMap<>();

      Node(int id, Vec3 pos, String name) {
         this.id = id;
         this.pos = pos;
         this.name = name;
      }

      public double distanceSq(Vec3 p) {
         return this.pos.distanceToSqr(p);
      }

      @Override
      public String toString() {
         return this.name != null ? this.name : "#" + this.id;
      }
   }

   public record Path(List<Graph.Node> nodes, double distance) {
   }
}
