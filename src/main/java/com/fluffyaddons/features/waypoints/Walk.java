package com.fluffyaddons.features.waypoints;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;

/**
 * Where you are on a route. Sub points hang on the main point before them: they show together with it, and stay until
 * the next main point is reached. In dungeon routes such a block is one step, and some of its points are done by an
 * action (click, break, stand on it) instead of by walking there.
 */
final class Walk {
   private static final long STAND_MS = 500L;

   /** How many points around the current one are shown. {@link #EVERY} = all of them. */
   record Shown(int before, boolean now, int after) {
      static final int EVERY = 33;

      Shown {
         before = Math.clamp(before, 0, EVERY);
         after = Math.clamp(after, 0, EVERY);
      }
   }

   /** The settings that decide when a point counts as reached. */
   record Rules(boolean skipAhead, boolean onlyShown, boolean restart, boolean tickOff, boolean back, Shown shown) {
   }

   /** What a block is when a point waits for it to be broken. */
   enum Seen {
      UNKNOWN, THERE, GONE
   }

   interface Blocks {
      Seen at(Point p);

      /** Whether you can stand in this block (then being close counts too). */
      boolean open(Point p);
   }

   private final Route route;
   private int index;
   /** The main point just passed whose sub points still show. */
   private Point open;
   /** Doesn't count again until you left it. */
   private Point waiting;
   /** While waiting, nothing else counts either (you stand on the last point and the route started over). */
   private boolean hold;
   /** After going back by hand, stepping back by itself waits until you are out of reach of the earlier points. */
   private boolean backPaused;
   private Point standing;
   private long standingSince;
   private final Set<Point> done = Collections.newSetFromMap(new IdentityHashMap<>());
   private final Set<Point> seenBlocks = Collections.newSetFromMap(new IdentityHashMap<>());
   /** Shows just this one (a temporary waypoint picked in chat). */
   Point only;
   /** Edit mode shows every point. */
   boolean showAll;
   /** Dungeon steps shown at once; 0 = the whole rest of the route. */
   int stepsShown;

   Walk(Route route) {
      this.route = route;
   }

   int index() {
      return this.index;
   }

   boolean finished() {
      return this.index >= this.route.size();
   }

   Point point() {
      return this.index < this.route.size() ? this.route.get(this.index) : null;
   }

   /** The point to go to now, or null. */
   Point target() {
      Point p = this.point();
      return p != null && p.on() ? p : null;
   }

   /** The main point you are at, or -1 when finished. */
   int main() {
      return this.finished() ? -1 : this.route.main(this.index);
   }

   boolean isDone(int i) {
      return this.done.contains(this.route.get(i));
   }

   // ----- changes to the route -----

   /** Points were added, removed or moved: stay with the same one. */
   void pointsMoved(Point current) {
      int at = current == null ? this.route.size() : this.route.indexOf(current);
      this.index = at < 0 ? Math.min(this.index, this.route.size()) : at;
   }

   void stayAt(int i) {
      this.index = Math.min(i, this.route.size());
   }

   /** Points were taken out or changed places, so what was done early doesn't count any more. */
   void shuffled(boolean forget) {
      if (forget) {
         this.done.clear();
      }
      this.standing = null;
   }

   /** Nothing waits for you to walk away any more. */
   void leave() {
      this.open = null;
      this.release();
      this.only = null;
   }

   /** The point you are at may have been turned off: go to the next one. */
   void toggled() {
      if (this.waiting != null && !this.waiting.on()) {
         this.release();
      }
      Point p = this.point();
      if (p == null || p.on()) {
         return;
      }
      if (p.sub()) {
         int main = this.route.main(this.index);
         for (int i = this.index + 1; i < this.route.blockEnd(main); i++) {
            if (this.asks(i)) {
               this.index = i;
               this.open = this.route.get(main);
               return;
            }
         }
      }
      this.index = this.orEnd(this.route.mainFrom(this.index + 1));
      this.open = null;
   }

