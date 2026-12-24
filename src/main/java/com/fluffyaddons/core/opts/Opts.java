package com.fluffyaddons.core.opts;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.util.Ticks;
import java.util.HashMap;
import java.util.Map;

/** Small per-module settings store (config/fluffyaddons/modopts.json), keyed "featureId.key". */
public final class Opts {
   private static Opts instance;
   public Map<String, Boolean> bools = new HashMap<>();
   public Map<String, Double> nums = new HashMap<>();
   public Map<String, Integer> colors = new HashMap<>();

   private record Name(String id, String key, String full) {
   }

   private static final int NAMES = 4096;
   private static final Name[] NAME = new Name[NAMES];

   /** "id.key". Settings are read every frame with the same few hundred names, so they are put together only once. */
   private static String name(String id, String key) {
      int at = id.hashCode() * 31 + key.hashCode() & NAMES - 1;
      Name n = NAME[at];
      if (n == null || !n.key.equals(key) || !n.id.equals(id)) {
         NAME[at] = n = new Name(id, key, id + "." + key);
      }
      return n.full;
   }

   static Opts get() {
      if (instance == null) {
         instance = JsonConfig.load("modopts", Opts.class, Opts::new);
         if (instance.bools == null) instance.bools = new HashMap<>();
         if (instance.nums == null) instance.nums = new HashMap<>();
         if (instance.colors == null) instance.colors = new HashMap<>();
      }
      return instance;
   }

   static void save() {
      waiting = false;
      JsonConfig.save("modopts", get());
   }

   private static boolean waiting;

   /** Saves half a second from now, so dragging a slider doesn't write the file every frame. */
   private static void soon() {
      if (!waiting) {
         waiting = true;
         Ticks.later(10, () -> {
            if (waiting) save();
         });
      }
   }

   public static boolean b(String id, String key, boolean def) {
      Boolean v = get().bools.get(name(id, key));
      return v == null ? def : v;
   }

   public static double n(String id, String key, double def) {
      Double v = get().nums.get(name(id, key));
      return v == null ? def : v;
   }

   public static int i(String id, String key, int def) {
      return (int)Math.round(n(id, key, def));
   }

   public static int color(String id, String key, int def) {
      Integer v = get().colors.get(name(id, key));
      return v == null ? def : v;
   }

   /** Saves one number, for screens that aren't an {@link OptsScreen}. */
   public static void set(String id, String key, double v) {
      Double old = get().nums.put(id + "." + key, v);
      if (old == null || old != v) soon();
   }

   /** Saves one switch, for screens that aren't an {@link OptsScreen}. */
   public static void setB(String id, String key, boolean v) {
      get().bools.put(id + "." + key, v);
      soon();
   }

   /** Saves one color, for screens that aren't an {@link OptsScreen}. */
   public static void setColor(String id, String key, int argb) {
      Integer old = get().colors.put(id + "." + key, argb);
      if (old == null || old != argb) soon();
   }

   static void reset(String id) {
      String p = id + ".";
      get().bools.keySet().removeIf(k -> k.startsWith(p));
      get().nums.keySet().removeIf(k -> k.startsWith(p));
      get().colors.keySet().removeIf(k -> k.startsWith(p));
   }
}
