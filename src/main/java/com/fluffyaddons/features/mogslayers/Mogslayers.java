package com.fluffyaddons.features.mogslayers;

import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudEditorScreen;
import com.fluffyaddons.core.hud.HudLayout;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.HudStyle;
import com.fluffyaddons.core.hud.PosElement;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.SoundOptions;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.gambling.GamblingPreview;
import com.fluffyaddons.features.partyslayer.PartySlayer;
import com.fluffyaddons.features.slayerbosses.SlayerBosses;
import com.fluffyaddons.features.tunnelmaps.Area;
import com.mojang.blaze3d.Blaze3D;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;

/**
 * Mogblock (called Mogslayers at first, so its id and settings file keep that name): the Combat XP you earn fills a mog
 * meter. A full meter is mog mode: {@value #MOG_SECONDS} seconds of hitmarkers and soda cans, restarted by every boss or
 * miniboss kill. Filling the meter again in mog mode goes up a stage (four of them), each louder and worth more aura. Your
 * slayer boss spawning starts mog mode at once, with a nightcore song. Steady high XP kills stretch it a little. Dying ends it.
 * The XP and kill watching here also feeds {@link AuraModule}, so it runs while either of the two modules is on.
 * The idea comes from MOGLOCK, a Deadlock mod by zaralX; all code, pictures and sounds here are our own.
 */
public final class Mogslayers extends Feature {
   public static final Mogslayers INSTANCE = new Mogslayers();
   private static final String ID = "mogslayers";
   private static final int W = 142, H = 32;
   private static final float PHONK_BPM = 140F, SONG_BPM = 176F;
   /** "(1,234/2,400) Combat XP" or "12/40 Kills" on the sidebar. */
   private static final Pattern PROGRESS = Pattern.compile("([\\d,.]+)(k?)/[\\d,.]+k?\\)? (?:Combat XP|Kills)");
   /** "Voidgloom Seraph IV" on the sidebar. */
   private static final Pattern BOSS = Pattern.compile("(?:Horror|Broodfather|Packmaster|Seraph|Demonlord|Bloodfiend) (IV|V|I{1,3})$");
   /** Combat XP that fills the meter; a next stage takes half. */
   private static final int FILL_XP = 10_000;
   private static final int MOG_SECONDS = 15;
   private static final long MOG_MS = MOG_SECONDS * 1000L;
   /** The meter starts draining, at 1% a second, after this long without XP. */
   private static final long DRAIN_AFTER_MS = 5000L;
   /** An average this high over the last kills stretches mog mode: a quarter second a kill, up to half at 300 XP. */
   private static final double HIGH_XP = 100;
   /** All the stretching one stage (or restart) can get. */
   private static final long EXTRA_MS = 5000L;
   /** By boss tier; the first is for a tier that couldn't be read. */
   private static final long[] BOSS_AURA = {500, 100, 250, 500, 1_000, 2_000};
   /** Minibosses worth more than the usual 50. */
   private static final Map<String, Integer> MINI_AURA = Map.ofEntries(
      Map.entry("Revenant Champion", 75), Map.entry("Tarantula Beast", 75), Map.entry("Sven Follower", 75), Map.entry("Voidling Radical", 75), Map.entry("Kindleheart Demon", 75),
      Map.entry("Deformed Revenant", 150), Map.entry("Atoned Champion", 150), Map.entry("Mutant Tarantula", 150), Map.entry("Sven Alpha", 150), Map.entry("Follower Soul", 150), Map.entry("Primal Soul", 150),
      Map.entry("Voidcrazed Maniac", 150), Map.entry("Burningsoul Demon", 150), Map.entry("Atoned Revenant", 300));
   static final int STAGES = 4;
   /** Mog mode's stages; aura is worth stage + 1 times as much. */
   static final String[] STAGE = {"", "MOG MODE", "MEGA MOG", "GIGA MOG", "MOGPOCALYPSE"};
   private static final float[] STAGE_SPEED = {1F, 1F, 1.06F, 1.12F, 1.2F};
   private static final String[] STREAKS = {"", "", "DOUBLE MOG", "TRIPLE MOG", "MEGAMOG", "GIGACHAD"};

   private final MogFx fx = new MogFx();
   private float fill;
   private float shown;
   private long lastFrame;
   private long lastKill;
   private int kills;
   private int streak;
   /** Mog mode runs until then; 0 = off. */
   private long mogUntil;
   /** When this stage began. */
   private long mogStart;
   private int stage;
   /** This mog mode so far, for the result at its end. */
   private long mogAura;
   private int mogKills;
   private final CombatXp xp = new CombatXp(this::gained);
   private long lastXp;
   /** The last few gains, for their average. */
   private final double[] recent = new double[5];
   private int gains;
   /** How much this mog mode has been stretched. */
   private long extra;
   private int bossTier;
   private long beatStart;
   private MogSong music;
   private boolean nightcore;

