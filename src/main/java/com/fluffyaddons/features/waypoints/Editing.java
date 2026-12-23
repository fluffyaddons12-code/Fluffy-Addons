package com.fluffyaddons.features.waypoints;

import com.fluffyaddons.core.util.ItemData;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Edit mode: left click picks a waypoint up and puts it down again, right click adds one, the wheel changes how far away. */
final class Editing {
   private static final double PICK_RANGE = 512;
   private static final double PICK_ROOM = 0.18;
   private static final double FARTHEST = 64;

   private final Library library;
   private final Prefs prefs;
   private boolean on;
   private Route route;

   /** The waypoint being moved. */
   private Route moving;
   private Point movingPoint;
   private boolean fromMenu;
   private Point lastPicked;

   /** Steps of the wheel towards you, as long as you aim at the same block. */
   private int nearer;
   private double wheel;
   private Object aimedAt;
   private long lastClick = Long.MIN_VALUE;

   Editing(Library library, Prefs prefs) {
      this.library = library;
      this.prefs = prefs;
   }

   boolean on() {
      return this.on;
   }

   void set(boolean on, Route route) {
      boolean was = this.on;
      this.on = on;
      this.moving = null;
      this.lastPicked = null;
      this.lastClick = Long.MIN_VALUE;
      this.resetDistance();
      // Turning it on again without a route keeps the one it was on.
      this.route = !on ? null : route != null ? route : this.route;
      this.library.editing(on, this.route);
      status(on ? "Edit mode on. Left click moves, right click adds." : "Edit mode disabled.", on ? ChatFormatting.AQUA : ChatFormatting.YELLOW);
      if (was != on) {
         this.sound();
      }
   }

   void toggle(Route route) {
      this.set(!this.on, route);
   }

   private void sound() {
      if (this.prefs.all.editSounds) {
         Waypoints.play(SoundEvents.STONE_HIT, 0.55F, 0.55F);
      }
   }

   static void status(String text, ChatFormatting color) {
      Minecraft mc = Minecraft.getInstance();
      Component line = Component.literal(text).withStyle(color);
      if (mc.player != null) {
         Waypoints.tell(line);
         mc.gui.hud.setOverlayMessage(line, false);
      }
   }

   void tick(Minecraft mc) {
      if (mc.player == null || mc.level == null) {
         this.moving = null;
         if (this.on) {
            this.on = false;
            this.route = null;
            this.library.editing(false, null);
         }
      } else if (mc.gui.screen() != null) {
         this.moving = null;
      }
   }

   /** Picks up a waypoint from the route editor; the editor comes back afterwards. */
   void move(Route r, Point p, boolean fromMenu) {
      Route saved = saved(r);
      if (!canPlace(this.library, saved)) {
         status("Enter this route's dungeon room to add or move waypoints.", ChatFormatting.YELLOW);
         return;
      }
      this.moving = saved;
      this.movingPoint = p;
      this.fromMenu = fromMenu;
      this.resetDistance();
      Minecraft.getInstance().gui.setScreen(null);
   }

   static Route saved(Route r) {
      return r.source != null ? r.source : r;
   }

   static boolean canPlace(Library library, Route r) {
      return !r.dungeon || library.room() != null && library.room().id().equals(r.zone());
   }

   /** A place in the world as the route saves it: dungeon rooms keep them from the room's corner. */
   static void store(Library library, Route r, Point p) {
      if (r.dungeon) {
         library.room().unplace(p);
      }
   }

   /** What a new waypoint in a dungeon route waits for. */
   static int newFlags(Minecraft mc, Route r, BlockPos at) {
      if (!r.dungeon) {
         return 0;
      }
      Block b = at == null || mc.level == null ? null : mc.level.getBlockState(at).getBlock();
      return b instanceof LeverBlock || b instanceof ButtonBlock || b instanceof ChestBlock || b instanceof EnderChestBlock ? Point.ON_CLICK : Point.ON_STAND;
   }

   // ----- clicks -----

