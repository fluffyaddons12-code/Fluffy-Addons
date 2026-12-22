package com.fluffyaddons.features.golem;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.HudMessage;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.TabLines;
import com.fluffyaddons.core.util.Ticks;
import com.fluffyaddons.features.slayerbosses.SlayerBosses;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * End Stone Protector (Golem) in The End: where it will rise, its stage, the 20 second spawn countdown, and your DPS and
 * loot quality after the fight. Spawn spots, chat lines and the tab line come from Devonian (GPL-3.0, see
 * THIRD_PARTY_NOTICES.txt).
 */
public final class GolemHelper extends Feature {
   public static final GolemHelper INSTANCE = new GolemHelper();
   private static final String ID = "golemhelper";
   private static final String[] STAGES = {"Resting", "Dormant", "Agitated", "Disturbed", "Awakening", "Summoned"};
   private static final int SUMMONED = STAGES.length - 1;
   /** x, z of every spot it can rise at. Its head sits at y = 4 + stage. */
   private static final int[][] SPOTS = {{-644, -269}, {-689, -273}, {-727, -284}, {-678, -332}, {-649, -219}, {-639, -328}};
   private static final int BASE_Y = 4;
   private static final int SPAWN_TICKS = 400;
   /** Give up on a fight nobody saw the end of. */
   private static final long FIGHT_LIMIT_MS = 600_000L;

   private static final Pattern STAGE = Pattern.compile("Protector: (\\w+)");
   private static final Pattern YOURS = Pattern.compile("^Your Damage: ([\\d,.]+).*\\(Position #(\\d+)\\)");
   private static final Pattern FIRST = Pattern.compile("^1st Damager - .* - ([\\d,.]+)$");
   private static final Pattern ZEALOTS = Pattern.compile("^Zealots Contributed: ([\\d,]+)/");
   private static final Pattern HEALTH = Pattern.compile("([\\d.,]+[kMB]?)(?:/[\\d.,]+[kMB]?)?\\s*❤");
   /** Quality for 1st to 12th place in damage. */
   private static final int[] PLACE_QUALITY = {200, 175, 150, 125, 110, 100, 100, 100, 90, 90, 80, 80};

   public static final class Cfg {
      private static Cfg instance;
      public HudPos pos = new HudPos(0.02F, 0.30F);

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

   private ClientLevel level;
   private boolean inEnd;
   private int stage = -1;
   private BlockPos spot;
   /** Server ticks until it rises, 0 = not counting. Lowered on the network thread. */
   private volatile int spawnTicks;
   private long fightStart;
   private Entity tag;
   private LivingEntity golem;
   private String health = "";
   private boolean down;
   private long tabIgnoredUntil;
   private long fightMs;
   private long firstDamage;
   private long yourDamage;
   private int place;

   private GolemHelper() {
      super(ID, "End Stone Protector", "Shows where the End Stone Protector (Golem) will rise, its stage and spawn countdown, then your DPS and loot quality", Category.COMBAT, false);
   }

   @Override
   public String icon() {
      return "♜";
   }

   @Override
   public int iconColor() {
      return 0xFFE8E4A0;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .header("Before the fight")
         .toggle("waypoint", "Waypoint at its spawn spot", true)
         .color("color", "Waypoint colour", 11)
         .toggle("stagemsg", "Chat message when the stage changes", true)
         .toggle("alert", "Alert and sound when it is about to rise", true)
         .header("During the fight")
         .toggle("outline", "Outline the Protector", true)
         .header("After the fight")
         .toggle("dps", "Your DPS", true)
         .toggle("quality", "Loot quality", true)
         .header("HUD")
         .toggle("hud", "Stage, spawn timer and health", true)
         .toggle("hidehud", "Hide while it is Resting", false));
   }

   private static boolean on(String key) {
      return Opts.b(ID, key, true);
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.reset();
   }

   private void reset() {
      this.inEnd = false;
      this.stage = -1;
      this.spot = null;
      this.spawnTicks = 0;
      this.down = false;
      this.endFight();
   }

   private void endFight() {
      this.fightStart = 0L;
      this.tag = null;
      this.golem = null;
      this.health = "";
   }

