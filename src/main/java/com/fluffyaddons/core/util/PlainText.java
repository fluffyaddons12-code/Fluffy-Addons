package com.fluffyaddons.core.util;

import net.minecraft.network.chat.Component;

/**
 * Text of name tags and chat messages without colour codes, worked out once per component. Dozens of modules read the
 * same tags several times a second; the game makes a new component whenever the server changes one, so the component
 * itself is the key. Fixed size: an entry is simply replaced when another component lands on its place.
 */
public final class PlainText {
   private record Entry(Component of, String text, String trimmed) {
   }

   private static final int SIZE = 2048;
   private static final Entry[] CACHE = new Entry[SIZE];

   private PlainText() {
   }

   private static Entry entry(Component c) {
      int i = System.identityHashCode(c) & SIZE - 1;
      Entry e = CACHE[i];
      if (e == null || e.of != c) {
         String s = Skyblock.strip(c.getString());
         CACHE[i] = e = new Entry(c, s, s.trim());
      }
      return e;
   }

   /** Same as {@code Skyblock.strip(c.getString())}. */
   public static String of(Component c) {
      return c == null ? "" : entry(c).text;
   }

   /** The same without spaces around it. An unchanged tag gives the very same String again. */
   public static String trimmed(Component c) {
      return c == null ? "" : entry(c).trimmed;
   }
}
