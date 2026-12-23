package com.fluffyaddons.features.dungeons.rooms;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.features.dungeons.DungeonMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * Draws the {@link Floorplan} into a square of {@link #SIZE}. Everything is laid out in map units, in which a cell is
 * 16 wide with 4 between two cells, and scaled so that the floor fills the square.
 */
public final class MapPainter {
   public static final int SIZE = 128;
   private static final int MARGIN = 6;
   private static final int CELL = 16;
   private static final int GAP = 4;
   private static final int STEP = CELL + GAP;
   private static final int LINE_HEIGHT = 9;
   private static final int WHITE = 0xFFFFFFFF;
   private static final int GREEN = 0xFF55FF55;
   private static final int RED = 0xFFFF5555;
   private static final int GREY = 0xFFAAAAAA;

   private MapPainter() {
   }

   // ---------------------------------------------------------------- where things are

   private static int width() {
      return HotbarMap.columns() * STEP - GAP;
   }

   private static int height() {
      return HotbarMap.rows() * STEP - GAP;
   }

   /** How large one map unit is in the square. */
   public static float scale() {
      return (SIZE - 2 * MARGIN) / (float)Math.max(width(), height());
   }

   /** Where a player's head is in the square. */
   public static float[] position(MapPlayer player) {
      float scale = scale();
      return new float[]{SIZE / 2.0F + (player.drawnX() - width() / 2.0F) * scale, SIZE / 2.0F + (player.drawnZ() - height() / 2.0F) * scale};
   }

   // ---------------------------------------------------------------- drawing

   /** alwaysNames: with everyone's name and your own head, whatever the settings say. */
   public static void draw(GuiGraphicsExtractor g, boolean alwaysNames) {
      DungeonMap.Config c = DungeonMap.c();
      Font font = Minecraft.getInstance().font;
      float scale = scale();
      g.pose().pushMatrix();
      g.pose().translate(SIZE / 2.0F, SIZE / 2.0F);
      g.pose().scale(scale, scale);
      g.pose().translate(-width() / 2.0F, -height() / 2.0F);
      for (Door door : Floorplan.doors()) {
         if (shown(c, door.state)) {
            // The gap a doorway is in starts after the cell; across it, the doorway is in the middle.
            int x = door.gridX / 2 * STEP + (door.gridX % 2 == 1 ? CELL : (CELL - GAP) / 2);
            int z = door.gridZ / 2 * STEP + (door.gridZ % 2 == 1 ? CELL : (CELL - GAP) / 2);
            g.fill(x, z, x + GAP, z + GAP, colour(c, door));
         }
      }
      for (Room room : Floorplan.rooms()) {
         if (shown(c, room.state)) {
            drawFloor(g, room, colour(c, room), c.roomRadius);
         }
      }
      for (Room room : Floorplan.rooms()) {
         if (!shown(c, room.state)) {
            continue;
         }
         if (c.labels == 0) {
            drawCheckmark(g, font, room, 1.1F * c.checkScale);
         } else {
            drawLabel(g, font, room, c);
         }
      }
      if (!Dungeon.inBoss()) {
         boolean names = alwaysNames || c.names == 2 || c.names == 1 && holdingLeap();
         MapPlayer self = null;
         for (MapPlayer player : DungeonRooms.players()) {
            if (player.self) {
               self = player;
            } else {
               drawPlayer(g, font, player, c, names);
            }
         }
         if (self != null && (c.ownHead || alwaysNames)) {
            drawPlayer(g, font, self, c, false);
         }
      }
      g.pose().popMatrix();
   }

   private static boolean shown(DungeonMap.Config c, RoomState state) {
      return c.showUndiscovered || state != RoomState.UNDISCOVERED;
   }

   private static int colour(DungeonMap.Config c, Room room) {
      int colour = switch (room.info.type()) {
         case BLOOD -> c.blood;
         case CHAMPION -> c.miniboss;
         case ENTRANCE -> c.entrance;
         case FAIRY -> c.fairy;
         case NORMAL -> c.normal;
         case PUZZLE -> c.puzzle;
         case RARE -> c.rare;
         case TRAP -> c.trap;
         case UNKNOWN -> c.unknown;
      };
      if (room.state == RoomState.UNDISCOVERED || room.state == RoomState.UNOPENED) {
         colour = blend(colour, 0, c.darken / 100.0F);
      }
      if (c.mimicRoom && room == Floorplan.mimicRoom() && !DungeonRooms.mimicKilled()) {
         colour = blend(colour, c.mimicColor, 0.5F);
      }
      return 0xFF000000 | colour;
   }

   private static int colour(DungeonMap.Config c, Door door) {
      int colour = switch (door.type) {
         case BLOOD -> c.bloodDoor;
         case ENTRANCE -> c.entranceDoor;
         case WITHER -> door.locked ? c.witherDoor : c.normalDoor;
         case NORMAL, FAIRY -> c.normalDoor;
      };
      return 0xFF000000 | (door.state == RoomState.UNDISCOVERED ? blend(colour, 0, c.darken / 100.0F) : colour);
   }

   /** Between two colours: 0 is all from, 1 is all to. */
   private static int blend(int from, int to, float part) {
      int colour = 0;
      for (int shift = 0; shift <= 16; shift += 8) {
         colour |= Math.round((from >> shift & 0xFF) * (1.0F - part) + (to >> shift & 0xFF) * part) << shift;
      }
      return colour;
   }

   /** The cells of a room, with the gaps between them filled in. */
   private static void drawFloor(GuiGraphicsExtractor g, Room room, int colour, int radius) {
      for (int cell : room.cells) {
         int cellX = cell % Floorplan.CELLS;
         int cellZ = cell / Floorplan.CELLS;
         int x = cellX * STEP;
         int z = cellZ * STEP;
         boolean right = Floorplan.cell(cellX + 1, cellZ) == room;
         boolean below = Floorplan.cell(cellX, cellZ + 1) == room;
         if (radius > 0 && !right && !below && Floorplan.cell(cellX - 1, cellZ) != room && Floorplan.cell(cellX, cellZ - 1) != room) {
            Draw.roundFill(g, x, z, CELL, CELL, radius, colour);
            continue;
         }
         boolean diagonal = Floorplan.cell(cellX + 1, cellZ + 1) == room;
         g.fill(x, z, x + (right ? STEP : CELL), z + CELL, colour);
         if (below) {
            g.fill(x, z + CELL, x + (right && diagonal ? STEP : CELL), z + STEP, colour);
         }
         if (room.cells.size() == 3) {
            softenBend(g, room, cellX, cellZ, colour);
         }
      }
   }

   /** The inner corner of an L-shaped room is a little filled in. */
   private static void softenBend(GuiGraphicsExtractor g, Room room, int cellX, int cellZ, int colour) {
      boolean right = Floorplan.cell(cellX + 1, cellZ) == room;
      boolean below = Floorplan.cell(cellX, cellZ + 1) == room;
      if (right == (Floorplan.cell(cellX - 1, cellZ) == room) || below == (Floorplan.cell(cellX, cellZ - 1) == room)) {
         return;
      }
      int x = cellX * STEP + (right ? CELL : 0);
      int z = cellZ * STEP + (below ? CELL : 0);
      int outX = right ? 1 : -1;
      int outZ = below ? 1 : -1;
      g.fill(Math.min(x, x + outX), Math.min(z, z + 2 * outZ), Math.max(x, x + outX), Math.max(z, z + 2 * outZ), colour);
      g.fill(Math.min(x, x + 2 * outX), Math.min(z, z + outZ), Math.max(x, x + 2 * outX), Math.max(z, z + outZ), colour);
   }

   private static int textColour(RoomState state) {
      return switch (state) {
         case GREEN -> GREEN;
         case CLEARED -> WHITE;
         case FAILED -> RED;
         default -> GREY;
      };
   }

   private static void drawCheckmark(GuiGraphicsExtractor g, Font font, Room room, float size) {
      RoomType type = room.info.type();
      if (!room.state.isFinished() || type == RoomType.ENTRANCE || type == RoomType.FAIRY) {
         return;
      }
      Label label = room.label();
      centred(g, font, room.state == RoomState.FAILED ? "✖" : "✔", label.x, label.z - 4.0F * size, size, textColour(room.state), true);
   }

   private static void drawLabel(GuiGraphicsExtractor g, Font font, Room room, DungeonMap.Config c) {
      RoomType type = room.info.type();
      if (!room.identified() || type == RoomType.ENTRANCE || type == RoomType.FAIRY || type == RoomType.BLOOD) {
         return;
      }
      Label label = room.label();
      String[] lines = label.lines(room, c.labels);
      float lineHeight = Math.min(5.76F * c.textScale, label.height / (float)lines.length);
      if (c.fitText) {
         int widest = 1;
         for (String line : lines) {
            widest = Math.max(widest, font.width(line));
         }
         lineHeight = Math.min(lineHeight, label.width * LINE_HEIGHT / (float)widest);
      }
      float top = label.z - lines.length * lineHeight / 2.0F;
      for (int i = 0; i < lines.length; i++) {
         centred(g, font, lines[i], label.x, top + i * lineHeight, lineHeight / LINE_HEIGHT, textColour(room.state), c.shadow);
      }
   }

   private static void centred(GuiGraphicsExtractor g, Font font, String text, float x, float top, float scale, int colour, boolean shadow) {
      g.pose().pushMatrix();
      g.pose().translate(x, top);
      g.pose().scale(scale, scale);
      g.text(font, text, -font.width(text) / 2, 0, colour, shadow);
      g.pose().popMatrix();
   }

   private static void drawPlayer(GuiGraphicsExtractor g, Font font, MapPlayer player, DungeonMap.Config c, boolean name) {
      if (player.dead || !player.placed()) {
         return;
      }
      player.glide();
      int classColour = Dungeon.classColor(player.clazz);
      if (name) {
         centred(g, font, player.name, player.drawnX(), player.drawnZ() + 4.0F * c.headScale + 2.0F, c.nameScale, c.classNames ? classColour : WHITE, true);
      }
      g.pose().pushMatrix();
      g.pose().translate(player.drawnX(), player.drawnZ());
      g.pose().rotate((float)Math.toRadians(player.drawnYaw() + 180.0F));
      g.pose().scale(c.headScale, c.headScale);
      if (c.heads) {
         if (c.headBorder > 0) {
            float grow = 1.0F + c.headBorder / 16.0F;
            g.pose().pushMatrix();
            g.pose().scale(grow, grow);
            g.fill(-4, -4, 4, 4, c.classBorder ? classColour : 0xFF000000);
            g.pose().popMatrix();
         }
         PlayerFaceExtractor.extractRenderState(g, skin(player.name), -4, -4, 8);
      } else {
         int colour = c.classBorder ? classColour : WHITE;
         g.fill(-1, -4, 1, 3, colour);
         g.fill(-2, -2, 2, -1, colour);
      }
      g.pose().popMatrix();
   }

   private static boolean holdingLeap() {
      Minecraft mc = Minecraft.getInstance();
      return mc.player != null && switch (ItemData.id(mc.player.getMainHandItem())) {
         case "SPIRIT_LEAP", "INFINITE_SPIRIT_LEAP", "HAUNT_ABILITY" -> true;
         default -> false;
      };
   }

   private static PlayerSkin skin(String name) {
      PlayerInfo info = Minecraft.getInstance().getConnection() == null ? null : Minecraft.getInstance().getConnection().getPlayerInfo(name);
      return info == null ? DefaultPlayerSkin.getDefaultSkin() : info.getSkin();
   }

   /** Where a room's text goes and how much room it has. Worked out again when the room grows or the text changes. */
   static final class Label {
      private final float x;
      private final float z;
      private final int width;
      private final int height;
      private String[] lines;
      private int kind;
      private int found;
      private RoomInfo of;

      Label(List<Integer> cells) {
         int left = Floorplan.CELLS;
         int right = 0;
         int top = Floorplan.CELLS;
         int bottom = 0;
         int[] perRow = new int[Floorplan.CELLS];
         for (int cell : cells) {
            int cellX = cell % Floorplan.CELLS;
            int cellZ = cell / Floorplan.CELLS;
            left = Math.min(left, cellX);
            right = Math.max(right, cellX);
            top = Math.min(top, cellZ);
            bottom = Math.max(bottom, cellZ);
            perRow[cellZ]++;
         }
         float middle = (top + bottom) / 2.0F;
         if (right > left && bottom > top) {
            // An L has its text in the long row, where there is only space for one cell's height.
            boolean bend = cells.size() == 3;
            middle = bend ? perRow[top] == 2 ? top : bottom : middle;
            this.width = 2 * CELL;
            this.height = bend ? CELL : 2 * CELL;
         } else {
            this.width = (right - left) * STEP + CELL;
            this.height = (bottom - top) * STEP + CELL;
         }
         this.x = (left + right) / 2.0F * STEP + CELL / 2.0F;
         this.z = middle * STEP + CELL / 2.0F;
      }

      /** kind: the "Room text" setting. */
      private String[] lines(Room room, int kind) {
         int found = room.secretsFound();
         if (this.lines == null || this.kind != kind || this.found != found || this.of != room.info) {
            this.kind = kind;
            this.found = found;
            this.of = room.info;
            int all = room.info.secrets();
            boolean name = kind == 2 || kind == 3 || kind == 4 && (all == 0 || room.info.type() == RoomType.PUZZLE);
            List<String> text = new ArrayList<>();
            if (name) {
               text.addAll(List.of(room.name().split(" ")));
            }
            if (!name || kind == 3 && all > 0) {
               text.add(all == 0 ? "0" : found + "/" + all);
            }
            this.lines = text.toArray(String[]::new);
         }
         return this.lines;
      }
   }
}
