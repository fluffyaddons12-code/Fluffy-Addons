package com.fluffyaddons.features.diana;

import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

/**
 * The rare Diana mobs around you: whose they are, their health, the damage you did to them and when they die. One scan,
 * twice a second, that the alert, the helper and the trackers share; it only runs on the Hub with one of them on.
 */
final class RareMobs {
   /** How close you must be to a mob for loot share. */
   static final double SHARE_RANGE = 30.0;
   /** The part of its health you must take for loot share. */
   private static final double SHARE_PART = 0.01;
   private static final Pattern HEALTH = Pattern.compile("([\\d.,]+[kKmMbB]?)/([\\d.,]+[kKmMbB]?)");
   /** A crit's damage number: "✧12,345✧", with other symbols after it when it was a special hit. */
   private static final Pattern SPLASH = Pattern.compile("^[^\\w\\s.,]([\\d.,]+[kKmMbB]?)[^\\w\\s]*$");
   /** The number of a hit shows up within this time after it. */
   private static final long HIT_MS = 900L;
   private static final long NAME_MS = 1500L;
   private static final long FRESH_MS = 3000L;
   private static final long RESPAWN_MS = 3000L;
   private static final long AWAY_MS = 300_000L;

   static final class Seen {
      final Diana.Mob mob;
      final long first = Diana.now();
      private final Vec3 firstPos;
      Entity body;
      private ArmorStand tag;
      private Component read;
      /** As the name tag writes it: "21.4M / 40M", or empty. */
      String health = "";
      double hp = -1.0;
      double max = -1.0;
      /** Has the extra Magic Find star from a shuriken. */
      boolean shuriken;
      /** You dug it out, at {@link #dugAt}. */
      boolean own;
      long dugAt;
      double damage;
      private final ArrayDeque<Long> hits = new ArrayDeque<>();
      private long lostAt;
      /** Kept by the helper: which warnings this mob already got. */
      boolean lowWarned;
      boolean starWarned;
      boolean shareTold;
      long freezeAt;
      Vec3 freezeFrom;
      boolean freezeWarned;

      private Seen(Diana.Mob mob, Entity body) {
         this.mob = mob;
         this.body = body;
         this.firstPos = body.position();
      }

      /** You did enough damage to get loot share when it dies. */
      boolean secured() {
         return this.max > 0.0 && this.damage >= this.max * SHARE_PART;
      }

      boolean named() {
         return this.read != null;
      }
   }

   private record Dug(Diana.Mob mob, Vec3 pos, long at, long window) {
   }

   private record Fresh(ArmorStand stand, long at) {
   }

   /** The living rare mobs in sight. */
   static final List<Seen> AROUND = new ArrayList<>();
   /** Out of sight, but not known to be dead: the same mob can come back. */
   private static final List<Seen> AWAY = new ArrayList<>();
   private static final Set<Integer> DEAD = new HashSet<>();
   private static final List<Dug> DIGS = new ArrayList<>();
   /** Name tags and damage numbers that just appeared and have no text yet. */
   private static final ArrayDeque<Fresh> FRESH = new ArrayDeque<>();
   private static final List<Feature> USERS = new ArrayList<>();
   private static boolean ready;
   private static boolean on;
   private static int tick;

   private RareMobs() {
   }

