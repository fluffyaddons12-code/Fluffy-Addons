package com.fluffyaddons.features.dungeons.rooms;

import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PlainText;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/** Keeps the {@link Floorplan} of the current dungeon up to date while a module wants it: rooms, players, the Mimic. */
public final class DungeonRooms {
   private static final Pattern SECRETS = Pattern.compile("(\\d+)/(\\d+) Secrets");
   private static final String[] MIMIC_DEAD = {"mimic dead", "mimic killed", "$skytils-dungeon-score-mimic$", "child destroyed!",
      "mimic obliterated!", "you charmed a mimic"};
   private static final int MAP_SLOT = 8;

   private static final List<MapPlayer> PLAYERS = new ArrayList<>();
   private static final List<BlockPos> MIMIC_CHESTS = new ArrayList<>();
   private static BooleanSupplier wanted = () -> false;
   private static boolean mimicKilled;
   private static ClientLevel level;
   private static int ticks;

   private DungeonRooms() {
   }

   public static void init(BooleanSupplier wantedBy) {
      wanted = wantedBy;
      RoomInfo.load();
      clear();
      Guard.endTick(DungeonRooms::tick);
      ClientChunkEvents.CHUNK_LOAD.register((world, chunk) -> {
         if (world == level && active()) {
            WorldScan.chunkArrived(chunk);
         }
      });
      ChatBus.listen((message, overlay) -> {
         if (overlay) {
            readActionBar(message);
         } else if (!mimicKilled) {
            String text = PlainText.of(message).toLowerCase(Locale.ROOT);
            for (String line : MIMIC_DEAD) {
               mimicKilled |= text.contains(line);
            }
         }
      });
   }

   private static void readActionBar(net.minecraft.network.chat.Component message) {
      Room room = Floorplan.current;
      if (room == null) {
         return;
      }
      Matcher secrets = SECRETS.matcher(PlainText.of(message));
      if (secrets.find()) {
         room.counted = Integer.parseInt(secrets.group(1));
      }
   }

   private static boolean active() {
      return wanted.getAsBoolean() && Dungeon.inDungeon() && !Dungeon.inBoss();
   }

   /** Whether there is a map to show yet. */
   public static boolean ready() {
      return HotbarMap.placed() || !Floorplan.rooms().isEmpty();
   }

   public static List<MapPlayer> players() {
      return PLAYERS;
   }

   public static MapPlayer player(String name) {
      for (MapPlayer player : PLAYERS) {
         if (player.name.equalsIgnoreCase(name)) {
            return player;
         }
      }
      return null;
   }

   public static List<BlockPos> mimicChests() {
      return MIMIC_CHESTS;
   }

   public static boolean mimicKilled() {
      return mimicKilled;
   }

   public static void setMimicKilled() {
      mimicKilled = true;
   }

   private static void clear() {
      Floorplan.clear();
      WorldScan.clear();
      HotbarMap.clear();
      PLAYERS.clear();
      MIMIC_CHESTS.clear();
      mimicKilled = false;
   }

   private static void tick(Minecraft mc) {
      if (mc.level != level) {
         level = mc.level;
         clear();
      }
      if (level == null || mc.player == null || !active()) {
         return;
      }
      ticks++;
      int floor = Dungeon.floor();
      HotbarMap.assume(floor);
      if (PLAYERS.isEmpty() || ticks % 10 == 0) {
         updatePlayers(mc.player.getName().getString());
      }
      if (ticks % 4 == 0) {
         MapId id = mc.player.getInventory().getItem(MAP_SLOT).get(DataComponents.MAP_ID);
         MapItemSavedData map = id == null ? null : level.getMapData(id);
         if (map != null) {
            readMarkers(map.decorations);
            HotbarMap.read(map.colors, floor);
         }
      }
      WorldScan.tick(level);
      if (floor >= 6 && ticks % 20 == 0 && !mimicKilled && Floorplan.mimic == null) {
         findMimic();
      }
      Room room = Floorplan.at(mc.player.getX(), mc.player.getZ());
      Floorplan.current = room != null && room.identified() ? room : null;
      for (MapPlayer player : PLAYERS) {
         AbstractClientPlayer entity = player.self ? mc.player : loaded(player.name);
         if (entity != null && entity.isAlive()) {
            player.move(units(entity.getX()), units(entity.getZ()), entity.getYRot());
         }
      }
   }

   /** A world coordinate in map units. */
   private static float units(double world) {
      return (float)((world - Floorplan.START) / 32 * 20 + 8);
   }

   private static AbstractClientPlayer loaded(String name) {
      for (AbstractClientPlayer player : level.players()) {
         if (player.getName().getString().equals(name)) {
            return player;
         }
      }
      return null;
   }

   /** The team in tab list order; Hypixel numbers the markers on its map in the same order. */
   private static void updatePlayers(String self) {
      Map<String, MapPlayer> before = new HashMap<>();
      for (MapPlayer player : PLAYERS) {
         before.put(player.name, player);
      }
      PLAYERS.clear();
      for (Dungeon.Teammate mate : Dungeon.teammates()) {
         MapPlayer player = before.computeIfAbsent(mate.name(), MapPlayer::new);
         player.self = mate.name().equals(self);
         player.dead = mate.dead();
         if (!mate.clazz().isEmpty()) {
            player.clazz = mate.clazz();
         }
         PLAYERS.add(player);
      }
   }

   /** Teammates too far away to be loaded, from their markers. Your own marker is the frame. */
   private static void readMarkers(Map<String, MapDecoration> markers) {
      if (!HotbarMap.placed()) {
         return;
      }
      List<MapPlayer> others = new ArrayList<>(4);
      for (MapPlayer player : PLAYERS) {
         if (!player.self && !player.dead) {
            others.add(player);
         }
      }
      markers.forEach((id, marker) -> {
         int number = id.isEmpty() ? -1 : Character.digit(id.charAt(id.length() - 1), 10);
         if (number >= 0 && number < others.size() && marker.type().value() != MapDecorationTypes.FRAME.value()) {
            others.get(number).marker = id;
         }
      });
      for (MapPlayer player : others) {
         MapDecoration marker = markers.get(player.marker);
         if (marker != null && loaded(player.name) == null) {
            player.move(HotbarMap.unitsX(marker.x()), HotbarMap.unitsZ(marker.y()), marker.rot() * 22.5F);
         }
      }
   }

   /** The Mimic is a trapped chest more than its room usually has. */
   private static void findMimic() {
      Map<Room, List<BlockPos>> chests = new HashMap<>();
      for (int x = -13; x <= 0; x++) {
         for (int z = -13; z <= 0; z++) {
            LevelChunk chunk = level.getChunkSource().getChunk(x, z, false);
            if (chunk == null) {
               continue;
            }
            for (BlockEntity entity : chunk.getBlockEntities().values()) {
               if (entity.getBlockState().is(Blocks.TRAPPED_CHEST)) {
                  BlockPos pos = entity.getBlockPos();
                  Room room = Floorplan.at(pos.getX(), pos.getZ());
                  if (room != null && room.identified() && room.info.type() != RoomType.TRAP) {
                     chests.computeIfAbsent(room, r -> new ArrayList<>(2)).add(pos.immutable());
                  }
               }
            }
         }
      }
      chests.forEach((room, found) -> {
         if (Floorplan.mimic == null && found.size() > room.info.trappedChests()) {
            Floorplan.mimic = room;
            MIMIC_CHESTS.addAll(found);
         }
      });
   }
}
