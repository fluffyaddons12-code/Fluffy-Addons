package com.fluffyaddons.features.waypoints;

import java.util.UUID;

/** A folder in the route list. The routes in it are kept in the list's own order. */
final class Folder {
   static final int COLOR = 0x5CE1D6;

   final String id;
   final String zone;
   String name;
   boolean collapsed;
   int color;

   Folder(String id, String name, String zone, boolean collapsed, int color) {
      this.id = id;
      this.name = name;
      this.zone = Zones.canonical(zone);
      this.collapsed = collapsed;
      this.color = color & 0xFFFFFF;
   }

   static Folder create(String name, String zone) {
      return new Folder(UUID.randomUUID().toString(), name, zone, false, COLOR);
   }
}