   /** Mobs you hit lately: entity id to when. */
   private final Map<Integer, Long> hits = new HashMap<>();
   /** Minibosses near you: entity id to the aura they give. */
   private final Map<Integer, Integer> minis = new HashMap<>();
   private ClientLevel level;
   private int tick;
   private boolean quest;
   private boolean bossUp;
   /** A boss of yours was up (or a quest began) and its kill hasn't been counted. */
   private boolean bossOwed;
   private double progress = -1;
   private double unit;
   /** Kills seen as a dying mob that the sidebar hasn't confirmed yet, so they don't count twice. */
   private int ahead;
   private long aheadAt;
   private long miniDied;
   private int miniDiedAura;
   private long diedAt;
   /** When a miniboss kill was counted: the big quest jump after it is that kill, not many mobs. */
   private long miniCounted;

   /** Set while the settings' test runs. */
   private boolean demo;
   private int demoStep;
   private long demoMog;
   private long demoNext;

   private Mogslayers() {
      super(ID, "Mogblock", "Combat XP fills a mog meter. Fill it up for mog mode: hitmarkers, soda cans, airhorns and a very loud screen", Category.FUN, false);
   }

   @Override
   public String icon() {
      return "☠";
   }

   @Override
   public int iconColor() {
      return 0xFF7CFF5A;
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.reset();
   }

   /** Kills are watched for the meter or for aura. */
   private boolean tracking() {
      return !this.demo && (this.isEnabled() || Aura.on());
   }

   private boolean tracked;

   private boolean mog() {
      return this.mogUntil != 0L;
   }

   private boolean crazy() {
      return Opts.i(ID, "quality", 0) == 0 && !(this.fx.tired() && Opts.b(ID, "calm", true));
   }

   /** World FOV multiplier: a small zoom punch on each beat of mog mode. */
   public static float fovPunch() {
      Mogslayers m = INSTANCE;
      if (m.mogUntil == 0L) return 1F;
      // And a deeper one on every kill.
      float kill = 0.05F * (float) Math.exp(-m.sinceKill() * 9);
      return 1F - ((0.03F + 0.012F * m.stage) * m.pulse() + kill) * (float) Opts.n(ID, "shake", 60) / 100F;
   }

   /** Camera tilt in degrees; 0 outside mog mode. */
   public static float roll() {
      Mogslayers m = INSTANCE;
      if (m.mogUntil == 0L) return 0F;
      double sway = Math.sin((System.currentTimeMillis() - m.beatStart) / 60000.0 * m.bpm() * Math.PI) * (0.9 + 0.6 * m.stage) * (0.4 + 0.6 * m.pulse());
      // Kills knock it to one side, then the other.
      double kick = ((m.kills & 1) == 0 ? 1 : -1) * (1 + 0.5 * m.stage) * Math.exp(-m.sinceKill() * 7);
      return (float) ((sway + kick) * Opts.n(ID, "shake", 60) / 100.0);
   }

   /** How strongly the screen warp bends the picture now, 0-1; 0 outside mog mode, with light effects and when FPS dropped. */
   float warp() {
      if (this.mogUntil == 0L || !this.crazy()) return 0F;
      long now = System.currentTimeMillis();
      // Swells in on the first stage and lets go in the last half second.
      float in = this.stage > 1 ? 1F : Math.min(1F, (now - this.mogStart) / 400F);
      return Math.clamp((this.mogUntil - now) / 500F, 0F, 1F) * in * (float) Opts.n(ID, "warp", 100) / 100F;
   }

   int stage() {
      return this.stage;
   }

   long beat() {
      return (long) Math.floor((System.currentTimeMillis() - this.beatStart) / 60000.0 * this.bpm());
   }

   /** Seconds since your last kill. */
   float sinceKill() {
      return (System.currentTimeMillis() - this.lastKill) / 1000F;
   }

   /** A new stage begins with comic-book frames: black and white, the other way round, then fading back. One flash per stage. */
   float impact() {
      long age = System.currentTimeMillis() - this.mogStart;
      if (age >= 320L || !Opts.b(ID, "flashes", true)) return 0F;
      return age < 90L ? 1F : age < 180L ? -1F : -(320 - age) / 140F;
   }

