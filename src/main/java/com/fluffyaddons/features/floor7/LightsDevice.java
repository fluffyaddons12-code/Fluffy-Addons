package com.fluffyaddons.features.floor7;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.F7;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PacketHooks;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * The lights device of Goldor's phase: a wall of 5 x 4 levers where only six do something. The others are taken away on
 * your side, the six are marked until their lamp is on, and a triggerbot can flip the one you look at.
 */
public final class LightsDevice extends Feature {
   public static final LightsDevice INSTANCE = new LightsDevice();
   private static final int WALL_Z = 142;
   private static final Set<BlockPos> REAL = new LinkedHashSet<>();
   private static final Set<BlockPos> DECOYS = new LinkedHashSet<>();

   static {
      // Top row to bottom row, x 58 to 62: L is a lever that lights a lamp.
      String[] wall = {"L...L", "..L..", "..L..", "L...L"};
      for (int row = 0; row < wall.length; row++) {
         for (int i = 0; i < wall[row].length(); i++) {
            (wall[row].charAt(i) == 'L' ? REAL : DECOYS).add(new BlockPos(58 + i, 136 - row, WALL_Z));
         }
      }
   }

   /** Levers clicked a moment ago, and when: the server hasn't lit their lamp yet. */
   private final Map<BlockPos, Long> clicked = new HashMap<>();
   private long botClickedAt;

   private LightsDevice() {
      super("lightsdevice", "Lights Device", "F7 lights device: hide useless levers, highlight the right ones, optional triggerbot", Category.DUNGEONS, false);
   }

   /** Part of {@link F7Devices}: on when that module and this device's toggle are. */
   @Override
   public boolean isEnabled() {
      return F7Devices.on(2);
   }

   @Override
   public void setEnabled(boolean enabled) {
      F7Devices.set(2, enabled);
   }

   @Override
   public String icon() {
      return "☀";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD43B;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      Config.get();
      PacketHooks.register(packet -> packet instanceof ClientboundBlockUpdatePacket change && this.hides(change.getPos()));
      UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
         BlockPos at = hit.getBlockPos();
         if (this.hides(at)) return InteractionResult.FAIL;
         if (REAL.contains(at) && this.isEnabled()) this.clicked.put(at.immutable(), System.currentTimeMillis());
         return InteractionResult.PASS;
      });
      Guard.endTick(this::tick);
      Guard.collectSubmits(this::mark);
   }

   private boolean hides(BlockPos at) {
      return DECOYS.contains(at) && this.isEnabled() && Config.get().hideUseless && F7.phase() == 3;
   }

   private void tick(Minecraft mc) {
      if (mc.level == null || mc.player == null || mc.gameMode == null || !this.isEnabled() || F7.phase() != 3) {
         this.clicked.clear();
         return;
      }
      Config c = Config.get();
      long now = System.currentTimeMillis();
      long patience = Math.max(1000L, c.delay + 150L);
      this.clicked.entrySet().removeIf(e -> now - e.getValue() >= patience || !isDark(mc.level, e.getKey()));
      if (c.hideUseless && mc.player.distanceToSqr(60.0, 135.0, WALL_Z) < 20.0 * 20.0) {
         for (BlockPos p : DECOYS) {
            if (!mc.level.getBlockState(p).isAir()) mc.level.setBlock(p, Blocks.AIR.defaultBlockState(), 0);
         }
      }
      if (c.triggerbot && mc.gui.screen() == null && now - this.botClickedAt >= c.delay) this.flipLookedAt(mc, now);
   }

   private void flipLookedAt(Minecraft mc, long now) {
      if (!(mc.hitResult instanceof BlockHitResult look) || look.getType() == HitResult.Type.MISS) return;
      BlockPos at = look.getBlockPos();
      if (!REAL.contains(at) || this.clicked.containsKey(at) || !isDark(mc.level, at)) return;
      if (!mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, look).consumesAction()) return;
      //#if MC >= 26.3
      //$$ mc.player.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
      //#else
      mc.player.swing(InteractionHand.MAIN_HAND);
      //#endif
      this.clicked.put(at.immutable(), now);
      this.botClickedAt = now;
   }

   private void mark(LevelRenderContext ctx) {
      Level world = Minecraft.getInstance().level;
      if (world == null || !this.isEnabled() || !Config.get().highlight || F7.phase() != 3) return;
      int rgb = Palette.rgb(Config.get().color, 0.0F);
      for (BlockPos p : REAL) {
         if (this.clicked.containsKey(p) || !isDark(world, p)) continue;
         AABB box = new AABB(p).deflate(0.25);
         WorldBoxes.filled(ctx, box, rgb | 0x60000000, true);
         WorldBoxes.outline(ctx, box, rgb | 0xFF000000, 2.0F, true);
      }
   }

   /** A lever that still has to be flipped. The lamp behind it tells; a lever without a lamp tells by itself. */
   private static boolean isDark(Level world, BlockPos lever) {
      BlockState state = world.getBlockState(lever);
      if (!state.is(Blocks.LEVER)) return false;
      for (Direction side : Direction.values()) {
         BlockState next = world.getBlockState(lever.relative(side));
         if (next.is(Blocks.REDSTONE_LAMP)) return !next.getValue(RedstoneLampBlock.LIT);
      }
      return !state.getValue(LeverBlock.POWERED);
   }

   public static final class Config {
      private static Config instance;
      public boolean hideUseless = true;
      public boolean highlight = true;
      public int color = 18;
      public boolean triggerbot = false;
      public int delay = 200;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("lightsdevice", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("lightsdevice", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Lights Device", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Hide useless levers", () -> c.hideUseless, v -> c.hideUseless = v));
         this.rows.add(new Toggle("Highlight levers still off", () -> c.highlight, v -> c.highlight = v));
         this.rows.add(new ColorPicker("Highlight colour", () -> c.color, v -> c.color = v));
         this.rows.add(new Toggle("Triggerbot", () -> c.triggerbot, v -> c.triggerbot = v));
         this.rows.add(new Slider("Triggerbot delay", 70, 500, 10, () -> c.delay, v -> c.delay = (int)Math.round(v), v -> Math.round(v) + "ms"));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
