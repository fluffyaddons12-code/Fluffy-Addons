package com.fluffyaddons.features.diana;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.HudMessage;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.petdisplay.PetDisplay;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Diana Burrow Guesser: works out the next burrow from the spade's lava trail and from the arrow over a burrow you just
 * dug, and shows only the chain you are on. Other burrows show while you are near them and go away when you leave.
 */
public final class BurrowGuesser extends Feature {
   public static final BurrowGuesser INSTANCE = new BurrowGuesser();
   private static final String ID = "dianaburrows";
   private static final int UNKNOWN = 0;
   private static final int START = 1;
   private static final int MOB = 2;
   private static final int TREASURE = 3;
   private static final String[] TYPES = {"Burrow", "Start", "Mob", "Treasure"};
   private static final int[] COLORS = {11, 10, 12, 6};
   private static final int LAST_COLOR = 17;
   /** Burrow particles reach this far; a little less than the real 32 so a missing one is really missing. */
   private static final double PARTICLE_RANGE = 28.0;
   private static final long CHAIN_LIFE = 30 * 60_000L;
   private static final long SPADE_WINDOW = 3000L;
   private static final long PET_EVERY = 30_000L;
   private static final Pattern PROFILE = Pattern.compile("^(?:You are playing on profile|Your profile was changed to): (\\w+)");

   /** The next burrow of a chain. */
   static final class Target {
      /** Blocks it can be on, best first; the first one is shown. */
      List<BlockPos> options;
      int step;
      int total;
      int type;
      long born = System.currentTimeMillis();
      /** Quarter seconds in particle range without this burrow showing any. */
      int missing;
      boolean seen;
      /** You already hit it once: mobs and treasure need a second dig. */
      boolean opened;

      Target(List<BlockPos> options, int step, int total) {
         this.options = options;
         this.step = step;
         this.total = total;
      }

      BlockPos pos() {
         return this.options.get(0);
      }

      /** Part of a chain you already dug into. */
      boolean chain() {
         return this.step > 1;
      }

      boolean last() {
         return this.total > 1 && this.step == this.total;
      }
   }

   /** What survives a restart (diana_chain.json): burrows stay yours for a while after you log out. */
   private static final class Saved {
      String player = "";
      String profile = "";
      int nextStep;
      int total;
      boolean follows;
      List<Point> points = new ArrayList<>();
   }

   private static final class Point {
      boolean active;
      int step;
      int total;
      int type;
      boolean seen;
      boolean opened;
      long born;
      List<int[]> blocks;
   }

   private static final class Found {
      int type;
      long seen;
      boolean opened;
   }

   private Target active;
   private final List<Target> paused = new ArrayList<>();
   private final Map<BlockPos, Found> found = new LinkedHashMap<>();
   private final Map<BlockPos, Long> removed = new LinkedHashMap<>();
   private final List<BurrowArrow> arrows = new ArrayList<>();
   private long lastArrow;
   private BlockPos lastArrowFrom;
   private List<BlockPos> earlyArrow;

   /** The last dig of a chain that isn't finished: its next step, and when. */
   private int nextStep;
   private int total;
   private long digAt;
   /** The spade points at the next burrow of the chain you dug last. */
   private boolean spadeFollowsChain;
   private boolean needSpade;

   private long usedAt;
   private long lastLava;
   private Vec3 eye;
   private final List<double[]> looks = new ArrayList<>();
   private double[] tickLook;
   private final List<double[]> trail = new ArrayList<>();
   private SpadeCurve curve;
   private int[] trailBlock;
   private Target trailTarget;
   /** Burrow particles were seen since you joined: with low particle quality they never come, so a missing one means nothing. */
   private boolean particles;
   private BlockPos mobDig;
   private int tick;
   private boolean loaded;
   private String savedState = "";
   private String profile = "";
   /** The last dig or lobby change: autopet rules need a moment after those. */
   private long petAt;
   private long petWarned;

   private BurrowGuesser() {
      super(ID, "Diana Burrow Guesser", "Finds the next Griffin burrow from your spade and from the arrow after a dig. Shows only the chain you're on, plus burrows right next to you",
         Category.EVENTS, false);
   }

   @Override
   public String icon() {
      return "✦";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD166;
   }

   private static boolean b(String key, boolean def) {
      return Opts.b(ID, key, def);
   }