   @Override
   public void init() {
      Cfg.get();
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (mc.level != this.level) {
            this.level = mc.level;
            this.reset();
         }
         if (mc.level == null || mc.player == null || mc.player.tickCount % 10 != 0 || !this.isEnabled()) return;
         this.inEnd = Skyblock.inSkyblock() && Skyblock.island().equals("The End");
         if (this.inEnd) this.update(mc);
      });
      // Hypixel sends one ping packet per server tick, so the countdown stays right when the server lags.
      PacketHooks.register(packet -> {
         if (this.spawnTicks > 0 && packet instanceof ClientboundPingPacket) this.spawnTicks--;
         return false;
      });
      ChatBus.listen((msg, overlay) -> {
         if (overlay || !this.inEnd || !this.isEnabled()) return;
         this.onChat(PlainText.trimmed(msg));
      });
      TextHud.register("End Stone Protector", ID, () -> Cfg.get().pos, new Cfg().pos, () -> this.isEnabled() && on("hud"), () -> Cfg.get().save(), () -> true, () -> 60, this::lines);
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (!this.inEnd || !this.isEnabled()) return;
         try {
            this.render(ctx);
         } catch (Throwable ignored) {
         }
      });
   }

   /** Twice a second while in The End. */
   private void update(Minecraft mc) {
      // The tab list updates a moment after the chat lines; don't let it undo them.
      if (this.spawnTicks > 0 || System.currentTimeMillis() < this.tabIgnoredUntil) return;
      if (this.fightStart > 0L) {
         if (System.currentTimeMillis() - this.fightStart > FIGHT_LIMIT_MS) this.endFight();
         else this.findGolem(mc);
         return;
      }
      String line = TabLines.find("Protector:");
      Matcher m = line == null ? null : STAGE.matcher(line);
      int now = m != null && m.find() ? List.of(STAGES).indexOf(m.group(1)) : -1;
      if (now >= 0) this.setStage(now);
      if (this.stage != 0 || now < 0) this.findSpot(mc, now >= 0);
   }

   private void setStage(int now) {
      if (now == this.stage) return;
      boolean first = this.stage < 0;
      this.stage = now;
      if (now == 0) this.spot = null;
      if (on("stagemsg") && !(first && now == 0)) Chat.mod("§fEnd Stone Protector: " + stageText(now));
   }

   /** Its head shows at one of six spots, one block higher every stage. Without the tab widget the height tells the stage. */
   private void findSpot(Minecraft mc, boolean tabKnown) {
      BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
      for (int[] s : SPOTS) {
         if (!mc.level.hasChunk(s[0] >> 4, s[1] >> 4)) continue;
         for (int st = SUMMONED; st >= 1; st--) {
            if (!(mc.level.getBlockState(p.set(s[0], BASE_Y + st, s[1])).getBlock() instanceof AbstractSkullBlock)) continue;
            this.spot = p.immutable();
            if (!tabKnown) this.setStage(st);
            return;
         }
      }
   }

   private void findGolem(Minecraft mc) {
      if (this.tag == null || this.tag.isRemoved()) {
         this.tag = null;
         this.golem = null;
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof LivingEntity && !e.hasCustomName()) continue;
            String t = SlayerBosses.tag(e);
            if (t != null && t.indexOf('❤') >= 0 && (t.contains("Endstone Protector") || t.contains("End Stone Protector"))) {
               this.tag = e;
               break;
            }
         }
      }
      if (this.tag == null) return;
      Matcher m = HEALTH.matcher(String.valueOf(SlayerBosses.tag(this.tag)));
      if (m.find()) this.health = m.group(1);
      if (this.tag instanceof LivingEntity l && !(l instanceof ArmorStand)) this.golem = l;
      else if (this.golem == null || this.golem.isRemoved()) this.golem = SlayerBosses.below(mc, this.tag, 6.0);
   }

   private void onChat(String t) {
      if (t.startsWith("The ground begins to shake as an End Stone Protector rises")) {
         this.spawnTicks = SPAWN_TICKS;
         this.stage = SUMMONED;
         if (on("alert")) {
            HudMessage.show("§e§lEnd Stone Protector §frises in §a20s", 4000L);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ANVIL_PLACE, 1.0F, 1.0F)));
         }
      } else if (t.startsWith("BEWARE - An End") && t.endsWith("Protector has risen!")) {
         this.spawnTicks = 0;
         this.down = false;
         this.endFight();
         this.fightStart = System.currentTimeMillis();
      } else if (t.equals("END STONE PROTECTOR DOWN!")) {
         this.fightMs = this.fightStart > 0L ? System.currentTimeMillis() - this.fightStart : 0L;
         this.endFight();
         this.spawnTicks = 0;
         this.spot = null;
         this.stage = 0;
         this.tabIgnoredUntil = System.currentTimeMillis() + 5000L;
         this.down = true;
         this.firstDamage = 0L;
         this.yourDamage = 0L;
         this.place = 0;
      } else if (this.down) {
         this.onResult(t);
      }
   }

   /** The damage list after the kill: 1st place, then yours, then your Zealots, which ends it. */
   private void onResult(String t) {
      Matcher m = FIRST.matcher(t);
      if (m.find()) {
         this.firstDamage = number(m.group(1));
         return;
      }
      m = YOURS.matcher(t);
      if (m.find()) {
         this.yourDamage = number(m.group(1));
         this.place = Integer.parseInt(m.group(2));
         if (on("dps") && this.fightMs > 0L) {
            double secs = Math.max(0.05, this.fightMs / 1000.0);
            String text = String.format(Locale.ROOT, "§fProtector DPS: §e%,d §7(%,d damage in %.1fs)", Math.round(this.yourDamage / secs), this.yourDamage, secs);
            Ticks.later(20, () -> Chat.mod(text));
         }
         return;
      }
      m = ZEALOTS.matcher(t);
      if (!m.find()) return;
      this.down = false;
      if (!on("quality") || this.place < 1) return;
      int q = quality(this.place, this.yourDamage, this.firstDamage, number(m.group(1)));
      String text = "§fLoot quality: §e" + q + " §8| " + need("Tier Boost Core", q, 250) + " §8| " + need("Protection VII", q, 240) + " §8| " + need("Shard", q, 240);
      Ticks.later(21, () -> Chat.mod(text));
   }

   private static String need(String item, int quality, int needed) {
      return quality >= needed ? "§a✔ " + item : "§c✘ " + item + " §7(" + needed + ")";
   }

   /** Place in damage + up to 50 for your share of 1st place's damage + up to 100 Zealots. */
   static int quality(int place, long yours, long first, long zealots) {
      int base = place <= PLACE_QUALITY.length ? PLACE_QUALITY[place - 1] : yours > 1L ? 70 : 10;
      double share = place == 1 || first <= 0L ? (place == 1 ? 1.0 : 0.0) : Math.min(1.0, (double) yours / first);
      return base + (int) (50.0 * share) + (int) Math.min(100L, zealots);
   }

   private static long number(String s) {
      try {
         return Long.parseLong(s.replace(",", "").replace(".", ""));
      } catch (NumberFormatException e) {
         return 0L;
      }
   }

   private static String stageText(int stage) {
      String c = stage >= 4 ? "§c" : stage >= 2 ? "§e" : stage == 1 ? "§a" : "§7";
      return c + STAGES[stage] + " §7(" + stage + "/" + SUMMONED + ")";
   }

   private static String seconds(int ticks) {
      return String.format(Locale.ROOT, "%.1fs", ticks / 20.0);
   }

   private List<String> lines(boolean preview) {
      if (preview) return List.of("§eEnd Stone Protector", "§fStage: " + stageText(4), "§fRises in: §a12.4s");
      if (!this.inEnd) return List.of();
      List<String> out = new ArrayList<>(3);
      out.add("§eEnd Stone Protector");
      if (this.fightStart > 0L) {
         if (!this.health.isEmpty()) out.add("§fHealth: §c" + this.health + "❤");
         out.add(String.format(Locale.ROOT, "§fFight: §b%.1fs", (System.currentTimeMillis() - this.fightStart) / 1000.0));
         return out;
      }
      if (this.stage < 0 || this.stage == 0 && Opts.b(ID, "hidehud", false)) return List.of();
      out.add("§fStage: " + stageText(this.stage));
      int left = this.spawnTicks;
      if (left > 0) out.add("§fRises in: §a" + seconds(left));
      return out;
   }

   private void render(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) return;
      int argb = Palette.argb(Opts.color(ID, "color", 11));
      if (this.fightStart > 0L) {
         LivingEntity g = this.golem;
         if (g == null || g.isRemoved() || !on("outline")) return;
         float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         WorldBoxes.outline(ctx, g.getBoundingBox().move(g.getPosition(pt).subtract(g.position())), argb, 2.0F, true);
         return;
      }
      BlockPos p = this.spot;
      if (p == null || this.stage < 1 || !on("waypoint")) return;
      AABB box = new AABB(p);
      WorldBoxes.filled(ctx, box, argb & 0xFFFFFF | 0x50000000, true);
      WorldBoxes.outline(ctx, box, argb, 2.0F, true);
      Vec3 at = box.getCenter().add(0.0, 1.6, 0.0);
      double dist = Math.sqrt(mc.player.distanceToSqr(at));
      float scale = (float) Math.max(1.2, dist / 12.0);
      int left = this.spawnTicks;
      WorldBoxes.text(ctx, at, "§eProtector " + (left > 0 ? "§a" + seconds(left) : stageText(this.stage)) + " §b" + Math.round(dist) + "m", scale, true);
   }
}
