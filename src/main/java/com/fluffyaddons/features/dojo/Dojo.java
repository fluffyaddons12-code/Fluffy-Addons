package com.fluffyaddons.features.dojo;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.Skyblock;
import java.util.Deque;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.skeleton.WitherSkeleton;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Dojo: help with the tests of the Crimson Isle's Dojo. Hypixel's chat says which test begins ("Test of Force
 * OBJECTIVES") and when it's over; everything else is up to that test's own {@link DojoTest}.
 */
public final class Dojo extends Feature {
   public static final Dojo INSTANCE = new Dojo();

   private enum Kind {
      FORCE(ZombieTest.Force::new), STAMINA(null), MASTERY(WoolTest.Mastery::new), DISCIPLINE(ZombieTest.Discipline::new),
      SWIFTNESS(WoolTest.Swiftness::new), CONTROL(Control::new), TENACITY(Tenacity::new);

      /** Null: a test there's no help for. */
      final Supplier<DojoTest> help;

      Kind(Supplier<DojoTest> help) {
         this.help = help;
      }

      /** "Test of X" when the line says so, else the first test it names anywhere. */
      static Kind in(String line) {
         String upper = line.toUpperCase(Locale.ROOT);
         for (Kind k : values()) {
            if (upper.contains("TEST OF " + k.name())) return k;
         }
         for (Kind k : values()) {
            if (upper.contains(k.name())) return k;
         }
         return null;
      }
   }

   private Kind kind;
   private DojoTest test;
   private ClientLevel level;
   /** The last chat lines about tests, for /fluffy dojodebug. */
   private final Deque<String> heard = new ConcurrentLinkedDeque<>();

   private Dojo() {
      super("dojo", "Dojo", "Helpers for every Dojo test: highlights, blocked wrong hits, auto swap and aim", Category.COMBAT, false);
   }

   @Override
   public String icon() {
      return "☯";
   }

   @Override
   public int iconColor() {
      return 0xFFFF5555;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      Config.get();
      // Straight from the packets: a chat filter can't hide a line there.
      PacketHooks.register(packet -> {
         this.read(packet);
         return false;
      });
      Guard.endTick(this::tick);
      Guard.collectSubmits(this::draw);
      AttackEntityCallback.EVENT.register((player, world, hand, target, hit) ->
         this.test != null && this.isEnabled() && player instanceof LocalPlayer me && target instanceof Zombie zombie && this.test.inArena() && this.test.stops(me, zombie)
            ? InteractionResult.FAIL : InteractionResult.PASS);
   }

   /** Ends the test there was, if any, and begins this one. */
   private void begin(Kind next) {
      if (this.test != null) this.test.end();
      this.kind = next;
      this.test = next == null || next.help == null ? null : next.help.get();
   }

   @Override
   protected void onToggle(boolean enabled) {
      // The same test, from scratch.
      this.begin(this.kind);
   }

   private void read(Packet<?> packet) {
      if (packet instanceof ClientboundSystemChatPacket chat) {
         if (!chat.overlay()) this.onChat(Skyblock.strip(chat.content().getString()));
         return;
      }
      DojoTest now = this.test;
      if (now == null || !this.isEnabled()) return;
      switch (packet) {
         case ClientboundBlockUpdatePacket one -> this.onBlock(now, one.getPos(), one.getBlockState());
         case ClientboundSectionBlocksUpdatePacket many -> many.runUpdates((pos, state) -> this.onBlock(now, pos.immutable(), state));
         case ClientboundLevelParticlesPacket cloud -> {
            //#if MC >= 26.3
            //$$ if (cloud.particle().getType() == ParticleTypes.FLAME) now.onFlame(new Vec3(cloud.x(), cloud.y(), cloud.z()));
            //#else
            if (cloud.getParticle().getType() == ParticleTypes.FLAME) now.onFlame(new Vec3(cloud.getX(), cloud.getY(), cloud.getZ()));
            //#endif
         }
         default -> {
         }
      }
   }

   private void onBlock(DojoTest now, BlockPos pos, BlockState state) {
      if (Minecraft.getInstance().player != null && pos.closerToCenterThan(DojoTest.CENTRE, 40.0)) now.onBlock(pos, state);
   }

   private void onChat(String line) {
      boolean over = line.contains("Your Rank:") || line.contains("CHALLENGE COMPLETED") || line.contains("CHALLENGE FAILED");
      boolean begins = line.contains("OBJECTIVES");
      if (!over && !begins && !line.contains("CHALLENGE ")) return;
      this.heard.addLast(line.replace('\n', '|'));
      if (this.heard.size() > 6) this.heard.pollFirst();
      if (!this.isEnabled()) return;
      Kind named = over ? null : Kind.in(line);
      if (over || named != null) this.begin(named);
   }

   private void tick(Minecraft mc) {
      if (mc.level != this.level) {
         this.level = mc.level;
         this.begin(null);
      }
      if (this.test == null || mc.player == null || mc.level == null || !this.isEnabled()) return;
      try {
         this.test.tick(mc.player);
      } catch (RuntimeException e) {
         this.begin(this.kind);
      }
   }

   private void draw(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      if (this.test == null || mc.player == null || !this.isEnabled()) return;
      float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      // One block ahead of the camera, or lines from it couldn't be seen.
      Vec3 eye = ctx.levelState().cameraRenderState.pos.add(mc.player.getViewVector(partialTick));
      this.test.draw(ctx, eye, partialTick);
   }

   /** /fluffy dojodebug: what this module sees. */
   public static void dump() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null) return;
      Dojo d = INSTANCE;
      Chat.mod("§eDojo: enabled=" + d.isEnabled() + " test=" + d.kind + " dist=" + Math.round(mc.player.position().distanceTo(DojoTest.CENTRE))
         + " area=\"" + Skyblock.area() + "\"" + (d.test == null ? "" : " " + d.test.state()));
      for (String line : d.heard) Chat.mod("§7chat: " + line);
      mc.level.getEntitiesOfClass(LivingEntity.class, DojoTest.arena(25.0), e -> e instanceof Zombie || e instanceof WitherSkeleton).stream().limit(8).forEach(e ->
         Chat.mod("§7" + e.getType().toShortString() + " helmet=" + ZombieTest.helmet(e) + " tag=\"" + ZombieTest.tag(e) + "\" costs points="
            + ZombieTest.Force.costsPoints(e) + " sword=" + ZombieTest.Discipline.swordFor(e)));
   }

   public static final class Config {
      private static Config instance;
      public boolean forceHighlight = true;
      public boolean forceBlock = true;
      public boolean disciplineHighlight = true;
      public boolean disciplineBlock = true;
      public boolean disciplineSwap = false;
      public boolean masteryTracers = true;
      public int masteryAmount = 3;
      public boolean masteryAuto = false;
      public int masteryOffset = 500;
      public boolean swiftPath = true;
      public boolean controlHighlight = true;
      public boolean controlAim = false;
      public boolean controlPing = true;
      public int controlLead = 5;
      public boolean tenacityPaths = true;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("dojo", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("dojo", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Dojo", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Force"));
         this.rows.add(new Toggle("Highlight minus-point mobs", () -> c.forceHighlight, v -> c.forceHighlight = v));
         this.rows.add(new Toggle("Block hits on them", () -> c.forceBlock, v -> c.forceBlock = v));
         this.rows.add(new Header("Discipline"));
         this.rows.add(new Toggle("Highlight mobs for your sword", () -> c.disciplineHighlight, v -> c.disciplineHighlight = v));
         this.rows.add(new Toggle("Block wrong-sword hits", () -> c.disciplineBlock, v -> c.disciplineBlock = v));
         this.rows.add(new Toggle("Swap to the right sword", () -> c.disciplineSwap, v -> c.disciplineSwap = v));
         this.rows.add(new Header("Mastery"));
         this.rows.add(new Toggle("Lines to the next wool", () -> c.masteryTracers, v -> c.masteryTracers = v));
         this.rows.add(new Slider("How many", 1, 4, 1, () -> c.masteryAmount, v -> c.masteryAmount = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         this.rows.add(new Toggle("Auto shoot (sneak to pause)", () -> c.masteryAuto, v -> c.masteryAuto = v));
         this.rows.add(new Slider("Release before red", 0, 1000, 50, () -> c.masteryOffset, v -> c.masteryOffset = (int)Math.round(v), v -> Math.round(v) + "ms"));
         this.rows.add(new Header("Swiftness"));
         this.rows.add(new Toggle("Show the wool path", () -> c.swiftPath, v -> c.swiftPath = v));
         this.rows.add(new Header("Control"));
         this.rows.add(new Toggle("Highlight the real skeleton", () -> c.controlHighlight, v -> c.controlHighlight = v));
         this.rows.add(new Toggle("Auto aim", () -> c.controlAim, v -> c.controlAim = v));
         this.rows.add(new Toggle("Add ping to the lead", () -> c.controlPing, v -> c.controlPing = v));
         this.rows.add(new Slider("Lead", -10, 10, 1, () -> c.controlLead, v -> c.controlLead = (int)Math.round(v), v -> Math.round(v) + " ticks"));
         this.rows.add(new Header("Tenacity"));
         this.rows.add(new Toggle("Show fireball paths", () -> c.tenacityPaths, v -> c.tenacityPaths = v));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