   boolean leftClick(Minecraft mc, int clicks) {
      if (this.moving != null) {
         if (clicks > 0) {
            this.putDown(mc);
         }
         return true;
      }
      if (!this.on) {
         return false;
      }
      if (clicks > 0) {
         Scene.Mark m = this.pick(mc);
         if (m != null) {
            Route r = saved(m.route);
            this.move(r, r.get(m.index), false);
         }
      }
      return true;
   }

   private void putDown(Minecraft mc) {
      Route r = this.moving;
      Point p = this.movingPoint;
      if (r.indexOf(p) < 0 || !canPlace(this.library, r)) {
         this.moving = null;
         return;
      }
      BlockHitResult hit = this.aim(mc);
      if (hit == null) {
         return;
      }
      Point to = new Point(0, 0, 0);
      if (p.tiny()) {
         Vec3 at = hit.getLocation();
         to.fine((int)Math.floor(at.x * 16 + 1.0E-4), (int)Math.floor(at.y * 16 + 1.0E-4), (int)Math.floor(at.z * 16 + 1.0E-4));
      } else {
         BlockPos at = block(hit);
         to.block(at.getX(), at.getY(), at.getZ());
      }
      store(this.library, r, to);
      p.fine(to.fineX, to.fineY, to.fineZ);
      r.changed();
      this.library.edited(r);
      this.library.changed();
      this.moving = null;
      this.sound();
      if (this.fromMenu) {
         mc.execute(() -> Waypoints.INSTANCE.openEditor(r, p));
      }
   }

   boolean rightClick(Minecraft mc) {
      if (mc.player == null || mc.level == null || !this.on && this.moving == null) {
         return false;
      }
      if (this.on && mc.hasShiftDown()) {
         return true;
      }
      if (this.moving != null) {
         this.moving = null;
         this.sound();
         return true;
      }
      if (mc.level.getGameTime() == this.lastClick) {
         return true;
      }
      this.lastClick = mc.level.getGameTime();
      if (ItemData.id(mc.player.getMainHandItem()).equals("DUNGEONBREAKER")) {
         Scene.Mark m = this.pick(mc);
         if (m != null) {
            Route r = saved(m.route);
            r.remove(m.index);
            this.library.edited(r);
            this.library.changed();
            this.lastPicked = null;
            this.sound();
            status("Waypoint removed.", ChatFormatting.AQUA);
         }
         return true;
      }
      BlockHitResult hit = this.aim(mc);
      if (hit != null) {
         BlockPos at = block(hit);
         Route r = this.route != null ? this.route : this.library.targetOrNew(this.prefs.all.skipAheadMechanicEnabled);
         if (Waypoints.add(r, at.getX(), at.getY(), at.getZ(), "", newFlags(mc, r, at), false) != null) {
            this.sound();
         }
      }
      return true;
   }

   /** The waypoint under the crosshair; clicking again takes the one behind it. */
   private Scene.Mark pick(Minecraft mc) {
      record Hit(Scene.Mark mark, double distance) {
      }
      Vec3 eye = mc.player.getEyePosition();
      Vec3 end = eye.add(mc.player.getViewVector(1).scale(PICK_RANGE));
      List<Hit> hits = new ArrayList<>();
      for (Route r : this.library.active()) {
         r.walk.visible(this.prefs.all.shown(), this.prefs.all.keepSubwaypointsVisibleUntilNextWaypoint, i -> {
            Scene.Mark m = new Scene.Mark();
            m.route = r;
            m.index = i;
            m.point = r.get(i);
            AABB box = Scene.box(mc.level, m.point, 1).inflate(PICK_ROOM);
            if (box.contains(eye)) {
               hits.add(new Hit(m, 0));
            } else {
               box.clip(eye, end).ifPresent(at -> hits.add(new Hit(m, at.distanceTo(eye))));
            }
         });
      }
      if (hits.isEmpty()) {
         this.lastPicked = null;
         return null;
      }
      hits.sort(java.util.Comparator.comparingDouble(h -> h.distance));
      int next = 0;
      for (int i = 0; i < hits.size(); i++) {
         Scene.Mark m = hits.get(i).mark;
         if (saved(m.route).get(m.index) == this.lastPicked) {
            next = (i + 1) % hits.size();
         }
      }
      Scene.Mark m = hits.get(next).mark;
      this.lastPicked = saved(m.route).get(m.index);
      return m;
   }

