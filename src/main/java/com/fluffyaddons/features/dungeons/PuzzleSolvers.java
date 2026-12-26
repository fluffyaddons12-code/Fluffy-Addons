package com.fluffyaddons.features.dungeons;

import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.core.util.PlainText;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudEditorScreen;
import com.fluffyaddons.core.hud.HudLayout;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.PosElement;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.F7;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.features.dungeons.map.DungeonScan;
import com.fluffyaddons.features.dungeons.map.RoomDb;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Puzzle Solvers: Blaze, Three Weirdos, Creeper Beams, Boulder, Quiz, Teleport Maze, Water Board, Tic Tac Toe, Ice Path,
 * Ice Fill. Each can be turned on on its own. Needs the room data and rotation from the
 * Dungeon Map scanner. Ported from NoammAddons' puzzle solvers (https://github.com/Noamm9/NoammAddons, CC0); the
 * solution tables (beams, boulder, quiz, water) are NoammAddons' data, downloaded with the room data.
 */
public final class PuzzleSolvers extends Feature {
   public static final PuzzleSolvers INSTANCE = new PuzzleSolvers();

   private DungeonScan.Unique room;
   private String roomName = "";
   private BlockPos center = BlockPos.ZERO;
   private int rotation;
   private boolean entered;
   private ClientLevel level;
   /** The puzzle room the progress below belongs to: kept while you step out, dropped once you enter another puzzle. */
   private String stateName = "";
   private int retry;