   /** Each module that needs the mobs calls this from init. */
   static void init(Feature user) {
      USERS.add(user);
      if (ready) return;
      ready = true;
      ClientTickEvents.END_CLIENT_TICK.register(RareMobs::onTick);
      ClientEntityEvents.ENTITY_LOAD.register((e, level) -> {
         if (on && e instanceof ArmorStand a) {
            FRESH.addLast(new Fresh(a, Diana.now()));
            if (FRESH.size() > 128) FRESH.removeFirst();
         }
      });
      AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
         if (on && player == Minecraft.getInstance().player) {
            for (Seen s : AROUND) if (s.body == entity) s.hits.addLast(Diana.now());
         }
         return InteractionResult.PASS;
      });
      Diana.LISTENERS.add(new Diana.Listener() {
         @Override
         public void mob(Diana.Mob mob, BlockPos pos) {
            // A Sphinx only starts to fight after its question.
            if (mob.rare) dug(mob, pos, mob == Diana.Mob.SPHINX ? 120_000L : 6000L);
         }

         @Override
         public void cocoon(Diana.Mob mob) {
            if (mob.rare) dug(mob, null, 20_000L);
         }

         @Override
         public void world() {
            clear();
         }
      });
   }

   private static void dug(Diana.Mob mob, BlockPos pos, long window) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) return;
      DIGS.add(new Dug(mob, pos == null ? mc.player.position() : Vec3.atCenterOf(pos), Diana.now(), window));
   }

   private static void clear() {
      AROUND.clear();
      AWAY.clear();
      DEAD.clear();
      DIGS.clear();
      FRESH.clear();
   }

   /** The nearest one, or null. */
   static Seen nearest(Entity to) {
      Seen best = null;
      for (Seen s : AROUND) if (best == null || s.body.distanceToSqr(to) < best.body.distanceToSqr(to)) best = s;
      return best;
   }

   private static void onTick(Minecraft mc) {
      boolean scan = ++tick % 10 == 0;
      if (scan) {
         boolean any = false;
         if (Diana.hub) for (Feature f : USERS) any |= f.isEnabled();
         if (on && !any) clear();
         on = any;
      }
      if (!on || mc.player == null || mc.level == null) return;
      long now = Diana.now();
      if (scan) scan(mc, now);
      if (!FRESH.isEmpty()) readFresh(now);
      update();
   }

   /** Reads health and notices deaths. Also called before a drop is counted, so it is known whose mob it came from. */
   static void update() {
      if (AROUND.isEmpty()) return;
      long now = Diana.now();
      for (int i = AROUND.size() - 1; i >= 0; i--) {
         Seen s = AROUND.get(i);
         read(s);
         boolean dead = s.hp == 0.0 || (s.body instanceof RemotePlayer p && (p.deathTime > 0 || p.getHealth() <= 0.0F));
         if (dead) {
            AROUND.remove(i);
            DEAD.add(s.body.getId());
            if (!s.own && s.secured()) Diana.lootShared();
            for (Diana.Listener l : Diana.LISTENERS) l.rareDied(s);
         } else if (s.body.isRemoved()) {
            AROUND.remove(i);
            s.lostAt = now;
            AWAY.add(s);
         }
      }
   }

   private static void scan(Minecraft mc, long now) {
      if (!AWAY.isEmpty()) AWAY.removeIf(s -> now - s.lostAt > AWAY_MS);
      List<ArmorStand> tags = null;
      for (Entity e : mc.level.entitiesForRendering()) {
         // They are player entities named after the mob. Real players have version 4 ids, so somebody called "Sphinx"
         // isn't mistaken for one.
         if (e instanceof RemotePlayer && e.getUUID().version() != 4) {
            Diana.Mob mob = rare(e.getName().getString());
            if (mob != null && e.isAlive() && !DEAD.contains(e.getId())) see(mob, e, now);
         } else if (e instanceof ArmorStand a && a.hasCustomName()) {
            if (tags == null) tags = new ArrayList<>();
            tags.add(a);
         }
      }
      if (AROUND.isEmpty()) return;
      if (tags != null) {
         for (Seen s : AROUND) {
            if (s.tag != null && !s.tag.isRemoved()) continue;
            s.tag = null;
            double best = 36.0;
            for (ArmorStand t : tags) {
               double d = t.distanceToSqr(s.body);
               if (d < best && Skyblock.strip(t.getCustomName().getString()).contains(s.mob.label)) {
                  best = d;
                  s.tag = t;
               }
            }
         }
      }
      if (!DIGS.isEmpty()) matchDigs(now);
   }

   private static Diana.Mob rare(String name) {
      if (name.length() < 6) return null;
      for (Diana.Mob m : Diana.Mob.values()) if (m.rare && name.contains(m.label) && Skyblock.strip(name).trim().equals(m.label)) return m;
      return null;
   }

   private static void see(Diana.Mob mob, Entity e, long now) {
      for (Seen s : AROUND) if (s.body == e) return;
      for (Iterator<Seen> it = AWAY.iterator(); it.hasNext(); ) {
         Seen s = it.next();
         // It came back into sight, or the server swapped the entity right after spawning it.
         if (s.mob == mob && (s.body.getId() == e.getId() || (now - s.lostAt < RESPAWN_MS && s.body.distanceToSqr(e) < 64.0))) {
            it.remove();
            s.body = e;
            s.tag = null;
            AROUND.add(s);
            return;
         }
      }
      AROUND.add(new Seen(mob, e));
   }

   /** Which of the mobs around you are the ones you dug out. */
   private static void matchDigs(long now) {
      for (Iterator<Dug> it = DIGS.iterator(); it.hasNext(); ) {
         Dug d = it.next();
         Seen best = null;
         double bestD = 400.0;
         for (Seen s : AROUND) {
            if (s.own || s.mob != d.mob || s.first < d.at - 2000L || s.first > d.at + d.window) continue;
            double dist = s.firstPos.distanceToSqr(d.pos);
            if (dist < bestD) {
               bestD = dist;
               best = s;
            }
         }
         if (best != null) {
            best.own = true;
            best.dugAt = Math.max(d.at, best.first - 1000L);
            it.remove();
         } else if (now - d.at > d.window) {
            it.remove();
         }
      }
   }

   private static void read(Seen s) {
      if (s.tag == null) return;
      Component name = s.tag.getCustomName();
      if (name == null || name == s.read) return;
      s.read = name;
      String t = Skyblock.strip(name.getString());
      // The star is a resource pack symbol since the Magic Find rework.
      s.shuriken = t.indexOf('✯') >= 0 || t.indexOf('\uE01A') >= 0;
      double[] hp = health(t);
      if (hp == null) return;
      s.hp = hp[0];
      s.max = hp[1];
      Matcher m = HEALTH.matcher(t);
      if (m.find()) s.health = m.group(1) + " / " + m.group(2);
   }

   /** Health and maximum health in a name tag, or null. */
   static double[] health(String tag) {
      if (tag.indexOf('/') < 0) return null;
      Matcher m = HEALTH.matcher(tag);
      if (!m.find()) return null;
      double hp = number(m.group(1));
      double max = number(m.group(2));
      return hp < 0.0 || max <= 0.0 ? null : new double[]{hp, max};
   }

   static double number(String s) {
      s = s.replace(",", "").toLowerCase(Locale.ROOT);
      double mult = 1.0;
      if (s.endsWith("k")) mult = 1e3;
      else if (s.endsWith("m")) mult = 1e6;
      else if (s.endsWith("b")) mult = 1e9;
      try {
         return Double.parseDouble(mult == 1.0 ? s : s.substring(0, s.length() - 1)) * mult;
      } catch (NumberFormatException e) {
         return -1.0;
      }
   }

   /** New armour stands get their text a moment after they appear: either a mob's name or a damage number. */
   private static void readFresh(long now) {
      for (Iterator<Fresh> it = FRESH.iterator(); it.hasNext(); ) {
         Fresh f = it.next();
         Component name = f.stand.getCustomName();
         if (name != null) {
            it.remove();
            String t = Skyblock.strip(name.getString()).trim();
            if (!splash(f, t)) RareMobHelper.INSTANCE.named(f.stand, t, f.at);
         } else if (now - f.at > FRESH_MS || f.stand.isRemoved()) {
            it.remove();
         }
      }
   }

   /** Each hit of yours claims one crit number that shows up next to the mob right after it. */
   private static boolean splash(Fresh f, String t) {
      Matcher m = SPLASH.matcher(t);
      if (!m.matches()) return false;
      Seen best = null;
      Long hit = null;
      for (Seen s : AROUND) {
         while (!s.hits.isEmpty() && f.at - s.hits.peekFirst() > HIT_MS + NAME_MS) s.hits.removeFirst();
         if (s.body.distanceToSqr(f.stand) > 25.0 || (best != null && best.body.distanceToSqr(f.stand) <= s.body.distanceToSqr(f.stand))) continue;
         for (Long h : s.hits) {
            if (f.at - h >= 0L && f.at - h <= HIT_MS) {
               best = s;
               hit = h;
               break;
            }
         }
      }
      double n = number(m.group(1));
      if (best != null && n > 0.0) {
         best.hits.remove(hit);
         best.damage += n;
      }
      return true;
   }
}