   // ----- where it goes -----

   private void resetDistance() {
      this.nearer = 0;
      this.wheel = 0;
      this.aimedAt = null;
   }

   private BlockHitResult far(Minecraft mc) {
      Vec3 eye = mc.player.getEyePosition();
      double reach = Math.max(this.prefs.all.editModePlacementReach, mc.player.blockInteractionRange());
      BlockHitResult hit = mc.level.clip(new ClipContext(eye, eye.add(mc.player.getViewVector(1).scale(reach)), ClipContext.Block.OUTLINE,
         ClipContext.Fluid.ANY, CollisionContext.of(mc.player)));
      Object at = hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : "air";
      if (!at.equals(this.aimedAt)) {
         this.aimedAt = at;
         this.nearer = 0;
      }
      return hit;
   }

   private double distance(BlockHitResult hit, Vec3 eye) {
      double d = eye.distanceTo(hit.getLocation());
      return this.nearer == 0 ? d : Math.clamp(d - this.nearer, Math.min(1, d), hit.getType() == HitResult.Type.BLOCK ? d : Math.max(d, FARTHEST));
   }

   /** Where you aim, closer or further when the wheel was used. */
   BlockHitResult aim(Minecraft mc) {
      if (mc.player == null || mc.level == null) {
         return null;
      }
      BlockHitResult hit = this.far(mc);
      if (this.nearer == 0) {
         return hit;
      }
      Vec3 eye = mc.player.getEyePosition();
      Vec3 at = eye.add(mc.player.getViewVector(1).scale(this.distance(hit, eye)));
      return BlockHitResult.miss(at, net.minecraft.core.Direction.UP, BlockPos.containing(at));
   }

   static BlockPos block(BlockHitResult hit) {
      return hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : BlockPos.containing(hit.getLocation());
   }

   boolean scroll(Minecraft mc, double by) {
      if (mc.player == null || mc.level == null || !this.on && this.moving == null || by == 0 || mc.hasShiftDown()) {
         return false;
      }
      this.wheel += by;
      int steps = (int)this.wheel;
      this.wheel -= steps;
      if (steps != 0) {
         BlockHitResult hit = this.far(mc);
         Vec3 eye = mc.player.getEyePosition();
         double d = eye.distanceTo(hit.getLocation());
         double most = hit.getType() == HitResult.Type.BLOCK ? d : Math.max(d, FARTHEST);
         this.nearer = Math.clamp(this.nearer - steps, (int)Math.ceil(d - most), (int)Math.floor(d - Math.min(1, d)));
         mc.gui.hud.setOverlayMessage(Component.literal(String.format(Locale.ROOT, "Placement distance: %.1f blocks", this.distance(hit, eye)))
            .withStyle(ChatFormatting.AQUA), false);
      }
      return true;
   }

   /** The box drawn where a click would put it. */
   AABB outline(Minecraft mc) {
      if (!this.on && this.moving == null) {
         return null;
      }
      BlockHitResult hit = this.aim(mc);
      if (hit == null) {
         return null;
      }
      if (this.moving != null && this.movingPoint.tiny()) {
         Vec3 at = hit.getLocation();
         double x = Math.floor(at.x * 16 + 1.0E-4) / 16;
         double y = Math.floor(at.y * 16 + 1.0E-4) / 16;
         double z = Math.floor(at.z * 16 + 1.0E-4) / 16;
         return new AABB(x, y, z, x + 0.0625, y + 0.0625, z + 0.0625);
      }
      return new AABB(block(hit));
   }
}