   void check() {
      this.index = this.settle(this.index);
      this.done.removeIf(p -> this.route.indexOf(p) < 0 || this.route.all && !p.on());
      if (this.openIndex() < 0) {
         this.open = null;
      }
      if (this.waiting != null && this.route.indexOf(this.waiting) < 0) {
         this.release();
      }
      if (this.only != null && (this.route.indexOf(this.only) < 0 || !this.only.on())) {
         this.only = null;
      }
      this.standing = null;
      if (this.route.all) {
         this.tickedAll();
      }
   }

   /** The nearest index that can be a target: a point that is on, and a sub point only if it asks for something. */
   private int settle(int i) {
      int size = this.route.size();
      if (i >= size || size == 0) {
         return size;
      }
      i = Math.max(0, i);
      if (this.route.get(i).sub()) {
         if (this.asks(i)) {
            return i;
         }
         int main = this.route.main(i);
         if (this.route.get(main).on()) {
            return main;
         }
      }
      int next = this.route.mainFrom(i);
      return next < 0 ? size : next;
   }

   void jump(int i) {
      if (i >= 0 && i < this.route.size() && !this.route.get(i).on()) {
         this.restart();
         return;
      }
      this.forgetFrom(i);
      this.index = this.settle(i);
      this.forgetFrom(this.index);
      this.open = null;
      this.release();
      this.standing = null;
   }

   /** Like {@link #jump}, but a sub point can be the target too. */
   void aim(int i) {
      if (i >= 0 && i < this.route.size() && this.route.get(i).on()) {
         this.index = i;
         this.open = null;
         this.release();
         this.standing = null;
      } else {
         this.jump(i);
      }
   }

   /** Go on from a point you just placed: it counts once you walked away and came back. */
   void placed(int i) {
      this.index = this.settle(i);
      this.open = null;
      this.standing = null;
      this.forgetFrom(this.index);
      this.waiting = this.point();
      this.hold = false;
   }

   void restart() {
      int first = this.route.mainFrom(0);
      this.index = first < 0 ? this.route.size() : first;
      this.open = null;
      this.standing = null;
      this.done.clear();
      this.release();
      this.route.version++;
   }

   /** Takes over the progress of an older copy of the same route. */
   void follow(Walk old) {
      Route before = old.route;
      boolean same = before.size() == this.route.size();
      for (int i = 0; same && i < before.size(); i++) {
         same = samePlace(before.get(i), this.route.get(i));
      }
      if (same) {
         this.index = this.settle(old.index);
         for (int i = 0; i < before.size(); i++) {
            if (old.done.contains(before.get(i))) {
               this.done.add(this.route.get(i));
            }
         }
         int open = old.open == null ? -1 : before.indexOf(old.open);
         this.open = open < 0 ? null : this.route.get(open);
         if (old.index < before.size() && this.route.get(old.index).on()) {
            this.index = old.index;
         }
         this.check();
         return;
      }
      Point at = old.point();
      for (int i = 0; at != null && old.index > 0 && i < this.route.size(); i++) {
         if (samePlace(at, this.route.get(i))) {
            this.aim(i);
            return;
         }
      }
   }

   private static boolean samePlace(Point a, Point b) {
      return a.fineX == b.fineX && a.fineY == b.fineY && a.fineZ == b.fineZ && a.sub() == b.sub();
   }

   private void forgetFrom(int i) {
      if (!this.route.all && !this.done.isEmpty()) {
         for (int k = Math.max(0, i); k < this.route.size(); k++) {
            this.done.remove(this.route.get(k));
         }
      }
   }

   private void release() {
      this.waiting = null;
      this.hold = false;
   }

   // ----- going on -----

   /** Whether the point must be done in order: it is on, asks for an action and wasn't done early. */
   private boolean asks(int i) {
      Point p = this.route.get(i);
      return p.on() && p.has(Point.ACTIONS) && (!this.route.steps() || !this.anyOrder(i) && !this.done.contains(p));
   }

   boolean anyOrder(int i) {
      Point p = this.route.get(i);
      return i > 0 && p.sub() && p.has(Point.ANY_ORDER) && this.route.steps();
   }

   /** This point is done; go on to the next. */
   void pass(int i) {
      this.passOne(i);
      while (!this.done.isEmpty() && !this.finished() && this.route.steps()) {
         int before = this.index;
         if (this.isDone(before)) {
            this.passOne(before);
         } else if (!this.point().sub() && this.secretsDone(before)) {
            this.index = this.orEnd(this.route.mainFrom(before + 1));
            this.open = null;
         } else {
            return;
         }
         if (this.index <= before) {
            return;
         }
      }
   }

