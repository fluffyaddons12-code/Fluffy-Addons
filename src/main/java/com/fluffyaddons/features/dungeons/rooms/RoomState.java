package com.fluffyaddons.features.dungeons.rooms;

/** How far a room is, best first: a room only moves toward the front (puzzles can go back, they can be reset). */
public enum RoomState {
   GREEN, CLEARED, FAILED, DISCOVERED, UNOPENED, UNDISCOVERED;

   public boolean isCleared() {
      return this == GREEN || this == CLEARED;
   }

   boolean isFinished() {
      return this.ordinal() <= FAILED.ordinal();
   }
}
