package com.fluffyaddons.features.dungeons;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.dungeons.rooms.Floorplan;
import com.fluffyaddons.features.dungeons.rooms.Room;
import com.fluffyaddons.features.dungeons.rooms.RoomType;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Door ESP: unopened Wither (coal) and Blood (red terracotta) doors, coloured by whether you have the key, plus a
 * box where you walk into the fairy room (an open doorway), and a box and tracer to Wither / Blood keys lying in the world.
 * Door grid and key messages from NoammAddons' DoorESP / DoorKeys (https://github.com/Noamm9/NoammAddons, CC0).
 */
public final class DoorEsp extends Feature {
   public static final DoorEsp INSTANCE = new DoorEsp();
   static final String[] STYLES = {"Outline", "Filled", "Filled + Outline"};

   private record Door(AABB box, boolean blood, boolean fairy) {
   }

   private final List<Door> doors = new ArrayList<>();
   private Entity key;
   private boolean keyIsBlood;
   private boolean hasWitherKey;
   private boolean hasBloodKey;
   private int tick;
   private Object level;
   /** Grid columns (z * 11 + x) that held a Wither door at some point, so an opened one isn't taken for the fairy doorway. */
   private final boolean[] witherSeen = new boolean[121];
   /** You have been in the fairy room. */
   private boolean fairyVisited;
   /** You have been in the fairy room and its Wither door is open: nothing left to guide to. */
   private boolean fairyDone;

