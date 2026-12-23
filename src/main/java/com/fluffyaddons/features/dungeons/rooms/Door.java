package com.fluffyaddons.features.dungeons.rooms;

/** A doorway between two rooms, at a step of the 11 x 11 grid where exactly one coordinate is odd. */
public final class Door {
   public enum Type { NORMAL, WITHER, BLOOD, ENTRANCE, FAIRY }

   public final int gridX;
   public final int gridZ;
   public Type type;
   public RoomState state = RoomState.UNDISCOVERED;
   /** Still shut, as far as the map shows. */
   public boolean locked;

   Door(int gridX, int gridZ, Type type) {
      this.gridX = gridX;
      this.gridZ = gridZ;
      this.type = type;
      this.locked = type == Type.WITHER || type == Type.BLOOD;
   }

   void readMap(int colour) {
      this.type = switch (colour) {
         case 18 -> Type.BLOOD;
         case 30 -> Type.ENTRANCE;
         case 82 -> Type.FAIRY;
         case 119 -> Type.WITHER;
         default -> Type.NORMAL;
      };
      this.state = colour == 85 || colour == 119 ? RoomState.UNOPENED : RoomState.DISCOVERED;
      this.locked = this.type == Type.BLOOD || this.type == Type.WITHER;
   }
}
