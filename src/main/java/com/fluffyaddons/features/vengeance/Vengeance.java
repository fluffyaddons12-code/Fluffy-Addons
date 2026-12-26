package com.fluffyaddons.features.vengeance;

import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.F7;
import com.fluffyaddons.features.slayerbosses.BossFinder;
import com.fluffyaddons.features.slayerbosses.SlayerBosses;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;

/**
 * Vengeance: the Firedust daggers repeat your damage 6 seconds after the first hit on a freshly switched Hellion
 * Shield. Counts those 6 seconds down and tracks the damage of each proc on your Inferno Demonlord.
 * Based on Athen by Starred (BSD-3-Clause, see THIRD_PARTY_NOTICES.txt).
 */
public final class Vengeance extends Feature {
   public static final Vengeance INSTANCE = new Vengeance();
   private static final String ID = "vengeance";
   private static final Pattern SHIELD = Pattern.compile("\\b(ASHEN|SPIRIT|AURIC|CRYSTAL)\\b\\s*♨\\s*(\\d+)");
   /** The proc's floating number: "12,345,678ﬗ". */
   private static final Pattern SPLASH = Pattern.compile("^(\\d{1,3}(?:,\\d{3})*|\\d+)ﬗ$");
   private static final Set<String> DAGGERS = Set.of("FIREDUST_DAGGER", "BURSTFIRE_DAGGER", "HEARTFIRE_DAGGER");
   private static final int PROC_TICKS = 120;

   private LivingEntity boss;
   private Entity shield;
   private String att = "";
   private int hits;
   /** The shield switched and hasn't been hit since. */
   private boolean armed;
   /** Client tick the dagger was last held, so a swap right after the hit still counts. */
   private int heldTick = -1000;
   private boolean running;
   private long startMs;
   private long startServer;
   private long last;
   private long total;
   private int procs;
   private int deadTicks;
   private long bossGone;
   private final Set<Integer> seen = new HashSet<>();

   private Vengeance() {
      super(ID, "Vengeance Timer", "Blaze slayer: countdown to your dagger's Vengeance proc, and the damage each proc did", Category.SLAYERS, false);
   }

   @Override
   public String icon() {
      return "♨";
   }

   @Override
   public int iconColor() {
      return 0xFFFF5555;
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.clear();
   }

   @Override
   public void init() {
      Cfg.get();
      TextHud.register("Vengeance", "vengeance_hud", () -> Cfg.get().pos, new HudPos(0.45F, 0.58F), this::isEnabled, () -> Cfg.get().save(),
         () -> Opts.b(ID, "box", true), () -> Opts.i(ID, "opacity", 60), this::lines);
      Guard.endTick(mc -> {
         if (!this.isEnabled() || mc.player == null || mc.level == null) {
            return;
         }
         if (this.boss == null) {
            // Nothing to look for unless a slayer quest is going on.
            if (mc.player.tickCount % 5 != 0 || !Skyblock.slayerActive()) return;
            this.find(mc);
            if (this.boss == null) return;
         }
         boolean dead = this.boss.isDeadOrDying();
         if (this.boss.level() != mc.level || this.boss.isRemoved() && !dead) {
            this.end(false);
            return;
         }
         if (dead) {
            // The number of the proc that killed the boss shows up just after its death, so keep looking for a second.
            this.running = false;
            this.splashes(mc);
            if (++this.deadTicks > 20) this.end(true);
            return;
         }
         if (mc.player.tickCount % 2 == 0) this.splashes(mc);
         String held = ItemData.id(mc.player.getMainHandItem());
         if (held != null && DAGGERS.contains(held)) this.heldTick = mc.player.tickCount;
         this.shield(mc);
         if (this.running && this.left() <= 0) {
            this.running = false;
            if (Opts.b(ID, "sound", false)) ping(mc);
         }
      });
   }

   private void find(Minecraft mc) {
      String me = mc.player.getGameProfile().name();
      for (BossFinder.Found f : BossFinder.scan(mc, 40.0, me::equalsIgnoreCase)) {
         if (f.type() == BossFinder.BLAZE) {
            this.clear();
            this.boss = f.mob();
            return;
         }
      }
   }

   /** Watches the boss's shield line and starts the countdown on the first hit after a switch. */
   private void shield(Minecraft mc) {
      Matcher m = this.shield == null || this.shield.isRemoved() ? null : SHIELD.matcher(String.valueOf(SlayerBosses.tag(this.shield)));
      if (m == null || !m.find()) {
         this.shield = null;
         m = null;
         double best = Double.MAX_VALUE;
         for (Entity e : mc.level.getEntities(this.boss, this.boss.getBoundingBox().inflate(0.8, 2.5, 0.8), x -> x instanceof ArmorStand && x.hasCustomName())) {
            Matcher x = SHIELD.matcher(String.valueOf(SlayerBosses.tag(e)));
            double dx = e.getX() - this.boss.getX();
            double dz = e.getZ() - this.boss.getZ();
            if (x.find() && dx * dx + dz * dz < best) {
               best = dx * dx + dz * dz;
               this.shield = e;
               m = x;
            }
         }
         if (m == null) return;
      }
      String a = m.group(1);
      int h = Integer.parseInt(m.group(2));
      boolean hit;
      if (!a.equals(this.att)) {
         // The switch and its first hit can arrive in the same tick (8 hits, so 7 left).
         this.armed = h >= 7;
         hit = h == 7;
      } else {
         hit = h < this.hits;
      }
      this.att = a;
      this.hits = h;
      if (!hit || !this.armed) return;
      this.armed = false;
      boolean counts = a.equals("ASHEN") || a.equals("AURIC") && Opts.b(ID, "auric", false);
      if (counts && !this.running && mc.player.tickCount - this.heldTick <= 10) {
         this.running = true;
         this.startMs = System.currentTimeMillis();
         this.startServer = F7.serverTicks();
      }
   }

