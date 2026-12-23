package com.fluffyaddons.features.waypoints;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.Map;

/** One waypoint. Its place is kept in sixteenths of a block, so small ones can sit anywhere on a block's face. */
final class Point {
   static final int NO_BEAM = 1;
   static final int NO_NAME = 1 << 1;
   static final int THROUGH_WALLS = 1 << 2;
   static final int OWN_COLOR = 1 << 3;
   static final int SUB = 1 << 4;
   static final int TINY = 1 << 5;
   static final int FILLED = 1 << 6;
   static final int GONE_WITH_PARENT = 1 << 7;
   static final int BEHIND_WALLS = 1 << 8;
   static final int ON_STAND = 1 << 9;
   static final int ON_CLICK = 1 << 10;
   static final int ON_MINE = 1 << 11;
   static final int SECRET = 1 << 12;
   static final int ETHERWARP = 1 << 13;
   static final int BREAKER = 1 << 14;
   static final int SUPERBOOM = 1 << 15;
   static final int PEARL = 1 << 16;
   static final int PEARL_LANDING = 1 << 17;
   static final int ITEM = 1 << 18;
   static final int BAT = 1 << 19;
   static final int OFF = 1 << 20;
   static final int ANY_ORDER = 1 << 21;
   /** Done by doing something in a dungeon instead of by walking there. */
   static final int ACTIONS = ON_STAND | ON_CLICK | ON_MINE;
   /** Only for sub points. */
   static final int SUB_LOOK = TINY | FILLED | GONE_WITH_PARENT;
   /** Everything that only means something in a dungeon route. */
   static final int DUNGEON = ACTIONS | SECRET | ETHERWARP | BREAKER | SUPERBOOM | PEARL | PEARL_LANDING | ITEM | BAT | ANY_ORDER;

   static final int GREEN = 0x4FE05A;
   static final double MAX_RADIUS = 100;

   /** How a temporary waypoint goes away. */
   enum Until {
      NEVER, TIME, REACHED, LEFT
   }

   /** Position in 1/16 blocks. A whole block means its middle (+8). */
   int fineX, fineY, fineZ;
   String name = "";
   int color = GREEN;
   int flags;
   /** 0 = the route's. */
   double radius;
   JsonObject style;
   /** Keys from the file this version doesn't know. */
   JsonObject other;

   Until until = Until.NEVER;
   long expires;
   String sender = "";
   /** For {@link Until#REACHED}: you stood in it when it was made, so it waits until you left once. */
   Boolean waitForExit;

   /** The colour picked by hand, kept while the route shows a gradient or one colour. */
   int picked = GREEN;

   Point(int x, int y, int z) {
      this.block(x, y, z);
   }

   Point copy() {
      Point p = new Point(0, 0, 0);
      p.fineX = this.fineX;
      p.fineY = this.fineY;
      p.fineZ = this.fineZ;
      p.name = this.name;
      p.color = this.color;
      p.picked = this.picked;
      p.flags = this.flags;
      p.radius = this.radius;
      p.style = this.style == null ? null : this.style.deepCopy();
      p.other = this.other == null ? null : this.other.deepCopy();
      p.until = this.until;
      p.expires = this.expires;
      p.sender = this.sender;
      return p;
   }

   void block(int x, int y, int z) {
      this.fine(x * 16 + 8, y * 16 + 8, z * 16 + 8);
   }

   void fine(int x, int y, int z) {
      this.fineX = x;
      this.fineY = y;
      this.fineZ = z;
   }

   int x() {
      return this.fineX >> 4;
   }

   int y() {
      return this.fineY >> 4;
   }

   int z() {
      return this.fineZ >> 4;
   }

   boolean has(int flag) {
      return (this.flags & flag) != 0;
   }

   void set(int flag, boolean on) {
      this.flags = on ? this.flags | flag : this.flags & ~flag;
   }