   private int orEnd(int i) {
      return i < 0 ? this.route.size() : i;
   }

   private void passOne(int i) {
      boolean sub = this.route.get(i).sub();
      int main = this.route.main(i);
      int end = this.route.blockEnd(main);
      for (int k = i + 1; k < end; k++) {
         if (this.asks(k)) {
            this.index = k;
            this.open = this.route.get(main);
            return;
         }
      }
      int next = this.orEnd(this.route.mainFrom(end));
      if (sub) {
         this.index = next;
         this.open = null;
         return;
      }
      this.index = this.settle(Math.max(this.index, next));
      this.open = end > i + 1 && this.index == next ? this.route.get(main) : null;
   }

   /** All secrets of this step were taken before you got to its main point. */
   private boolean secretsDone(int main) {
      boolean any = false;
      for (int i = main + 1; i < this.route.blockEnd(main); i++) {
         Point p = this.route.get(i);
         if (p.on() && p.has(Point.SECRET)) {
            if (!this.done.contains(p)) {
               return false;
            }
            any = true;
         }
      }
      return any;
   }

   /** Goes to the point before this one, the same way as you came. */
   boolean back() {
      int was = this.index;
      Point wasOpen = this.open;
      int size = this.route.size();
      this.index = this.settle(0);
      this.open = null;
      int before = -1;
      while (this.index < Math.min(was, size)) {
         before = this.index;
         this.pass(before);
         if (this.index <= before) {
            break;
         }
      }
      if (this.index != was) {
         // The way there never came by here (you jumped): take the nearest one before.
         before = -1;
         for (int i = Math.min(was, size) - 1; i >= 0 && before < 0; i--) {
            Point p = this.route.get(i);
            if (p.on() && (!this.route.steps() || !p.sub() || p.has(Point.ACTIONS) && !this.anyOrder(i))) {
               before = i;
            }
         }
      }
      if (before < 0) {
         this.index = was;
         this.open = wasOpen;
         return false;
      }
      this.index = before;
      this.open = null;
      this.release();
      this.standing = null;
      return true;
   }

   /** Skips the current point by hand. */
   void skip(boolean restart) {
      this.pass(this.index);
      this.backPaused = true;
      if (restart && !this.route.steps()) {
         this.startOver();
      }
   }

   /** Back to the start when finished. The last point's sub points stay until you leave it. */
   private void startOver() {
      if (this.finished() && this.route.size() > 0) {
         Point last = this.open != null && !this.route.all && this.route.mainFrom(this.route.indexOf(this.open) + 1) < 0 ? this.open : null;
         this.restart();
         this.open = last;
      }
   }

   /** Where the block starts whose sub points still show although you are past it, or -1. */
   int openIndex() {
      int i = this.open == null || this.route.all ? -1 : this.route.indexOf(this.open);
      if (i < 0 || this.open.sub() || this.route.blockEnd(i) == i + 1 || this.finished()) {
         return -1;
      }
      int main = this.main();
      if (main == i && this.point().sub()) {
         return i;
      }
      int next = this.route.mainFrom(i + 1);
      return main == (next < 0 ? this.route.mainFrom(0) : next) ? i : -1;
   }

   // ----- what is shown -----

   void visible(Shown shown, boolean keepSubs, IntConsumer out) {
      int size = this.route.size();
      if (this.only != null) {
         out.accept(this.route.indexOf(this.only));
         return;
      }
      if (this.route.all || this.showAll) {
         this.rest(0, out);
         return;
      }
      if (size == 0) {
         return;
      }
      int opened = this.openIndex();
      boolean steps = this.route.steps();
      if (this.finished()) {
         // (A boss floor route is gone once it is done.)
         if (this.route.dungeon || !steps) {
            this.earlier(this.route.mainUpTo(size - 1), opened, shown.before, true, keepSubs, out);
         }
         return;
      }
      int main = this.main();
      if (steps) {
         this.visibleSteps(main, opened, out);
         return;
      }
      this.earlier(main, opened, shown.before, false, keepSubs, out);
      if (shown.now) {
         this.block(main, opened, opened < 0 || opened == main, keepSubs, out);
      }
      boolean openedShown = opened > main && this.route.get(opened).on() && shown.before > 0;
      int next = main;
      for (int left = shown.after == Shown.EVERY ? size : shown.after; left > 0; left--) {
         next = this.route.mainFrom(next + 1);
         if (next < 0) {
            return;
         }
         if (next != opened || !openedShown) {
            out.accept(next);
         }
      }
   }

