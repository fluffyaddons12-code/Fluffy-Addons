package com.fluffyaddons.features.diana;

import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.Mannequin;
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
   private static final Pattern HEALTH = Pattern.compile("([\\d.,]+[kKmMbB]?) ?/ ?([\\d.,]+[kKmMbB]?)");
   /** King Minos counts hits instead of health for a while. */
   private static final Pattern HITS = Pattern.compile("(\\d+) Hits");
   /** A crit's damage number: "✧12,345✧", with other symbols after it when it was a special hit. */
   private static final Pattern SPLASH = Pattern.compile("^[^\\w\\s.,]([\\d.,]+[kKmMbB]?)[^\\w\\s]*$");
   /** The number of a hit shows up within this time after it. */
   private static final long HIT_MS = 900L;
   private static final long NAME_MS = 1500L;
   private static final long FRESH_MS = 3000L;
   private static final long RESPAWN_MS = 3000L;
   private static final long AWAY_MS = 300_000L;
   /** A body that lost its name tag and stands still for this long was left behind by the server. */
   private static final long GHOST_MS = 3000L;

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
      private Vec3 lastPos;
      private long activeAt = Diana.now();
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
   /** Bodies without a mob in them, until a name tag shows up over one again. */
   private static final Set<Integer> GHOSTS = new HashSet<>();
   /** Name tags of rare mobs, and every other named stand with the text it was checked for. */
   private static final Map<ArmorStand, Diana.Mob> TAGS = new IdentityHashMap<>();
   private static final Map<ArmorStand, Component> CHECKED = new IdentityHashMap<>();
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
            // The Sphinx is hit through what it rides, or its name tag.
            for (Seen s : AROUND) if (s.body == entity || s.tag == entity || s.body.getVehicle() == entity || entity.getVehicle() == s.body) s.hits.addLast(Diana.now());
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
      GHOSTS.clear();
      TAGS.clear();
      CHECKED.clear();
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
         boolean dead = s.hp == 0.0 || (s.body instanceof LivingEntity l && (l.deathTime > 0 || l.getHealth() <= 0.0F));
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
      TAGS.keySet().removeIf(Entity::isRemoved);
      CHECKED.keySet().removeIf(Entity::isRemoved);
      for (Entity e : mc.level.entitiesForRendering()) {
         // They are player-like entities named after the mob. Real players have version 4 ids, so somebody called
         // "Sphinx" isn't mistaken for one.
         if (e instanceof Mannequin || (e instanceof RemotePlayer && e.getUUID().version() != 4)) {
            Diana.Mob mob = rare(e.getName().getString());
            if (mob != null && e.isAlive() && !DEAD.contains(e.getId()) && !GHOSTS.contains(e.getId())) see(mob, e, now);
         } else if (e instanceof ArmorStand a && a.getCustomName() != null && CHECKED.get(a) != a.getCustomName()) {
            // Only read again when the text changed.
            CHECKED.put(a, a.getCustomName());
            String t = PlainText.of(a.getCustomName());
            Diana.Mob mob = countsHits(t) ? Diana.Mob.KING : rare(t);
            if (mob != null) TAGS.put(a, mob);
            else if (!TAGS.isEmpty()) TAGS.remove(a);
         }
      }
      for (Seen s : AROUND) {
         boolean named = s.tag != null && !s.tag.isRemoved() && s.tag.getCustomName() != null;
         // The hits King Minos still takes can be on a name tag of their own.
         if (named && (s.mob != Diana.Mob.KING || countsHits(text(s.tag)))) continue;
         // Its last text can still say that it died.
         read(s);
         ArmorStand best = null;
         double bestD = 36.0;
         for (Map.Entry<ArmorStand, Diana.Mob> t : TAGS.entrySet()) {
            double d = t.getKey().distanceToSqr(s.body);
            if (t.getValue() == s.mob && d < bestD && !taken(t.getKey(), s) && (!named || countsHits(text(t.getKey())))) {
               bestD = d;
               best = t.getKey();
            }
         }
         if (best != null) s.tag = best;
      }
      // A tag over something else than a body with the mob's name: whatever stands under it is the mob.
      for (Map.Entry<ArmorStand, Diana.Mob> t : TAGS.entrySet()) {
         if (taken(t.getKey(), null) || !fighting(t.getKey())) continue;
         LivingEntity body = RareMobHelper.bodyOf(mc, t.getKey());
         if (body == null || DEAD.contains(body.getId())) continue;
         GHOSTS.remove(body.getId());
         see(t.getValue(), body, now);
         for (Seen s : AROUND) if (s.body == body) s.tag = t.getKey();
      }
      dropGhosts(mc, now);
      if (!DIGS.isEmpty() && !AROUND.isEmpty()) matchDigs(now);
   }

   private static boolean taken(ArmorStand tag, Seen but) {
      for (Seen s : AROUND) if (s != but && s.tag == tag) return true;
      return false;
   }

   private static String text(ArmorStand tag) {
      return tag.getCustomName() == null ? "" : PlainText.of(tag.getCustomName());
   }

   private static boolean countsHits(String text) {
      return text.contains(" Hits") && HITS.matcher(text).find();
   }

   /** Sometimes the server leaves a mob's body standing after it is gone. */
   private static void dropGhosts(Minecraft mc, long now) {
      for (int i = AROUND.size() - 1; i >= 0; i--) {
         Seen s = AROUND.get(i);
         Vec3 at = s.body.position();
         if (!at.equals(s.lastPos) || s.tag == null || !s.tag.isRemoved() || s.body.distanceToSqr(mc.player) > 1024.0) {
            s.lastPos = at;
            s.activeAt = now;
         } else if (now - s.activeAt > GHOST_MS) {
            AROUND.remove(i);
            GHOSTS.add(s.body.getId());
         }
      }
   }

   private static Diana.Mob rare(String name) {
      if (name.length() < 6) return null;
      for (Diana.Mob m : Diana.Mob.values()) if (m.rare && name.contains(m.label)) return m;
      return null;
   }

   /** The name tag of a real mob: "✿ Empyrean Sphinx 20M/125M❤". The flower is a resource pack symbol by now. */
   private static boolean fighting(ArmorStand tag) {
      String text = text(tag);
      if (text.indexOf('✿') < 0 && text.indexOf('\uE07E') < 0) return false;
      double[] hp = health(text);
      return hp != null && hp[0] > 0.0;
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
      if (hp == null) {
         Matcher hits = HITS.matcher(t);
         if (hits.find()) s.health = hits.group(1) + " hits";
         return;
      }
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
