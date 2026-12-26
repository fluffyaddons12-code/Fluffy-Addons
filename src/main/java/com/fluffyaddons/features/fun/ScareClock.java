package com.fluffyaddons.features.fun;

import java.util.function.IntUnaryOperator;

final class ScareClock {
   static final long SECOND = 1_000_000_000L;
   // 14 frames stretched to the full 74,880-sample audio clip.
   static final long DURATION = 74_880L * SECOND / 44_100L;
   private long last, accumulated, started;
   private boolean tracking, playing;

   boolean advance(long now, int denominator, IntUnaryOperator nextInt) {
      if (!tracking) {
         tracking = true;
         last = now;
         return false;
      }
      long delta = now - last;
      last = now;
      // Do not replay missed seconds after a stall or a suspended machine.
      if (delta < 0 || delta > 2 * SECOND) return false;
      accumulated += delta;
      boolean start = false;
      while (accumulated >= SECOND) {
         accumulated -= SECOND;
         if (nextInt.applyAsInt(denominator) == 0 && frame(now) < 0) {
            started = now;
            playing = true;
            start = true;
         }
      }
      return start;
   }

   int frame(long now) {
      long elapsed = now - started;
      if (!playing || elapsed < 0 || elapsed >= DURATION) return -1;
      return (int)(elapsed * 14 / DURATION);
   }

   void pause() {
      tracking = false;
      playing = false;
   }

   void reset() {
      pause();
      accumulated = 0;
   }
}
