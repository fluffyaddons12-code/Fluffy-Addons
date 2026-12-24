package com.fluffyaddons.features.waypoints;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The islands a route list can show, or a route can move to. */
final class ZoneList {
   /** Views that aren't islands. */
   static final String TEMPORARY = "__temporary__";
   static final String ROOMS = "__dungeon_rooms__";

   /** A zone, a family of zones that folds, or (without either) the more/less line. */
   record Row(String zone, String family, boolean inside, int count) {
   }

   private final Library library;
   /** Whether it picks where a route moves to. */
   final boolean moving;
   final Set<String> unfolded = new HashSet<>();
   boolean more;
   String search = "";

   ZoneList(Library library, String shown, boolean moving) {
      this.library = library;
      this.moving = moving;
      this.more = moving;
      String family = family(moving ? library.hereOrUnknown() : shown);
      if (family != null) {
         this.unfolded.add(family);
      }
   }

   static String label(String zone) {
      return zone.equals(TEMPORARY) ? "Temporary" : zone.equals(ROOMS) ? "Dungeon rooms" : Zones.name(zone);
   }

   private int count(String zone) {
      if (zone.equals(TEMPORARY)) {
         return this.library.temporaries().stream().mapToInt(r -> r.size() > 0 ? 1 : 0).sum();
      }
      return (int)this.library.all().stream().filter(r -> zone.equals(ROOMS) ? RoomRoutes.isRoom(r.zone()) : r.zone().equals(zone)).count();
   }

   private static String family(String zone) {
      return zone.startsWith("mineshaft_") ? "Mineshafts" : zone.startsWith("dungeon_f") ? "Catacombs" : zone.startsWith("dungeon_m") ? "Master Mode" : null;
   }

   String here() {
      String here = this.library.hereOrUnknown();
      return RoomRoutes.isRoom(here) ? ROOMS : here;
   }

   List<Row> rows() {
      List<Row> out = new ArrayList<>();
      String here = this.here();
      Set<String> zones = new HashSet<>(Zones.all());
      Map<String, Integer> counts = new HashMap<>();
      for (Route r : this.library.all()) {
         if (!RoomRoutes.isRoom(r.zone())) {
            zones.add(r.zone());
            counts.merge(r.zone(), 1, Integer::sum);
         }
      }
      zones.add(here);
      zones.remove("dungeon");
      zones.remove(ROOMS);
      List<String> order = new ArrayList<>(zones);
      Comparator<String> byName = Comparator.comparing(z -> label(z).toLowerCase(Locale.ROOT));
      order.sort(Comparator.<String, Boolean>comparing(z -> !z.equals(here)).thenComparing(z -> !counts.containsKey(z)).thenComparing(byName));
      String word = this.search.strip().toLowerCase(Locale.ROOT);
      if (this.moving) {
         order.removeIf(z -> z.equals(Zones.UNKNOWN) || z.equals(Zones.ALONE) || Zones.isCatacombs(z));
      } else {
         order.add(here.equals(ROOMS) ? 0 : 1, ROOMS);
         counts.put(ROOMS, this.count(ROOMS));
         if (this.count(TEMPORARY) > 0) {
            order.addFirst(TEMPORARY);
            counts.put(TEMPORARY, this.count(TEMPORARY));
         }
      }
      if (!word.isEmpty()) {
         for (String z : order) {
            String family = family(z);
            if ((label(z) + " " + z + " " + (family == null ? "" : family)).toLowerCase(Locale.ROOT).contains(word)) {
               out.add(new Row(z, null, false, counts.getOrDefault(z, 0)));
            }
         }
         return out;
      }
      boolean hidden = false;
      Set<String> done = new HashSet<>();
      for (String z : order) {
         boolean shown = this.more || counts.containsKey(z) || z.equals(here);
         hidden |= !shown;
         if (!shown) {
            continue;
         }
         String family = family(z);
         if (family == null) {
            out.add(new Row(z, null, false, counts.getOrDefault(z, 0)));
         } else if (done.add(family)) {
            List<String> members = order.stream().filter(o -> family.equals(family(o)) && (this.more || counts.containsKey(o) || o.equals(here))).toList();
            out.add(new Row(null, family, false, members.stream().mapToInt(m -> counts.getOrDefault(m, 0)).sum()));
            if (this.unfolded.contains(family)) {
               members.forEach(m -> out.add(new Row(m, null, true, counts.getOrDefault(m, 0))));
            }
         }
      }
      if (!this.moving && (hidden || this.more)) {
         out.add(new Row(null, null, false, 0));
      }
      return out;
   }
}
