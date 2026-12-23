package com.fluffyaddons.features.dungeons.rooms;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A room of the current dungeon and the cells (0-35, row by row) it covers. */
public final class Room {
   public final List<Integer> cells = new ArrayList<>(4);
   public RoomInfo info;
   public RoomState state = RoomState.UNDISCOVERED;
   /** From the action bar; -1 until it was shown in here. */
   int counted = -1;
   /** Dungeon Recap: how long each player was in here before it was cleared (ms), and whether that clear was counted. */
   public final Map<String, Long> timeIn = new HashMap<>(4);
   public boolean clearCounted;
   private MapPainter.Label label;

   Room(RoomInfo info) {
      this.info = info;
   }

   public String name() {
      return this.info.name();
   }

   /** Whether the room was recognised in the world, so its name and secrets are known. */
   public boolean identified() {
      return this.info.known();
   }

   public int secretsFound() {
      return this.state == RoomState.GREEN || this.identified() && this.info.secrets() == 0 ? this.info.secrets() : Math.max(0, this.counted);
   }

   void add(int cell) {
      if (!this.cells.contains(cell)) {
         this.cells.add(cell);
         this.label = null;
      }
   }

   MapPainter.Label label() {
      if (this.label == null) {
         this.label = new MapPainter.Label(this.cells);
      }
      return this.label;
   }

   /** Takes over what is known about another room that turned out to be this one. */
   void absorb(Room other) {
      other.cells.forEach(this::add);
      if (other.state.compareTo(this.state) < 0) {
         this.state = other.state;
      }
      this.counted = Math.max(this.counted, other.counted);
      other.timeIn.forEach((player, ms) -> this.timeIn.merge(player, ms, Long::sum));
      this.clearCounted |= other.clearCounted;
   }

   /** Reads the state off the hotbar map: the colour in the room's middle (its checkmark) and in its corner. */
   void readMap(int middle, int corner) {
      if (middle == 0 || this.state == RoomState.GREEN && this.name().equals("Golden Oasis")) {
         return; // Golden Oasis' map colour changes again after its green checkmark
      }
      RoomType type = this.info.type();
      RoomState seen;
      if (middle == 34) {
         seen = RoomState.CLEARED;
      } else if (middle == 30) {
         seen = corner == 30 || type == RoomType.ENTRANCE ? RoomState.DISCOVERED : RoomState.GREEN;
      } else if (middle == 18) {
         seen = type == RoomType.PUZZLE ? RoomState.FAILED : type == RoomType.BLOOD ? RoomState.DISCOVERED : this.state;
      } else if (middle == 85 || middle == 119) {
         seen = RoomState.UNOPENED;
      } else {
         seen = this.state.isFinished() ? this.state : RoomState.DISCOVERED;
      }
      if (type == RoomType.PUZZLE || seen.compareTo(this.state) < 0) {
         this.state = seen;
      }
   }
}