   @Override
   public void init() {
      Diana.init(this);
      Diana.LISTENERS.add(new Diana.Listener() {
         @Override
         public void burrow(int k, int n, BlockPos pos) {
            if (BurrowGuesser.this.isEnabled()) BurrowGuesser.this.onDug(k, n, pos);
         }

         @Override
         public void mob(Diana.Mob mob, BlockPos pos) {
            BurrowGuesser.this.mobDig = pos;
            BurrowGuesser.this.opened(pos, MOB);
         }

         @Override
         public void treasure(String item, long coins, BlockPos pos) {
            BurrowGuesser.this.opened(pos, TREASURE);
         }

         @Override
         public void death() {
            BurrowGuesser.this.onDeath();
         }

         @Override
         public void cleared() {
            BurrowGuesser.this.reset();
         }

         @Override
         public void world() {
            BurrowGuesser.this.saveChain();
            BurrowGuesser.this.petAt = Diana.now();
            // Burrows are yours on every hub, so the chain survives a server switch; what was seen here is read again.
            BurrowGuesser.this.found.clear();
            BurrowGuesser.this.removed.clear();
            BurrowGuesser.this.arrows.clear();
            BurrowGuesser.this.trail.clear();
            BurrowGuesser.this.usedAt = 0L;
            BurrowGuesser.this.particles = false;
         }
      });
      PacketHooks.register(this::onPacket);
      ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> this.saveChain());
      ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled()) this.onProfile(message.getString());
      });
      PetDisplay.watch(() -> this.isEnabled() && b("pet", true));
      UseItemCallback.EVENT.register((player, level, hand) -> this.onUse());
      UseBlockCallback.EVENT.register((player, level, hand, hit) -> this.onUse());
      ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (Diana.doing && this.isEnabled()) this.render(ctx);
      });
      PanelHud.register(this, "Diana Burrow", "burrow", 4, 4, 14, () -> Diana.doing, this::panel);
      ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(ClientCommands.literal("resetburrows").executes(ctx -> {
         this.resetCommand();
         return 1;
      })));
   }

   /** /fluffy resetburrows, /resetburrows and the settings button. */
   public void resetCommand() {
      this.reset();
      Chat.mod("§aCleared all burrows. §7Use your spade to find the next one.");
   }

   private void reset() {
      this.active = null;
      this.paused.clear();
      this.found.clear();
      this.removed.clear();
      this.arrows.clear();
      this.trail.clear();
      this.earlyArrow = null;
      this.lastArrowFrom = null;
      this.usedAt = 0L;
      this.digAt = 0L;
      this.spadeFollowsChain = false;
      this.mobDig = null;
      this.needSpade = true;
   }

   // ---------------------------------------------------------------- what the other Diana modules ask

   /** The burrow to go to: the active chain's, else the nearest one in sight. Null when there is none. */
   static BlockPos target() {
      if (!INSTANCE.isEnabled()) return null;
      Target t = INSTANCE.active;
      if (t != null) return t.pos();
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) return null;
      BlockPos best = null;
      for (BlockPos p : INSTANCE.found.keySet()) {
         if (best == null || p.distSqr(mc.player.blockPosition()) < best.distSqr(mc.player.blockPosition())) best = p;
      }
      return best;
   }

   /** The spade was just used and its trail hasn't given a burrow yet. */
   static boolean guessing() {
      return INSTANCE.usedAt != 0L && INSTANCE.trailBlock == null && Diana.now() - INSTANCE.usedAt < 700L;
   }

   /** Hypixel sometimes plays the Ancestral Spade's sound as looping music; true for those. */
   public static boolean muted(SoundInstance s) {
      if (!Diana.doing || !INSTANCE.isEnabled() || !b("muteMusic", true)) return false;
      try {
         if (!s.getIdentifier().getPath().startsWith("music")) return false;
         return !(s.getPitch() == 1.0F && s.getVolume() == 1.0F && s.getX() == 0.0 && s.getY() == 0.0 && s.getZ() == 0.0);
      } catch (RuntimeException e) {
         return false; // volume and pitch aren't known before the sound is resolved
      }
   }

   // ---------------------------------------------------------------- digging

   private void opened(BlockPos pos, int type) {
      if (pos == null) return;
      Found f = this.found.get(pos);
      if (f != null) {
         f.type = type;
         f.opened = true;
      }
      Target t = this.owner(pos);
      if (t != null) {
         t.options = List.of(pos);
         t.type = type;
         t.seen = true;
         t.opened = true;
      }
   }

   private Target owner(BlockPos pos) {
      if (this.active != null && this.active.options.contains(pos)) return this.active;
      for (Target t : this.paused) if (t.options.contains(pos)) return t;
      return null;
   }

   /** Its particles were seen here, or a chain's next burrow is guessed to be here. */
   static boolean isBurrow(BlockPos pos) {
      return INSTANCE.found.containsKey(pos) || INSTANCE.owner(pos) != null;
   }

   private void onDug(int k, int n, BlockPos pos) {
      this.mobDig = null;
      this.petAt = Diana.now();
      if (pos != null) {
         this.found.remove(pos);
         this.removed.put(pos, Diana.now());
      }
      Target dug = pos == null ? this.active : this.owner(pos);
      // The guess was a little off, but it is the same step of the same chain.
      if (dug == null && this.active != null && this.active.chain() && this.active.step == k && this.active.total == n) dug = this.active;
      if (this.active != null && this.active != dug && this.active.chain()) this.paused.add(this.active);
      this.paused.remove(dug);
      this.active = null;
      this.total = n;
      if (k < n) {
         this.nextStep = k + 1;
         this.digAt = Diana.now();
         this.spadeFollowsChain = true;
         this.needSpade = false;
         if (this.earlyArrow != null && Diana.now() - this.lastArrow < 1500L && (pos == null || pos.equals(this.lastArrowFrom))) this.arrowFound(this.earlyArrow);
         this.earlyArrow = null;
      } else {
         this.digAt = 0L;
         this.spadeFollowsChain = false;
         this.resume("§eChain finished");
      }
   }

   /** Goes back to an unfinished chain if there is one, else asks for the spade. */
   private void resume(String why) {
      Minecraft mc = Minecraft.getInstance();
      Target best = null;
      for (Target t : this.paused) {
         if (mc.player != null && (best == null || t.pos().distSqr(mc.player.blockPosition()) < best.pos().distSqr(mc.player.blockPosition()))) best = t;
      }
      if (best != null) {
         this.paused.remove(best);
         this.active = best;
      } else {
         this.askSpade(why);
      }
   }

   private void askSpade(String why) {
      this.needSpade = true;
      if (Diana.doing && b("spadeTitle", true)) Diana.title("§eUse Your Spade", "§7" + why.replace("§e", ""), 30);
   }

   private void onDeath() {
      BlockPos pos = this.mobDig;
      this.mobDig = null;
      if (pos == null || !this.isEnabled()) return;
      // Dying to a burrow's mob ends that chain.
      Target t = this.owner(pos);
      this.found.remove(pos);
      this.removed.put(pos, Diana.now());
      if (t == null) return;
      this.paused.remove(t);
      if (this.active == t) {
         this.active = null;
         this.digAt = 0L;
         this.spadeFollowsChain = false;
         this.resume("The chain was lost");
      }
   }

   // ---------------------------------------------------------------- packets

   private boolean onPacket(Packet<?> packet) {
      if (!Diana.doing || !(packet instanceof ClientboundLevelParticlesPacket p) || !this.isEnabled()) return false;
      ParticleType<?> type = p.particle().getType();
      if (type == ParticleTypes.DUST) {
         if (p.count() == 0 && p.xMaxSpeed() == 1.0F) this.onDust(p);
      } else if (type == ParticleTypes.DRIPPING_LAVA) {
         if (p.count() == 2 && p.xMaxSpeed() == -0.5F) this.onTrail(p.x(), p.y(), p.z());
         else if (matches(p, 2, 0.01F, 0.35F, 0.1F)) this.onBurrow(p, TREASURE);
      } else if (type == ParticleTypes.ENCHANT) {
         if (matches(p, 5, 0.05F, 0.5F, 0.4F)) this.onBurrow(p, UNKNOWN);
      } else if (type == ParticleTypes.ENCHANTED_HIT) {
         if (matches(p, 4, 0.01F, 0.5F, 0.1F)) this.onBurrow(p, START);
      } else if (type == ParticleTypes.CRIT) {
         if (matches(p, 3, 0.01F, 0.5F, 0.1F)) this.onBurrow(p, MOB);
      } else if (type == ParticleTypes.LARGE_SMOKE) {
         if (p.xMaxSpeed() == 0.01F && p.xDist() == 0.0F && p.yDist() == 0.0F && p.zDist() == 0.0F) this.onSmoke(BlockPos.containing(p.x(), p.y() - 1.0, p.z()));
      }
      return false;
   }

   private static boolean matches(ClientboundLevelParticlesPacket p, int count, float speed, float side, float up) {
      return p.count() == count && p.xMaxSpeed() == speed
         && Math.abs(p.xDist() - side) < 0.005F && Math.abs(p.yDist() - up) < 0.005F && Math.abs(p.zDist() - side) < 0.005F;
   }

   /** A burrow's own particles: it is there, and what kind it is. */
   private void onBurrow(ClientboundLevelParticlesPacket p, int type) {
      BlockPos pos = BlockPos.containing(p.x(), p.y() - 1.0, p.z());
      if (this.removed.containsKey(pos)) return;
      this.particles = true;
      Found f = this.found.get(pos);
      if (f == null) {
         f = new Found();
         this.found.put(pos, f);
         if (b("foundSound", false)) Diana.ding(1.6F);
      }
      f.seen = Diana.now();
      if (type != UNKNOWN) f.type = type;
      Target t = this.owner(pos);
      if (t != null) {
         if (t.options.size() > 1) t.options = List.of(pos);
         t.seen = true;
         t.missing = 0;
         if (f.type != UNKNOWN) t.type = f.type;
      }
   }

   /** Smoke marks a burrow that is gone: dug, or taken away with its chain. */
   private void onSmoke(BlockPos pos) {
      this.found.remove(pos);
      this.removed.put(pos, Diana.now());
   }

   // ---------------------------------------------------------------- arrow after a dig

   private void onDust(ClientboundLevelParticlesPacket p) {
      if (!b("arrow", true)) return;
      double[] range = BurrowArrow.range(p.xDist(), p.yDist(), p.zDist());
      if (range == null) return;
      List<BlockPos> clicks = Diana.recentClicks();
      if (clicks.isEmpty()) return;
      this.arrows.removeIf(a -> !clicks.contains(new BlockPos(a.block[0], a.block[1], a.block[2])));
      for (BlockPos c : clicks) {
         // The arrow is redrawn for a while; one look at it is enough.
         if (c.equals(this.lastArrowFrom) && Diana.now() - this.lastArrow < 18_000L) continue;
         BurrowArrow arrow = null;
         for (BurrowArrow a : this.arrows) if (a.block[0] == c.getX() && a.block[1] == c.getY() && a.block[2] == c.getZ()) arrow = a;
         if (arrow == null) {
            arrow = new BurrowArrow(new int[]{c.getX(), c.getY(), c.getZ()});
            this.arrows.add(arrow);
         }
         double[] dir = arrow.add(p.x(), p.y(), p.z());
         if (dir == null) continue;
         this.arrows.remove(arrow);
         List<BlockPos> targets = new ArrayList<>();
         for (int[] t : arrow.targets(dir, range, BurrowGuesser::canHold)) targets.add(new BlockPos(t[0], t[1], t[2]));
         this.lastArrow = Diana.now();
         this.lastArrowFrom = c;
         if (targets.isEmpty()) {
            if (this.digAt != 0L) {
               this.digAt = 0L;
               this.askSpade("Couldn't read the arrow");
            }
         } else if (this.digAt != 0L && Diana.now() - this.digAt < 5000L) {
            this.arrowFound(targets);
         } else {
            this.earlyArrow = targets;
         }
         return;
      }
   }

   private void arrowFound(List<BlockPos> targets) {
      this.digAt = 0L;
      this.needSpade = false;
      // The spade can have answered first, and it is exact.
      if (this.active != null && this.active.step == this.nextStep && targets.contains(this.active.pos())) return;
      this.active = new Target(targets, this.nextStep, this.total);
      this.adoptFound(this.active);
   }

   private void adoptFound(Target t) {
      for (BlockPos p : t.options) {
         Found f = this.found.get(p);
         if (f != null) {
            t.options = List.of(p);
            t.type = f.type;
            t.seen = true;
            t.opened = f.opened;
            return;
         }
      }
   }

   // ---------------------------------------------------------------- spade

   private static double[] look(float yaw, float pitch) {
      double y = Math.toRadians(yaw);
      double p = Math.toRadians(pitch);
      return new double[]{-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p)};
   }

   private InteractionResult onUse() {
      Minecraft mc = Minecraft.getInstance();
      if (!Diana.doing || Diana.heldSince == 0L || mc.player == null || !this.isEnabled() || !b("spade", true)) return InteractionResult.PASS;
      long now = Diana.now();
      // A second use would cut off the trail that is being read.
      if (now - this.lastLava < 200L) return InteractionResult.FAIL;
      if (this.trail.isEmpty() && now - this.usedAt < 300L) return InteractionResult.PASS;
      this.trail.clear();
      this.usedAt = now;
      this.eye = mc.player.getEyePosition();
      this.looks.clear();
      this.looks.add(look(mc.player.getYRot(), mc.player.getXRot()));
      if (this.tickLook != null) this.looks.add(this.tickLook);
      this.curve = null;
      this.trailBlock = null;
      this.trailTarget = null;
      return InteractionResult.PASS;
   }

   private void onTrail(double x, double y, double z) {
      long now = Diana.now();
      long gap = now - this.lastLava;
      this.lastLava = now;
      if (this.usedAt == 0L || now - this.usedAt > SPADE_WINDOW) return;
      double[] p = {x, y, z};
      if (!this.trail.isEmpty()) {
         double[] l = this.trail.get(this.trail.size() - 1);
         double d = Math.sqrt((x - l[0]) * (x - l[0]) + (y - l[1]) * (y - l[1]) + (z - l[2]) * (z - l[2]));
         if (d > 3.0 || d == 0.0 || gap > 300L) return;
      }
      this.trail.add(p);
      if (this.trail.size() < 2) return;
      if (this.trailBlock != null && this.curve != null && this.curve.fits(this.trail, this.trailBlock)) return;
      if (this.trail.size() <= 9) {
         for (double[] look : this.trailLooks()) {
            SpadeCurve c = new SpadeCurve(this.trail.get(0), look);
            int[] block = c.solve(this.trail, BurrowGuesser::canHold);
            if (block != null) {
               this.curve = c;
               this.spadeFound(block);
               return;
            }
         }
      } else if (this.trail.size() == 10 || this.trail.size() % 5 == 0) {
         double[] end = SpadeCurve.extrapolate(this.trail);
         if (end != null) this.spadeFound(nearest(end));
      }
   }

   /** The first particle is one block from your eyes, so it shows the look the server used. */
   private List<double[]> trailLooks() {
      double[] p = this.trail.get(0);
      double dx = p[0] - this.eye.x;
      double dy = p[1] - this.eye.y;
      double dz = p[2] - this.eye.z;
      double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
      return Math.abs(d - 1.0) < 0.001 ? List.of(new double[]{dx / d, dy / d, dz / d}) : this.looks;
   }

   private static int[] nearest(double[] end) {
      int bx = (int)Math.floor(end[0]);
      int by = (int)Math.floor(end[1] - 0.5);
      int bz = (int)Math.floor(end[2]);
      int[] best = null;
      double bestD = Double.MAX_VALUE;
      for (int dx = -1; dx <= 1; dx++) {
         for (int dy = -1; dy <= 1; dy++) {
            for (int dz = -1; dz <= 1; dz++) {
               int[] b = {bx + dx, by + dy, bz + dz};
               if (!canHold(b)) continue;
               double d = Math.pow(b[0] + 0.5 - end[0], 2) + Math.pow(b[1] + 1.0 - end[1], 2) + Math.pow(b[2] + 0.5 - end[2], 2);
               if (d < bestD) {
                  bestD = d;
                  best = b;
               }
            }
         }
      }
      return best == null ? new int[]{bx, by, bz} : best;
   }

   private void spadeFound(int[] block) {
      this.trailBlock = block;
      this.needSpade = false;
      BlockPos pos = new BlockPos(block[0], block[1], block[2]);
      Target t = this.active;
      if (t != null && t.options.contains(pos)) {
         t.options = List.of(pos);
         this.trailTarget = t;
         return;
      }
      if (t != null && (t == this.trailTarget || (this.spadeFollowsChain && t.step == this.nextStep))) {
         // The same burrow, read more exactly.
         t.options = List.of(pos);
         t.missing = 0;
         t.seen = false;
      } else {
         if (t != null && t.chain()) this.paused.add(t);
         Target known = null;
         for (Target o : this.paused) if (o.options.contains(pos)) known = o;
         if (known != null) {
            this.paused.remove(known);
            known.options = List.of(pos);
            this.active = known;
         } else {
            this.active = new Target(List.of(pos), this.spadeFollowsChain ? this.nextStep : 1, this.spadeFollowsChain ? this.total : 0);
         }
         if (this.spadeFollowsChain) this.digAt = 0L;
      }
      this.trailTarget = this.active;
      this.adoptFound(this.active);
   }

   /** Grass with nothing on it. Blocks in chunks you haven't loaded count as possible. */
   private static boolean canHold(int[] b) {
      if (!BurrowArrow.inHub(b)) return false;
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) return false;
      LevelChunk chunk = mc.level.getChunkSource().getChunk(b[0] >> 4, b[2] >> 4, ChunkStatus.FULL, false);
      if (chunk == null) return true;
      BlockPos pos = new BlockPos(b[0], b[1], b[2]);
      BlockState ground = chunk.getBlockState(pos);
      // A block you just dug at can be gone for a moment.
      if (!ground.is(Blocks.GRASS_BLOCK) && !(ground.isAir() && Diana.recentClicks().contains(pos))) return false;
      BlockState above = chunk.getBlockState(pos.above());
      return above.isAir() || above.getCollisionShape(mc.level, pos.above()).isEmpty();
   }

   // ---------------------------------------------------------------- upkeep

   private static double near() {
      return Opts.n(ID, "near", 30);
   }

   private void onTick(Minecraft mc) {
      if (!Diana.doing || mc.player == null || !this.isEnabled()) return;
      this.tickLook = look(mc.player.getYRot(), mc.player.getXRot());
      if (++this.tick % 5 != 0) return;
      long now = Diana.now();
      if (!this.loaded) this.loadChain(mc);
      if (this.tick % 20 == 0) {
         this.saveChain();
         this.checkPet(now);
      }
      Vec3 me = mc.player.position();
      this.removed.values().removeIf(t -> now - t > 1500L);
      // Digging without an arrow: nothing shows the next burrow but the spade.
      if (this.digAt != 0L && now - this.digAt > 5000L) {
         this.digAt = 0L;
         if (this.active == null) this.askSpade("No arrow found");
      }
      boolean showing = Diana.heldSince != 0L && now - Diana.heldSince > 2500L;
      double leave = near() + 6.0;
      for (Iterator<Map.Entry<BlockPos, Found>> it = this.found.entrySet().iterator(); it.hasNext(); ) {
         Map.Entry<BlockPos, Found> e = it.next();
         double d = Math.sqrt(e.getKey().distToCenterSqr(me));
         boolean mine = this.active != null && this.active.options.contains(e.getKey());
         // Moved away, or it stopped showing its particles while the spade is out.
         if ((d > leave && !mine) || (showing && d < PARTICLE_RANGE && now - e.getValue().seen > 4000L)) it.remove();
      }
      this.paused.removeIf(t -> now - t.born > CHAIN_LIFE);
      if (this.active != null) {
         this.checkActive(me, showing);
         if (this.active != null && now - this.active.born > CHAIN_LIFE) {
            this.active = null;
            this.resume("The chain ran out of time");
         }
      }
   }

   // ---------------------------------------------------------------- chains over a restart

   private void loadChain(Minecraft mc) {
      this.loaded = true;
      if (this.active != null || !this.paused.isEmpty()) return;
      Saved s = JsonConfig.load("diana_chain", Saved.class, Saved::new);
      if (s.points == null || !mc.player.getStringUUID().equals(s.player) || (!this.profile.isEmpty() && s.profile != null && !s.profile.isEmpty() && !this.profile.equals(s.profile))) return;
      if (this.profile.isEmpty() && s.profile != null) this.profile = s.profile;
      for (Point p : s.points) {
         if (p == null || p.blocks == null || p.blocks.isEmpty() || Diana.now() - p.born > CHAIN_LIFE) continue;
         List<BlockPos> options = new ArrayList<>();
         for (int[] b : p.blocks) if (b != null && b.length == 3) options.add(new BlockPos(b[0], b[1], b[2]));
         if (options.isEmpty()) continue;
         Target t = new Target(options, p.step, p.total);
         t.type = Math.max(0, Math.min(TYPES.length - 1, p.type));
         t.seen = p.seen;
         t.opened = p.opened;
         t.born = p.born;
         if (p.active && this.active == null) this.active = t;
         else this.paused.add(t);
      }
      if (this.active == null && this.paused.isEmpty()) return;
      this.nextStep = s.nextStep;
      this.total = s.total;
      this.spadeFollowsChain = s.follows;
      if (this.active == null) this.resume("");
      HudMessage.show("§aPicked up your burrow chain again");
   }

   /** Written only when something about the chain changed. */
   private void saveChain() {
      Minecraft mc = Minecraft.getInstance();
      if (!this.loaded || mc.player == null) return;
      StringBuilder key = new StringBuilder(this.profile);
      if (this.active != null) describe(key.append('!'), this.active);
      for (Target t : this.paused) describe(key.append(';'), t);
      String state = key.toString();
      if (state.equals(this.savedState)) return;
      this.savedState = state;
      Saved s = new Saved();
      s.player = mc.player.getStringUUID();
      s.profile = this.profile;
      s.nextStep = this.nextStep;
      s.total = this.total;
      s.follows = this.spadeFollowsChain;
      if (this.active != null) s.points.add(point(this.active, true));
      for (Target t : this.paused) s.points.add(point(t, false));
      JsonConfig.save("diana_chain", s);
   }

   private static void describe(StringBuilder sb, Target t) {
      sb.append(t.pos().asLong()).append(',').append(t.options.size()).append(',').append(t.step).append(',').append(t.type).append(t.seen).append(t.opened);
   }

   private static Point point(Target t, boolean active) {
      Point p = new Point();
      p.active = active;
      p.step = t.step;
      p.total = t.total;
      p.type = t.type;
      p.seen = t.seen;
      p.opened = t.opened;
      p.born = t.born;
      p.blocks = new ArrayList<>();
      for (BlockPos b : t.options) if (p.blocks.size() < 12) p.blocks.add(new int[]{b.getX(), b.getY(), b.getZ()});
      return p;
   }

   /** Each profile has its own burrows. */
   private void onProfile(String raw) {
      if (!raw.contains("profile")) return;
      Matcher m = PROFILE.matcher(Skyblock.strip(raw).trim());
      if (!m.find()) return;
      String name = m.group(1);
      boolean other = !this.profile.isEmpty() && !this.profile.equals(name);
      this.profile = name;
      if (other) this.reset();
   }

   // ---------------------------------------------------------------- pet

   /** Without a Griffin pet out there are no burrows. Stays quiet while the pet isn't known. */
   private void checkPet(long now) {
      if (Diana.heldSince == 0L || now - Diana.heldSince < 2500L || now - this.petAt < 5000L || !b("pet", true)) return;
      String pet = PetDisplay.active();
      if (pet == null || pet.contains("Griffin")) return;
      if (now - this.petWarned < PET_EVERY) return;
      this.petWarned = now;
      Diana.title("§cGriffin pet!", pet.isEmpty() ? "§7You have no pet out" : "§7You have your " + pet + " §7out", 40);
      Chat.mod(Component.literal("§eYour Griffin pet isn't out. §b§nOpen the pets menu").withStyle(st -> st.withClickEvent(new ClickEvent.RunCommand("/pets"))));
   }

   /** Drops guesses that turn out to be wrong once you are close enough to know. */
   private void checkActive(Vec3 me, boolean showing) {
      Target t = this.active;
      if (t.opened) return;
      BlockPos pos = t.pos();
      boolean gone = !t.seen && this.tick % 20 == 0 && !canHold(new int[]{pos.getX(), pos.getY(), pos.getZ()});
      if (!gone && this.particles && showing && Math.sqrt(pos.distToCenterSqr(me)) < PARTICLE_RANGE && !this.found.containsKey(pos)) {
         gone = ++t.missing >= 12;
      }
      if (!gone) return;
      t.missing = 0;
      if (t.seen) {
         // It was there and isn't any more: dug without us noticing, or its chain ended.
         this.active = null;
         this.resume("That burrow is gone");
         return;
      }
      if (t.options.size() > 1) {
         t.options = new ArrayList<>(t.options.subList(1, t.options.size()));
         return;
      }
      this.active = null;
      this.askSpade("That guess was wrong");
   }

   // ---------------------------------------------------------------- drawing

   private static int color(int type) {
      return Palette.argb(Opts.color(ID, "color" + type, COLORS[type]));
   }

   private static int color(Target t) {
      return t.last() && b("lastColor", true) ? Palette.argb(Opts.color(ID, "colorLast", LAST_COLOR)) : color(t.type);
   }

   private void render(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || RareMobAlert.focusing()) return;
      Vec3 cam = ctx.levelState().cameraRenderState.pos;
      Target t = this.active;
      double near = near();
      if (b("nearby", true)) {
         for (Map.Entry<BlockPos, Found> e : this.found.entrySet()) {
            if (t != null && t.options.contains(e.getKey())) continue;
            if (Math.sqrt(e.getKey().distToCenterSqr(mc.player.position())) > near) continue;
            Found f = e.getValue();
            box(ctx, cam, e.getKey(), color(f.type), 0x30, 1.5F, code(f.type) + TYPES[f.type] + (f.opened ? " §7(dig again)" : ""), null);
         }
         for (Target o : this.paused) {
            if (this.found.containsKey(o.pos()) || Math.sqrt(o.pos().distToCenterSqr(mc.player.position())) > near) continue;
            box(ctx, cam, o.pos(), color(o), 0x30, 1.5F, "§7" + TYPES[o.type] + " " + o.step + "/" + o.total, null);
         }
      }
      if (t == null) return;
      BlockPos pos = t.pos();
      int c = color(t);
      String step = t.chain() && t.total > 0 ? (t.last() ? " §f" : " §7") + t.step + "/" + t.total : "";
      double d = Math.sqrt(pos.distToCenterSqr(mc.player.position()));
      box(ctx, cam, pos, c, 0x58, 3.0F, code(t.type) + "§l" + TYPES[t.type] + step, t.opened ? "§fDig again" : "§f" + Math.round(d) + "m");
      if (b("beam", true) && d > 6.0) beam(ctx, cam, Vec3.atCenterOf(pos).add(0.0, 0.5, 0.0), c);
      if (b("line", true)) {
         Vec3 from = mc.player.getEyePosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)).add(mc.player.getLookAngle());
         WorldBoxes.line(ctx, from, clamp(cam, Vec3.atCenterOf(pos).add(0.0, 0.5, 0.0), 90.0), c, (float)Opts.n(ID, "lineWidth", 2.5), true);
      }
      if (b("others", false)) {
         for (int i = 1; i < t.options.size() && i < 6; i++) box(ctx, cam, t.options.get(i), color(UNKNOWN), 0x20, 1.0F, "§8Maybe here", null);
      }
   }

   private static String code(int type) {
      return switch (type) {
         case START -> "§a";
         case MOB -> "§c";
         case TREASURE -> "§6";
         default -> "§b";
      };
   }

   /** Keeps far markers inside the drawn world: same direction, closer. */
   public static Vec3 clamp(Vec3 cam, Vec3 at, double max) {
      Vec3 d = at.subtract(cam);
      double len = d.length();
      return len <= max ? at : cam.add(d.scale(max / len));
   }

   /** A soft beacon beam. Far ones are drawn closer and thinner, so they look the same. */
   public static void beam(LevelRenderContext ctx, Vec3 cam, Vec3 at, int argb) {
      Vec3 p = clamp(cam, at, 90.0);
      double k = p.distanceTo(cam) / Math.max(1.0, at.distanceTo(cam));
      double w = Math.max(0.12, 0.3 * k);
      AABB core = new AABB(p.x - w / 2.0, p.y, p.z - w / 2.0, p.x + w / 2.0, p.y + 150.0, p.z + w / 2.0);
      WorldBoxes.filled(ctx, core, argb & 0xFFFFFF | 0x70000000, true);
      WorldBoxes.filled(ctx, core.inflate(w * 0.6, 0.0, w * 0.6), argb & 0xFFFFFF | 0x28000000, true);
   }

   private static void box(LevelRenderContext ctx, Vec3 cam, BlockPos pos, int argb, int fill, float width, String label, String below) {
      Vec3 centre = Vec3.atCenterOf(pos);
      double d = centre.distanceTo(cam);
      if (d < 90.0) {
         AABB a = new AABB(pos).inflate(0.002);
         WorldBoxes.filled(ctx, a, argb & 0xFFFFFF | fill << 24, true);
         WorldBoxes.outline(ctx, a, argb, width, true);
      }
      label(ctx, cam, centre.add(0.0, 1.6, 0.0), label, below);
   }

   /** A label that stays readable at any distance, with an optional second line under it. */
   public static void label(LevelRenderContext ctx, Vec3 cam, Vec3 at, String label, String below) {
      Vec3 p = clamp(cam, at, 60.0);
      double d = p.distanceTo(cam);
      float scale = (float)Math.max(1.0, d / 9.0);
      if (below != null) WorldBoxes.text(ctx, p, below, scale * 0.85F, true);
      WorldBoxes.text(ctx, p.add(0.0, 0.26 * scale, 0.0), label, scale, true);
   }

   private PanelHud.Panel panel(boolean preview) {
      PanelHud.Panel p = new PanelHud.Panel("Diana Burrow");
      Target t = this.active;
      if (preview && t == null) {
         return p.row("Chain", "2 / 4").row("Next", "Mob", null, color(MOB)).row("Distance", "132m");
      }
      if (t != null) {
         Minecraft mc = Minecraft.getInstance();
         if (t.chain() && t.total > 0) p.row("Chain", t.step + " / " + t.total);
         p.row("Next", t.type == UNKNOWN ? "Guess" : TYPES[t.type], t.opened ? "dig again" : null, color(t));
         if (mc.player != null) p.row("Distance", Math.round(Math.sqrt(t.pos().distToCenterSqr(mc.player.position()))) + "m");
         if (!this.paused.isEmpty()) p.row("Other chains", Integer.toString(this.paused.size()), null, PanelHud.DIM);
         return p;
      }
      if (guessing()) return p.note("Reading the spade...", PanelHud.LABEL);
      if (this.digAt != 0L) return p.note("Reading the arrow...", PanelHud.LABEL);
      if (!this.found.isEmpty()) return p.row("Nearby", Integer.toString(this.found.size()));
      return p.note(this.needSpade ? "Use your spade" : "Use your spade to start", PanelHud.WARN);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.button("Reset shown burrows", "/fluffy resetburrows", () -> {
            this.reset();
            HudMessage.show("§aBurrows cleared");
         });
         s.header("Finding burrows")
            .toggle("spade", "Guess from the spade's trail", true)
            .toggle("arrow", "Guess from the arrow after a dig", true)
            .toggle("spadeTitle", "Title when you need the spade", true)
            .toggle("muteMusic", "Mute the spade's broken music", true)
            .toggle("pet", "Warn when your Griffin pet isn't out", true)
            .header("Shown burrows")
            .toggle("nearby", "Show other burrows near you", true)
            .slider("near", "Show others within", 5, 60, 5, 30, v -> Math.round(v) + " blocks")
            .toggle("others", "Show other places the arrow can mean", false)
            .toggle("foundSound", "Sound when a burrow shows up", false)
            .toggle("line", "Line to the next burrow", true)
            .toggle("beam", "Beacon beam on it", true)
            .slider("lineWidth", "Line width", 1, 6, 0.5, 2.5, v -> String.format(java.util.Locale.ROOT, "%.1f", v))
            .color("color0", "Unknown burrow", COLORS[0])
            .color("color1", "Start burrow", COLORS[1])
            .color("color2", "Mob burrow", COLORS[2])
            .color("color3", "Treasure burrow", COLORS[3])
            .toggle("lastColor", "Own colour for a chain's last one", true)
            .color("colorLast", "Last burrow", LAST_COLOR)
            .header("Chat")
            .toggle("hideBurrows", "Hide burrow messages", false)
            .toggle("hideSpade", "Hide spade messages", false)
            .header("HUD");
         PanelHud.options(s, "burrow", 14);
      });
   }
}
