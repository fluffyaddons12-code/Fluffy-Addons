package com.fluffyaddons.features.diana;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.Skyblock;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Diana Rare Mob Helper: everything for the fight itself. Whether you did enough damage for loot share, low health and
 * no-shuriken warnings, kill times, Fire Freeze timer, boxes around the mobs you dug out and see-through players.
 */
public final class RareMobHelper extends Feature {
   public static final RareMobHelper INSTANCE = new RareMobHelper();
   static final String ID = "dianamobhelper";
   private static final long FREEZE_DELAY = 5000L;
   private static final long FREEZE_TIME = 10_000L;
   private static final double FREEZE_RANGE = 5.0;
   private static final IntOpenHashSet NOBODY = new IntOpenHashSet();

   /** A common mob you dug out, waiting for its name tag. */
   private static final class Dig {
      final Diana.Mob mob;
      final Vec3 pos;
      final long at = Diana.now();
      int left;

      Dig(Diana.Mob mob, Vec3 pos) {
         this.mob = mob;
         this.pos = pos;
         this.left = mob == Diana.Mob.LYNX ? 2 : 1;
      }
   }

   private record Tag(ArmorStand stand, Diana.Mob mob, long at) {
   }

   private static final class Boxed {
      final ArmorStand tag;
      LivingEntity body;

      Boxed(ArmorStand tag) {
         this.tag = tag;
      }
   }

   private final List<Dig> digs = new ArrayList<>();
   private final List<Tag> tags = new ArrayList<>();
   private final List<Boxed> boxed = new ArrayList<>();
   /** Entity ids of the players that are drawn see-through or not at all. */
   private static volatile IntOpenHashSet faded = NOBODY;
   private static volatile boolean hide;
   private static volatile int alpha = 80;
   /** The Siamese Lynx you can hit right now: the one with the angry particles. */
   private static volatile int lynx = -1;
   private static volatile long lynxAt;
   private long frozeAt;
   private int tick;

   private RareMobHelper() {
      super(ID, "Diana Rare Mob Helper", "Shows if you have loot share on a rare mob, warns on low health or no shuriken, times your kills, boxes your mobs and makes players in the way see-through",
         Category.EVENTS, false);
   }

   @Override
   public String icon() {
      return "⚔";
   }

   @Override
   public int iconColor() {
      return 0xFF7BD8FF;
   }

   private static boolean b(String key, boolean def) {
      return Opts.b(ID, key, def);
   }

   // ---------------------------------------------------------------- asked by the mixins, for every entity

   /** True for a player standing in front of a rare mob, while those are completely hidden. */
   public static boolean hides(Entity e) {
      IntOpenHashSet f = faded;
      return hide && !f.isEmpty() && f.contains(e.getId());
   }

   /** Draws such a player like a ghost: no armour, items or cape, and the body see-through. */
   public static void fade(Entity e, AvatarRenderState s) {
      IntOpenHashSet f = faded;
      if (f.isEmpty() || !f.contains(e.getId())) return;
      s.isInvisible = true;
      s.isInvisibleToPlayer = false;
      s.headEquipment = ItemStack.EMPTY;
      s.chestEquipment = ItemStack.EMPTY;
      s.legsEquipment = ItemStack.EMPTY;
      s.feetEquipment = ItemStack.EMPTY;
      s.headItem.clear();
      s.wornHeadType = null;
      s.rightHandItemState.clear();
      s.leftHandItemState.clear();
      s.showCape = false;
      s.parrotOnLeftShoulder = null;
      s.parrotOnRightShoulder = null;
      s.shadowPieces.clear();
   }

   /** The colour, with alpha, a see-through body is drawn in. */
   public static int fadeTint(Object state, int vanilla) {
      IntOpenHashSet f = faded;
      return !f.isEmpty() && state instanceof AvatarRenderState s && f.contains(s.id) ? alpha << 24 | 0xFFFFFF : vanilla;
   }

   static int lynxGlow(Entity e) {
      return lynx == e.getId() && Diana.now() - lynxAt < 1000L ? 0xFFE632 : -1;
   }