   private void rest(int from, IntConsumer out) {
      for (int i = from; i < this.route.size(); i++) {
         if (this.route.get(i).on()) {
            out.accept(i);
         }
      }
   }

   private void visibleSteps(int main, int opened, IntConsumer out) {
      int count = this.route.dungeon ? this.stepsShown : Math.max(1, this.stepsShown);
      if (count == 0) {
         if (opened >= 0) {
            for (int i = opened; i < this.route.blockEnd(opened); i++) {
               if (this.route.get(i).on()) {
                  out.accept(i);
               }
            }
         }
         this.rest(main, out);
         return;
      }
      if (this.point().on() && !this.point().has(Point.PEARL_LANDING)) {
         out.accept(this.index);
      }
      int end = this.route.blockEnd(main);
      for (int i = Math.max(main, this.index) + 1; i < end; i++) {
         Point p = this.route.get(i);
         if (p.on() && !this.done.contains(p) && p.has(Point.ACTIONS) && !p.has(Point.PEARL_LANDING)) {
            out.accept(i);
         }
      }
      for (int i = main + 1; i < Math.min(end, this.index); i++) {
         if (this.anyOrder(i) && this.route.get(i).on() && !this.isDone(i)) {
            out.accept(i);
         }
      }
      int next = main;
      while (--count > 0 && (next = this.route.mainFrom(next + 1)) >= 0) {
         out.accept(next);
      }
   }

   /** The points before this one, oldest first. */
   private void earlier(int main, int opened, int count, boolean with, boolean keepSubs, IntConsumer out) {
      if (count == 0 || main < 0) {
         return;
      }
      count = count == Shown.EVERY ? Integer.MAX_VALUE : count;
      if (!with && opened > main && this.route.get(opened).on()) {
         // The route started over and you are still at its last point.
         this.block(opened, opened, true, keepSubs, out);
         if (--count == 0) {
            return;
         }
      }
      int newest = with ? main : this.route.mainUpTo(main - 1);
      int oldest = newest;
      while (--count > 0) {
         int before = this.route.mainUpTo(oldest - 1);
         if (before < 0) {
            break;
         }
         oldest = before;
      }
      for (int i = oldest; i >= 0 && i <= newest; i = this.route.mainFrom(i + 1)) {
         this.block(i, opened, i == opened, keepSubs, out);
      }
   }

   private void block(int main, int opened, boolean subs, boolean keepSubs, IntConsumer out) {
      if (!this.route.get(main).on()) {
         return;
      }
      out.accept(main);
      for (int i = main + 1; subs && i < this.route.blockEnd(main); i++) {
         Point p = this.route.get(i);
         if (p.on() && (main != opened || keepSubs || this.route.dungeon || !p.has(Point.GONE_WITH_PARENT))) {
            out.accept(i);
         }
      }
   }

   // ----- walking -----

   /** Whether the points of the current step can be done by actions. */
   boolean stepping() {
      return !this.route.temporary && !this.route.all && !this.finished() && this.route.steps()
         && (!this.route.dungeon || this.stepsShown > 0);
   }

   private boolean byAction(Point p, int kind) {
      return p.has(kind) && this.route.steps() && !this.route.temporary && !this.finished();
   }

