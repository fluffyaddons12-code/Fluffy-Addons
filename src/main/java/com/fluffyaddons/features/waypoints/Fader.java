package com.fluffyaddons.features.waypoints;

import java.util.IdentityHashMap;
import java.util.Map;

/** Lets waypoints fade in and out when you go on to the next one. */
final class Fader {
   private static final long GAP_MS = 1000L;

   private Map<Point, Float> last = Map.of();
   private Map<Point, Float> from = Map.of();
   private Point at;
   private int size = -1;
   private long since;
   private long seen;
   private boolean running;

   /**
    * @param now how strongly each point shows
    * @param at the point you go to
    * @param ms how long it takes
    * @return the same with the fading worked in, also for points that are going away
    */
   Map<Point, Float> step(Map<Point, Float> now, Point at, int size, long ms, long time) {
      if (size != this.size || time - this.seen > GAP_MS) {
         this.running = false;
      } else if (at != this.at) {
         this.from = this.last;
         this.since = time;
         this.running = true;
      }
      this.at = at;
      this.size = size;
      this.seen = time;
      float t = ms <= 0 ? 1 : (float)(time - this.since) / ms;
      if (!this.running || t >= 1) {
         this.running = false;
         this.last = now;
         return now;
      }
      Map<Point, Float> out = new IdentityHashMap<>();
      this.from.forEach((p, v) -> out.put(p, v * (1 - t)));
      now.forEach((p, v) -> out.merge(p, v * t, Float::sum));
      this.last = out;
      return out;
   }
}
