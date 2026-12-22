package com.fluffyaddons.features.foraging;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.F7;
import com.fluffyaddons.core.util.PacketHooks;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Forest Highlight: Lushlilacs and Sea Lumies on Galatea, and the forest nodes (floor drops) lying around. What they look
 * like to the client is from Skyblocker (LGPL-3.0).
 */
public final class ForestHighlight extends Feature {
   public static final ForestHighlight INSTANCE = new ForestHighlight();
   private static final String ID = "foresthighlight";
   /** Chunks still to search, a few per tick so joining Galatea doesn't stutter. */
   private final ArrayDeque<LevelChunk> queue = new ArrayDeque<>();
   private final Set<BlockPos> plants = new HashSet<>();
   private final Map<BlockPos, Long> nodes = new HashMap<>();
   /** What is near enough to draw, picked twice a second: a position and its colour. */
   private List<Object[]> drawn = List.of();
   private ClientLevel level;
   private boolean active;
   private boolean nodeArea;
   private int tick;

   private ForestHighlight() {
      super(ID, "Forest Highlight", "Highlights Lushlilacs and Sea Lumies on Galatea, and forest nodes on the ground", Category.FORAGING, false);
   }

   @Override
   public String icon() {
      return "✿";
   }

   private static boolean plant(BlockState s) {
      return s.is(Blocks.FLOWERING_AZALEA) || s.is(Blocks.SEA_PICKLE);
   }

