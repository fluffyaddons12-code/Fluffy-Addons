package com.fluffyaddons.core.util;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** Runs tasks a number of client ticks later, on the client thread. */
public final class Ticks {
   private static final List<long[]> DUE = new ArrayList<>();
   private static final List<Runnable> TASKS = new ArrayList<>();
   private static long tick;

   private Ticks() {
   }

   public static void register() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         tick++;
         List<Runnable> run;
         synchronized (DUE) {
            if (DUE.isEmpty()) {
               return;
            }
            run = new ArrayList<>();
            Iterator<long[]> d = DUE.iterator();
            Iterator<Runnable> t = TASKS.iterator();
            while (d.hasNext()) {
               long[] due = d.next();
               Runnable r = t.next();
               if (due[0] <= tick) {
                  run.add(r);
                  d.remove();
                  t.remove();
               }
            }
         }
         for (Runnable r : run) {
            try {
               r.run();
            } catch (Throwable ignored) {
            }
         }
      });
   }

   /** Client ticks since the game started; one tick's shared readings are keyed by this. */
   public static long now() {
      return tick;
   }

   public static void later(int ticks, Runnable r) {
      synchronized (DUE) {
         DUE.add(new long[]{tick + Math.max(0, ticks)});
         TASKS.add(r);
      }
   }
}
