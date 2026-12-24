package com.fluffyaddons.features.dungeons;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudEditorScreen;
import com.fluffyaddons.core.hud.HudLayout;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.PosElement;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.dungeons.map.DungeonScan;
import com.fluffyaddons.features.dungeons.rooms.DungeonRooms;
import com.fluffyaddons.features.dungeons.rooms.MapPainter;
import com.fluffyaddons.features.dungeons.rooms.MapPlayer;
import com.fluffyaddons.features.waypoints.Waypoints;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * Dungeon Map: every room the game has loaded shows up right away, darkened until you find it, in its real shape with
 * doors, name or secrets, checkmark, the Mimic room and teammates' heads, over a secrets / crypts / deaths line. Also
 * drawn by the Leap Menu's map layout. The scanner and the drawing are in rooms/.
 */
public final class DungeonMap extends Feature {
   public static final DungeonMap INSTANCE = new DungeonMap();
   static final String[] LABELS = {"Checkmarks", "Secrets", "Room name", "Room name + secrets", "Secrets + puzzle name"};
   static final String[] NAMES = {"Off", "Holding leap", "Always"};
   private static final Pattern TAB_SECRETS = Pattern.compile("Secrets Found: ([\\d.]+%)");
   private static final Pattern TAB_CRYPTS = Pattern.compile("Crypts: (\\d+)");
   private static final Pattern TAB_DEATHS = Pattern.compile("Deaths: \\(?(\\d+)\\)?");
   private static String infoLine = "";

