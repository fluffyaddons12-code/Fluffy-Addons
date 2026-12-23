package com.fluffyaddons.features.dungeons.rooms;

/** What kind of room it is. The names are used in the room list and in Dungeon Recap's saved times. */
public enum RoomType {
   BLOOD(18), CHAMPION(74), ENTRANCE(30), FAIRY(82), NORMAL(63), PUZZLE(66), RARE(-1), TRAP(62), UNKNOWN(85);

   /** The room's colour on Hypixel's hotbar map. */
   private final int mapColour;

   RoomType(int mapColour) {
      this.mapColour = mapColour;
   }

   /** The type a map colour stands for, or null for anything that isn't a room. */
   static RoomType ofMapColour(int colour) {
      if (colour == 119) {
         return UNKNOWN; // a closed room next to a Wither door
      }
      for (RoomType type : values()) {
         if (type.mapColour == colour) {
            return type;
         }
      }
      return null;
   }
}