   boolean sub() {
      return this.has(SUB);
   }

   boolean on() {
      return !this.has(OFF);
   }

   boolean tiny() {
      return (this.flags & (SUB | TINY)) == (SUB | TINY);
   }

   /** A tiny one marks a 1/16 cube, so its middle is half a step further. */
   private double middle(int fine) {
      return (this.tiny() ? fine + 0.5 : fine) / 16;
   }

   double cx() {
      return this.middle(this.fineX);
   }

   double cy() {
      return this.middle(this.fineY);
   }

   double cz() {
      return this.middle(this.fineZ);
   }

   boolean at(int x, int y, int z) {
      return this.x() == x && this.y() == y && this.z() == z;
   }

   double distanceSq(double x, double y, double z) {
      double dx = this.cx() - x;
      double dy = this.cy() - y;
      double dz = this.cz() - z;
      return dx * dx + dy * dy + dz * dz;
   }

   boolean midBlock() {
      return (this.fineX & 15) == 8 && (this.fineY & 15) == 8 && (this.fineZ & 15) == 8;
   }

   String coords() {
      return this.x() + " " + this.y() + " " + this.z();
   }

   boolean temporary() {
      return this.until != Until.NEVER;
   }

   JsonObject save() {
      JsonObject o = new JsonObject();
      o.addProperty("x", this.x());
      o.addProperty("y", this.y());
      o.addProperty("z", this.z());
      if (this.style != null && !this.style.isEmpty()) {
         o.add("styleOverride", this.style);
      }
      if (!this.name.isEmpty()) {
         o.addProperty("name", this.name);
      }
      o.addProperty("color", this.color);
      if (this.flags != 0) {
         o.addProperty("flags", this.flags);
      }
      if (this.radius > 0) {
         o.addProperty("radius", this.radius);
      }
      if (!this.midBlock()) {
         o.addProperty("preciseX", this.fineX);
         o.addProperty("preciseY", this.fineY);
         o.addProperty("preciseZ", this.fineZ);
      }
      if (this.other != null) {
         this.other.entrySet().forEach(e -> o.add(e.getKey(), e.getValue()));
      }
      return o;
   }

   static Point load(JsonObject o) {
      Point p = new Point(o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt());
      for (Map.Entry<String, com.google.gson.JsonElement> e : o.entrySet()) {
         switch (e.getKey()) {
            case "x", "y", "z" -> {
            }
            case "name" -> p.name = Texts.clean(e.getValue().getAsString());
            case "color" -> p.color = e.getValue().getAsInt() & 0xFFFFFF;
            case "flags" -> p.flags = e.getValue().getAsInt();
            case "radius" -> p.radius = cleanRadius(e.getValue().getAsDouble());
            case "preciseX" -> p.fineX = e.getValue().getAsInt();
            case "preciseY" -> p.fineY = e.getValue().getAsInt();
            case "preciseZ" -> p.fineZ = e.getValue().getAsInt();
            case "styleOverride" -> p.style = loadStyle(e.getValue());
            default -> {
               if (p.other == null) {
                  p.other = new JsonObject();
               }
               p.other.add(e.getKey(), e.getValue());
            }
         }
      }
      p.picked = p.color;
      return p;
   }

   static double cleanRadius(double r) {
      return Double.isFinite(r) && r > 0 ? Math.min(r, MAX_RADIUS) : 0;
   }

   /** Settings of a single route or point: every value is kept as text, like the old files do. */
   static JsonObject loadStyle(com.google.gson.JsonElement e) {
      if (e == null || !e.isJsonObject()) {
         return null;
      }
      JsonObject style = new JsonObject();
      e.getAsJsonObject().entrySet().forEach(v -> {
         if (v.getValue().isJsonPrimitive()) {
            style.add(v.getKey(), new JsonPrimitive(v.getValue().getAsString()));
         }
      });
      return style.isEmpty() ? null : style;
   }
}