   /** Ticks until the proc: server ticks when the server sends them (right under lag), else real time. */
   private long left() {
      long ms = System.currentTimeMillis() - this.startMs;
      long server = F7.serverTicks() - this.startServer;
      return PROC_TICKS - (server > 0 || ms < 1000L ? server : ms / 50L);
   }

   private void splashes(Minecraft mc) {
      long min = Opts.i(ID, "min", 500) * 1000L;
      for (Entity e : mc.level.getEntities(this.boss, this.boss.getBoundingBox().inflate(5.0), x -> x instanceof ArmorStand && x.tickCount <= 40 && x.hasCustomName())) {
         if (this.seen.contains(e.getId())) continue;
         String t = SlayerBosses.tag(e);
         if (t == null || t.indexOf('ﬗ') < 0) continue;
         this.seen.add(e.getId());
         Matcher m = SPLASH.matcher(t);
         if (!m.find()) continue;
         long dmg = Long.parseLong(m.group(1).replace(",", ""));
         if (dmg < min) continue;
         this.last = dmg;
         this.total += dmg;
         this.procs++;
         boolean best = dmg > Cfg.get().best;
         if (best) {
            Cfg.get().best = dmg;
            Cfg.get().save();
         }
         if (Opts.b(ID, "chat", true)) {
            Chat.mod("§cVengeance §7dealt §c" + (Opts.b(ID, "short", false) ? amount(dmg) : String.format(Locale.ROOT, "%,d", dmg)) + (best ? " §6§lNEW BEST!" : ""));
         }
      }
   }

   private void end(boolean killed) {
      if (killed && this.procs > 1 && Opts.b(ID, "summary", true)) {
         Chat.mod("§cVengeance §7this boss: §c" + amount(this.total) + " §7from §f" + this.procs + " §7procs");
      }
      this.boss = null;
      this.shield = null;
      this.running = false;
      this.bossGone = System.currentTimeMillis();
      this.seen.clear();
   }

   private void clear() {
      this.deadTicks = 0;
      this.boss = null;
      this.shield = null;
      this.att = "";
      this.hits = 0;
      this.armed = false;
      this.running = false;
      this.last = 0L;
      this.total = 0L;
      this.procs = 0;
      this.bossGone = 0L;
      this.seen.clear();
   }

   private List<String> lines(boolean preview) {
      boolean stats = Opts.b(ID, "stats", true);
      if (preview) {
         return stats ? List.of("§cVengeance: §f4.3s", "§7Last: §c14.2M", "§7Total: §c39.8M" + (Opts.b(ID, "count", true) ? " §8(3)" : ""), "§7Best: §618.6M") : List.of("§cVengeance: §f4.3s");
      }
      if (this.boss == null && System.currentTimeMillis() - this.bossGone > 5000L) return List.of();
      List<String> out = new ArrayList<>(4);
      if (this.running) {
         out.add("§cVengeance: §f" + String.format(Locale.ROOT, "%.1fs", Math.max(0L, this.left()) / 20.0));
      } else if (stats) {
         out.add("§cVengeance: §8-");
      }
      if (stats) {
         if (this.procs > 0) {
            out.add("§7Last: §c" + amount(this.last));
            out.add("§7Total: §c" + amount(this.total) + (Opts.b(ID, "count", true) ? " §8(" + this.procs + ")" : ""));
         }
         if (Cfg.get().best > 0L) out.add("§7Best: §6" + amount(Cfg.get().best));
      }
      return out;
   }

   private static String amount(long n) {
      if (n >= 1_000_000L) return String.format(Locale.ROOT, "%.1fM", n / 1e6);
      return n >= 1000L ? String.format(Locale.ROOT, "%.0fk", n / 1e3) : Long.toString(n);
   }

   private static void ping(Minecraft mc) {
      ModSounds.play(ID, SoundEvents.NOTE_BLOCK_PLING.value(), 1.6F, 1.0F);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .header("Timer")
         .toggle("auric", "Also start on Auric shields", false)
         .toggle("sound", "Sound when it procs", false)
         .header("Damage")
         .toggle("stats", "Show damage on the HUD", true)
         .toggle("count", "Number of procs beside the total", true)
         .toggle("chat", "Send each proc in chat", true)
         .toggle("summary", "Total in chat after the boss", true)
         .toggle("short", "Short numbers in chat", false)
         .slider("min", "Smallest proc to count", 0, 5000, 100, 500, v -> Math.round(v) + "k")
         .button("Best proc", "Reset", () -> {
            Cfg.get().best = 0L;
            Cfg.get().save();
         })
         .header("HUD")
         .toggle("box", "Background", true)
         .slider("opacity", "Background opacity", 0, 100, 5, 60, v -> Math.round(v) + "%"));
   }

   public static final class Cfg {
      private static Cfg instance;
      public HudPos pos = new HudPos(0.45F, 0.58F);
      public long best;

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load(ID, Cfg.class, Cfg::new);
            if (instance.pos == null) instance.pos = new Cfg().pos;
         }
         return instance;
      }

      void save() {
         JsonConfig.save(ID, this);
      }
   }
}
