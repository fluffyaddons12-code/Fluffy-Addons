package com.fluffyaddons.features.waypoints;

import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Secrets;
import com.fluffyaddons.features.dungeons.SecretBox;
import com.fluffyaddons.features.dungeons.SecretChime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Things you do that finish a waypoint in a dungeon route: clicks, pearls, etherwarps, picked up items and secret bats. */
final class Actions {
   /** A chest only counts when "That chest is locked!" doesn't come within this time. */
   private static final int CHEST_TICKS = 6;
   private static final long WARP_MS = 1500L;
   private static final long SOUND_GAP_MS = 150L;

   private record Click(Object level, BlockPos pos, boolean superboom, int[] ticks) {
   }

   private final Library library;
   private final Prefs prefs;
   private final List<Click> chests = new ArrayList<>();
   private long warpAt;
   private Vec3 lastPos;
   private long soundAt;

   Actions(Library library, Prefs prefs) {
      this.library = library;
      this.prefs = prefs;
   }

   void init() {
      UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
         if (world.isClientSide() && Waypoints.on()) {
            BlockPos pos = hit.getBlockPos().immutable();
            String id = ItemData.id(player.getItemInHand(hand));
            boolean superboom = id.equals("SUPERBOOM_TNT") || id.equals("INFINITE_SUPERBOOM_TNT");
            Block b = world.getBlockState(pos).getBlock();
            if (b == Blocks.CHEST || b == Blocks.TRAPPED_CHEST) {
               this.chests.add(new Click(world, pos, superboom, new int[]{CHEST_TICKS}));
            } else {
               this.click(pos, superboom);
            }
         }
         return InteractionResult.PASS;
      });
      UseItemCallback.EVENT.register((player, world, hand) -> {
         if (world.isClientSide() && Waypoints.on()) {
            ItemStack item = player.getItemInHand(hand);
            if (item.is(Items.ENDER_PEARL)) {
               this.done(r -> r.walk.pearled(player.getX(), player.getY(), player.getZ()));
            } else if (player.isShiftKeyDown() && this.dungeon() && etherwarp(item)) {
               this.warpAt = System.currentTimeMillis();
            }
         }
         return InteractionResult.PASS;
      });
      ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
         Minecraft mc = Minecraft.getInstance();
         if (entity instanceof ItemEntity item && Waypoints.on() && mc.player != null && mc.player.distanceToSqr(entity) <= 36 && this.dungeon()) {
            this.item(item);
         }
      });
      PacketHooks.register(packet -> {
         if (packet instanceof ClientboundTakeItemEntityPacket take && Waypoints.on()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && take.getPlayerId() == mc.player.getId() && this.dungeon()) {
               Entity e = mc.level.getEntity(take.getItemId());
               if (e instanceof ItemEntity item) {
                  this.item(item);
               }
            }
         } else if (packet instanceof ClientboundSoundPacket s && Waypoints.on() && s.getSound().value() == SoundEvents.BAT_DEATH
            && Math.abs(s.getVolume() - 0.1F) < 0.001F && this.dungeon()) {
            this.done(r -> r.walk.happened(Point.BAT, s.getX(), s.getY(), s.getZ()));
         }
         return false;
      });
      ChatBus.listen((msg, overlay) -> {
         if (!this.chests.isEmpty() && PlainText.trimmed(msg).equalsIgnoreCase("That chest is locked!")) {
            this.chests.clear();
         }
      });
   }

   private boolean dungeon() {
      return this.prefs.all.enabled && Dungeon.inDungeon();
   }

   private static boolean etherwarp(ItemStack s) {
      String id = ItemData.id(s);
      if (!id.equals("ASPECT_OF_THE_END") && !id.equals("ASPECT_OF_THE_VOID")) {
         return false;
      }
      CompoundTag tag = ItemData.tag(s);
      return tag.getIntOr("ethermerge", 0) == 1;
   }

   private void item(ItemEntity item) {
      if (Secrets.isItem(item.getItem().getHoverName().getString())) {
         this.done(r -> r.walk.happened(Point.ITEM, item.getX(), item.getY(), item.getZ()));
      }
   }

   private void click(BlockPos pos, boolean superboom) {
      Walk.Rules rules = this.prefs.all.rules();
      this.done(r -> r.walk.clicked(pos.getX(), pos.getY(), pos.getZ(), superboom, rules));
   }

   /** Tries it on every route that shows. */
   private void done(Function<Route, Point> what) {
      for (Route r : List.copyOf(this.library.active())) {
         Point p = what.apply(r);
         if (p != null) {
            this.after(r, p.has(Point.SECRET));
         }
      }
   }

   void after(Route r, boolean secret) {
      if (secret) {
         this.sound();
      }
      if (r.temporary) {
         this.library.temporaryWent();
      } else if (r.source != null && r.walk.finished()) {
         this.library.refresh();
      }
   }

   private void sound() {
      long now = System.currentTimeMillis();
      // Secret Chime and Clicked Secrets play their own sound for the same secret.
      if (this.prefs.all.secretCompletionSound && now - this.soundAt >= SOUND_GAP_MS && !SecretChime.INSTANCE.isEnabled()
         && !SecretBox.INSTANCE.playsCollectSound()) {
         this.soundAt = now;
         Waypoints.play(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.15F, 0.45F);
      }
   }

   void tick(Minecraft mc) {
      if (!this.chests.isEmpty()) {
         List<Click> ready = new ArrayList<>();
         this.chests.removeIf(c -> {
            if (c.level != mc.level) {
               return true;
            }
            if (--c.ticks[0] > 0) {
               return false;
            }
            ready.add(c);
            return true;
         });
         ready.forEach(c -> this.click(c.pos, c.superboom));
      }
      if (mc.player == null) {
         this.lastPos = null;
         this.warpAt = 0;
         return;
      }
      Vec3 now = mc.player.position();
      if (this.warpAt != 0 && this.lastPos != null) {
         if (System.currentTimeMillis() - this.warpAt > WARP_MS) {
            this.warpAt = 0;
         } else if (now.distanceToSqr(this.lastPos) >= 4) {
            this.warpAt = 0;
            if (this.dungeon()) {
               this.done(r -> r.walk.happened(Point.ETHERWARP, now.x, now.y, now.z));
            }
         }
      }
      this.lastPos = now;
   }
}
