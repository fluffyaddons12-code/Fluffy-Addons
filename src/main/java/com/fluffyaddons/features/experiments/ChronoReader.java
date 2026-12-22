package com.fluffyaddons.features.experiments;

import java.util.ArrayList;
import java.util.List;

/**
 * Works out the Chronomatron order from single slot updates, in the order the server sent them. The menu shows the
 * whole order again every round with one new colour at the end, and says the round (= length of the order) at the top.
 * Reading updates one by one matters: a colour can go dark and light up again between two client ticks.
 */
final class ChronoReader {
   private static final int SLOTS = 54;
   /** Colour lit in each slot, or null. */
   private final String[] lit = new String[SLOTS];
   /** The order known so far. */
   private final List<String> order = new ArrayList<>();
   /** Colours flashed since this round's showing began. */
   private final List<String> shown = new ArrayList<>();
   /** A colour that lit up in the same tick as, but just before, the start of this showing. */
   private String early;
   private String lastTimerFlash;
   private long lastTimerFlashTick = -1;
   private boolean showing = true;
   private boolean ready;
   private int round;
   private int done;

   void reset() {
      java.util.Arrays.fill(this.lit, null);
      this.order.clear();
      this.shown.clear();
      this.early = null;
      this.lastTimerFlash = null;
      this.lastTimerFlashTick = -1;
      this.showing = true;
      this.ready = false;
      this.round = 0;
      this.done = 0;
   }

   /** A board slot changed; colour is null when it is not lit. */
   void slot(int slot, String colour, long tick) {
      String old = this.lit[slot];
      if (java.util.Objects.equals(old, colour)) return;
      this.lit[slot] = null;
      // several slots share a colour: only the first one to light is a new flash
      boolean flash = colour != null && !java.util.Arrays.asList(this.lit).contains(colour);
      this.lit[slot] = colour;
      if (!flash) return;
      if (this.showing) {
         this.shown.add(colour);
      } else {
         this.lastTimerFlash = colour;
         this.lastTimerFlashTick = tick;
         // the timer started before the new colour was shown
         if (this.ready && this.done == 0 && this.order.size() < this.round) this.order.add(colour);
      }
   }

   void showing(boolean now, long tick) {
      if (now == this.showing) return;
      this.showing = now;
      if (now) {
         this.shown.clear();
         this.early = this.lastTimerFlashTick == tick ? this.lastTimerFlash : null;
         this.ready = false;
      }
   }

   void round(int n) {
      this.round = n;
   }

   /** Call once per tick. True when the player's turn has just begun. */
   boolean turnStarted() {
      if (this.showing || this.ready) return false;
      this.ready = true;
      this.done = 0;
      this.solve();
      return true;
   }

   private void solve() {
      int n = this.shown.size();
      if (n == 0) return;
      if (n != this.round) {
         if (this.early != null && n + 1 == this.round) {
            this.shown.add(0, this.early);
         } else if (!this.order.isEmpty()) {
            boolean continues = n > this.order.size() && this.shown.subList(0, this.order.size()).equals(this.order);
            if (!continues) {
               // a flash was missed or is extra: the earlier rounds are still right, only the last colour is new
               if (!this.shown.equals(this.order)) this.order.add(this.shown.get(n - 1));
               return;
            }
         }
      }
      this.order.clear();
      this.order.addAll(this.shown);
   }

   boolean playerTurn() {
      return this.ready && !this.showing;
   }

   /** The colour to click now (ahead = 0) or after that, or null when not known. */
   String next(int ahead) {
      int i = this.done + ahead;
      return this.playerTurn() && i < this.order.size() ? this.order.get(i) : null;
   }

   void clicked() {
      this.done++;
   }
}