   private float bpm() {
      return (this.nightcore ? SONG_BPM : PHONK_BPM * STAGE_SPEED[this.stage]) * SoundOptions.pitch(ID);
   }

   float pulse() {
      double b = (System.currentTimeMillis() - this.beatStart) / 60000.0 * this.bpm();
      return (float) Math.exp(-(b - Math.floor(b)) * 4);
   }

   private void reset() {
      this.fill = this.shown = 0F;
      this.kills = this.streak = this.stage = 0;
      this.mogUntil = 0L;
      this.demo = false;
      this.extra = 0L;
      this.gains = 0;
      this.forget();
      this.quest = this.bossUp = this.bossOwed = false;
      this.stopMusic();
      this.fx.clear();
   }

   private void forget() {
      this.hits.clear();
      this.xp.forget();
      this.minis.clear();
      this.progress = -1;
      this.unit = 0;
      this.ahead = 0;
      this.miniDied = 0L;
      this.miniCounted = 0L;
   }

   @Override
   public void init() {
      Cfg.get();
      HudPos def = new HudPos();
      def.copy(new Cfg().pos);
      HudLayout.register(new PosElement("Mog Meter", () -> Cfg.get().pos, def, () -> W, () -> H, g -> this.meter(g, true), () -> Cfg.get().save(), this::isEnabled));
      // Under the crosshair and hotbar, so the game's own HUD stays readable.
      Guard.hudBefore(VanillaHudElements.CROSSHAIR, FluffyAddons.id("mogslayers_fx"), (g, delta) -> {
         if (this.isEnabled() && !this.demo) this.effects(g, Minecraft.getInstance().font, g.guiWidth(), g.guiHeight());
      });
      Guard.hudAfter(VanillaHudElements.OVERLAY_MESSAGE, FluffyAddons.id("mog_meter"), (g, delta) -> {
         if (!this.isEnabled() || this.demo || !this.quest && this.fill <= 0F && !this.mog()) return;
         if (Minecraft.getInstance().gui.screen() instanceof HudEditorScreen) return;
         this.placedMeter(g, g.guiWidth(), g.guiHeight());
      });
      Guard.endTick(mc -> {
         if (this.demo) {
            if (!(mc.gui.screen() instanceof GamblingPreview)) this.reset();
            else this.update();
         } else if (this.tracking() && mc.player != null && mc.level != null) {
            // What was seen before a pause is stale: a jump in quest progress since then isn't kills.
            if (!this.tracked) this.forget();
            this.tracked = true;
            this.track(mc);
            this.xp.tick();
            this.update();
         } else {
            this.tracked = false;
         }
      });
      AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
         if (world.isClientSide() && this.tracking() && player == Minecraft.getInstance().player) this.hit(entity);
         return InteractionResult.PASS;
      });
      // Arrows and abilities: the server rarely says who did their damage.
      new MyHits(this::tracking, this::hit);
      PacketHooks.register(p -> {
         // And when the server says who did the damage.
         if (p instanceof ClientboundDamageEventPacket d && this.tracking()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.level != null && d.sourceCauseId() == mc.player.getId() && d.entityId() != mc.player.getId()) this.hit(mc.level.getEntity(d.entityId()));
         }
         return false;
      });
      ChatBus.listen((message, overlay) -> {
         if (!this.isEnabled() && !Aura.on()) return;
         if (overlay) {
            if (!this.demo) this.xp.actionBar(message.getString());
            return;
         }
         String s = PlainText.trimmed(message);
         if (s.equals("SLAYER QUEST STARTED!")) {
            this.bossOwed = true;
         } else if ((s.equals("SLAYER QUEST COMPLETE!") || s.equals("NICE! SLAYER BOSS SLAIN!")) && this.bossOwed) {
            // Without auto-slayer both lines come for one boss: only the first counts.
            this.bossOwed = false;
            this.kill(2, BOSS_AURA[this.bossTier]);
         } else if (s.equals("SLAYER QUEST FAILED!")) {
            this.bossOwed = false;
         } else if (s.startsWith("☠ You ")) {
            this.died();
         }
      });
      ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> mc.execute(this::reset));
   }

   private void hit(Entity e) {
      // Real players have a version 4 UUID; SkyBlock's player-shaped mobs don't.
      if (!(e instanceof LivingEntity) || e instanceof ArmorStand || e instanceof Player && e.getUUID().version() == 4) return;
      this.hits.put(e.getId(), System.currentTimeMillis());
   }

   /** Watches the quest on the sidebar and the mobs you fight. */
   private void track(Minecraft mc) {
      if (mc.level != this.level) {
         this.level = mc.level;
         this.forget();
      }
      this.tick++;
      long now = System.currentTimeMillis();
      if (this.tick % 4 == 0) this.sidebar(now);
      boolean any = this.isEnabled() && Opts.i(ID, "count", 0) == 1 || Aura.anyMob();
      if (!this.quest && !any) {
         if (!this.hits.isEmpty()) this.hits.clear();
         return;
      }
      if (this.quest && this.tick % 10 == 0) this.findMinis(mc);
      for (Iterator<Map.Entry<Integer, Integer>> it = this.minis.entrySet().iterator(); it.hasNext(); ) {
         Map.Entry<Integer, Integer> mini = it.next();
         int id = mini.getKey(), worth = mini.getValue();
         Entity e = mc.level.getEntity(id);
         if (e == null) {
            it.remove();
         } else if (e instanceof LivingEntity l && l.isDeadOrDying()) {
            it.remove();
            if (this.hits.remove(id) != null) {
               this.miniCounted = now;
               this.kill(1, worth);
            } else {
               // Not seen hitting it (an ability, maybe): yours if your quest moves right after.
               this.miniDied = now;
               this.miniDiedAura = worth;
            }
         }
      }
      for (Iterator<Map.Entry<Integer, Long>> it = this.hits.entrySet().iterator(); it.hasNext(); ) {
         Map.Entry<Integer, Long> h = it.next();
         Entity e = mc.level.getEntity(h.getKey());
         if (e == null || now - h.getValue() > 10_000L) {
            it.remove();
         } else if (e instanceof LivingEntity l && l.isDeadOrDying()) {
            it.remove();
            this.ahead(now);
            this.kill(0, 0);
         }
      }
   }

   /** Your own death message: aura, streak and mog mode gone. */
   private void died() {
      long now = System.currentTimeMillis();
      if (now - this.diedAt < 3000L) return;
      this.diedAt = now;
      this.streak = 0;
      if (this.mog()) this.endMog(now);
      if (!Aura.on()) return;
      long lost = Aura.lose();
      if (lost <= 0) return;
      if (this.isEnabled()) this.fx.popup("-" + Aura.number(lost) + " AURA", 0xFF5555);
      else AuraModule.INSTANCE.flash("-" + Aura.number(lost), 0xFF5555);
   }

   private void ahead(long now) {
      this.ahead++;
      this.aheadAt = now;
   }

   private void findMinis(Minecraft mc) {
      for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(24), x -> x instanceof ArmorStand && x.hasCustomName())) {
         String tag = SlayerBosses.tag(e);
         if (tag == null) continue;
         for (String name : PartySlayer.MINIBOSSES) {
            if (!tag.contains(name)) continue;
            LivingEntity mob = SlayerBosses.below(mc, e, 4.0);
            if (mob != null) this.minis.put(mob.getId(), MINI_AURA.getOrDefault(name, 50));
            break;
         }
      }
   }

   private boolean bossLine(String l) {
      Matcher t = BOSS.matcher(com.fluffyaddons.features.slayerbosses.BossFinder.questLine(l));
      if (!t.find()) return false;
      this.bossTier = switch (t.group(1)) {
         case "I" -> 1;
         case "II" -> 2;
         case "III" -> 3;
         case "IV" -> 4;
         default -> 5;
      };
      return true;
   }

   /** The quest's state, plus kills the mob watching missed: your quest's progress only moves for your own kills. */
   private void sidebar(long now) {
      boolean q = false, boss = false;
      Matcher m = null;
      if (Skyblock.inSkyblock()) {
         for (String raw : Area.sidebarLines()) {
            String l = Skyblock.strip(raw).trim();
            if (l.equalsIgnoreCase("Slayer Quest")) q = true;
            else if (l.contains("Slay the boss")) boss = true;
            else if (q && this.bossLine(l)) continue;
            else if (l.endsWith("Combat XP") || l.endsWith("Kills")) {
               Matcher x = PROGRESS.matcher(l);
               if (x.find()) m = x;
            }
         }
      }
      boss &= q;
      if (boss && !this.bossUp) {
         this.bossOwed = true;
         this.bossSpawned();
      }
      this.quest = q;
      this.bossUp = boss;
      if (now - this.aheadAt > 3000L) this.ahead = 0;
      if (this.miniDied != 0L && now - this.miniDied > 2000L) this.miniDied = 0L;
      if (!q || m == null) {
         this.progress = -1;
         return;
      }
      double value;
      try {
         value = Double.parseDouble(m.group(1).replace(",", ""));
      } catch (NumberFormatException e) {
         return;
      }
      boolean thousands = !m.group(2).isEmpty();
      if (thousands) value *= 1000;
      double gain = this.progress < 0 ? 0 : value - this.progress;
      this.progress = value;
      if (gain <= 0) return;
      if (this.miniDied != 0L) {
         this.miniDied = 0L;
         this.kill(1, this.miniDiedAura);
         return;
      }
      if (now - this.miniCounted < 3000L) {
         this.miniCounted = 0L;
         return;
      }
      if (!thousands && (this.unit <= 0 || gain < this.unit)) this.unit = gain;
      int n = thousands || this.unit <= 0 ? 1 : (int) Math.max(1, Math.min(10, Math.round(gain / this.unit)));
      int seen = Math.min(n, this.ahead);
      this.ahead -= seen;
      for (int i = seen; i < n; i++) this.kill(0, 0);
   }

   /** Whether Combat XP and mob kills count for the meter right now. The test only shows off Mogblock. */
   private boolean metering() {
      return this.demo || this.isEnabled() && (this.quest || Opts.i(ID, "count", 0) == 1);
   }

   /** Combat XP came in: it fills the meter and earns aura in proportion. */
   private void gained(double amount) {
      boolean meter = this.metering();
      boolean earns = Aura.on() && (this.demo || this.quest || Aura.anyMob());
      if (!meter && !earns) return;
      long now = System.currentTimeMillis();
      this.lastXp = now;
      // A tenth of the XP, more in a kill streak (up to double) and in mog mode.
      int chain = now - this.lastKill < 4000L ? Math.min(10, Math.max(0, this.streak - 1)) : 0;
      long aura = Math.max(1L, Math.round(amount * (10 + chain) / 100.0)) * (this.stage + 1);
      if (earns) this.earn(aura);
      if (!meter) return;
      boolean was = this.mog();
      float before = this.fill;
      if (was) this.stretch(amount);
      if (this.stage < STAGES) this.fill = Math.min(1F, this.fill + (float) (amount / (was ? FILL_XP / 2 : FILL_XP)));
      if (!was && before < 0.5F && this.fill >= 0.5F) this.play("can", 1F, 0.9F);
      // Only one stage at a time. The test's numbers aren't kept, but its stages are real.
      if (this.stage < STAGES && this.fill >= 0.999F) this.stageUp(now);
   }

   /** Kill after kill worth a lot of XP adds a little time. */
   private void stretch(double amount) {
      this.recent[this.gains++ % this.recent.length] = amount;
      if (this.gains < this.recent.length) return;
      double sum = 0;
      for (double v : this.recent) sum += v;
      double average = sum / this.recent.length;
      if (average < HIGH_XP) return;
      long add = Math.min(EXTRA_MS - this.extra, Math.round(Math.min(500, 250 + (average - HIGH_XP) * 1.25)));
      this.extra += add;
      this.mogUntil += add;
   }

   private void earn(long aura) {
      String title = Aura.title(Aura.own());
      if (!this.demo) Aura.add(aura);
      boolean ranked = !title.equals(Aura.title(Aura.own()));
      if (this.mog()) this.mogAura += aura;
      if (this.demo || this.isEnabled()) {
         Minecraft mc = Minecraft.getInstance();
         this.fx.gain("+" + Aura.number(aura) + " AURA", crazy(), mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
         if (ranked) this.fx.popup("NEW TITLE: " + Aura.title(Aura.own()), Aura.color(Aura.own()));
      } else {
         AuraModule.INSTANCE.flash(ranked ? "NEW TITLE!" : "+" + Aura.number(aura), ranked ? Aura.color(Aura.own()) : 0x7CFF5A);
      }
   }

   /** kind: 0 = mob, 1 = miniboss, 2 = boss; bonus = a boss's or miniboss's extra aura, on top of what its XP gives. */
   private void kill(int kind, long bonus) {
      this.xp.killed();
      // A boss or miniboss is quest business whatever the setting says.
      boolean meter = kind > 0 ? this.demo || this.isEnabled() : this.metering();
      boolean earns = Aura.on() && (kind > 0 || this.demo || this.quest || Aura.anyMob());
      if (!meter && !earns) return;
      long now = System.currentTimeMillis();
      this.streak = now - this.lastKill < 4000L ? this.streak + 1 : 1;
      this.lastKill = now;
      this.kills++;
      if (meter && this.mog()) this.mogKills++;
      if (earns && bonus > 0) this.earn(bonus * (this.stage + 1));
      if (!meter) return;
      Minecraft mc = Minecraft.getInstance();
      int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
      this.fx.kill(this.mog() ? 1F : this.fill, crazy(), w, h);
      this.play("hitmarker", 0.95F + (float) Math.random() * 0.15F, 0.8F);
      if (kind > 0) {
         this.fx.popup(kind == 1 ? "MINIBOSS MOGGED" : "BOSS MOGGED", kind == 1 ? 0xFFC94D : 0xFF5555);
         this.fx.burst(crazy(), w, h);
         this.play("boom", 1F, 0.9F);
         // A boss brings mog mode back if the fight outlasted it; a miniboss only restarts a running one.
         if (kind == 2 || this.mog()) this.refill(now);
      } else if (this.streak >= 2) {
         this.fx.popup(this.streak < STREAKS.length ? STREAKS[this.streak] : "MOG x" + this.streak, this.streak >= 5 ? 0xFFC94D : 0xFFFFFF);
      }
   }

   /** Mog mode at its full time: started if it isn't running. */
   private void refill(long now) {
      if (!this.mog()) {
         this.stageUp(now);
         return;
      }
      this.extra = 0L;
      this.mogUntil = now + MOG_MS;
   }

   /** Into mog mode, or up to its next stage: the timer starts over, the meter too. */
   private void stageUp(long now) {
      if (this.stage++ == 0) {
         this.mogAura = 0L;
         this.mogKills = 0;
      }
      this.fill = this.stage == STAGES ? 1F : 0F;
      this.mogStart = now;
      this.mogUntil = now + MOG_MS;
      this.extra = 0L;
      this.fx.stage();
      this.play("boom", 0.8F, 1F);
      this.play("airhorn", 0.9F + 0.1F * this.stage, 0.8F);
      // A nightcore song from an earlier mog mode can still be going: leave it on.
      if (this.nightcore) return;
      this.beatStart = now;
      this.stopMusic();
      // The song starts over a little faster on every stage.
      if (Opts.b(ID, "music", true)) this.start(new MogSong("phonk", null, 0.6F, volume(), STAGE_SPEED[this.stage] * SoundOptions.pitch(ID)));
   }

   private void endMog(long now) {
      if (Opts.b(ID, "result", true)) {
         String got = Aura.on() ? "+" + Aura.number(this.mogAura) + " aura, " : "";
         this.fx.result(STAGE[this.stage] + " OVER", got + this.mogKills + (this.mogKills == 1 ? " kill" : " kills"), this.stage);
      }
      this.mogUntil = 0L;
      this.stage = 0;
      this.fill = 0F;
      this.streak = 0;
      if (!this.nightcore) this.stopMusic();
   }

   /** Your slayer boss is up: straight into mog mode, or its timer back to full. */
   private void bossSpawned() {
      if (!this.demo && !this.isEnabled()) return;
      boolean remix = !this.nightcore && Opts.b(ID, "nightcore", true);
      // Set before mog mode starts, so it doesn't start its own song under the remix.
      if (remix) {
         this.stopMusic();
         this.nightcore = true;
      }
      this.refill(System.currentTimeMillis());
      if (!remix) return;
      Path own = MogSong.ownFile();
      this.beatStart = System.currentTimeMillis();
      this.start(new MogSong("nightcore", own, 0.7F, volume(), (own == null ? 1F : (float) Opts.n(ID, "speed", 1.25)) * SoundOptions.pitch(ID)));
      this.fx.popup("BOSS SPAWNED", 0xFF55FF);
   }

   /** Once a tick: the meter draining, mog mode running out, the song ending. */
   private void update() {
      long now = System.currentTimeMillis();
      if (this.mog()) {
         if (now >= this.mogUntil) this.endMog(now);
      }
      if (this.fill > 0F && this.stage < STAGES && now - this.lastXp > DRAIN_AFTER_MS) {
         this.fill = Math.max(0F, this.fill - 0.01F / 20F);
      }
      // The song plays on through a boss fight that outlasts mog mode.
      if (this.nightcore && !this.mog() && !this.bossUp) this.stopMusic();
   }

   private static float volume() {
      return (float) Opts.n(ID, "volume", 50) / 100F;
   }

   private void play(String sound, float pitch, float volume) {
      if (!Opts.b(ID, "sounds", true)) return;
      ModSounds.play(SoundEvent.createVariableRangeEvent(FluffyAddons.id("mog." + sound)), pitch, volume, volume(), SoundOptions.pitch(ID));
   }

   private void start(MogSong song) {
      this.music = song;
      if (volume() > 0F) ModSounds.play(song);
   }

   private void stopMusic() {
      this.nightcore = false;
      if (this.music != null) {
         this.music.drop();
         Minecraft.getInstance().getSoundManager().stop(this.music);
      }
      this.music = null;
   }

   private void effects(GuiGraphicsExtractor g, Font f, int w, int h) {
      this.fx.draw(g, f, w, h, this.fill, this.stage, this.mogKills, System.currentTimeMillis() - this.mogStart, Math.min(1F, (this.mogUntil - System.currentTimeMillis()) / (float) MOG_MS), this.beatStart, this.bpm(), crazy(),
         Opts.b(ID, "flashes", true), (float) Opts.n(ID, "intensity", 100) / 100F);
   }

   private void placedMeter(GuiGraphicsExtractor g, int w, int h) {
      HudPos p = Cfg.get().pos;
      g.pose().pushMatrix();
      g.pose().translate(p.x(w), p.y(h));
      g.pose().scale(p.scale, p.scale);
      this.meter(g, false);
      g.pose().popMatrix();
   }

   private void meter(GuiGraphicsExtractor g, boolean preview) {
      Font f = Minecraft.getInstance().font;
      long now = System.currentTimeMillis();
      boolean mog = this.mog() && !preview;
      boolean auraOn = Aura.on();
      long aura = preview ? 12_340L : Aura.own();
      float dt = Math.min(0.1F, (now - this.lastFrame) / 1000F);
      this.lastFrame = now;
      this.shown += (this.fill - this.shown) * Math.min(1F, dt * 12F);
      float v = preview ? 0.7F : this.shown;
      if (mog) g.pose().translate((float) Math.sin(now / 23.0) * 0.8F, (float) Math.cos(now / 19.0) * 0.8F);
      if (Opts.b(ID, "box", true) || HudStyle.themed()) HudStyle.box(g, W, H, Opts.b(ID, "box", true) ? Opts.i(ID, "opacity", 60) : 0, true);
      MogFx.can(g, 5, 5, mog ? 1F : v);
      int x = 24, bw = W - x - 6;
      int hue = mog ? 0xFF000000 | MogFx.hue(this.stage, 0) : 0;
      String left = mog ? STAGE[this.stage] : auraOn ? Aura.title(aura) : "Mog Meter";
      HudStyle.text(g, f, left, x, 5, mog ? hue : auraOn ? 0xFF000000 | Aura.color(aura) : 0xFFFFFFFF);
      String right = mog ? tenths(Math.max(0L, this.mogUntil - now)) : Math.round(v * 100) + "%";
      HudStyle.text(g, f, right, W - 6 - Fonts.width(f, right), 5, 0xFFFFFFFF);
      g.fill(x, 16, x + bw, 22, 0xB0000000);
      int full = Math.round(bw * v);
      if (mog) {
         for (int i = 0; i < full; i += 6) g.fill(x + i, 16, Math.min(x + full, x + i + 6), 22, 0xFF000000 | MogFx.hue(this.stage, i / (float) bw));
      } else if (full > 0) {
         g.fillGradient(x, 16, x + full, 22, 0xFF000000 | color(v), 0xFF000000 | (color(v) >> 1 & 0x7F7F7F));
      }
      for (int i = 1; i < 10; i++) g.fill(x + bw * i / 10, 16, x + bw * i / 10 + 1, 22, 0x60000000);
      // A thin line under the bar: the way to the next rank.
      if (auraOn) g.fill(x, 22, x + Math.round(bw * Aura.toNext(aura)), 23, 0xFF000000 | Aura.color(aura));
      boolean draining = !preview && !mog && this.fill > 0F && now - this.lastXp > DRAIN_AFTER_MS;
      String low = draining ? "Mog fading..." : mog && auraOn ? "x" + (this.stage + 1) + " aura" : auraOn ? Aura.progress(aura) : Math.round(v * (mog ? FILL_XP / 2 : FILL_XP)) + " / " + Aura.number(mog ? FILL_XP / 2 : FILL_XP) + " XP";
      g.pose().pushMatrix();
      g.pose().translate(x, 24);
      g.pose().scale(0.75F, 0.75F);
      HudStyle.text(g, f, low, 0, 0, draining ? 0xFFFF6B6B : 0xFFA9A1BA);
      if (this.streak >= 2 && now - this.lastKill < 4000L) {
         String s = "x" + this.streak;
         HudStyle.text(g, f, s, Math.round(bw / 0.75F) - Fonts.width(f, s), 0, 0xFFFFC94D);
      }
      g.pose().popMatrix();
   }

   private static String tenths(long ms) {
      return ms / 1000 + "." + ms % 1000 / 100 + "s";
   }

   /** Green, then yellow, then red as it fills. */
   private static int color(float v) {
      return java.awt.Color.HSBtoRGB(0.33F * (1F - v), 0.75F, 1F) & 0xFFFFFF;
   }

   /** The settings' test: fills the meter, goes through every stage of mog mode, spawns a boss and kills it. */
   private void test(Screen parent) {
      this.reset();
      this.demo = true;
      this.demoStep = 0;
      this.demoMog = 0L;
      this.demoNext = 400L;
      Minecraft.getInstance().gui.setScreen(new GamblingPreview(parent, 60_000L, -1, (g, font, w, h, t) -> {
         if (!this.demo) return;
         if (this.stage < STAGES && this.demoMog == 0L) {
            // Kills until the last stage, with a moment to look at each one.
            if (t > this.demoNext) {
               int was = this.stage;
               this.kill(0, 0);
               this.gained(FILL_XP / 10.0);
               this.demoNext = t + (this.stage != was ? 2200L : 250L);
               if (this.stage == STAGES) this.demoMog = t;
            }
         } else if (this.demoStep == 0) {
            long s = t - this.demoMog;
            if (s > 3000L && !this.bossUp) {
               this.bossUp = true;
               this.bossSpawned();
            } else if (s > 7000L) {
               this.demoStep = 1;
               this.kill(2, BOSS_AURA[4]);
               this.bossUp = false;
               // No need to sit through all of a long one.
               this.mogUntil = Math.min(this.mogUntil, System.currentTimeMillis() + 5000L);
               this.demoMog = t;
            }
         } else if (!this.mog() && t - this.demoMog > 8500L) {
            Minecraft.getInstance().gui.screen().onClose();
            return;
         }
         this.effects(g, font, w, h);
         this.placedMeter(g, w, h);
      }) {
         @Override
         public void removed() {
            super.removed();
            Mogslayers.this.reset();
         }
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      OptsScreen[] self = new OptsScreen[1];
      self[0] = new OptsScreen(parent, this, s -> s
         .button("Test", "▶ Play", () -> this.test(self[0]))
         .header("Mog meter")
         .dropdown("count", "Combat XP that counts", new String[]{"During a slayer quest", "Any kill"}, 0)
         .toggle("box", "Background", true)
         .slider("opacity", "Background opacity", 0, 100, 5, 60, v -> Math.round(v) + "%")
         .toggle("result", "Result when mog mode ends", true)
         .header("Screen")
         .dropdown("quality", "Effects", new String[]{"Crazy", "Light (weak PCs)"}, 0)
         .slider("intensity", "Color strength", 20, 100, 5, 100, v -> Math.round(v) + "%")
         .slider("shake", "Screen shake", 0, 100, 5, 60, v -> Math.round(v) + "%")
         .slider("warp", "Screen warp", 0, 100, 5, 100, v -> v < 1 ? "Off" : Math.round(v) + "%")
         .toggle("flashes", "Flashing lights", true)
         .toggle("calm", "Switch to Light if FPS drops", true)
         .header("Sound")
         .volume("volume", "Volume", 50)
         .soundPitch()
         .toggle("sounds", "Hitmarkers, airhorn and booms", true)
         .toggle("music", "Music in mog mode", true)
         .toggle("nightcore", "Nightcore when a boss spawns", true)
         .button("Your own song (.ogg)", "Open folder", () -> {
            try {
               Files.createDirectories(MogSong.folder());
               Blaze3D.openPath(MogSong.folder());
            } catch (Exception ignored) {
            }
         })
         .slider("speed", "Speed of your own song", 1, 1.5, 0.05, 1.25, v -> String.format(Locale.ROOT, "%.2fx", v)));
      return self[0];
   }

   public static final class Cfg {
      private static Cfg instance;
      public HudPos pos = new HudPos(0.39F, 0.68F);
      /** Aura per Minecraft account (UUID). */
      public Map<String, Long> aura = new HashMap<>();
      /** Accounts whose aura on the server was already added to this file. */
      public Set<String> auraSynced = new HashSet<>();
      /** Accounts that switched aura off and were taken off the server's list. */
      public Set<String> auraHidden = new HashSet<>();

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load(ID, Cfg.class, Cfg::new);
            if (instance.pos == null) instance.pos = new Cfg().pos;
            if (instance.aura == null) instance.aura = new HashMap<>();
            if (instance.auraSynced == null) instance.auraSynced = new HashSet<>();
            if (instance.auraHidden == null) instance.auraHidden = new HashSet<>();
         }
         return instance;
      }

      void save() {
         JsonConfig.save(ID, this);
      }
   }
}