   /** You are here now. True if something changed. */
   boolean tick(double x, double y, double z, long now, Rules rules, Blocks blocks) {
      if (this.route.temporary) {
         return this.tickTemporary(x, y, z);
      }
      boolean changed = false;
      int opened = this.openIndex();
      if (opened >= 0 && this.route.mainFrom(opened + 1) < 0 && !this.route.reaches(this.open, x, y, z)) {
         this.open = null;
         changed = true;
      }
      if (this.waiting != null && !this.route.reaches(this.waiting, x, y, z)) {
         this.release();
      }
      if (this.standing != null && !(this.byAction(this.standing, Point.ON_STAND) && on(this.standing, x, y, z))) {
         this.standing = null;
      }
      if (rules.tickOff && this.route.all) {
         return this.tickOff(x, y, z, now, blocks) || changed;
      }
      return this.walk(x, y, z, now, rules, blocks) || changed;
   }

   private boolean tickTemporary(double x, double y, double z) {
      boolean changed = false;
      for (int i = this.route.size() - 1; i >= 0; i--) {
         Point p = this.route.get(i);
         if (p.until != Point.Until.REACHED) {
            continue;
         }
         boolean here = this.route.reaches(p, x, y, z);
         if (p.waitForExit == null || !here) {
            p.waitForExit = here;
         } else if (!p.waitForExit && (this.only == null || this.only == p)) {
            this.route.remove(i);
            changed = true;
         }
      }
      return changed;
   }

   private boolean tickOff(double x, double y, double z, long now, Blocks blocks) {
      boolean changed = false;
      for (int i = 0; i < this.route.size(); i++) {
         Point p = this.route.get(i);
         if (!p.sub() && p.on() && p != this.waiting && !this.done.contains(p) && this.reached(p, x, y, z, now, blocks)) {
            changed = true;
            if (this.tickOff(p)) {
               break;
            }
         }
      }
      return changed;
   }

   /** Marks a point of an all-at-once route as reached. True when that was the last one, and they all show again. */
   private boolean tickOff(Point p) {
      this.done.add(p);
      this.route.version++;
      return this.tickedAll();
   }

   private boolean tickedAll() {
      if (this.done.isEmpty()) {
         return false;
      }
      for (Point p : this.route.points()) {
         if (!p.sub() && p.on() && !this.done.contains(p)) {
            return false;
         }
      }
      this.done.clear();
      this.route.version++;
      return true;
   }

   private boolean walk(double x, double y, double z, long now, Rules rules, Blocks blocks) {
      if (this.finished() && !rules.back || this.hold) {
         return false;
      }
      boolean ahead = rules.skipAhead && this.route.skipAhead;
      int hit = -1;
      Point at = this.target();
      if (at != null && at != this.waiting && (!ahead || at.sub()) && this.reached(at, x, y, z, now, blocks)) {
         hit = this.index;
      }
      if (hit < 0 && ahead) {
         hit = this.furthest(x, y, z, now, rules, blocks);
      } else if (hit < 0 && this.stepping()) {
         hit = this.candidate(false, i -> {
            Point p = this.route.get(i);
            return i != this.index && p != this.waiting && p.has(Point.ON_STAND) && !p.has(Point.ITEM | Point.BAT) && this.stood(p, x, y, z, now);
         });
         if (hit >= 0 && this.anyOrder(hit)) {
            return this.finish(hit);
         }
      }
      if (hit < 0) {
         return rules.back && this.stepBack(x, y, z);
      }
      this.reach(hit, rules);
      return true;
   }

   /** The last point in reach from the current one on. */
   private int furthest(double x, double y, double z, long now, Rules rules, Blocks blocks) {
      boolean[] shown = null;
      for (int i = this.route.size() - 1; i >= this.index; i--) {
         Point p = this.route.get(i);
         if (!p.on() || p == this.waiting) {
            continue;
         }
         if (i == this.index) {
            return this.reached(p, x, y, z, now, blocks) ? i : -1;
         }
         if (p.sub() || this.byAction(p, Point.ITEM | Point.BAT) || !this.route.reaches(p, x, y, z)) {
            continue;
         }
         if (rules.onlyShown) {
            if (shown == null) {
               boolean[] list = new boolean[this.route.size()];
               Shown s = rules.shown;
               this.visible(s.after == Shown.EVERY ? new Shown(s.before, s.now, Shown.EVERY - 1) : s, false, k -> list[k] = true);
               shown = list;
            }
            if (!shown[i]) {
               continue;
            }
         }
         return i;
      }
      return -1;
   }