   // ---------------------------------------------------------------- events

   @Override
   protected void onToggle(boolean enabled) {
      this.clear();
   }

   private void clear() {
      this.digs.clear();
      this.tags.clear();
      this.boxed.clear();
      faded = NOBODY;
      lynx = -1;
   }

   @Override
   public void init() {
      Diana.init(this);
      RareMobs.init(this);
      Diana.LISTENERS.add(new Diana.Listener() {
         @Override
         public void mob(Diana.Mob mob, BlockPos pos) {
            if (mob.rare || !RareMobHelper.this.isEnabled() || boxes() == 0) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) RareMobHelper.this.digs.add(new Dig(mob, pos == null ? mc.player.position() : Vec3.atCenterOf(pos)));
         }

         @Override
         public void cocoon(Diana.Mob mob) {
            if (!mob.rare || !RareMobHelper.this.isEnabled() || !b("cocoon", true)) return;
            Diana.title("§b§lCOCOON!", mob.coloured() + " §fhatches again", 40);
            DianaSounds.play(ID, "alertSound", DianaSounds.BELL, 1.0);
         }

         @Override
         public void rareDied(RareMobs.Seen mob) {
            if (RareMobHelper.this.isEnabled()) RareMobHelper.this.onDied(mob);
         }

         @Override
         public void world() {
            RareMobHelper.this.clear();
         }
      });
      PacketHooks.register(this::onPacket);
      UseItemCallback.EVENT.register((player, level, hand) -> {
         this.onUse(player.getItemInHand(hand));
         return InteractionResult.PASS;
      });
      UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
         this.onUse(player.getItemInHand(hand));
         return InteractionResult.PASS;
      });
      ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (Diana.hub && !(RareMobs.AROUND.isEmpty() && this.boxed.isEmpty()) && this.isEnabled()) this.render(ctx);
      });
   }

   /** Kill time and personal best, for the mobs you dug out. */
   private void onDied(RareMobs.Seen s) {
      if (!s.own) return;
      long ms = Diana.now() - s.dugAt;
      long best = DianaStats.killTime(s.mob, ms);
      boolean record = best == 0L || ms < best;
      if (b("killTime", true)) {
         Chat.mod(s.mob.coloured() + " §7killed in §f" + seconds(ms) + (best == 0L ? "" : record ? " §a§lNew best! §7(was " + seconds(best) + ")" : " §7(best " + seconds(best) + ")"));
      }
      if (b("killParty", false)) Chat.command("pc " + s.mob.label + " killed in " + seconds(ms) + (record && best != 0L ? " (new best)" : ""));
   }

   static String seconds(long ms) {
      return ms < 60_000L ? String.format(Locale.ROOT, "%.1fs", ms / 1000.0) : Diana.time(ms);
   }

   private boolean onPacket(Packet<?> packet) {
      if (!Diana.hub || !(packet instanceof ClientboundLevelParticlesPacket p) || p.particle().getType() != ParticleTypes.ANGRY_VILLAGER || !this.isEnabled() || !b("lynx", true)) return false;
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) return false;
      Cat best = null;
      double bestD = 2.25;
      double second = Double.MAX_VALUE;
      for (Cat c : mc.level.getEntitiesOfClass(Cat.class, new AABB(p.x(), p.y(), p.z(), p.x(), p.y(), p.z()).inflate(4.0))) {
         // The particles are placed by where the server has the cat, which is a little ahead of where it is drawn.
         Vec3 at = c.getPositionCodec().getBase();
         double d = (at.x - p.x()) * (at.x - p.x()) + (at.z - p.z()) * (at.z - p.z());
         if (Math.abs(p.y() - at.y) > 3.0) continue;
         if (d < bestD) {
            second = best == null ? second : bestD;
            bestD = d;
            best = c;
         } else {
            second = Math.min(second, d);
         }
      }
      // Two cats on top of each other can't be told apart: better keep the last answer.
      if (best != null && Math.sqrt(second) - Math.sqrt(bestD) >= 0.2) {
         lynx = best.getId();
         lynxAt = Diana.now();
      }
      return false;
   }

   private void onUse(ItemStack item) {
      if (!Diana.hub || RareMobs.AROUND.isEmpty() || item.isEmpty() || !this.isEnabled() || !b("freeze", true)) return;
      long now = Diana.now();
      if (now - this.frozeAt < 10_000L || !ItemData.id(item).equals("FIRE_FREEZE_STAFF")) return;
      Minecraft mc = Minecraft.getInstance();
      this.frozeAt = now;
      for (RareMobs.Seen s : RareMobs.AROUND) {
         // A Manticore can't be frozen.
         if (s.mob == Diana.Mob.MANTICORE || !circled(s.body.position(), mc.player.position())) continue;
         s.freezeAt = now + FREEZE_DELAY;
         s.freezeFrom = mc.player.position();
         s.freezeWarned = false;
      }
   }

   /** Inside the Fire Freeze circle around {@code centre}. */
   private static boolean circled(Vec3 at, Vec3 centre) {
      return flat(at, centre) <= FREEZE_RANGE * FREEZE_RANGE && Math.abs(at.y - centre.y) <= FREEZE_RANGE;
   }

   /** Squared distance without the height. */
   private static double flat(Vec3 a, Vec3 b) {
      return (a.x - b.x) * (a.x - b.x) + (a.z - b.z) * (a.z - b.z);
   }

   // ---------------------------------------------------------------- boxes: finding the mobs you dug out

   private static int boxes() {
      return Opts.i(ID, "boxes", 1);
   }

   /** An armour stand near you just got this name. */
   void named(ArmorStand stand, String name, long at) {
      if (!this.isEnabled() || boxes() == 0 || RareMobs.health(name) == null) return;
      Diana.Mob mob = name.contains("Bagheera") || name.contains("Azrael") || name.contains("Lynx") ? Diana.Mob.LYNX : Diana.Mob.in(name);
      if (mob != null && !mob.rare) this.tags.add(new Tag(stand, mob, at));
   }

   private void matchDigs(long now) {
      for (Iterator<Dig> it = this.digs.iterator(); it.hasNext(); ) {
         Dig d = it.next();
         while (d.left > 0) {
            Tag best = null;
            double bestD = 64.0;
            for (Tag t : this.tags) {
               double dist = t.stand.position().distanceToSqr(d.pos);
               // The mob can show up a moment before the message about it.
               if (t.mob == d.mob && t.at >= d.at - 1500L && dist < bestD) {
                  bestD = dist;
                  best = t;
               }
            }
            if (best == null) break;
            this.tags.remove(best);
            this.boxed.add(new Boxed(best.stand));
            d.left--;
         }
         if (d.left == 0 || now - d.at > 4000L) it.remove();
      }
   }

   /** The mob under a name tag. Both are spawned together, so its id is right next to the tag's. */
   static LivingEntity bodyOf(Minecraft mc, ArmorStand tag) {
      for (int k = 1; k <= 5; k++) {
         if (mc.level.getEntity(tag.getId() - k) instanceof LivingEntity e && isBody(e, tag)) return e;
         if (mc.level.getEntity(tag.getId() + k) instanceof LivingEntity e && isBody(e, tag)) return e;
      }
      LivingEntity best = null;
      for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class, tag.getBoundingBox().inflate(3.0, 6.0, 3.0), e -> isBody(e, tag))) {
         if (best == null || flat(e.position(), tag.position()) < flat(best.position(), tag.position())) best = e;
      }
      return best;
   }

   private static boolean isBody(LivingEntity e, ArmorStand tag) {
      if (e instanceof ArmorStand || !e.isAlive() || (e instanceof Player && e.getUUID().version() == 4)) return false;
      double up = tag.getY() - e.getY();
      return flat(e.position(), tag.position()) <= 9.0 && up >= -1.0 && up <= 6.0;
   }

   // ---------------------------------------------------------------- upkeep

   private void onTick(Minecraft mc) {
      if (mc.player == null || mc.level == null || !Diana.hub || !this.isEnabled()) {
         if (!faded.isEmpty()) faded = NOBODY;
         return;
      }
      if (++this.tick % 4 != 0) return;
      long now = Diana.now();
      if (!this.digs.isEmpty()) this.matchDigs(now);
      if (!this.tags.isEmpty()) this.tags.removeIf(t -> now - t.at > 4000L || t.stand.isRemoved());
      for (Iterator<Boxed> it = this.boxed.iterator(); it.hasNext(); ) {
         Boxed x = it.next();
         if (x.tag.isRemoved() || (x.body != null && (x.body.isRemoved() || !x.body.isAlive()))) it.remove();
         else if (x.body == null) x.body = bodyOf(mc, x.tag);
      }
      this.fadePlayers(mc);
      for (RareMobs.Seen s : RareMobs.AROUND) this.warn(mc, s, now);
   }

   private void fadePlayers(Minecraft mc) {
      int mode = Opts.i(ID, "players", 1);
      if (mode == 0 || RareMobs.AROUND.isEmpty()) {
         if (!faded.isEmpty()) faded = NOBODY;
         return;
      }
      double range = Opts.n(ID, "playersRange", 5);
      IntOpenHashSet ids = new IntOpenHashSet();
      for (Player p : mc.level.players()) {
         if (p == mc.player || p.getUUID().version() != 4) continue;
         for (RareMobs.Seen s : RareMobs.AROUND) {
            if (s.body.distanceToSqr(p) <= range * range) {
               ids.add(p.getId());
               break;
            }
         }
      }
      hide = mode == 2;
      alpha = (int)Math.round(Opts.n(ID, "playersOpacity", 30) * 2.55);
      faded = ids;
   }

   private void warn(Minecraft mc, RareMobs.Seen s, long now) {
      if (s.freezeAt != 0L) {
         if (now >= s.freezeAt && s.freezeFrom != null) {
            // Only what is still in the circle when it goes off gets frozen.
            if (!circled(s.body.position(), s.freezeFrom)) s.freezeAt = 0L;
            s.freezeFrom = null;
         } else if (now >= s.freezeAt + FREEZE_TIME) {
            s.freezeAt = 0L;
         } else if (!s.freezeWarned && now >= s.freezeAt + FREEZE_TIME - FREEZE_DELAY) {
            s.freezeWarned = true;
            Diana.title("§b§lFreeze again!", s.mob.coloured() + " §fthaws in 5s", 30);
            DianaSounds.play(ID, "alertSound", DianaSounds.BELL, 1.0);
         }
      }
      if (!s.named() || s.body.distanceToSqr(mc.player) > 40.0 * 40.0) return;
      if (!s.lowWarned && s.hp > 0.0 && b("low", true) && s.hp <= s.max * Opts.n(ID, "lowAt", 20) / 100.0) {
         s.lowWarned = true;
         Diana.title("§c§lLow health!", s.mob.coloured() + " §f" + s.health.replace(" ", ""), 30);
         DianaSounds.play(ID, "alertSound", DianaSounds.BELL, 1.0);
      }
      if (!s.starWarned && !s.shuriken && now - s.first > 2000L && b("shuriken", false)) {
         s.starWarned = true;
         Diana.title("§e§lNo shuriken!", s.mob.coloured() + " §fhas no star yet", 40);
         DianaSounds.play(ID, "alertSound", DianaSounds.BELL, 1.0);
      }
      if (!s.shareTold && !s.own && s.secured()) {
         s.shareTold = true;
         if (b("shareDone", true)) DianaSounds.play(ID, "shareSound", DianaSounds.ORB, 1.0);
         if (b("shareParty", false)) Chat.command("pc I have loot share on the " + s.mob.label);
      }
   }

   // ---------------------------------------------------------------- drawing

   private void render(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      Vec3 cam = ctx.levelState().cameraRenderState.pos;
      float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      int mode = boxes();
      boolean walls = b("boxWalls", false);
      long now = Diana.now();
      for (RareMobs.Seen s : RareMobs.AROUND) {
         if (mode == 2) box(ctx, s.body, pt, 0xFF000000 | RareMobAlert.colour(s.mob), walls);
         Vec3 top = s.body.getPosition(pt).add(0.0, s.body.getBbHeight() + 1.1, 0.0);
         if (top.distanceTo(cam) > 60.0) continue;
         String freeze = s.freezeAt == 0L ? null : now < s.freezeAt ? "§bFreezes in " + tenth(s.freezeAt - now) : "§b§lFrozen §b" + tenth(s.freezeAt + FREEZE_TIME - now);
         String share = !s.own && b("share", true) ? shareLabel(s) : null;
         if (share != null) BurrowGuesser.label(ctx, cam, top, share, freeze);
         else if (freeze != null) BurrowGuesser.label(ctx, cam, top, freeze, null);
      }
      if (mode == 0) return;
      int c = Palette.argb(Opts.color(ID, "boxColor", 10));
      for (Boxed x : this.boxed) if (x.body != null) box(ctx, x.body, pt, c, walls);
   }

   private static String tenth(long ms) {
      return String.format(Locale.ROOT, "%.1fs", Math.max(0L, ms) / 1000.0);
   }

   /** Percent of the damage loot share needs. */
   static int progress(RareMobs.Seen s) {
      return s.max > 0.0 ? Math.min(99, (int)(s.damage / s.max * 10_000.0)) : 0;
   }

   static String shareLabel(RareMobs.Seen s) {
      if (s.secured()) return "§a§lLoot share ✔";
      return s.damage > 0.0 ? "§e" + progress(s) + "% to loot share" : "§7No loot share yet";
   }

   private static void box(LevelRenderContext ctx, Entity e, float pt, int argb, boolean walls) {
      Vec3 p = e.getPosition(pt);
      double w = e.getBbWidth() / 2.0 + 0.08;
      AABB a = new AABB(p.x - w, p.y + 0.02, p.z - w, p.x + w, p.y + e.getBbHeight() + 0.08, p.z + w);
      WorldBoxes.filled(ctx, a, argb & 0xFFFFFF | 0x28000000, walls);
      WorldBoxes.outline(ctx, a, argb, 2.5F, walls);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.header("Loot share")
            .toggle("share", "Show it above other people's mobs", true)
            .toggle("shareDone", "Sound once you have it", true)
            .toggle("shareParty", "Tell your party once you have it", false)
            .header("Warnings")
            .toggle("low", "Low health", true)
            .slider("lowAt", "Low means under", 5, 90, 5, 20, v -> Math.round(v) + "%")
            .toggle("shuriken", "No shuriken on it", false)
            .toggle("cocoon", "Cocooned a rare mob", true)
            .toggle("freeze", "Fire Freeze timer", true);
         DianaSounds.options(s, ID, "alertSound", "Warning sound", DianaSounds.BELL, 1.0);
         DianaSounds.options(s, ID, "shareSound", "Loot share sound", DianaSounds.ORB, 1.0);
         s.header("Kill time")
            .toggle("killTime", "Kill time and personal best in chat", true)
            .toggle("killParty", "Tell your party", false)
            .header("Seeing the mob")
            .dropdown("boxes", "Boxes around", new String[]{"Nothing", "Common mobs you dug out", "Those and every rare mob"}, 1)
            .color("boxColor", "Box colour", 10)
            .toggle("boxWalls", "Boxes through walls", false)
            .toggle("lynx", "Glow on the Lynx you can hit", true)
            .dropdown("players", "Players next to a rare mob", new String[]{"Normal", "See-through", "Hidden"}, 1)
            .slider("playersOpacity", "See-through opacity", 5, 80, 5, 30, v -> Math.round(v) + "%")
            .slider("playersRange", "Next to means within", 1, 15, 1, 5, v -> Math.round(v) + " blocks");
      });
   }
}
