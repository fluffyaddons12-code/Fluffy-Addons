package com.fluffyaddons.core.util;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SkullBlockEntity;

/**
 * The dungeon secrets you collect, reported once each while clearing (never in the boss room): chests, levers, wither
 * essence and redstone keys when you click them, secret items when you pick them up and secret bats when they die near
 * you. Does no work while no listener is active.
 */
public final class Secrets {
   public enum Type {
      CHEST, LEVER, ESSENCE, KEY, ITEM, BAT
   }

   /** @param entity the item that was picked up; null for every other type */
   public record Found(Type type, BlockPos pos, Entity entity) {
   }

   private record Listener(BooleanSupplier active, Consumer<Found> run) {
   }

   private static final UUID ESSENCE = UUID.fromString("2865274b-3097-394e-8149-ec629c72d850");
   private static final UUID KEY = UUID.fromString("fed95410-aba1-39df-9b95-1d4f361eb66e");
   /** Hypixel kills secret bats with a quiet sound; every other bat is louder. */
   private static final float BAT_VOLUME = 0.1F;
   private static final double ITEM_RANGE_SQ = 36.0;
   /** Parts of the names of items that lie around as secrets. */
   private static final String[] ITEMS = {
      "architect's first draft", "candycomb", "decoy", "defuse kit", "dungeon chest key", "healing 8", "healing potion", "healing viii",
      "health potion", "inflatable jerry", "revive stone", "secret dye", "spirit leap", "training weights", "trap", "treasure talisman"
   };
   private static final long LOCKED_WINDOW_MS = 2000L;

   private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();
   private static final List<Consumer<BlockPos>> LOCKED = new CopyOnWriteArrayList<>();
   private static final Set<BlockPos> CLICKED = new HashSet<>();
   private static final Set<Integer> TAKEN = new HashSet<>();
   private static Object level;
   private static BlockPos lastChest;
   private static long lastChestAt;

   private Secrets() {
   }

   /** Calls run on the game thread for every secret collected while active is true. */
   public static void register(BooleanSupplier active, Consumer<Found> run) {
      LISTENERS.add(new Listener(active, run));
   }

   /** Called with the chest you just clicked when it turns out to be locked. It counts again on the next click. */
   public static void onLocked(Consumer<BlockPos> run) {
      LOCKED.add(run);
   }

   public static void init() {
      UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
         if (world.isClientSide()) {
            click(world, hit.getBlockPos());
         }
         return InteractionResult.PASS;
      });
      PacketHooks.register(packet -> {
         onPacket(packet);
         return false;
      });
      ChatBus.listen((msg, overlay) -> {
         if (overlay || lastChest == null || System.currentTimeMillis() - lastChestAt > LOCKED_WINDOW_MS) {
            return;
         }
         if (PlainText.trimmed(msg).equals("That chest is locked!")) {
            BlockPos pos = lastChest;
            lastChest = null;
            CLICKED.remove(pos);
            for (Consumer<BlockPos> l : LOCKED) {
               l.accept(pos);
            }
         }
      });
   }

   private static boolean active() {
      boolean any = false;
      for (Listener l : LISTENERS) {
         if (l.active.getAsBoolean()) {
            any = true;
            break;
         }
      }
      if (!any || !Dungeon.inClear()) {
         return false;
      }
      Object now = Minecraft.getInstance().level;
      if (now != level) {
         level = now;
         CLICKED.clear();
         TAKEN.clear();
         lastChest = null;
      }
      return now != null;
   }

   private static void click(Level world, BlockPos pos) {
      Block b = world.getBlockState(pos).getBlock();
      Type type = b == Blocks.CHEST || b == Blocks.TRAPPED_CHEST ? Type.CHEST : b == Blocks.LEVER ? Type.LEVER
         : b == Blocks.PLAYER_HEAD || b == Blocks.PLAYER_WALL_HEAD ? skull(world, pos) : null;
      if (type == null || !active() || !CLICKED.add(pos.immutable())) {
         return;
      }
      if (type == Type.CHEST) {
         lastChest = pos.immutable();
         lastChestAt = System.currentTimeMillis();
      }
      fire(new Found(type, pos.immutable(), null));
   }

   private static Type skull(Level world, BlockPos pos) {
      if (!(world.getBlockEntity(pos) instanceof SkullBlockEntity s) || s.getOwnerProfile() == null) {
         return null;
      }
      UUID id = s.getOwnerProfile().partialProfile().id();
      return ESSENCE.equals(id) ? Type.ESSENCE : KEY.equals(id) ? Type.KEY : null;
   }

   private static void onPacket(Packet<?> packet) {
      if (packet instanceof ClientboundSoundPacket s) {
         if (s.getSound().value() == SoundEvents.BAT_DEATH && Math.abs(s.getVolume() - BAT_VOLUME) < 0.001F && active()) {
            fire(new Found(Type.BAT, BlockPos.containing(s.getX(), s.getY(), s.getZ()), null));
         }
      } else if (packet instanceof ClientboundTakeItemEntityPacket t) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null && active()) {
            if (t.getPlayerId() == mc.player.getId()) {
               item(mc, t.getItemId());
            } else {
               // A teammate took it: its removal right after is not yours.
               TAKEN.add(t.getItemId());
            }
         }
      } else if (packet instanceof ClientboundRemoveEntitiesPacket r) {
         // Some secret items just vanish when picked up, with no pickup packet.
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null && active()) {
            for (int id : r.entityIds()) {
               item(mc, id);
            }
         }
      }
   }

   /** Whether an item with this name is a dungeon secret. */
   public static boolean isItem(String name) {
      String lower = name.toLowerCase(Locale.ROOT);
      for (String part : ITEMS) {
         if (lower.contains(part)) {
            return true;
         }
      }
      return false;
   }

   private static void item(Minecraft mc, int id) {
      if (mc.level.getEntity(id) instanceof ItemEntity e && e.distanceToSqr(mc.player) <= ITEM_RANGE_SQ
         && isItem(e.getItem().getHoverName().getString()) && TAKEN.add(id)) {
         fire(new Found(Type.ITEM, e.blockPosition(), e));
      }
   }

   private static void fire(Found f) {
      for (Listener l : LISTENERS) {
         try {
            if (l.active.getAsBoolean()) {
               l.run.accept(f);
            }
         } catch (Throwable ignored) {
         }
      }
   }
}