   private boolean reached(Point p, double x, double y, double z, long now, Blocks blocks) {
      if (this.byAction(p, Point.ITEM | Point.BAT)) {
         return false;
      }
      if (this.byAction(p, Point.ON_STAND)) {
         return on(p, x, y, z) ? this.stood(p, x, y, z, now) : blocks.open(p) && this.route.reaches(p, x, y, z);
      }
      return !this.byAction(p, Point.ON_CLICK | Point.ON_MINE) && this.route.reaches(p, x, y, z);
   }

   /** Feet in the block or right on top of it. */
   private static boolean on(Point p, double x, double y, double z) {
      int bx = (int)Math.floor(x);
      int bz = (int)Math.floor(z);
      return p.at(bx, (int)Math.floor(y), bz) || p.at(bx, (int)Math.floor(y - 0.01), bz);
   }

   /** On it for half a second. */
   private boolean stood(Point p, double x, double y, double z, long now) {
      if (!on(p, x, y, z)) {
         this.standing = this.standing == p ? null : this.standing;
         return false;
      }
      if (this.standing != p) {
         this.standing = p;
         this.standingSince = now;
      }
      return now - this.standingSince >= STAND_MS;
   }

   private void reach(int hit, Rules rules) {
      Point p = this.route.get(hit);
      if (rules.back) {
         this.waiting = p;
         this.hold = false;
      }
      this.pass(hit);
      if (!rules.restart || this.route.steps()) {
         return;
      }
      boolean over = this.finished();
      Point waited = this.waiting;
      boolean held = this.hold;
      this.startOver();
      if (this.route.mains(true) == 1) {
         this.waiting = this.point();
         this.hold = false;
      } else if (over && !this.finished()) {
         this.waiting = p;
         this.hold = true;
      } else {
         this.waiting = waited;
         this.hold = held;
      }
   }

   /** You walked back to an earlier point: go on from there. */
   private boolean stepBack(double x, double y, double z) {
      int to = -1;
      if (!this.route.all && this.waiting == null) {
         for (int i = Math.min(this.index, this.route.size()) - 1; i >= 0 && to < 0; i--) {
            Point p = this.route.get(i);
            if (p.on() && !p.sub() && !(this.route.steps() && p.has(Point.ACTIONS)) && this.route.reaches(p, x, y, z)) {
               to = i;
            }
         }
      }
      if (to >= 0 && this.orEnd(this.route.mainFrom(to + 1)) >= this.index) {
         to = -1;
      }
      if (this.backPaused) {
         this.backPaused = to >= 0;
         return false;
      }
      if (to < 0) {
         return false;
      }
      this.aim(to);
      this.pass(to);
      this.waiting = this.route.get(to);
      this.hold = false;
      return true;
   }

   // ----- dungeon actions -----

   /**
    * The points of the current step that can be done now, the current one first.
    *
    * @param later also secrets of later steps (you may take them early)
    */
   private int candidate(boolean later, IntPredicate test) {
      int main = this.main();
      if (main < 0) {
         return -1;
      }
      if (this.doable(this.index) && test.test(this.index)) {
         return this.index;
      }
      int end = this.route.blockEnd(main);
      for (int i = main; i < (later ? this.route.size() : end); i++) {
         boolean mine = i >= end ? this.route.get(i).has(Point.SECRET) : i > this.index || i < this.index && this.anyOrder(i);
         if (mine && this.doable(i) && test.test(i)) {
            return i;
         }
      }
      return -1;
   }

   private boolean doable(int i) {
      Point p = this.route.get(i);
      return p.on() && !this.done.contains(p) && p.has(Point.ACTIONS) && !p.has(Point.PEARL_LANDING);
   }

   /** Finishes a point of the current step, or marks one that was done early. */
   private boolean finish(int i) {
      if (i == this.index || i > this.index && i < this.route.blockEnd(this.main()) && !this.anyOrder(i)) {
         this.pass(i);
         return true;
      }
      return this.done.add(this.route.get(i));
   }

