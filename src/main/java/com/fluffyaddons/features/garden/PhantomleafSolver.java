package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.diana.BurrowGuesser;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Phantomleaf Solver: works out from the sound's volume where the hiding Phantomleaf is. */
public final class PhantomleafSolver extends Feature {
   public static final PhantomleafSolver INSTANCE = new PhantomleafSolver();
   private static final String ID = "phantomleaf";
   private static final int SIDE = 6;
   private static final int Y = 74;
   /** The volume falls by 1/30 for every block between you and the hiding place. */
   private static final double RANGE = 30.0;
   private static final long END_MS = 60_000L;
   private static long heardAt;
   private static long startedAt;
   private static int plot = -1;
   /** Error added up per block around the middle of the plot, and how many sounds were read. */
   private static final double[] off = new double[(SIDE * 2 + 1) * (SIDE * 2 + 1)];
   private static int sounds;
   private static Vec3 lastPos;
   private static List<BlockPos> best = List.of();

   private PhantomleafSolver() {
      super(ID, "Phantomleaf Solver", "Greenhouse: finds the hiding Phantomleaf from how loud its sound is. Move around a little while it plays", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "☽";
   }

   @Override
   public int iconColor() {
      return 0xFFC9BCFB;
   }

   private static void clear() {
      startedAt = 0L;
      plot = -1;
      sounds = 0;
      lastPos = null;
      best = List.of();
      java.util.Arrays.fill(off, 0.0);
   }

   @Override
   public void init() {
      Garden.use(this);
      ChatBus.listen((message, overlay) -> {
         if (overlay || !Garden.here || !this.isEnabled()) return;
         String text = PlainText.of(message);
         if (!text.contains("Phantomleaf: ")) return;
         clear();
         if (text.contains("Try and find me")) startedAt = System.currentTimeMillis();
      });
      PacketHooks.register(packet -> {
         if (startedAt == 0L || !(packet instanceof ClientboundSoundPacket p) || p.getPitch() < 0.6F || p.getPitch() > 0.62F) return false;
         if (p.getSound().value().location().equals(SoundEvents.NOTE_BLOCK_BASEDRUM.value().location())) {
            Minecraft.getInstance().execute(() -> heard(p.getVolume()));
         }
         return false;
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (startedAt == 0L || best.isEmpty() || !Garden.here || !this.isEnabled()) return;
         if (System.currentTimeMillis() - Math.max(startedAt, heardAt) > END_MS) {
            clear();
            return;
         }
         Vec3 cam = ctx.levelState().cameraRenderState.pos;
         int color = best.size() == 1 ? 0xFF55FF55 : 0xFFFFDD55;
         for (BlockPos b : best) {
            AABB box = new AABB(b);
            WorldBoxes.filled(ctx, box, color & 0xFFFFFF | 0x70000000, true);
            WorldBoxes.outline(ctx, box, color, 2.0F, true);
            if (best.size() == 1) BurrowGuesser.beam(ctx, cam, Vec3.atCenterOf(b), color);
         }
      });
   }

   private static void heard(float volume) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || !Garden.here || volume <= 0.0F) return;
      int here = Garden.plotHere();
      int[] corner = Garden.corner(here);
      if (corner == null) return;
      heardAt = System.currentTimeMillis();
      if (here != plot) {
         plot = here;
         sounds = 0;
         java.util.Arrays.fill(off, 0.0);
      }
      Vec3 at = mc.player.position();
      // While you move, the server hears from a place you already left.
      boolean still = lastPos != null && lastPos.subtract(at).horizontalDistanceSqr() < 1.0E-6;
      lastPos = at;
      double r = (1.0 - Math.min(1.0, volume)) * RANGE;
      sounds++;
      double least = Double.MAX_VALUE;
      for (int i = 0; i < off.length; i++) {
         double x = corner[0] + 47 + i % (SIDE * 2 + 1) - SIDE + 0.5;
         double z = corner[1] + 47 + i / (SIDE * 2 + 1) - SIDE + 0.5;
         double e = Math.abs(Math.hypot(x - at.x, z - at.z) - r);
         // A sound heard while standing still names the distance almost exactly.
         off[i] += still ? Math.min(e, 2.0) * 10.0 : Math.min(e, 2.0);
         least = Math.min(least, off[i]);
      }
      List<BlockPos> found = new ArrayList<>();
      for (int i = 0; i < off.length; i++) {
         if (off[i] <= least + 0.02 * sounds + 0.01) found.add(new BlockPos(corner[0] + 47 + i % (SIDE * 2 + 1) - SIDE, Y, corner[1] + 47 + i / (SIDE * 2 + 1) - SIDE));
      }
      best = found;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.header("Green: this is it. Yellow: move a little more"));
   }
}