   private PuzzleSolvers() {
      super("puzzlesolvers", "Puzzle Solvers", "Solves every dungeon puzzle: Blaze, Weirdos, Beams, Boulder, Quiz, Teleport Maze, Water, Tic Tac Toe, Ice", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "✪";
   }

   @Override
   public int iconColor() {
      return 0xFFB197FC;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   // ---------------------------------------------------------------- wiring

   @Override
   public void init() {
      Config.get();
      Guard.endTick(mc -> {
         try {
            this.tick(mc);
         } catch (Throwable ignored) {
         }
      });
      com.fluffyaddons.core.util.ChatBus.listen((msg, overlay) -> {
         if (overlay || !this.isEnabled() || !Dungeon.inDungeon()) {
            return;
         }
         try {
            String s = PlainText.of(msg);
            if (s.startsWith("You used the Architect's First Draft to reset Water Board")) {
               this.clearWater();
            }
            this.weirdosChat(s);
            this.quizChat(s);
         } catch (Throwable ignored) {
         }
      });
      UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
         if (!world.isClientSide() || !this.isEnabled() || !Dungeon.inClear()) {
            return InteractionResult.PASS;
         }
         try {
            return this.interact(world.getBlockState(hit.getBlockPos()), hit.getBlockPos());
         } catch (Throwable t) {
            return InteractionResult.PASS;
         }
      });
      PacketHooks.register(packet -> {
         if (!this.isEnabled() || !Dungeon.inDungeon()) {
            return false;
         }
         try {
            if (packet instanceof ClientboundPlayerPositionPacket p) {
               this.mazeTeleport(p);
            } else if (packet instanceof ClientboundAddEntityPacket a && a.getType() == EntityTypes.ITEM_FRAME && this.in("Tic Tac Toe")) {
               this.tttDirty = 3;
            }
         } catch (Throwable ignored) {
         }
         return false;
      });
      Guard.collectSubmits(ctx -> {
         try {
            this.render(ctx);
         } catch (Throwable ignored) {
         }
      });
      HudPos def = new HudPos(0.5F, 0.3F);
      HudLayout.register(new PosElement("Puzzle Info", () -> c().hudPos, def, () -> 150, () -> 40,
         g -> g.text(Minecraft.getInstance().font, "§dQuiz §7(1/3): §b10.0s", 0, 0, 0xFFFFFFFF, true), () -> c().save(), this::isEnabled));
      Guard.hudAfter(VanillaHudElements.OVERLAY_MESSAGE, FluffyAddons.id("puzzle_info"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen || !Dungeon.inDungeon()) {
            return;
         }
         List<String> lines = this.hudLines();
         if (lines.isEmpty()) {
            return;
         }
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(c().hudPos.x(w), c().hudPos.y(h));
         g.pose().scale(c().hudPos.scale, c().hudPos.scale);
         int y = 0;
         for (String l : lines) {
            g.text(mc.font, l, 0, y, 0xFFFFFFFF, true);
            y += 10;
         }
         g.pose().popMatrix();
      });
   }

   private boolean in(String name) {
      return this.entered && this.roomName.equals(name);
   }

   private void tick(Minecraft mc) {
      if (mc.level != this.level) {
         this.level = mc.level;
         this.exitRoom();
         this.clearState();
         this.quizReset();
      }
      if (!this.isEnabled() || mc.player == null || mc.level == null || !Dungeon.inDungeon()) {
         return;
      }
      if (Dungeon.inBoss()) {
         this.exitRoom();
         return;
      }
      DungeonScan.Unique now = DungeonScan.currentRoom;
      if (now != this.room) {
         this.exitRoom();
         this.room = now;
      }
      if (this.room != null && !this.entered && this.room.rotation != null && this.room.main != null) {
         this.entered = true;
         this.roomName = this.room.name;
         this.center = new BlockPos(this.room.main.x, 0, this.room.main.z);
         this.rotation = this.room.rotation;
         this.enterRoom(mc);
      }
      if (this.waterPattern >= 0) {
         this.tickWater(mc.level);
      }
      if (!this.active()) {
         return;
      }
      if (--this.retry <= 0) {
         this.retry = 10;
         this.solveRoom(mc);
      }
      if (this.roomName.contains("Blaze")) {
         this.tickBlaze(mc);
      }
      if (this.in("Ice Path")) {
         this.tickIcePath(mc);
      }
      if (this.in("Tic Tac Toe") && ((this.tttDirty > 0 && --this.tttDirty == 0) || mc.player.tickCount % 10 == 0)) {
         this.solveTtt(mc);
      }
   }

   private static boolean isPuzzle(String name) {
      return switch (name) {
         case "Creeper Beams", "Boulder", "Quiz", "Teleport Maze", "Tic Tac Toe", "Ice Fill", "Ice Path", "Water Board", "Three Weirdos" -> true;
         default -> name.contains("Blaze");
      };
   }

   /** In a puzzle room this module solves. */
   private boolean active() {
      return this.entered && this.roomName.equals(this.stateName);
   }

   private void enterRoom(Minecraft mc) {
      if (!isPuzzle(this.roomName)) {
         return;
      }
      if (!this.roomName.equals(this.stateName)) {
         this.clearState();
         this.stateName = this.roomName;
      }
      this.retry = 0;
      if (this.roomName.equals("Quiz")) {
         this.enterQuiz();
      } else if (this.roomName.equals("Tic Tac Toe")) {
         this.tttDirty = 3;
      } else if (this.roomName.contains("Blaze")) {
         this.blazeReversed = this.roomName.equalsIgnoreCase("Lower Blaze");
         this.blazeLast = 10;
      }
   }

   /**
    * The puzzles read from the room's blocks. Tried twice a second until solved: when you walk in, the far side of the
    * room or the solution data may not have arrived yet.
    */
   private void solveRoom(Minecraft mc) {
      Config c = c();
      ClientLevel lvl = mc.level;
      boolean cleared = this.room.main.state == DungeonScan.State.GREEN;
      switch (this.roomName) {
         case "Creeper Beams" -> {
            if (cleared) {
               this.beams.clear();
            } else if (c.beams) {
               this.solveBeams(lvl);
            }
         }
         case "Boulder" -> {
            if (cleared) {
               this.boulder.clear();
            } else if (c.boulder && !this.boulderSolved) {
               this.solveBoulder(lvl);
            }
         }
         case "Teleport Maze" -> {
            if (c.maze && !this.mazeUsed && (this.mazePads == null || this.mazePads.size() < MAZE_PADS)) {
               this.scanMaze(lvl);
            }
         }
         case "Ice Fill" -> {
            if (c.iceFill && !cleared && !this.iceSolving && this.iceFill.size() < 3 && this.iceTries < 8) {
               this.solveIceFill(lvl);
            }
         }
         case "Water Board" -> {
            if (cleared) {
               this.clearWater();
            } else if (this.waterPattern < 0) {
               this.solveWater(lvl);
            }
         }
         default -> {
         }
      }
   }

   /** Stepping out keeps the progress: a half done puzzle can't be read from its blocks again. */
   private void exitRoom() {
      this.entered = false;
      this.room = null;
      this.roomName = "";
      this.blazes.clear();
      this.iceFish = null;
      this.iceLast = null;
      this.icePath.clear();
      this.tttBest.clear();
   }

   private void clearState() {
      this.stateName = "";
      this.blazes.clear();
      this.weirdoCorrect = null;
      this.weirdoWrong.clear();
      this.beams.clear();
      this.boulder.clear();
      this.boulderSolved = false;
      this.mazePads = null;
      this.mazeUsed = false;
      this.clearWater();
      this.tttBest.clear();
      this.icePath.clear();
      this.iceFish = null;
      this.iceLast = null;
      this.iceFill.clear();
      this.iceTries = 0;
   }

   private InteractionResult interact(BlockState state, BlockPos pos) {
      Config c = c();
      Block b = state.getBlock();
      if (this.in("Three Weirdos") && pos.equals(this.weirdoCorrect)) {
         this.weirdoCorrect = null;
         this.weirdoWrong.clear();
      }
      if (this.in("Boulder")) {
         if (b instanceof ButtonBlock || b instanceof LeverBlock || b instanceof WallSignBlock) {
            this.boulder.removeIf(box -> box[1].equals(pos));
         } else if (b instanceof ChestBlock) {
            this.boulder.clear();
         }
      }
      if (this.in("Quiz") && c.quiz && c.quizBlockWrong && this.quizPos != null && this.quizCorrect >= 0
         && !Minecraft.getInstance().player.isShiftKeyDown()) {
         for (int i = 0; i < 3; i++) {
            if (this.quizPos[i].distManhattan(pos) <= 1 && i != this.quizCorrect) {
               return InteractionResult.FAIL;
            }
         }
      }
      // Your own flick of the water lever starts the clock: the block only changes a ping later.
      if (this.in("Water Board") && this.waterPattern >= 0 && this.waterStart < 0 && pos.equals(this.leverPos(Lever.WATER))) {
         this.waterClickAt = F7.serverTicks();
      }
      if (this.in("Tic Tac Toe") && c.ttt && c.tttBlockWrong && b == Blocks.STONE_BUTTON && !this.tttBest.isEmpty() && !this.tttBest.contains(pos)) {
         return InteractionResult.FAIL;
      }
      return InteractionResult.PASS;
   }

   static BlockPos real(BlockPos rel, BlockPos center, int rotation) {
      return DungeonScan.realCoord(rel, center, rotation);
   }

   private static final Map<String, JsonElement> DATA = new HashMap<>();

   private static JsonElement data(String name) {
      JsonElement d = DATA.get(name);
      if (d == null) {
         String s = RoomDb.dataFile(name);
         if (s != null) {
            DATA.put(name, d = JsonParser.parseString(s));
         }
      }
      return d;
   }

   // ---------------------------------------------------------------- Blaze

   private static final Pattern BLAZE_HP = Pattern.compile("^\\[Lv\\d+].*Blaze [\\d.,]+[kKmMbB]?/([\\d.,]+)([kKmMbB]?)[^\\d/]*$");
   private final List<Blaze> blazes = new ArrayList<>();
   private boolean blazeReversed;
   private int blazeLast = 10;

   private void tickBlaze(Minecraft mc) {
      if (!c().blaze) {
         return;
      }
      Map<Integer, Double> hp = new HashMap<>();
      List<Blaze> found = new ArrayList<>();
      for (Entity e : mc.level.entitiesForRendering()) {
         if (!(e instanceof ArmorStand s) || s.getCustomName() == null) {
            continue;
         }
         Matcher m = BLAZE_HP.matcher(PlainText.of(s.getCustomName()));
         if (!m.find()) {
            continue;
         }
         Blaze b = blazeOf(mc.level, s, hp);
         if (b != null) {
            hp.put(b.getId(), health(m.group(1), m.group(2)));
            found.add(b);
         }
      }
      found.sort(Comparator.comparingDouble(b -> hp.get(b.getId())));
      if (this.blazeReversed) {
         java.util.Collections.reverse(found);
      }
      this.blazes.clear();
      this.blazes.addAll(found);
      if (found.isEmpty() && this.blazeLast == 1 && c().blazeDoneMessage) {
         Chat.command("pc Blaze Done!");
      }
      this.blazeLast = found.size();
   }

   private static double health(String number, String unit) {
      double v = Double.parseDouble(number.replace(",", ""));
      return switch (unit.toLowerCase(java.util.Locale.ROOT)) {
         case "k" -> v * 1e3;
         case "m" -> v * 1e6;
         case "b" -> v * 1e9;
         default -> v;
      };
   }

   /** The living blaze under a name tag: the one spawned right before the tag, else the closest one below it. */
   private static Blaze blazeOf(ClientLevel lvl, ArmorStand tag, Map<Integer, Double> used) {
      if (lvl.getEntity(tag.getId() - 1) instanceof Blaze b && b.distanceToSqr(tag) < 9.0) {
         return b.isAlive() && !used.containsKey(b.getId()) ? b : null;
      }
      Blaze best = null;
      double bestD = Double.MAX_VALUE;
      for (Blaze b : lvl.getEntitiesOfClass(Blaze.class, tag.getBoundingBox().expandTowards(0, -2, 0))) {
         double dx = b.getX() - tag.getX();
         double dz = b.getZ() - tag.getZ();
         double d = dx * dx + dz * dz;
         if (b.isAlive() && !used.containsKey(b.getId()) && d < bestD) {
            bestD = d;
            best = b;
         }
      }
      return best;
   }

   // ---------------------------------------------------------------- Three Weirdos

   private static final Pattern NPC = Pattern.compile("^\\[NPC] (\\w+): (.+)$");
   private static final Pattern[] WEIRDO_RIGHT = {
      Pattern.compile("The reward is not in my chest!"),
      Pattern.compile("At least one of them is lying, and the reward is not in .+'s chest.?"),
      Pattern.compile("My chest doesn't have the reward. We are all telling the truth.?"),
      Pattern.compile("My chest has the reward and I'm telling the truth!"),
      Pattern.compile("The reward isn't in any of our chests.?"),
      Pattern.compile("Both of them are telling the truth. Also, .+ has the reward in their chest.?")
   };
   private static final Pattern[] WEIRDO_WRONG = {
      Pattern.compile("One of us is telling the truth[.!]?"),
      Pattern.compile("They are both telling the truth\\. The reward isn't in .+'s chest[.!]?"),
      Pattern.compile("We are all telling the truth[.!]?"),
      Pattern.compile("\\w+ is telling the truth and the reward is in (?:his|her|their) chest[.!]?"),
      Pattern.compile("My chest doesn't have the reward\\. At least one of the others is telling the truth[.!]?"),
      Pattern.compile("One of the others is lying[.!]?"),
      Pattern.compile("They are both telling the truth, the reward is in .+'s chest[.!]?"),
      Pattern.compile("They are both lying, the reward is in my chest[.!]?"),
      Pattern.compile("The reward is in my chest[.!]?"),
      Pattern.compile("The reward is not in my chest\\. They are both lying[.!]?"),
      Pattern.compile("\\w+ is telling the truth[.!]?"),
      Pattern.compile("My chest has the reward[.!]?")
   };
   private BlockPos weirdoCorrect;
   private final Set<BlockPos> weirdoWrong = new HashSet<>();

   private void weirdosChat(String s) {
      if (!c().weirdos || !this.in("Three Weirdos")) {
         return;
      }
      Matcher m = NPC.matcher(s.trim());
      if (!m.find()) {
         return;
      }
      String npc = m.group(1);
      String text = m.group(2);
      boolean right = says(WEIRDO_RIGHT, text);
      // Anything else they say is small talk, not a clue.
      if (!right && !says(WEIRDO_WRONG, text)) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e instanceof ArmorStand && Math.abs(e.getX() - this.center.getX()) < 16 && Math.abs(e.getZ() - this.center.getZ()) < 16
            && PlainText.trimmed(e.getName()).equals(npc)) {
            BlockPos npcPos = new BlockPos((int)Math.floor(e.getX()), 69, (int)Math.floor(e.getZ()));
            BlockPos chest = npcPos.offset(DungeonScan.rotate(new BlockPos(1, 0, 0), 360 - this.rotation));
            if (right) {
               this.weirdoCorrect = chest;
               ModSounds.play("puzzlesolvers", SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 1.0F);
            } else {
               this.weirdoWrong.add(chest);
            }
            return;
         }
      }
   }

   private static boolean says(Pattern[] lines, String text) {
      for (Pattern p : lines) {
         if (p.matcher(text).matches()) {
            return true;
         }
      }
      return false;
   }

   // ---------------------------------------------------------------- Creeper Beams

   private static final int[] BEAM_COLORS = {0xFF5555, 0x55FF55, 0x5555FF, 0xFFFF55, 0x55FFFF, 0xFFAA00, 0xFFFFFF, 0xFF55FF};
   /** start, end, colour (as BlockPos x = rgb). */
   private final List<Object[]> beams = new ArrayList<>();

   private void solveBeams(ClientLevel lvl) {
      this.beams.clear();
      JsonElement d = data("creeperBeamSolutions.json");
      if (d == null) {
         return;
      }
      int rot = 360 - this.rotation + 180;
      int ci = 0;
      for (JsonElement pair : d.getAsJsonArray()) {
         JsonArray a = pair.getAsJsonArray().get(0).getAsJsonArray();
         JsonArray b = pair.getAsJsonArray().get(1).getAsJsonArray();
         BlockPos s = real(new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()), this.center, rot);
         BlockPos e = real(new BlockPos(b.get(0).getAsInt(), b.get(1).getAsInt(), b.get(2).getAsInt()), this.center, rot);
         // The table lists one pair twice; drawing it twice would mix two colours.
         boolean seen = this.beams.stream().anyMatch(o -> s.equals(o[0]) && e.equals(o[1]) || s.equals(o[1]) && e.equals(o[0]));
         if (!seen && beamBlock(lvl.getBlockState(s)) && beamBlock(lvl.getBlockState(e))) {
            this.beams.add(new Object[]{s, e, BEAM_COLORS[ci++ % BEAM_COLORS.length]});
         }
      }
   }

   private static boolean beamBlock(BlockState s) {
      return s.is(Blocks.PRISMARINE) || s.is(Blocks.SEA_LANTERN);
   }

   // ---------------------------------------------------------------- Boulder

   /** box, click, render. */
   private final List<BlockPos[]> boulder = new ArrayList<>();
   private boolean boulderSolved;

   private void solveBoulder(ClientLevel lvl) {
      this.boulder.clear();
      JsonElement d = data("boulderSolutions.json");
      if (d == null) {
         return;
      }
      int rot = 360 - this.rotation + 180;
      StringBuilder sb = new StringBuilder();
      for (int z = 0; z <= 5; z++) {
         for (int x = 0; x <= 6; x++) {
            BlockPos p = real(new BlockPos(-9 + x * 3, 65, -9 + z * 3), this.center, rot);
            sb.append(lvl.getBlockState(p).isAir() ? '0' : '1');
         }
      }
      JsonElement sol = d.getAsJsonObject().get(sb.toString());
      if (sol == null) {
         return;
      }
      this.boulderSolved = true;
      for (JsonElement el : sol.getAsJsonArray()) {
         JsonArray a = el.getAsJsonArray();
         BlockPos box = real(new BlockPos(a.get(0).getAsInt(), 65, a.get(1).getAsInt()), this.center, rot);
         BlockPos click = real(new BlockPos(a.get(2).getAsInt(), 65, a.get(3).getAsInt()), this.center, rot);
         this.boulder.add(new BlockPos[]{box, click});
      }
   }

   // ---------------------------------------------------------------- Quiz

   private BlockPos[] quizPos;
   private int quizCorrect = -1;
   private List<String> quizAnswers;
   private int quizStage;
   private long quizUntil;

   private void enterQuiz() {
      int rot = 360 - this.rotation;
      this.quizPos = new BlockPos[]{real(new BlockPos(5, 70, -9), this.center, rot), real(new BlockPos(0, 70, -6), this.center, rot),
         real(new BlockPos(-5, 70, -9), this.center, rot)};
   }

   private void quizReset() {
      this.quizPos = null;
      this.quizStage = 0;
      this.quizUntil = 0L;
      this.quizCorrect = -1;
      this.quizAnswers = null;
   }

   private void quizChat(String text) {
      if (!c().quiz) {
         return;
      }
      if (text.indexOf('\n') < 0) {
         this.quizLine(text);
         return;
      }
      for (String line : text.split("\n")) {
         this.quizLine(line);
      }
   }

   private void quizLine(String message) {
      String t = message.trim();
      if (message.contains("I am Oruo the Omniscient. I have lived many lives.")) {
         this.quizNext(1, 11000L);
         return;
      }
      if (message.contains("2 questions left... Then you will have proven your worth to me!")) {
         this.quizNext(2, 5000L);
         return;
      }
      if (message.contains("One more question!")) {
         this.quizNext(3, 5000L);
         return;
      }
      if (message.startsWith("[STATUE] Oruo the Omniscient: ") 
         && (message.contains("answered the final question") || message.contains("chose the wrong answer"))) {
         this.quizStage = 0;
         this.quizCorrect = -1;
         return;
      }
      if (t.startsWith("ⓐ") || t.startsWith("ⓑ") || t.startsWith("ⓒ")) {
         if (this.quizAnswers == null) {
            return;
         }
         // The whole option has to match: "15 Fairy Souls" also ends with "5 Fairy Souls".
         String option = t.substring(1).trim();
         for (String a : this.quizAnswers) {
            if (option.equalsIgnoreCase(a)) {
               this.quizCorrect = t.charAt(0) - 'ⓐ';
               Chat.mod("§dQuiz §f> §aAnswer: §b" + t.charAt(0) + " " + a);
               return;
            }
         }
         return;
      }
      if (t.equals("What SkyBlock year is it?")) {
         long year = (System.currentTimeMillis() / 1000L - 1560276000L) / 446400L + 1;
         this.quizAnswers = List.of("Year " + year);
         return;
      }
      JsonElement d = data("quizSolutions.json");
      if (d == null) {
         return;
      }
      for (Map.Entry<String, JsonElement> e : d.getAsJsonObject().entrySet()) {
         if (message.contains(e.getKey())) {
            List<String> answers = new ArrayList<>();
            for (JsonElement a : e.getValue().getAsJsonArray()) {
               answers.add(a.getAsString());
            }
            this.quizAnswers = answers;
            return;
         }
      }
   }

   private void quizNext(int stage, long time) {
      this.quizStage = stage;
      this.quizUntil = System.currentTimeMillis() + time;
      this.quizCorrect = -1;
      this.quizAnswers = null;
   }

   // ---------------------------------------------------------------- Teleport Maze

   private static final class Pad {
      final BlockPos pos;
      final int cell;
      double angle;
      boolean bad;

      Pad(BlockPos pos, int cell) {
         this.pos = pos;
         this.cell = cell;
      }
   }

   private static final int MAZE_PADS = 30;
   private List<Pad> mazePads;
   private boolean mazeUsed;
   private int mazeMinX;
   private int mazeMinZ;

   private void scanMaze(ClientLevel lvl) {
      List<Pad> pads = new ArrayList<>();
      int minX = Integer.MAX_VALUE;
      int minZ = Integer.MAX_VALUE;
      List<BlockPos> found = new ArrayList<>();
      for (int dx = 0; dx <= 31; dx++) {
         for (int dz = 0; dz <= 31; dz++) {
            BlockPos p = new BlockPos(this.center.getX() + dx - 16, 69, this.center.getZ() + dz - 16);
            if (lvl.getBlockState(p).is(Blocks.END_PORTAL_FRAME)) {
               found.add(p);
               minX = Math.min(minX, p.getX());
               minZ = Math.min(minZ, p.getZ());
            }
         }
      }
      if (found.isEmpty()) {
         return;
      }
      for (BlockPos p : found) {
         int cx = (p.getX() - minX) / 8;
         int cz = (p.getZ() - minZ) / 8;
         pads.add(new Pad(p, Math.clamp(cx * 3 + cz, 0, 8)));
      }
      this.mazeMinX = minX;
      this.mazeMinZ = minZ;
      this.mazePads = pads;
   }

   private int mazeCell(double x, double z) {
      int xi = (int)Math.floor(x);
      int zi = (int)Math.floor(z);
      if (xi < this.mazeMinX || xi > this.mazeMinX + 23 || zi < this.mazeMinZ || zi > this.mazeMinZ + 23) {
         return -1;
      }
      return (xi - this.mazeMinX) / 8 * 3 + (zi - this.mazeMinZ) / 8;
   }

   private Pad padNear(double x, double z) {
      int cell = this.mazeCell(x, z);
      if (cell < 0) {
         return null;
      }
      for (Pad p : this.mazePads) {
         if (p.cell == cell && Math.abs(x - (p.pos.getX() + 0.5)) + Math.abs(z - (p.pos.getZ() + 0.5)) <= 3.0) {
            return p;
         }
      }
      return null;
   }

   private boolean startOrEnd(Pad pad) {
      if (pad.cell == 4) {
         return true;
      }
      int n = 0;
      for (Pad p : this.mazePads) {
         if (p.cell == pad.cell) {
            n++;
         }
      }
      return n == 1;
   }

   private void mazeTeleport(ClientboundPlayerPositionPacket packet) {
      if (!this.in("Teleport Maze") || this.mazePads == null || !c().maze) {
         return;
      }
      Vec3 pos = packet.change().position();
      if (pos.x % 0.5 != 0 || pos.y != 69.5 || pos.z % 0.5 != 0) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      Pad from = this.padNear(mc.player.getX(), mc.player.getZ());
      Pad to = this.padNear(pos.x, pos.z);
      if (from == null || to == null || from == to || to.cell == 4) {
         return;
      }
      this.mazeUsed = true;
      from.bad = true;
      if (this.startOrEnd(to)) {
         return; // back at the start: only the pad you took was wrong
      }
      to.bad = true;
      double yaw = Math.toRadians(packet.change().yRot());
      double lx = -Math.sin(yaw);
      double lz = Math.cos(yaw);
      for (Pad p : this.mazePads) {
         if (this.startOrEnd(p) || p.bad) {
            continue;
         }
         double dx = p.pos.getX() + 0.5 - pos.x;
         double dz = p.pos.getZ() + 0.5 - pos.z;
         double dist = Math.sqrt(dx * dx + dz * dz);
         double dot = Math.clamp((lx * dx + lz * dz) / dist, -1.0, 1.0);
         p.angle += Math.toDegrees(Math.acos(dot));
      }
   }

   private Pad nextPad() {
      Minecraft mc = Minecraft.getInstance();
      int cell = this.mazeCell(mc.player.getX(), mc.player.getZ());
      if (cell < 0 || cell == 4) {
         return null;
      }
      Pad best = null;
      for (Pad p : this.mazePads) {
         if (p.cell != cell || p.bad) {
            continue;
         }
         if (best == null || p.angle < best.angle || p.angle == best.angle
            && mc.player.distanceToSqr(Vec3.atCenterOf(p.pos)) < mc.player.distanceToSqr(Vec3.atCenterOf(best.pos))) {
            best = p;
         }
      }
      return best;
   }

   // ---------------------------------------------------------------- Water Board

   private enum Lever {
      QUARTZ(5, 61, 5, "quartz_block"), GOLD(5, 61, 0, "gold_block"), COAL(5, 61, -5, "coal_block"),
      DIAMOND(-5, 61, 5, "diamond_block"), EMERALD(-5, 61, 0, "emerald_block"), CLAY(-5, 61, -5, "hardened_clay"),
      WATER(0, 60, -10, "water");

      final BlockPos rel;
      final String key;

      Lever(int x, int y, int z, String key) {
         this.rel = new BlockPos(x, y, z);
         this.key = key;
      }

      String nice() {
         return this == WATER ? "Water" : this.name().charAt(0) + this.name().substring(1).toLowerCase(java.util.Locale.ROOT);
      }
   }

   private int waterPattern = -1;
   private final Map<Lever, List<Double>> waterSolution = new EnumMap<>(Lever.class);
   /** Flicks seen on each lever, counted from the board's untouched state (every lever off). */
   private final Map<Lever, Integer> waterFlicks = new EnumMap<>(Lever.class);
   private final Map<Lever, Boolean> waterOn = new EnumMap<>(Lever.class);
   private final Map<Lever, BlockPos> waterLevers = new EnumMap<>(Lever.class);
   private long waterStart = -1;
   private long waterClickAt = -1;
   private long waterChanged;

   private BlockPos leverPos(Lever l) {
      return real(l.rel, this.center, 360 - this.rotation);
   }

   private void solveWater(ClientLevel lvl) {
      if (!c().water) {
         return;
      }
      int rot = 360 - this.rotation;
      StringBuilder gates = new StringBuilder();
      for (int i = 0; i < 5; i++) {
         if (lvl.getBlockState(real(new BlockPos(0, 56, 4 - i), this.center, rot)).is(BlockTags.WOOL)) {
            gates.append(i);
         }
      }
      if (gates.length() != 3) {
         return;
      }
      int pattern;
      if (lvl.getBlockState(real(new BlockPos(-1, 77, 12), this.center, rot)).is(Blocks.TERRACOTTA)) {
         pattern = 0;
      } else if (lvl.getBlockState(real(new BlockPos(1, 78, 12), this.center, rot)).is(Blocks.EMERALD_BLOCK)) {
         pattern = 1;
      } else if (lvl.getBlockState(real(new BlockPos(-1, 78, 12), this.center, rot)).is(Blocks.DIAMOND_BLOCK)) {
         pattern = 2;
      } else if (lvl.getBlockState(real(new BlockPos(-1, 78, 12), this.center, rot)).is(Blocks.QUARTZ_BLOCK)) {
         pattern = 3;
      } else {
         return;
      }
      JsonElement d = data("waterSolutions.json");
      if (d == null) {
         return;
      }
      JsonElement byGates = d.getAsJsonObject().getAsJsonObject(String.valueOf(pattern)).get(gates.toString());
      if (byGates == null) {
         return;
      }
      this.waterSolution.clear();
      for (Map.Entry<String, JsonElement> e : byGates.getAsJsonObject().entrySet()) {
         for (Lever l : Lever.values()) {
            if (l.key.equals(e.getKey())) {
               List<Double> times = new ArrayList<>();
               for (JsonElement t : e.getValue().getAsJsonArray()) {
                  times.add(t.getAsDouble());
               }
               this.waterSolution.put(l, times);
            }
         }
      }
      this.waterLevers.clear();
      this.waterOn.clear();
      this.waterFlicks.clear();
      for (Lever l : Lever.values()) {
         // A lever a teammate flicked before the board was read counts as flicked once.
         BlockPos at = this.leverPos(l);
         BlockState state = lvl.getBlockState(at);
         boolean on = state.getBlock() instanceof LeverBlock && state.getValue(LeverBlock.POWERED);
         this.waterLevers.put(l, at);
         this.waterOn.put(l, on);
         this.waterFlicks.put(l, on ? 1 : 0);
      }
      this.waterStart = -1;
      this.waterClickAt = -1;
      this.waterChanged = F7.serverTicks();
      this.waterPattern = pattern;
   }

   private void clearWater() {
      this.waterPattern = -1;
      this.waterSolution.clear();
      this.waterFlicks.clear();
      this.waterOn.clear();
      this.waterLevers.clear();
      this.waterStart = -1;
      this.waterClickAt = -1;
   }

   /**
    * Flicks are read from the levers themselves, so a teammate's count too and a click the server turned down doesn't.
    */
   private void tickWater(ClientLevel lvl) {
      long now = F7.serverTicks();
      for (Map.Entry<Lever, BlockPos> e : this.waterLevers.entrySet()) {
         BlockState state = lvl.getBlockState(e.getValue());
         if (!(state.getBlock() instanceof LeverBlock)) {
            continue;
         }
         Lever l = e.getKey();
         boolean on = state.getValue(LeverBlock.POWERED);
         if (on == this.waterOn.get(l)) {
            continue;
         }
         if (l == Lever.WATER && this.waterStart < 0 && this.waterFlicks.get(l) == 0) {
            this.startWater(this.waterClickAt >= 0 && now - this.waterClickAt < 40 ? this.waterClickAt : now);
         }
         this.waterOn.put(l, on);
         this.waterFlicks.merge(l, 1, Integer::sum);
         this.waterChanged = now;
      }
      // Every lever off again long after the last flick, with the gates still standing: the board was reset.
      if (now - this.waterChanged > 300 && !this.waterOn.containsValue(true) && this.waterFlicks.values().stream().anyMatch(n -> n > 0)) {
         this.clearWater();
      }
   }

   /** Before the water runs only where a lever stands matters: flicking one twice by mistake undoes itself. */
   private void startWater(long tick) {
      this.waterStart = tick;
      for (Lever l : Lever.values()) {
         if (l != Lever.WATER) {
            this.waterFlicks.put(l, this.waterOn.get(l) && this.flickedFirst(l) ? 1 : 0);
         }
      }
   }

   /** Whether the solution flicks this lever before the water is let out. */
   private boolean flickedFirst(Lever l) {
      List<Double> t = this.waterSolution.get(l);
      return t != null && !t.isEmpty() && t.get(0) == 0.0;
   }

   /** Remaining clicks in order: lever and time in seconds after the water lever. */
   private List<Object[]> waterOrder() {
      List<Object[]> out = new ArrayList<>();
      boolean running = this.waterStart >= 0 || this.waterFlicks.getOrDefault(Lever.WATER, 0) > 0;
      for (Lever l : Lever.values()) {
         List<Double> t = this.waterSolution.getOrDefault(l, List.of());
         int done = this.waterFlicks.getOrDefault(l, 0);
         if (!running && l != Lever.WATER) {
            boolean on = this.waterOn.getOrDefault(l, false);
            boolean first = this.flickedFirst(l);
            done = first && on ? 1 : 0;
            if (!first && on) {
               // Flicked too early: put it back before the water runs.
               out.add(new Object[]{l, 0.0});
            }
         }
         for (int i = done; i < t.size(); i++) {
            out.add(new Object[]{l, t.get(i)});
         }
      }
      out.sort(Comparator.comparingDouble(o -> (Double)o[1] + (o[0] == Lever.WATER ? 0.01 : 0)));
      return out;
   }

   /** Every flick left as a time above its lever, the next one closest to the lever. */
   private void waterLabels(LevelRenderContext ctx, Vec3 eye, List<Object[]> order) {
      Map<Lever, Integer> row = new EnumMap<>(Lever.class);
      double since = this.waterStart < 0 ? 0 : (F7.serverTicks() - this.waterStart) / 20.0;
      for (int i = 0; i < order.size(); i++) {
         Lever l = (Lever)order.get(i)[0];
         double left = (Double)order.get(i)[1] - since;
         String text;
         if (left > 0) {
            // Before the water runs these are the times after pulling the water lever.
            String color = this.waterStart < 0 ? "§e" : left < 2 ? "§c" : left < 6 ? "§e" : "§a";
            text = String.format(java.util.Locale.ROOT, "%s%.1fs", color, left);
         } else {
            // The water lever comes after every lever that has to be flicked first.
            text = l == Lever.WATER && i > 0 ? "§7Wait" : "§a§lCLICK";
         }
         int n = row.merge(l, 1, Integer::sum) - 1;
         Vec3 at = Vec3.atCenterOf(this.leverPos(l));
         float scale = (float)Math.max(1.4, at.distanceTo(eye) / 6.0);
         WorldBoxes.text(ctx, at.add(0, 0.95 + n * 0.28 * scale, 0), text, scale, true);
      }
   }

   // ---------------------------------------------------------------- Tic Tac Toe

   private final List<BlockPos> tttBest = new ArrayList<>();
   private int tttDirty;

   private void solveTtt(Minecraft mc) {
      this.tttBest.clear();
      if (!c().ttt) {
         return;
      }
      AABB area = new AABB(this.center.getX() - 9, 70, this.center.getZ() - 9, this.center.getX() + 9, 73, this.center.getZ() + 9);
      List<ItemFrame> frames = new ArrayList<>();
      for (ItemFrame f : mc.level.getEntitiesOfClass(ItemFrame.class, area)) {
         if (f.getItem().getItem() instanceof MapItem && f.getItem().has(DataComponents.MAP_ID)) {
            frames.add(f);
         }
      }
      if (frames.size() % 2 == 0) {
         return; // nothing placed yet, or the other side's turn
      }
      // The board is found from the frames themselves: they hang where the buttons were, three cells wide along the wall.
      // Which end counts as the first column does not matter to the game.
      Direction along = frames.get(0).getDirection().getClockWise();
      BlockPos base = frames.get(0).blockPosition().atY(70);
      Set<BlockPos> taken = new HashSet<>();
      for (ItemFrame f : frames) {
         taken.add(f.blockPosition());
      }
      int first = 0;
      int last = 0;
      for (int k = -2; k <= 2; k++) {
         for (int y = 70; y <= 72; y++) {
            BlockPos p = base.relative(along, k).atY(y);
            if (taken.contains(p) || mc.level.getBlockState(p).is(Blocks.STONE_BUTTON)) {
               first = Math.min(first, k);
               last = Math.max(last, k);
            }
         }
      }
      if (last - first != 2) {
         return;
      }
      char[] board = "         ".toCharArray();
      for (ItemFrame f : frames) {
         MapId id = f.getItem().get(DataComponents.MAP_ID);
         MapItemSavedData md = id == null ? null : mc.level.getMapData(id);
         BlockPos at = f.blockPosition();
         int row = 72 - at.getY();
         int col = -1;
         for (int k = first; k <= last; k++) {
            if (at.equals(base.relative(along, k).atY(at.getY()))) {
               col = k - first;
            }
         }
         int color = md == null ? 0 : md.colors[8256] & 0xFF;
         // A tile that can't be read yet would make the advice wrong: wait for it.
         if (row < 0 || row > 2 || col < 0 || color != 114 && color != 33) {
            return;
         }
         board[row * 3 + col] = color == 114 ? 'X' : 'O';
      }
      for (int idx : TicTacToe.bestMoves(board, 'O', 'X')) {
         this.tttBest.add(base.relative(along, first + idx % 3).atY(72 - idx / 3));
      }
   }

   /** Plain minimax over the 3x3 board. */
   static final class TicTacToe {
      static boolean won(char[] b, char p) {
         int[][] lines = {{0, 1, 2}, {3, 4, 5}, {6, 7, 8}, {0, 3, 6}, {1, 4, 7}, {2, 5, 8}, {0, 4, 8}, {2, 4, 6}};
         for (int[] l : lines) {
            if (b[l[0]] == p && b[l[1]] == p && b[l[2]] == p) {
               return true;
            }
         }
         return false;
      }

      static int score(char[] b, char me, char opp, boolean myTurn, int depth) {
         if (won(b, me)) {
            return 10 - depth;
         }
         if (won(b, opp)) {
            return depth - 10;
         }
         boolean any = false;
         int best = myTurn ? Integer.MIN_VALUE : Integer.MAX_VALUE;
         for (int i = 0; i < 9; i++) {
            if (b[i] != ' ') {
               continue;
            }
            any = true;
            b[i] = myTurn ? me : opp;
            int s = score(b, me, opp, !myTurn, depth + 1);
            b[i] = ' ';
            best = myTurn ? Math.max(best, s) : Math.min(best, s);
         }
         return any ? best : 0;
      }

      static List<Integer> bestMoves(char[] b, char me, char opp) {
         List<Integer> out = new ArrayList<>();
         if (won(b, me) || won(b, opp)) {
            return out;
         }
         int best = Integer.MIN_VALUE;
         for (int i = 0; i < 9; i++) {
            if (b[i] != ' ') {
               continue;
            }
            b[i] = me;
            int s = score(b, me, opp, false, 1);
            b[i] = ' ';
            if (s > best) {
               best = s;
               out.clear();
            }
            if (s == best) {
               out.add(i);
            }
         }
         return out;
      }
   }

   // ---------------------------------------------------------------- Ice Path

   private static final int GRID = 19;
   private static final int MIN_OFF = -8;
   private final int[][] iceGrid = new int[GRID][GRID];
   private Silverfish iceFish;
   private int[] iceLast;
   private final List<Vec3[]> icePath = new ArrayList<>();

   private void tickIcePath(Minecraft mc) {
      if (!c().icePath) {
         return;
      }
      int rot = 360 - this.rotation;
      if (this.iceFish == null || this.iceFish.isRemoved()) {
         AABB box = new AABB(this.center.getX() - 10, 67, this.center.getZ() - 10, this.center.getX() + 10, 68, this.center.getZ() + 10);
         List<Silverfish> fish = mc.level.getEntitiesOfClass(Silverfish.class, box);
         if (fish.isEmpty()) {
            return;
         }
         this.iceFish = fish.get(0);
      }
      BlockPos fp = this.iceFish.blockPosition();
      BlockPos rel = DungeonScan.rotate(new BlockPos(fp.getX() - this.center.getX(), 0, fp.getZ() - this.center.getZ()), -rot);
      int gx = rel.getX() - MIN_OFF;
      int gz = rel.getZ() - MIN_OFF;
      if (gx < 0 || gx >= GRID || gz < 0 || gz >= GRID) {
         return;
      }
      int[] now = {gx, gz};
      if (this.iceLast != null && this.iceLast[0] == gx && this.iceLast[1] == gz) {
         return;
      }
      this.iceLast = now;
      if (!this.icePath.isEmpty()) {
         Vec3[] seg = this.icePath.get(0);
         if (Math.abs(this.iceFish.getX() - seg[1].x) + Math.abs(this.iceFish.getZ() - seg[1].z) <= 0.8) {
            this.icePath.remove(0);
            return;
         }
         double minX = Math.min(seg[0].x, seg[1].x) - 0.8;
         double maxX = Math.max(seg[0].x, seg[1].x) + 0.8;
         double minZ = Math.min(seg[0].z, seg[1].z) - 0.8;
         double maxZ = Math.max(seg[0].z, seg[1].z) + 0.8;
         double x = this.iceFish.getX();
         double z = this.iceFish.getZ();
         if (x >= minX && x <= maxX && z >= minZ && z <= maxZ) {
            return;
         }
      }
      for (int z = 0; z < GRID; z++) {
         for (int x = 0; x < GRID; x++) {
            BlockPos p = real(new BlockPos(MIN_OFF + x, 67, MIN_OFF + z), this.center, rot);
            this.iceGrid[z][x] = mc.level.getBlockState(p).isAir() ? 0 : 1;
         }
      }
      List<int[]> path = this.iceBfs(now);
      this.icePath.clear();
      if (path.size() < 2) {
         return;
      }
      for (int i = 0; i + 1 < path.size(); i++) {
         this.icePath.add(new Vec3[]{this.iceWorld(path.get(i), rot), this.iceWorld(path.get(i + 1), rot)});
      }
   }

   private Vec3 iceWorld(int[] g, int rot) {
      BlockPos p = real(new BlockPos(MIN_OFF + g[0], 66, MIN_OFF + g[1]), this.center, rot);
      return new Vec3(p.getX() + 0.5, 67.5, p.getZ() + 0.5);
   }

   private List<int[]> iceBfs(int[] start) {
      int[][][] parent = new int[GRID][GRID][];
      ArrayDeque<int[]> q = new ArrayDeque<>();
      q.add(start);
      parent[start[1]][start[0]] = start;
      int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
      while (!q.isEmpty()) {
         int[] cur = q.poll();
         for (int[] d : dirs) {
            int steps = 1;
            while (true) {
               int nx = cur[0] + steps * d[0];
               int nz = cur[1] + steps * d[1];
               if (nx < 0 || nx >= GRID || nz < 0 || nz >= GRID || this.iceGrid[nz][nx] == 1) {
                  break;
               }
               steps++;
            }
            steps--;
            if (steps == 0) {
               continue;
            }
            int[] next = {cur[0] + steps * d[0], cur[1] + steps * d[1]};
            if (parent[next[1]][next[0]] != null) {
               continue;
            }
            parent[next[1]][next[0]] = cur;
            q.add(next);
            // The way out is three blocks wide.
            if (next[1] == GRID - 1 && next[0] >= 7 && next[0] <= 9) {
               ArrayDeque<int[]> path = new ArrayDeque<>();
               int[] t = next;
               while (t != start) {
                  path.addFirst(t);
                  t = parent[t[1]][t[0]];
               }
               path.addFirst(start);
               return new ArrayList<>(path);
            }
         }
      }
      return List.of();
   }

   // ---------------------------------------------------------------- Ice Fill

   private final List<List<BlockPos>> iceFill = new ArrayList<>();
   private boolean iceSolving;
   private int iceTries;

   private void solveIceFill(ClientLevel lvl) {
      int rot = 360 - this.rotation;
      BlockPos[] checkpoints = {real(new BlockPos(0, 69, -8), this.center, rot), real(new BlockPos(0, 70, -3), this.center, rot),
         real(new BlockPos(0, 71, 4), this.center, rot), real(new BlockPos(0, 71, 11), this.center, rot)};
      Set<BlockPos> ice = new HashSet<>();
      for (int dx = -22; dx <= 22; dx++) {
         for (int dz = -22; dz <= 22; dz++) {
            for (int y = 68; y <= 73; y++) {
               BlockPos p = new BlockPos(this.center.getX() + dx, y, this.center.getZ() + dz);
               BlockState s = lvl.getBlockState(p);
               if ((s.is(Blocks.ICE) || s.is(Blocks.PACKED_ICE)) && lvl.getBlockState(p.above()).isAir()) {
                  ice.add(p.above());
               }
            }
         }
      }
      if (ice.isEmpty()) {
         return;
      }
      // Separate the three boards.
      List<Set<BlockPos>> clusters = new ArrayList<>();
      Set<BlockPos> seen = new HashSet<>();
      for (BlockPos p : ice) {
         if (!seen.add(p)) {
            continue;
         }
         Set<BlockPos> cl = new HashSet<>();
         ArrayDeque<BlockPos> q = new ArrayDeque<>();
         q.add(p);
         while (!q.isEmpty()) {
            BlockPos cur = q.poll();
            cl.add(cur);
            for (Direction d : Direction.Plane.HORIZONTAL) {
               BlockPos n = cur.relative(d);
               if (ice.contains(n) && seen.add(n)) {
                  q.add(n);
               }
            }
         }
         clusters.add(cl);
      }
      clusters.sort(Comparator.comparingDouble(cl -> cl.stream().mapToDouble(p -> p.distSqr(checkpoints[0])).min().orElse(0)));
      List<Set<BlockPos>> boards = clusters.subList(0, Math.min(3, clusters.size()));
      List<Set<BlockPos>> copy = new ArrayList<>(boards);
      this.iceTries++;
      this.iceSolving = true;
      Thread t = new Thread(() -> {
         List<List<BlockPos>> out = new ArrayList<>();
         for (int i = 0; i < copy.size(); i++) {
            Set<BlockPos> spaces = copy.get(i);
            BlockPos cp0 = checkpoints[i];
            BlockPos cp1 = checkpoints[i + 1];
            BlockPos start = spaces.stream().min(Comparator.comparingDouble(p -> p.distSqr(cp0))).orElse(null);
            BlockPos end = spaces.stream().min(Comparator.comparingDouble(p -> p.distSqr(cp1))).orElse(null);
            List<BlockPos> path = IceFill.solve(spaces, start, end);
            if (path != null) {
               out.add(path);
            }
         }
         Minecraft.getInstance().execute(() -> {
            this.iceSolving = false;
            if (lvl == this.level && this.stateName.equals("Ice Fill")) {
               this.iceFill.clear();
               this.iceFill.addAll(out);
            }
         });
      }, "FluffyAddons-IceFill");
      t.setDaemon(true);
      t.start();
   }

   /** Path through every ice tile from start to end (a Hamiltonian path), by depth-first search with pruning. */
   static final class IceFill {
      static List<BlockPos> solve(Set<BlockPos> spaces, BlockPos start, BlockPos end) {
         if (start == null || end == null) {
            return null;
         }
         List<BlockPos> path = new ArrayList<>();
         Set<BlockPos> visited = new LinkedHashSet<>();
         path.add(start);
         visited.add(start);
         long deadline = System.currentTimeMillis() + 3000L;
         return dfs(spaces, start, end, path, visited, deadline) ? path : null;
      }

      private static boolean dfs(Set<BlockPos> spaces, BlockPos cur, BlockPos end, List<BlockPos> path, Set<BlockPos> visited, long deadline) {
         if (visited.size() == spaces.size()) {
            return cur.equals(end);
         }
         if (cur.equals(end) || System.currentTimeMillis() > deadline || !connected(spaces, visited, cur)) {
            return false;
         }
         List<BlockPos> next = new ArrayList<>();
         for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos n = cur.relative(d);
            if (spaces.contains(n) && !visited.contains(n)) {
               next.add(n);
            }
         }
         // Fewest onward moves first (Warnsdorff): dead ends get used before they're cut off.
         next.sort(Comparator.comparingInt(n -> free(spaces, visited, n)));
         for (BlockPos n : next) {
            visited.add(n);
            path.add(n);
            if (dfs(spaces, n, end, path, visited, deadline)) {
               return true;
            }
            path.remove(path.size() - 1);
            visited.remove(n);
         }
         return false;
      }

      private static int free(Set<BlockPos> spaces, Set<BlockPos> visited, BlockPos p) {
         int n = 0;
         for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos o = p.relative(d);
            if (spaces.contains(o) && !visited.contains(o)) {
               n++;
            }
         }
         return n;
      }

      /** All unvisited tiles still reachable from cur. */
      private static boolean connected(Set<BlockPos> spaces, Set<BlockPos> visited, BlockPos cur) {
         int remaining = spaces.size() - visited.size();
         Set<BlockPos> seen = new HashSet<>();
         ArrayDeque<BlockPos> q = new ArrayDeque<>();
         for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos n = cur.relative(d);
            if (spaces.contains(n) && !visited.contains(n) && seen.add(n)) {
               q.add(n);
            }
         }
         while (!q.isEmpty()) {
            BlockPos p = q.poll();
            for (Direction d : Direction.Plane.HORIZONTAL) {
               BlockPos n = p.relative(d);
               if (spaces.contains(n) && !visited.contains(n) && seen.add(n)) {
                  q.add(n);
               }
            }
         }
         return seen.size() == remaining;
      }
   }

   // ---------------------------------------------------------------- drawing

   private List<String> hudLines() {
      List<String> out = new ArrayList<>();
      long now = System.currentTimeMillis();
      if (this.in("Quiz") && this.quizStage > 0 && this.quizUntil > now && c().quiz && c().quizTimer) {
         out.add(String.format(java.util.Locale.ROOT, "§dQuiz §7(§f%d/3§7): §b%.1fs", this.quizStage, (this.quizUntil - now) / 1000.0));
      }
      return out;
   }

   private void render(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      if (!this.isEnabled() || mc.player == null || mc.level == null || !Dungeon.inDungeon()) {
         return;
      }
      Config c = c();
      float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      Vec3 eye = mc.player.getEyePosition(pt).add(mc.player.getViewVector(pt).scale(0.6));
      boolean walls = c.throughWalls;
      if (!this.active()) {
         return;
      }
      if (c.blaze && !this.blazes.isEmpty()) {
         int[] cols = {0xFF55FF55, 0xFFFFFF55, 0xFFFF5555};
         for (int i = 0; i < Math.min(c.blazeCount, this.blazes.size()); i++) {
            Blaze b = this.blazes.get(i);
            WorldBoxes.outline(ctx, b.getBoundingBox(), cols[Math.min(i, 2)], 2.5F, true);
            if (i > 0) {
               Blaze prev = this.blazes.get(i - 1);
               WorldBoxes.line(ctx, prev.getBoundingBox().getCenter(), b.getBoundingBox().getCenter(), 0xFFFFFFFF, 1.5F, true);
            }
         }
      }
      if (c.weirdos) {
         if (this.weirdoCorrect != null) {
            box(ctx, this.weirdoCorrect, 0x55FF55, walls);
         }
         for (BlockPos p : this.weirdoWrong) {
            box(ctx, p, 0xFF5555, false);
         }
      }
      if (c.beams) {
         for (Object[] bm : this.beams) {
            BlockPos s = (BlockPos)bm[0];
            BlockPos e = (BlockPos)bm[1];
            if (!mc.level.getBlockState(s).is(Blocks.SEA_LANTERN) && !mc.level.getBlockState(e).is(Blocks.SEA_LANTERN)) {
               continue;
            }
            int rgb = (Integer)bm[2];
            box(ctx, s, rgb, walls);
            box(ctx, e, rgb, walls);
            WorldBoxes.line(ctx, Vec3.atCenterOf(s), Vec3.atCenterOf(e), 0xFF000000 | rgb, 2.0F, walls);
         }
      }
      if (c.boulder && !this.boulder.isEmpty()) {
         for (int i = 0; i < (c.boulderAll ? this.boulder.size() : 1); i++) {
            BlockPos[] b = this.boulder.get(i);
            AABB big = new AABB(b[0].getX() - 1, b[0].getY() - 1, b[0].getZ() - 1, b[0].getX() + 2, b[0].getY() + 2, b[0].getZ() + 2);
            WorldBoxes.filled(ctx, big, 0x405555FF, true);
            WorldBoxes.outline(ctx, big, 0xFF5555FF, 2.0F, true);
            box(ctx, b[1], 0xFF5555, true);
         }
      }
      if (c.quiz && this.quizPos != null && this.quizCorrect >= 0 && this.quizCorrect < 3) {
         box(ctx, this.quizPos[this.quizCorrect], 0x55FFFF, true);
      }
      if (c.maze && this.mazePads != null) {
         for (Pad p : this.mazePads) {
            if (p.bad) {
               box(ctx, p.pos, 0xFF5555, false);
            }
         }
         Pad next = this.nextPad();
         if (next != null) {
            box(ctx, next.pos, 0x55FF55, true);
            if (c.mazeTracer) {
               WorldBoxes.line(ctx, eye, Vec3.atCenterOf(next.pos).add(0, 0.3125, 0), 0xFF55FF55, 2.0F, true);
            }
         }
      }
      if (c.water && this.waterPattern >= 0) {
         List<Object[]> order = this.waterOrder();
         if (!order.isEmpty()) {
            Vec3 first = Vec3.atCenterOf(this.leverPos((Lever)order.get(0)[0]));
            WorldBoxes.line(ctx, eye, first, 0xFF55FF55, 2.5F, true);
            box(ctx, BlockPos.containing(first), 0x55FF55, true);
            if (order.size() > 1 && order.get(1)[0] != order.get(0)[0]) {
               Vec3 second = Vec3.atCenterOf(this.leverPos((Lever)order.get(1)[0]));
               WorldBoxes.line(ctx, first, second, 0xFFFFFF55, 1.5F, true);
            }
            this.waterLabels(ctx, eye, order);
         }
      }
      if (c.ttt) {
         for (BlockPos p : this.tttBest) {
            if (mc.level.getBlockState(p).is(Blocks.STONE_BUTTON)) {
               box(ctx, p, 0x55FF55, true);
            }
         }
      }
      if (c.icePath && !this.icePath.isEmpty() && this.iceFish != null && !this.iceFish.isRemoved()) {
         for (int i = 0; i < this.icePath.size(); i++) {
            Vec3[] s = this.icePath.get(i);
            WorldBoxes.line(ctx, s[0], s[1], i == 0 ? 0xFF55FF55 : 0xFFFF5555, 4.0F, true);
         }
      }
      if (c.iceFill) {
         for (List<BlockPos> path : this.iceFill) {
            for (int i = 0; i + 1 < path.size(); i++) {
               Vec3 a = Vec3.atBottomCenterOf(path.get(i)).add(0, 0.05, 0);
               Vec3 b = Vec3.atBottomCenterOf(path.get(i + 1)).add(0, 0.05, 0);
               WorldBoxes.line(ctx, a, b, 0xFF55FF55, 2.5F, true);
            }
         }
      }
   }

   private static void box(LevelRenderContext ctx, BlockPos p, int rgb, boolean walls) {
      AABB b = new AABB(p);
      WorldBoxes.filled(ctx, b, 0x50000000 | rgb, walls);
      WorldBoxes.outline(ctx, b, 0xFF000000 | rgb, 2.0F, walls);
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (enabled) {
         RoomDb.ensureLoaded();
      } else {
         this.exitRoom();
         this.clearState();
         this.quizReset();
      }
   }

   // ---------------------------------------------------------------- config

   public static final class Config {
      private static Config instance;
      public HudPos hudPos = new HudPos(0.5F, 0.3F);
      public boolean throughWalls = true;
      public boolean blaze = true;
      public boolean blazeDoneMessage = false;
      public int blazeCount = 3;
      public boolean weirdos = true;
      public boolean beams = true;
      public boolean boulder = true;
      public boolean boulderAll = false;
      public boolean quiz = true;
      public boolean quizTimer = true;
      public boolean quizBlockWrong = true;
      public boolean maze = true;
      public boolean mazeTracer = true;
      public boolean water = true;
      public boolean ttt = true;
      public boolean tttBlockWrong = false;
      public boolean icePath = true;
      public boolean iceFill = true;
      /** Only read once, by {@link LividSolver}, which took this over. */
      public boolean livid = true;
      public int lividColor = 6;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("puzzlesolvers", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("puzzlesolvers", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Puzzle Solvers", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Highlights through walls", () -> c.throughWalls, v -> c.throughWalls = v));
         this.rows.add(new Link("Move puzzle info (quiz timer)", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Header("Blaze"));
         this.rows.add(new Toggle("Blaze order", () -> c.blaze, v -> c.blaze = v));
         this.rows.add(new Slider("Blazes to show", 1, 10, 1, () -> c.blazeCount, v -> c.blazeCount = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         this.rows.add(new Toggle("\"Blaze Done!\" party message", () -> c.blazeDoneMessage, v -> c.blazeDoneMessage = v));
         this.rows.add(new Header("Rooms"));
         this.rows.add(new Toggle("Three Weirdos", () -> c.weirdos, v -> c.weirdos = v));
         this.rows.add(new Toggle("Creeper Beams", () -> c.beams, v -> c.beams = v));
         this.rows.add(new Toggle("Boulder", () -> c.boulder, v -> c.boulder = v));
         this.rows.add(new Toggle("Boulder: show every move", () -> c.boulderAll, v -> c.boulderAll = v));
         this.rows.add(new Toggle("Quiz", () -> c.quiz, v -> c.quiz = v));
         this.rows.add(new Toggle("Quiz timer", () -> c.quizTimer, v -> c.quizTimer = v));
         this.rows.add(new Toggle("Quiz: block wrong answers (sneak to override)", () -> c.quizBlockWrong, v -> c.quizBlockWrong = v));
         this.rows.add(new Toggle("Teleport Maze", () -> c.maze, v -> c.maze = v));
         this.rows.add(new Toggle("Teleport Maze tracer", () -> c.mazeTracer, v -> c.mazeTracer = v));
         this.rows.add(new Toggle("Water Board", () -> c.water, v -> c.water = v));
         this.rows.add(new Toggle("Tic Tac Toe", () -> c.ttt, v -> c.ttt = v));
         this.rows.add(new Toggle("Tic Tac Toe: block wrong buttons", () -> c.tttBlockWrong, v -> c.tttBlockWrong = v));
         this.rows.add(new Toggle("Ice Path", () -> c.icePath, v -> c.icePath = v));
         this.rows.add(new Toggle("Ice Fill", () -> c.iceFill, v -> c.iceFill = v));
         this.rows.add(new Header("Room data"));
         this.rows.add(new Link("Room data", RoomDb::status, () -> null));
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
