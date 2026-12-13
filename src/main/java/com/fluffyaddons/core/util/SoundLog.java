package com.fluffyaddons.core.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;

/** Which sounds played recently (id, how often, when last), so settings screens can offer "mute what you just heard". */
public final class SoundLog {
   public record Heard(String id, int count, long lastAt, boolean world) {
   }

   private static final int MAX = 64;
   private static final Map<String, long[]> HEARD = new LinkedHashMap<>(MAX, 0.75F, true) {
      @Override
      protected boolean removeEldestEntry(Map.Entry<String, long[]> e) {
         return this.size() > MAX;
      }
   };

   private SoundLog() {
   }

   public static void record(SoundInstance sound) {
      if (sound == null) {
         return;
      }
      Identifier id = sound.getIdentifier();
      if (id == null) {
         return;
      }
      long now = System.currentTimeMillis();
      synchronized (HEARD) {
         long[] v = HEARD.computeIfAbsent(id.toString(), k -> new long[3]);
         if (now - v[1] > 60_000L) {
            v[0] = 0L;
         }
         v[0]++;
         v[1] = now;
         v[2] = sound.isRelative() ? 0L : 1L;
      }
   }

   /** Sounds heard in the last windowMs, most recent first. */
   public static List<Heard> recent(long windowMs, boolean worldOnly) {
      long now = System.currentTimeMillis();
      List<Heard> out = new ArrayList<>();
      synchronized (HEARD) {
         for (Map.Entry<String, long[]> e : HEARD.entrySet()) {
            long[] v = e.getValue();
            if (now - v[1] <= windowMs && (!worldOnly || v[2] == 1L)) {
               out.add(new Heard(e.getKey(), (int)v[0], v[1], v[2] == 1L));
            }
         }
      }
      out.sort((a, b) -> Long.compare(b.lastAt(), a.lastAt()));
      return out;
   }
}
