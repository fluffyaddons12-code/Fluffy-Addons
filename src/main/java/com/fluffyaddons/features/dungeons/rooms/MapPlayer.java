package com.fluffyaddons.features.dungeons.rooms;

/** Someone on the map. Positions are in map units: a cell is 16 wide and the next one starts 20 further. */
public final class MapPlayer {
   public final String name;
   public String clazz = "";
   public boolean dead;
   public boolean self;
   /** The id of their marker on the hotbar map. */
   String marker = "";
   private boolean placed;
   private float x;
   private float z;
   private float yaw;
   private boolean drawn;
   private float drawnX;
   private float drawnZ;
   private float drawnYaw;

   MapPlayer(String name) {
      this.name = name;
   }

   void move(float x, float z, float yaw) {
      this.x = x;
      this.z = z;
      this.yaw = yaw;
      this.placed = true;
   }

   public boolean placed() {
      return this.placed;
   }

   /** The room they are in, or null. */
   public Room room() {
      return this.placed ? Floorplan.cell((int)Math.floor((this.x + 2) / 20), (int)Math.floor((this.z + 2) / 20)) : null;
   }

   /** Call once per drawing: the drawn position follows the real one smoothly. */
   public void glide() {
      float part = this.drawn ? 0.3F : 1.0F;
      this.drawn = true;
      this.drawnX += (this.x - this.drawnX) * part;
      this.drawnZ += (this.z - this.drawnZ) * part;
      this.drawnYaw += net.minecraft.util.Mth.wrapDegrees(this.yaw - this.drawnYaw) * part;
   }

   public float drawnX() {
      return this.drawn ? this.drawnX : this.x;
   }

   public float drawnZ() {
      return this.drawn ? this.drawnZ : this.z;
   }

   public float drawnYaw() {
      return this.drawnYaw;
   }
}