   @Override
   public void init() {
      ClientChunkEvents.CHUNK_LOAD.register((l, chunk) -> {
         if (this.isEnabled()) this.queue.add(chunk);
      });
      ClientChunkEvents.CHUNK_UNLOAD.register((l, chunk) -> {
         if (!this.queue.isEmpty()) this.queue.remove(chunk);
         if (!this.plants.isEmpty()) this.plants.removeIf(p -> p.getX() >> 4 == chunk.getPos().x() && p.getZ() >> 4 == chunk.getPos().z());
      });
      F7.BLOCKS.add((pos, state) -> {
         if (!this.active) return;
         if (plant(state)) this.plants.add(pos.immutable());
         else this.plants.remove(pos);
      });
      PacketHooks.register(p -> {
         if (this.nodeArea && p instanceof ClientboundLevelParticlesPacket q && q.particle().getType() == ParticleTypes.HAPPY_VILLAGER) {
            BlockPos at = BlockPos.containing(q.x(), q.y() - 1.0, q.z());
            if (!this.nodes.containsKey(at) && node(at)) this.nodes.put(at, System.currentTimeMillis());
         }
         return false;
      });
      AttackBlockCallback.EVENT.register((player, l, hand, pos, dir) -> {
         this.taken(pos);
         return InteractionResult.PASS;
      });
      UseBlockCallback.EVENT.register((player, l, hand, hit) -> {
         this.taken(hit.getBlockPos());
         return InteractionResult.PASS;
      });
      ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         for (Object[] d : this.drawn) WorldBoxes.filled(ctx, (AABB)d[0], (int)d[1], true);
      });
   }

   private void taken(BlockPos pos) {
      if (!this.nodes.isEmpty() && Minecraft.getInstance().isSameThread() && this.nodes.remove(pos) != null) this.tick = 9;
   }

   /** A forest node is three string item displays in one block. */
   private static boolean node(BlockPos at) {
      ClientLevel l = Minecraft.getInstance().level;
      return l != null && l.getEntitiesOfClass(Display.ItemDisplay.class, AABB.ofSize(Vec3.atCenterOf(at), 1.0, 1.0, 1.0),
         d -> d.getItemStack().is(Items.STRING)).size() == 3;
   }

   private void onTick(Minecraft mc) {
      if (mc.level != this.level) {
         this.level = mc.level;
         this.queue.removeIf(c -> c.getLevel() != mc.level);
         this.plants.clear();
         this.nodes.clear();
         this.drawn = List.of();
      }
      if (this.active) {
         for (int i = 0; i < 4 && !this.queue.isEmpty(); i++) {
            this.queue.poll().findBlocks(ForestHighlight::plant, (pos, state) -> this.plants.add(pos.immutable()));
         }
      }
      if (++this.tick % 10 != 0) return;
      boolean on = mc.level != null && mc.player != null && this.isEnabled();
      this.active = on && Forest.galatea() && (Opts.b(ID, "lilac", true) || Opts.b(ID, "lumies", true));
      this.nodeArea = on && Opts.b(ID, "nodes", true) && (Forest.trees() || Forest.safari());
      // The island isn't known for the first seconds on a server, so chunks wait until it is.
      if (!on || !this.active && !com.fluffyaddons.core.util.Skyblock.island().isEmpty()) this.queue.clear();
      this.drawn = on ? this.pick(mc) : List.of();
   }

   private List<Object[]> pick(Minecraft mc) {
      List<Object[]> out = new ArrayList<>();
      if (this.active) {
         boolean lilac = Opts.b(ID, "lilac", true);
         boolean lumies = Opts.b(ID, "lumies", true);
         int min = Opts.i(ID, "count", 3);
         double range = Opts.n(ID, "range", 48);
         int lilacColor = 0x66000000 | Palette.rgb(Opts.color(ID, "lilacColor", 13));
         int lumiesColor = 0x66000000 | Palette.rgb(Opts.color(ID, "lumiesColor", 11));
         for (BlockPos p : this.plants) {
            if (p.distToCenterSqr(mc.player.position()) > range * range) continue;
            BlockState s = mc.level.getBlockState(p);
            if (lilac && s.is(Blocks.FLOWERING_AZALEA)) out.add(new Object[]{new AABB(p), lilacColor});
            else if (lumies && s.is(Blocks.SEA_PICKLE) && s.getValue(SeaPickleBlock.PICKLES) >= min) {
               out.add(new Object[]{s.getShape(mc.level, p).bounds().move(p), lumiesColor});
            }
         }
      }
      if (!this.nodeArea) {
         this.nodes.clear();
      } else if (!this.nodes.isEmpty()) {
         long now = System.currentTimeMillis();
         int color = 0x80000000 | Palette.rgb(Opts.color(ID, "nodeColor", 14));
         for (Iterator<Map.Entry<BlockPos, Long>> it = this.nodes.entrySet().iterator(); it.hasNext();) {
            Map.Entry<BlockPos, Long> n = it.next();
            if (node(n.getKey())) n.setValue(now);
            else if (now - n.getValue() > 5000L) {
               it.remove();
               continue;
            }
            out.add(new Object[]{new AABB(n.getKey()), color});
         }
      }
      return out;
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.queue.clear();
      this.plants.clear();
      this.nodes.clear();
      this.drawn = List.of();
      this.active = false;
      this.nodeArea = false;
      Minecraft mc = Minecraft.getInstance();
      if (!enabled || mc.level == null || mc.player == null) return;
      // Turned on while standing there: search what is already loaded.
      int r = mc.options.getEffectiveRenderDistance();
      int cx = mc.player.chunkPosition().x();
      int cz = mc.player.chunkPosition().z();
      for (int x = cx - r; x <= cx + r; x++) {
         for (int z = cz - r; z <= cz + r; z++) {
            LevelChunk c = mc.level.getChunkSource().getChunkNow(x, z);
            if (c != null) this.queue.add(c);
         }
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("lilac", "Lushlilacs", true)
         .color("lilacColor", "Lushlilac colour", 13)
         .toggle("lumies", "Sea Lumies", true)
         .color("lumiesColor", "Sea Lumies colour", 11)
         .slider("count", "Sea Lumies in one spot, at least", 1, 4, 1, 3, v -> Long.toString(Math.round(v)))
         .slider("range", "Range for plants", 16, 128, 8, 48, v -> Math.round(v) + " blocks")
         .toggle("nodes", "Forest nodes", true)
         .color("nodeColor", "Forest node colour", 14));
   }
}
