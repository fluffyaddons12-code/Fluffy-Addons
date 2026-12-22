package com.fluffyaddons.features.foraging;

import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.world.item.ItemStack;

/**
 * Reads attribute shard gains from chat and the amounts in your Hunting Box, for the hunting modules. Message formats
 * follow SkyHanni (LGPL-2.1) and NoFrills (GPL-3.0).
 */
final class Shards {
   enum Source { HUNT, CAPTURE, FUSION, SENT, OTHER }

   interface Listener {
      void gained(String name, int amount, Source source);

      /** An amount read from the Hunting Box. */
      default void owned(String name, int amount) {
      }
   }

   private record Format(Pattern pattern, Source source) {
      Format(String regex, Source source) {
         this(Pattern.compile(regex), source);
      }
   }

   private static final Format[] FORMATS = {
      new Format("You caught(?: an?)?(?: x(?<n>\\d+))? (?<name>.+) Shards?!", Source.HUNT),
      new Format("CHARM! You charmed .+ and received (?<n>\\d+) (?<name>.+) Shards?!", Source.HUNT),
      new Format("CAPTURE! You (?:caught an?|found) .+ and (?:gained|as a reward \\w+ gave you|received .+ and) (?:an?|(?<n>\\d+)x?) (?<name>.+) Shards?!", Source.CAPTURE),
      new Format("FUSION! You obtained(?: an?)? (?<name>.+) Shard(?: x(?<n>\\d+))?!(?: NEW!)?", Source.FUSION),
      new Format("You sent (?:an?|(?<n>\\d+)) (?<name>.+) Shards? to your Hunting Box\\.", Source.SENT),
      new Format("LOOT SHARE!? You received (?:.+ and )?(?:an?|(?<n>\\d+)x?) (?<name>.+) Shards? (?:for assisting|from) .+!", Source.OTHER),
      new Format("FLOOR DROP! You found (?<name>.+) Shard on the ground!", Source.OTHER),
      new Format("SHARD! Your contribution earned you the (?<name>.+) Shard!", Source.OTHER),
      new Format("You received (?:an?|x?(?<n>\\d+)x?) (?<name>.+) Shards?!", Source.OTHER),
      new Format(".{1,4} .+ CATCH! You caught (?:an? )?(?<name>.+) Shard(?: x(?<n>\\d+))?!", Source.OTHER)
   };
   /** Shards whose Bazaar id isn't simply their name. */
   private static final Map<String, String> PRODUCTS = Map.ofEntries(
      Map.entry("bogged", "SEA_ARCHER"), Map.entry("lotusfish", "LOTUS_FISH"), Map.entry("inkling", "NIGHT_SQUID"),
      Map.entry("loch emperor", "SEA_EMPEROR"), Map.entry("inferno demonlord", "BURNINGSOUL"),
      Map.entry("end stone protector", "ENDSTONE_PROTECTOR"), Map.entry("cinderbat", "CINDER_BAT"), Map.entry("beetle", "CROPEETLE"),
      Map.entry("abyssal lanternfish", "ABYSSAL_LANTERN"), Map.entry("seashine", "SEA_SHINE"), Map.entry("wither spectre", "WITHER_SPECTER"),
      Map.entry("field mouse", "PEST"), Map.entry("zealot bruiser", "BRUISER"), Map.entry("stridersurfer", "STRIDER_SURFER"),
      Map.entry("earthworm", "TERMITE"), Map.entry("flipflopper", "FLIP_FLOPPER"), Map.entry("packrat", "PACKRAT_SKULL"));
   private static final Pattern SOURCE = Pattern.compile("Source: (.+) Shard \\(.*\\)");
   private static final Pattern OWNED = Pattern.compile("Owned: ([\\d,]+) Shards?");
   private static final List<Listener> LISTENERS = new ArrayList<>();
   private static final List<BooleanSupplier> USERS = new ArrayList<>();
   private static final Map<String, Integer> OWNED_NOW = new HashMap<>();
   /** Fished shards reach your inventory first; sending those to the box isn't a second gain. */
   private static final Map<String, Integer> FISHED = new HashMap<>();
   private static long readAt;

   private Shards() {
   }

   /** Listens for as long as the module is on. */
   static void listen(BooleanSupplier on, Listener l) {
      if (LISTENERS.isEmpty()) start();
      LISTENERS.add(l);
      USERS.add(on);
   }

   private static boolean used() {
      for (BooleanSupplier b : USERS) if (b.getAsBoolean()) return true;
      return false;
   }

   private static void start() {
      ChatBus.listen((message, overlay) -> {
         if (overlay) return;
         String raw = message.getString();
         if (raw.contains(" Shard") && used()) onChat(Skyblock.strip(raw).trim());
      });
      ContainerHooks.OVERLAYS.add((s, g, mx, my) -> {
         long now = System.currentTimeMillis();
         if (now - readAt < 500L) return;
         readAt = now;
         if (!s.getTitle().getString().endsWith("Hunting Box") || !used()) return;
         int top = s.getMenu().slots.size() - 36;
         for (int i = 0; i < top; i++) readBox(s.getMenu().slots.get(i).getItem());
      });
   }

   private static void onChat(String l) {
      for (Format f : FORMATS) {
         Matcher m = f.pattern.matcher(l);
         if (!m.matches()) continue;
         String name = m.group("name");
         int n = 1;
         try {
            String amount = m.group("n");
            if (amount != null) n = Integer.parseInt(amount);
         } catch (IllegalArgumentException ignored) {
            // This format always gives one.
         }
         if (l.contains(" CATCH! ")) {
            FISHED.merge(key(name), n, Integer::sum);
         } else if (f.source == Source.SENT) {
            int fished = Math.min(n, FISHED.getOrDefault(key(name), 0));
            if (fished > 0) FISHED.merge(key(name), -fished, Integer::sum);
            n -= fished;
            if (n == 0) return;
         }
         int gained = n;
         OWNED_NOW.computeIfPresent(key(name), (k, v) -> v + gained);
         for (Listener listener : LISTENERS) listener.gained(name, n, f.source);
         return;
      }
   }

   private static void readBox(ItemStack s) {
      if (s.isEmpty()) return;
      String name = null;
      int n = -1;
      for (String raw : ItemData.lore(s)) {
         String l = Skyblock.strip(raw).trim();
         Matcher m = SOURCE.matcher(l);
         if (m.matches()) name = m.group(1);
         m = OWNED.matcher(l);
         if (m.matches()) n = Integer.parseInt(m.group(1).replace(",", ""));
      }
      if (n < 0) return;
      if (name == null) {
         name = Skyblock.strip(s.getHoverName().getString()).trim();
         if (name.endsWith(" Shard")) name = name.substring(0, name.length() - 6);
      }
      Integer old = OWNED_NOW.put(key(name), n);
      if (old != null && old == n) return;
      for (Listener listener : LISTENERS) listener.owned(name, n);
   }

   /** How many you have in the Hunting Box, or -1 when it hasn't been opened yet. */
   static int owned(String name) {
      return OWNED_NOW.getOrDefault(key(name), -1);
   }

   static String key(String name) {
      return name.toLowerCase(Locale.ROOT).trim();
   }

   /** Bazaar id of a shard. */
   static String product(String name) {
      String p = PRODUCTS.get(key(name));
      return "SHARD_" + (p != null ? p : key(name).toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_"));
   }
}