   /** You right clicked a block. Returns the point it did, or null. */
   Point clicked(int x, int y, int z, boolean superboom, Rules rules) {
      IntPredicate hit = i -> {
         Point p = this.route.get(i);
         return p.has(Point.ON_CLICK) && (superboom || !p.has(Point.SUPERBOOM)) && p.at(x, y, z);
      };
      if (this.stepping()) {
         int i = this.candidate(true, hit);
         Point p = i < 0 ? null : this.route.get(i);
         return p != null && this.finish(i) ? p : null;
      }
      if (this.route.temporary || this.finished() || !this.route.steps()) {
         return null;
      }
      int last = this.route.dungeon && this.stepsShown == 0 ? this.route.size() - 1 : this.index;
      for (int i = last; i >= this.index; i--) {
         if (this.route.get(i).on() && hit.test(i)) {
            Point p = this.route.get(i);
            this.reach(i, rules);
            return p;
         }
      }
      return null;
   }

   /** You threw a pearl from here. */
   Point pearled(double x, double y, double z) {
      if (this.stepping()) {
         int i = this.candidate(false, k -> this.route.get(k).has(Point.PEARL) && this.route.reaches(this.route.get(k), x, y, z));
         Point p = i < 0 ? null : this.route.get(i);
         return p != null && this.finish(i) ? p : null;
      }
      Point p = this.target();
      if (p == null || !p.has(Point.PEARL) || !this.route.reaches(p, x, y, z)) {
         return null;
      }
      this.pass(this.index);
      return p;
   }

   /** An item was picked up, a bat died or you etherwarped here. */
   Point happened(int kind, double x, double y, double z) {
      double range = kind == Point.BAT ? 100 : 36;
      if (this.stepping()) {
         double[] best = {Math.nextUp(range)};
         int[] at = {-1};
         this.candidate(kind != Point.ETHERWARP, i -> {
            Point p = this.route.get(i);
            double d = p.distanceSq(x, y, z);
            if (p.has(kind) && d < best[0]) {
               best[0] = d;
               at[0] = i;
            }
            return false;
         });
         Point p = at[0] < 0 ? null : this.route.get(at[0]);
         return p != null && this.finish(at[0]) ? p : null;
      }
      Point p = this.point();
      if (p == null || !p.has(kind) || p.distanceSq(x, y, z) > range) {
         return null;
      }
      this.pass(this.index);
      return p;
   }

   /** Looks whether blocks that have to be broken are gone. */
   boolean mined(Blocks blocks, Rules rules) {
      if (this.route.temporary || this.finished() || !this.route.steps()) {
         return false;
      }
      if (this.stepping()) {
         int[] furthest = {-1};
         boolean[] changed = {false};
         this.candidate(false, i -> {
            if (this.route.get(i).has(Point.ON_MINE) && blocks.at(this.route.get(i)) == Seen.GONE) {
               if (this.anyOrder(i)) {
                  changed[0] |= i != this.index && this.done.add(this.route.get(i));
               } else {
                  furthest[0] = Math.max(furthest[0], i);
               }
            }
            return false;
         });
         return furthest[0] >= 0 && this.finish(furthest[0]) || changed[0];
      }
      int last = this.route.all || rules.skipAhead && this.route.skipAhead ? this.route.size() - 1 : this.index;
      int furthest = -1;
      boolean changed = false;
      for (int i = this.index; i <= last; i++) {
         Point p = this.route.get(i);
         if (!p.on() || p.sub() && i != this.index || !p.has(Point.ON_MINE)) {
            continue;
         }
         // Only one that was there before counts.
         Seen seen = blocks.at(p);
         if (seen == Seen.THERE) {
            this.seenBlocks.add(p);
         } else if (seen == Seen.GONE && this.seenBlocks.remove(p)) {
            if (this.route.all) {
               changed |= !p.sub() && !this.done.contains(p);
               this.tickOff(p);
            } else {
               furthest = i;
            }
         }
      }
      if (furthest < 0) {
         return changed;
      }
      this.reach(furthest, rules);
      return true;
   }

   /** Secrets behind you, to notice when one was taken. */
   int secrets() {
      int n = 0;
      for (int i = 0; this.route.dungeon && i < this.route.size(); i++) {
         if (this.route.get(i).has(Point.SECRET) && (i < this.index || this.isDone(i))) {
            n++;
         }
      }
      return n;
   }
}