   private DungeonMap() {
      super("dungeonmap", "Dungeon Map", "Live dungeon map: every room, doors, names, secrets and your teammates' heads", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "▦";
   }

   @Override
   public int iconColor() {
      return 0xFF8CE99A;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   public static Config c() {
      return Config.get();
   }

   /** The map's height in its own units: 128, plus the info line. */
   private static int height() {
      return 128 + (c().info ? 10 : 0);
   }

   @Override
   public void init() {
      Config.get();
      // NoammAddons' scanner still runs for the features built on its room data.
      DungeonScan.init();
      DungeonScan.wanted = () -> SecretWaypoints.INSTANCE.isEnabled() || PuzzleSolvers.INSTANCE.isEnabled()
         || Waypoints.wantsRooms();
      DungeonRooms.init(() -> this.isEnabled() || DungeonRecap.INSTANCE.isEnabled() || RoomAlerts.INSTANCE.isEnabled() || LeapMenu.INSTANCE.isEnabled() && LeapMenu.c().layout == 2 || DoorEsp.wantsScan());
      HudPos def = new HudPos(0.005F, 0.01F);
      HudLayout.register(new PosElement("Dungeon Map", () -> c().pos, def, () -> 128, DungeonMap::height,
         g -> draw(g, true, false), () -> c().save(), this::isEnabled));
      Guard.hudAfter(VanillaHudElements.OVERLAY_MESSAGE, FluffyAddons.id("dungeon_map"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen
            || !Dungeon.inDungeon() || c().hideInBoss && Dungeon.inBoss()) {
            return;
         }
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(c().pos.x(w), c().pos.y(h));
         g.pose().scale(c().pos.scale, c().pos.scale);
         draw(g, false, false);
         g.pose().popMatrix();
      });
      Guard.endTick(mc -> {
         try {
            this.tickFarChunks(mc);
            if (mc.player != null && mc.player.tickCount % 20 == 0 && this.isEnabled() && c().info && Dungeon.inDungeon()) {
               infoLine = readInfo(mc);
            }
         } catch (Throwable ignored) {
         }
      });
      Guard.collectSubmits(ctx -> {
         Config c = c();
         if (!this.isEnabled() || !c.mimicEsp || DungeonRooms.mimicKilled() || DungeonRooms.mimicChests().isEmpty() || Dungeon.inBoss()) {
            return;
         }
         Minecraft mc = Minecraft.getInstance();
         if (mc.level == null) {
            return;
         }
         for (BlockPos p : DungeonRooms.mimicChests()) {
            if (mc.level.getBlockState(p).is(Blocks.TRAPPED_CHEST)) {
               AABB box = new AABB(p);
               com.fluffyaddons.core.render.WorldBoxes.filled(ctx, box, 0x50000000 | c.mimicColor, true);
               com.fluffyaddons.core.render.WorldBoxes.outline(ctx, box, 0xFF000000 | c.mimicColor, 2.0F, true);
            }
         }
      });
   }

   // ---------------------------------------------------------------- whole dungeon up front

   private static boolean farSent;

   /**
    * The server only sends chunks within the view distance you report, so rooms past it don't exist on your side
    * until you walk closer. In dungeons this asks for a 16-chunk radius (see PlayerInformationMixin). Your own render
    * distance, and so your FPS, stays the same.
    */
   public static boolean wantFarChunks() {
      return INSTANCE.isEnabled() && c().showUndiscovered && c().loadWholeDungeon && Dungeon.inDungeon();
   }

   private void tickFarChunks(Minecraft mc) {
      if (mc.player == null || mc.getConnection() == null || mc.player.tickCount % 10 != 0) {
         return;
      }
      boolean want = wantFarChunks();
      if (want != farSent) {
         farSent = want;
         mc.options.broadcastOptions();
      }
   }

   /** Secrets / crypts / deaths from the tab list. */
   private static String readInfo(Minecraft mc) {
      if (mc.getConnection() == null) {
         return "";
      }
      String secrets = null;
      String crypts = null;
      String deaths = null;
      for (PlayerInfo p : mc.getConnection().getOnlinePlayers()) {
         Component dn = p.getTabListDisplayName();
         if (dn == null) {
            continue;
         }
         String s = Skyblock.strip(dn.getString());
         Matcher m;
         if (secrets == null && (m = TAB_SECRETS.matcher(s)).find()) {
            secrets = m.group(1);
         } else if (crypts == null && (m = TAB_CRYPTS.matcher(s)).find()) {
            crypts = m.group(1);
         } else if (deaths == null && (m = TAB_DEATHS.matcher(s)).find()) {
            deaths = m.group(1);
         }
      }
      StringBuilder sb = new StringBuilder();
      if (secrets != null) {
         sb.append("§6Secrets: §b").append(secrets).append("   ");
      }
      if (crypts != null) {
         int n = Integer.parseInt(crypts);
         sb.append(n >= 5 ? "§a" : "§c").append("Crypts: ").append(n).append("   ");
      }
      if (deaths != null) {
         int n = Integer.parseInt(deaths);
         sb.append("§cDeaths: ").append(n == 0 ? "§a" : "§c").append(n);
      }
      return sb.toString().trim();
   }

   // ---------------------------------------------------------------- drawing

   /** Draws the map at the current pose origin, 128 wide. forLeap: names always on, no background. */
   public static void draw(GuiGraphicsExtractor g, boolean preview, boolean forLeap) {
      Config c = c();
      Minecraft mc = Minecraft.getInstance();
      Font font = mc.font;
      int h = forLeap ? 128 : height();
      if (!forLeap) {
         int alpha = com.fluffyaddons.core.hud.HudStyle.opacity(Math.round((c.background >>> 24) / 2.55F));
         Draw.roundFill(g, 0, 0, 128, h, c.radius, Math.round(alpha * 2.55F) << 24 | c.background & 0xFFFFFF);
         if (c.borderWidth > 0) {
            int t = c.borderWidth;
            g.fill(0, 0, 128, t, c.border);
            g.fill(0, h - t, 128, h, c.border);
            g.fill(0, 0, t, h, c.border);
            g.fill(128 - t, 0, 128, h, c.border);
         }
      }
      if (!DungeonRooms.ready()) {
         String s = preview ? "Dungeon Map" : "Waiting for the dungeon...";
         g.text(font, s, 64 - font.width(s) / 2, 60, preview ? 0xFFFFFFFF : 0xFFAAAAAA, true);
         return;
      }
      MapPainter.draw(g, forLeap);
      if (!forLeap && c.info && !infoLine.isEmpty()) {
         float w = font.width(infoLine);
         float sc = Math.min(0.7F, 124.0F / Math.max(1, w));
         g.pose().pushMatrix();
         g.pose().translate(64, 129);
         g.pose().scale(sc, sc);
         g.text(font, infoLine, -font.width(infoLine) / 2, 0, 0xFFFFFFFF, true);
         g.pose().popMatrix();
      }
   }

   /** Whether the map has anything to show yet (the Leap Menu's map layout waits for this). */
   public static boolean ready() {
      return DungeonRooms.ready();
   }

   /** 128-space position of a teammate's head, or null. */
   public static float[] headAt(String name) {
      MapPlayer player = DungeonRooms.player(name);
      return player == null || player.dead || !player.placed() || !ready() ? null : MapPainter.position(player);
   }

   /** Head radius in 128-space, for the Leap Menu's click targets. */
   public static float headRadius() {
      return 4.0F * c().headScale * MapPainter.scale();
   }

   // ---------------------------------------------------------------- config & settings

   public static final class Config {
      private static Config instance;
      public HudPos pos = new HudPos(0.005F, 0.01F);
      public boolean hideInBoss = true;
      public boolean info = true;
      public int labels = 2;
      public boolean fitText = true;
      public float textScale = 1.0F;
      public float checkScale = 1.0F;
      public boolean shadow = true;
      public int roomRadius = 2;
      public int radius = 4;
      /** Rooms read from the world before you find them, darkened. */
      public boolean showUndiscovered = true;
      public boolean loadWholeDungeon = true;
      public int darken = 40;
      public boolean mimicRoom = true;
      public boolean mimicEsp = false;
      public int mimicColor = 0xFF5555;
      public boolean heads = true;
      public boolean ownHead = true;
      public int names = 1;
      public float headScale = 1.0F;
      public float nameScale = 0.5F;
      public int headBorder = 2;
      public boolean classBorder = true;
      public boolean classNames = true;
      public int background = 0xCC000000;
      public int border = 0x40FFFFFF;
      public int borderWidth = 0;
      // Room colours (RGB).
      public int normal = 0x6B3A11;
      public int entrance = 0x51FF00;
      public int puzzle = 0x750085;
      public int trap = 0xD87F33;
      public int miniboss = 0xFEDF00;
      public int blood = 0xFF0000;
      public int fairy = 0xE000FF;
      public int rare = 0xFFFF55;
      public int unknown = 0xAAAAAA;
      // Door colours (RGB).
      public int normalDoor = 0xFF8400;
      public int witherDoor = 0x28EE01;
      public int bloodDoor = 0x00E7A9;
      public int entranceDoor = 0x51FF00;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("dungeonmap-quoi", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("dungeonmap-quoi", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Dungeon Map", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Toggle("Hide in boss", () -> c.hideInBoss, v -> c.hideInBoss = v));
         this.rows.add(new Toggle("Secrets / crypts / deaths line", () -> c.info, v -> c.info = v));
         this.rows.add(new Header("Rooms"));
         this.rows.add(new Dropdown("Room text", LABELS, () -> c.labels, v -> c.labels = v));
         this.rows.add(new Toggle("Shrink text to fit the room", () -> c.fitText, v -> c.fitText = v));
         this.rows.add(new Slider("Text size", 0.5, 3.0, 0.05, () -> c.textScale, v -> c.textScale = (float)v, v -> String.format(Locale.ROOT, "%.2fx", v)));
         this.rows.add(new Slider("Checkmark size", 0.3, 1.5, 0.1, () -> c.checkScale, v -> c.checkScale = (float)v, v -> String.format(Locale.ROOT, "%.1fx", v)));
         this.rows.add(new Toggle("Text shadow", () -> c.shadow, v -> c.shadow = v));
         this.rows.add(new Slider("Room corner radius", 0, 6, 1, () -> c.roomRadius, v -> c.roomRadius = (int)Math.round(v), v -> Math.round(v) + "px"));
         this.rows.add(new Header("Undiscovered rooms"));
         this.rows.add(new Toggle("Show rooms you haven't found", () -> c.showUndiscovered, v -> c.showUndiscovered = v));
         this.rows.add(new Toggle("Load the whole dungeon at the start", () -> c.loadWholeDungeon, v -> c.loadWholeDungeon = v));
         this.rows.add(new Slider("Darken", 0, 100, 5, () -> c.darken, v -> c.darken = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Highlight Mimic room (F6/F7)", () -> c.mimicRoom, v -> c.mimicRoom = v));
         this.rows.add(new Toggle("Mimic chest ESP", () -> c.mimicEsp, v -> c.mimicEsp = v));
         this.rows.add(new Header("Players"));
         this.rows.add(new Toggle("Player heads", () -> c.heads, v -> c.heads = v));
         this.rows.add(new Toggle("Your own head", () -> c.ownHead, v -> c.ownHead = v));
         this.rows.add(new Dropdown("Player names", NAMES, () -> c.names, v -> c.names = v));
         this.rows.add(new Slider("Head size", 0.5, 3.0, 0.1, () -> c.headScale, v -> c.headScale = (float)v, v -> String.format(Locale.ROOT, "%.1fx", v)));
         this.rows.add(new Slider("Name size", 0.2, 1.5, 0.05, () -> c.nameScale, v -> c.nameScale = (float)v, v -> String.format(Locale.ROOT, "%.2fx", v)));
         this.rows.add(new Slider("Head border", 0, 6, 1, () -> c.headBorder, v -> c.headBorder = (int)Math.round(v), v -> Math.round(v) + "px"));
         this.rows.add(new Toggle("Class coloured border", () -> c.classBorder, v -> c.classBorder = v));
         this.rows.add(new Toggle("Class coloured names", () -> c.classNames, v -> c.classNames = v));
         this.rows.add(new Header("Look"));
         this.rows.add(new Slider("Background opacity", 0, 100, 5, () -> (c.background >>> 24) * 100.0 / 255.0,
            v -> c.background = Math.round((float)(v * 2.55)) << 24, v -> Math.round(v) + "%"));
         this.rows.add(new Slider("Corner radius", 0, 10, 1, () -> c.radius, v -> c.radius = (int)Math.round(v), v -> Math.round(v) + "px"));
         this.rows.add(new Slider("Border", 0, 4, 1, () -> c.borderWidth, v -> c.borderWidth = (int)Math.round(v), v -> Math.round(v) + "px"));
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
