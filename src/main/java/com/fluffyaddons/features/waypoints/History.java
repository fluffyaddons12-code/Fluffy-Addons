package com.fluffyaddons.features.waypoints;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/** Undo and redo in the route editor. */
final class History {
   private static final int MOST = 100;
   private static final long TOGETHER_MS = 1500;

   /** A route's content at one moment. */
   private record State(String name, List<Point> points, Route.Colors colors, int single, int start, int end, boolean all, boolean skipAhead,
                        double radius, String radiusFrom) {
      static State of(Route r) {
         return new State(r.name, r.points().stream().map(Point::copy).toList(), r.colors, r.single, r.start, r.end, r.all, r.skipAhead, r.radius(), r.radiusFrom);
      }

      void put(Route r) {
         r.name = this.name;
         r.colors = this.colors;
         r.single = this.single;
         r.start = this.start;
         r.end = this.end;
         r.all = this.all;
         r.skipAhead = this.skipAhead;
         r.radius(this.radius);
         r.radiusFrom = this.radiusFrom;
         r.replaceAll(this.points.stream().map(Point::copy).toList());
      }
   }

   private final Route route;
   private final Deque<State> undo = new ArrayDeque<>();
   private final Deque<State> redo = new ArrayDeque<>();
   private String lastWhat = "";
   private long lastTime;

   History(Route route) {
      this.route = route;
   }

   /**
    * Call before a change.
    *
    * @param what typing in one box counts as one change: the same text here within a moment is kept together
    */
   void before(String what) {
      long now = System.currentTimeMillis();
      boolean together = !what.isEmpty() && what.equals(this.lastWhat) && now - this.lastTime < TOGETHER_MS;
      this.lastWhat = what;
      this.lastTime = now;
      if (together) {
         return;
      }
      this.undo.push(State.of(this.route));
      this.redo.clear();
      if (this.undo.size() > MOST) {
         this.undo.removeLast();
      }
   }

   boolean canUndo() {
      return !this.undo.isEmpty();
   }

   boolean canRedo() {
      return !this.redo.isEmpty();
   }

   boolean undo() {
      return this.swap(this.undo, this.redo);
   }

   boolean redo() {
      return this.swap(this.redo, this.undo);
   }

   private boolean swap(Deque<State> from, Deque<State> to) {
      if (from.isEmpty()) {
         return false;
      }
      to.push(State.of(this.route));
      from.pop().put(this.route);
      this.lastWhat = "";
      return true;
   }
}