   private DoorEsp() {
      super("dooresp", "Door & Key ESP", "Highlights Wither, Blood and Fairy room doors and the keys that open them", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "▮";
   }

   @Override
   public int iconColor() {
      return 0xFFFF6B6B;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      Guard.endTick(this::onTick);
      com.fluffyaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (!overlay) {
            this.onChat(PlainText.trimmed(message));
         }
      });
      Guard.collectSubmits(ctx -> {
         try {
            this.render(ctx);
         } catch (Throwable ignored) {
         }
      });
   }

   private void onChat(String s) {
      if (s.endsWith("has obtained Wither Key!") || s.equals("A Wither Key was picked up!")
         || s.contains("This key can only be used to open") && s.contains("WITHER")) {
         this.hasWitherKey = true;
      } else if (s.endsWith("has obtained Blood Key!") || s.equals("A Blood Key was picked up!")
         || s.contains("This key can only be used to open") && s.contains("BLOOD")) {
         this.hasBloodKey = true;
      } else if (s.endsWith("opened a WITHER door!")) {
         this.hasWitherKey = false;
      } else if (s.startsWith("The BLOOD DOOR has been opened")) {
         this.hasBloodKey = false;
      }
   }

   private void reset() {
      this.doors.clear();
      this.key = null;
      this.hasWitherKey = false;
      this.hasBloodKey = false;
      java.util.Arrays.fill(this.witherSeen, false);
      this.fairyVisited = false;
      this.fairyDone = false;
   }

   private void onTick(Minecraft mc) {
      if (mc.level != this.level) {
         this.level = mc.level;
         this.reset();
      }
      if (mc.level == null || mc.player == null || !this.isEnabled() || !Dungeon.inClear()) {
         this.reset();
         return;
      }
      if (++this.tick % 10 != 0) {
         return;
      }
      Config c = c();
      // Rooms sit on a 32-block grid from (-185, -185); doors are the half-steps between two rooms.
      this.doors.clear();
      if (c.doors || c.fairyDoor) {
         for (int gx = 0; gx <= 10; gx++) {
            for (int gz = 0; gz <= 10; gz++) {
               if ((gx + gz) % 2 == 0) {
                  continue;
               }
               int x = -185 + gx * 16;
               int z = -185 + gz * 16;
               Block b = mc.level.getBlockState(new BlockPos(x, 69, z)).getBlock();
               boolean wither = b == Blocks.COAL_BLOCK;
               String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).getPath();
               boolean blood = !wither && "red_terracotta".equals(id);
               if (wither) {
                  this.witherSeen[gz * 11 + gx] = true;
               }
               if (c.doors && (wither || blood)) {
                  this.doors.add(new Door(doorBox(x, z), blood, false));
               }
            }
         }
      }
      if (c.fairyDoor && !this.fairyDone) {
         this.findFairyDoor(mc);
      }
      this.key = null;
      if (c.witherKey || c.bloodKey) {
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof ArmorStand s && s.hasCustomName()) {
               String n = PlainText.of(s.getCustomName());
               if (c.witherKey && n.equals("Wither Key") || c.bloodKey && n.equals("Blood Key")) {
                  this.key = e;
                  this.keyIsBlood = n.startsWith("Blood");
                  break;
               }
            }
         }
      }
   }

   private static AABB doorBox(int x, int z) {
      return new AABB(x - 1, 69, z - 1, x + 2, 73, z + 2);
   }

   /**
    * The way into the fairy room has no door blocks, only an empty doorway, and the fairy room can have more of those
    * (puzzles, side rooms). No two rooms are connected in more than one way, so the entrance is the one doorway whose
    * other side leads back to the start without passing the fairy room.
    */
   private void findFairyDoor(Minecraft mc) {
      Room fairy = null;
      Room start = null;
      for (Room r : Floorplan.rooms()) {
         if (r.info.type() == RoomType.FAIRY) {
            fairy = r;
         } else if (r.info.type() == RoomType.ENTRANCE) {
            start = r;
         }
      }
      if (fairy == null) {
         return;
      }
      int col = fairy.cells.getFirst() % Floorplan.CELLS * 2;
      int row = fairy.cells.getFirst() / Floorplan.CELLS * 2;
      Room here = Floorplan.at(mc.player.getX(), mc.player.getZ());
      this.fairyVisited |= here == fairy;
      Set<Room> fromStart = Floorplan.connected(start, fairy);
      // Until the rooms in between are known: you haven't been in the fairy room, so you are on the start's side of it.
      Set<Room> fromHere = this.fairyVisited ? Set.of() : Floorplan.connected(here, fairy);
      Door entrance = null;
      Door likely = null;
      for (int side = 0; side < 4; side++) {
         int gx = col + (side == 0 ? 1 : side == 1 ? -1 : 0);
         int gz = row + (side == 2 ? 1 : side == 3 ? -1 : 0);
         if (gx < 0 || gx > 10 || gz < 0 || gz > 10) {
            continue;
         }
         int x = Floorplan.START + gx * 16;
         int z = Floorplan.START + gz * 16;
         LevelChunk chunk = mc.level.getChunkSource().getChunk(x >> 4, z >> 4, false);
         if (this.witherSeen[gz * 11 + gx]) {
            if (this.fairyVisited && chunk != null && chunk.getBlockState(new BlockPos(x, 69, z)).getBlock() != Blocks.COAL_BLOCK) {
               this.fairyDone = true;
               return;
            }
            continue;
         }
         if (Floorplan.door(gx, gz) == null && (chunk == null || !openDoorway(chunk, x, z))) {
            continue;
         }
         Room outside = Floorplan.cell(gx + gx - col >> 1, gz + gz - row >> 1);
         if (fromStart.contains(outside)) {
            entrance = new Door(doorBox(x, z), false, true);
         } else if (fromHere.contains(outside)) {
            likely = new Door(doorBox(x, z), false, true);
         }
      }
      if (entrance != null || likely != null) {
         this.doors.add(entrance != null ? entrance : likely);
      }
   }

   /** A floor with room to walk through above it. Outside a doorway there is a wall or nothing at all. */
   private static boolean openDoorway(LevelChunk chunk, int x, int z) {
      return !chunk.getBlockState(new BlockPos(x, 68, z)).isAir() && chunk.getBlockState(new BlockPos(x, 70, z)).isAir()
         && chunk.getBlockState(new BlockPos(x, 71, z)).isAir();
   }

   /** Whether this module needs the dungeon scanner to find the fairy room. */
   static boolean wantsScan() {
      return INSTANCE.isEnabled() && c().fairyDoor;
   }

   private void box(LevelRenderContext ctx, AABB box, int color, Config c) {
      int rgb = Palette.rgb(color);
      if (c.style != 0) {
         WorldBoxes.filled(ctx, box, Math.round(c.fillOpacity * 2.55F) << 24 | rgb, c.throughWalls);
      }
      if (c.style != 1) {
         WorldBoxes.outline(ctx, box, 0xFF000000 | rgb, c.lineWidth, c.throughWalls);
      }
   }

   private void render(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      if (!this.isEnabled() || mc.level == null || mc.player == null) {
         return;
      }
      Config c = c();
      for (Door d : this.doors) {
         if (d.fairy()) {
            this.box(ctx, d.box(), c.fairyDoorColor, c);
            continue;
         }
         boolean has = d.blood() ? this.hasBloodKey : this.hasWitherKey;
         this.box(ctx, d.box(), has ? c.hasKeyColor : c.noKeyColor, c);
      }
      Entity k = this.key;
      if (k != null && k.isAlive()) {
         float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         Vec3 p = k.getPosition(pt);
         int col = this.keyIsBlood ? c.bloodKeyColor : c.witherKeyColor;
         this.box(ctx, new AABB(p.x - 0.4, p.y + 1.2, p.z - 0.4, p.x + 0.4, p.y + 2.0, p.z + 0.4), col, c);
         if (c.tracer) {
            Vec3 cam = ctx.levelState().cameraRenderState.pos;
            Vec3 from = cam.add(mc.player.getViewVector(pt));
            WorldBoxes.line(ctx, from, new Vec3(p.x, p.y + 1.6, p.z), 0xFF000000 | Palette.rgb(col), c.lineWidth, true);
         }
      }
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.reset();
   }

   public static final class Config {
      private static Config instance;
      public boolean doors = true;
      public int noKeyColor = 12;
      public int hasKeyColor = 10;
      public boolean fairyDoor = true;
      public int fairyDoorColor = 13;
      public boolean witherKey = true;
      public int witherKeyColor = 8;
      public boolean bloodKey = true;
      public int bloodKeyColor = 4;
      public boolean tracer = true;
      public int style = 2;
      public boolean throughWalls = true;
      public float lineWidth = 2.5F;
      public int fillOpacity = 20;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("dooresp", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("dooresp", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Door & Key ESP", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Doors"));
         this.rows.add(new Toggle("Wither & Blood doors", () -> c.doors, v -> c.doors = v));
         this.rows.add(new ColorPicker("No key color", () -> c.noKeyColor, v -> c.noKeyColor = v));
         this.rows.add(new ColorPicker("Has key color", () -> c.hasKeyColor, v -> c.hasKeyColor = v));
         this.rows.add(new Toggle("Fairy room doorway", () -> c.fairyDoor, v -> c.fairyDoor = v));
         this.rows.add(new ColorPicker("Fairy doorway color", () -> c.fairyDoorColor, v -> c.fairyDoorColor = v));
         this.rows.add(new Header("Keys"));
         this.rows.add(new Toggle("Wither Key", () -> c.witherKey, v -> c.witherKey = v));
         this.rows.add(new ColorPicker("Wither Key color", () -> c.witherKeyColor, v -> c.witherKeyColor = v));
         this.rows.add(new Toggle("Blood Key", () -> c.bloodKey, v -> c.bloodKey = v));
         this.rows.add(new ColorPicker("Blood Key color", () -> c.bloodKeyColor, v -> c.bloodKeyColor = v));
         this.rows.add(new Toggle("Tracer to key", () -> c.tracer, v -> c.tracer = v));
         this.rows.add(new Header("Style"));
         this.rows.add(new Dropdown("Box style", STYLES, () -> c.style, v -> c.style = v));
         this.rows.add(new Toggle("Through walls", () -> c.throughWalls, v -> c.throughWalls = v));
         this.rows.add(new Slider("Line width", 1.0, 6.0, 0.5, () -> c.lineWidth, v -> c.lineWidth = (float)v, v -> String.format(java.util.Locale.ROOT, "%.1f", v)));
         this.rows.add(new Slider("Fill opacity", 5.0, 100.0, 5.0, () -> c.fillOpacity, v -> c.fillOpacity = (int)Math.round(v), v -> Math.round(v) + "%"));
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
