package com.fluffyaddons.features.slayertimer;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudEditorScreen;
import com.fluffyaddons.core.hud.HudLayout;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.HudStyle;
import com.fluffyaddons.core.hud.PosElement;
import com.fluffyaddons.core.ui.Colors;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.tunnelmaps.Area;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Slayer Timer: times each slayer quest from start to boss kill, and the boss fight itself (spawn to kill), and
 * sends both in chat when the quest is done. Keeps a personal best per boss and tier. Quest start / complete / fail
 * come from Hypixel's chat lines, the boss spawn from the sidebar's "Slay the boss!" line.
 */
public final class SlayerTimer extends Feature {
   public static final SlayerTimer INSTANCE = new SlayerTimer();
   private static final String[] BOSSES = {
      "Revenant Horror", "Tarantula Broodfather", "Sven Packmaster", "Voidgloom Seraph", "Inferno Demonlord", "Riftstalker Bloodfiend"
   };
   private static final String PREFIX = "§5[§dSlayer Timer§5] §r";

   /** System millis; 0 = not running. */
   private long questStart;
   private long bossSpawn;
   /** Millis the boss entity died; 0 = alive or unknown. */
   private long bossDeath;
   /** Your boss mob, found under the "Spawned by: you" tag. */
   private net.minecraft.world.entity.LivingEntity bossMob;
   /** Boss with tier from the sidebar, e.g. "Revenant Horror IV". */
   private String boss = "";
   private boolean sidebarQuest;
   private boolean sidebarSpawned;
   private long sidebarSpawnAt;
   /** Last finished quest, for the HUD. */
   private long lastQuest;
   /** When the last quest ended (finished, failed or cancelled). */
   private long idleSince;
   /** Sidebar slayer XP line and when it last changed. */
   private String xpLine = "";
   private long lastXpGain;
   private long lastKill;

   private SlayerTimer() {
      super("slayertimer", "Slayer Timer", "Times each slayer quest and boss kill and sends the times in chat, with personal bests", Category.SLAYERS, false);
   }

   @Override
   public String icon() {
      return "⏱";
   }

   @Override
   public int iconColor() {
      return 0xFFAA55FF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      HudPos def = new HudPos();
      def.copy(new Config().pos);
      HudLayout.register(new PosElement("Slayer Timer", () -> c().pos, def, () -> this.size(true)[0], () -> this.size(true)[1],
         g -> this.draw(g, true), () -> c().save(), () -> this.isEnabled() && c().hud));
      Guard.hudAfter(VanillaHudElements.OVERLAY_MESSAGE, FluffyAddons.id("slayer_timer"), (g, delta) -> {
         if (!com.fluffyaddons.core.util.Skyblock.slayerActive()) return;
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || !c().hud || mc.player == null || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         // Only while the boss is up or you're gaining slayer XP (sidebar "(x/y) Combat XP" changed in the last minute).
         if (!this.sidebarSpawned && System.currentTimeMillis() - this.lastXpGain > 60_000L) {
            return;
         }
         Config c = c();
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(c.pos.x(w), c.pos.y(h));
         g.pose().scale(c.pos.scale, c.pos.scale);
         this.draw(g, false);
         g.pose().popMatrix();
      });
      Guard.endTick(mc -> {
         if (this.isEnabled() && mc.player != null && mc.player.tickCount % 2 == 0) {
            this.readSidebar();
         }
         if (this.isEnabled() && mc.player != null && mc.level != null) {
            this.trackEntity(mc);
         }
      });
      com.fluffyaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled()) {
            this.onChat(message);
         }
      });
   }

   private void onChat(Component message) {
      String plain = PlainText.trimmed(message);
      if (plain.equals("SLAYER QUEST STARTED!")) {
         this.questStart = System.currentTimeMillis();
         this.bossSpawn = 0L;
         this.bossDeath = 0L;
         this.sidebarSpawnAt = 0L;
         this.bossMob = null;
      } else if (plain.equals("SLAYER QUEST COMPLETE!") || plain.equals("NICE! SLAYER BOSS SLAIN!")) {
         this.finish();
      } else if (plain.equals("SLAYER QUEST FAILED!") || plain.startsWith("Your Slayer Quest has been cancelled")) {
         if (this.questStart != 0L && c().chat && c().failMessage) {
            send("§c" + (this.boss.isEmpty() ? "Slayer quest" : this.boss) + " failed §7after §f" + fmt(System.currentTimeMillis() - this.questStart));
         }
         this.questStart = 0L;
         this.idleSince = System.currentTimeMillis();
         this.bossSpawn = 0L;
         this.bossDeath = 0L;
         this.sidebarSpawnAt = 0L;
         this.bossMob = null;
      }
   }

   /** Sidebar: the quest's boss and tier, and when "Slay the boss!" appears (boss spawned). */
   private void readSidebar() {
      boolean quest = false;
      boolean spawned = false;
      String name = "";
      List<String> lines = Area.sidebarLines();
      for (String raw : lines) {
         String l = com.fluffyaddons.features.slayerbosses.BossFinder.questLine(Skyblock.strip(raw).trim());
         if (l.endsWith("Combat XP") || l.endsWith("Kills")) {
            if (!l.equals(this.xpLine)) {
               if (!this.xpLine.isEmpty()) this.lastXpGain = System.currentTimeMillis();
               this.xpLine = l;
            }
         }
         if (l.equalsIgnoreCase("Slayer Quest")) {
            quest = true;
         } else if (l.contains("Slay the boss")) {
            spawned = true;
         }
         for (String b : BOSSES) {
            if (l.startsWith(b)) {
               name = l;
            }
         }
      }
      long now = System.currentTimeMillis();
      if (quest && !name.isEmpty()) {
         this.boss = name;
      }
      // Joined mid-quest or missed the chat line: start from when the sidebar first showed it.
      if (quest && !this.sidebarQuest && this.questStart == 0L) {
         this.questStart = now;
      }
      if (spawned && !this.sidebarSpawned && this.questStart != 0L && this.bossSpawn == 0L) {
         this.sidebarSpawnAt = now; // fallback only; the entity sets the real spawn time
      }
      this.sidebarQuest = quest;
      this.sidebarSpawned = spawned;
   }

   /** Boss timer = from the boss entity appearing to it dying. */
   private void trackEntity(Minecraft mc) {
      if (this.questStart == 0L) {
         this.bossMob = null;
         return;
      }
      if (this.bossMob != null) {
         if (!this.bossMob.isAlive() || this.bossMob.isRemoved() || this.bossMob.getHealth() <= 0.0F) {
            if (this.bossDeath == 0L) this.bossDeath = System.currentTimeMillis();
            this.bossMob = null;
         }
         return;
      }
      if (this.bossDeath != 0L) {
         // The Conjoined Brood is the Broodfather's second phase: same boss, so the timer runs on until it dies.
         if (this.boss.startsWith("Tarantula Broodfather") && mc.player.tickCount % 4 == 0) this.findBrood(mc);
         return;
      }
      String me = mc.player.getGameProfile().name();
      for (net.minecraft.world.entity.Entity e : com.fluffyaddons.features.slayerbosses.SlayerBosses.owners(mc)) {
         if (!me.equalsIgnoreCase(com.fluffyaddons.features.slayerbosses.SlayerBosses.ownerOf(e))
            || !com.fluffyaddons.features.slayerbosses.SlayerBosses.within(mc, e, 48)) continue;
         net.minecraft.world.entity.LivingEntity mob = com.fluffyaddons.features.slayerbosses.SlayerBosses.below(mc, e, 4.0);
         if (mob != null && mob.isAlive()) {
            this.bossMob = mob;
            if (this.bossSpawn == 0L) this.bossSpawn = System.currentTimeMillis();
            return;
         }
      }
   }

   private void findBrood(Minecraft mc) {
      String me = mc.player.getGameProfile().name();
      for (com.fluffyaddons.features.slayerbosses.BossFinder.Found f
            : com.fluffyaddons.features.slayerbosses.BossFinder.scan(mc, 48, me::equalsIgnoreCase)) {
         if (f.brood()) {
            this.bossMob = f.mob();
            this.bossDeath = 0L;
            return;
         }
      }
   }

   private void finish() {
      if (this.questStart == 0L) {
         return;
      }
      long now = System.currentTimeMillis();
      this.idleSince = now;
      if (this.bossSpawn == 0L && this.sidebarSpawnAt != 0L) this.bossSpawn = this.sidebarSpawnAt;
      long end = this.bossDeath != 0L ? this.bossDeath : now;
      long quest = end - this.questStart;
      long kill = this.bossSpawn != 0L ? end - this.bossSpawn : -1L;
      this.bossDeath = 0L;
      this.sidebarSpawnAt = 0L;
      this.bossMob = null;
      this.lastQuest = quest;
      this.lastKill = kill;
      this.questStart = 0L;
      this.bossSpawn = 0L;
      Config c = c();
      String name = this.boss.isEmpty() ? "Slayer boss" : this.boss;
      boolean pb = false;
      if (kill > 0) {
         Long best = c.bests.get(name);
         if (best == null || kill < best) {
            pb = best != null;
            c.bests.put(name, kill);
            c.save();
         }
      }
      if (!c.chat) {
         return;
      }
      StringBuilder sb = new StringBuilder();
      sb.append("§d").append(name).append(" §7done!");
      if (kill > 0) {
         sb.append(" §7Boss kill: §a").append(fmt(kill));
      }
      sb.append(" §7Total quest: §e").append(fmt(quest));
      if (kill > 0 && quest > kill) {
         sb.append(" §8(spawn ").append(fmt(quest - kill)).append(")");
      }
      send(sb.toString());
      if (pb && c.pbMessage) {
         send("§6§lNEW PERSONAL BEST! §r§7" + name + " in §a" + fmt(kill));
      }
   }

   private static void send(String text) {
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> {
         if (mc.player != null) {
            mc.player.sendSystemMessage(Component.literal(PREFIX + text));
         }
      });
   }

   /** 23.4s, 1m 05.2s. */
   static String fmt(long ms) {
      double s = ms / 1000.0;
      if (s < 60.0) {
         return String.format(Locale.ROOT, "%.1fs", s);
      }
      int m = (int)(s / 60.0);
      return String.format(Locale.ROOT, "%dm %04.1fs", m, s - m * 60);
   }

   private String[] lines(boolean preview) {
      String[] times = this.times(preview);
      if (!c().bossName) return times;
      String name = preview && this.boss.isEmpty() ? "Revenant Horror IV" : this.boss.isEmpty() ? "Slayer" : this.boss;
      return new String[]{name, times[0], times[1]};
   }

   private String[] times(boolean preview) {
      long now = System.currentTimeMillis();
      if (preview && this.questStart == 0L && this.lastQuest == 0L) {
         return new String[]{"Quest: 1m 12.4s", "Boss: 18.6s"};
      }
      if (this.questStart != 0L) {
         long end = this.bossDeath != 0L ? this.bossDeath : now;
         String boss = this.bossSpawn != 0L ? fmt(end - this.bossSpawn) : "not spawned";
         return new String[]{"Quest: " + fmt(end - this.questStart), "Boss: " + boss};
      }
      return new String[]{"Last quest: " + fmt(this.lastQuest), "Boss: " + (this.lastKill > 0 ? fmt(this.lastKill) : "-")};
   }

   private int[] size(boolean preview) {
      Font f = Minecraft.getInstance().font;
      int w = 0;
      String[] all = this.lines(preview);
      for (String l : all) {
         w = Math.max(w, Fonts.width(f, l));
      }
      return new int[]{w + HudStyle.padX() * 2, all.length * 11 + HudStyle.PAD_Y * 2 - 2};
   }

   private void draw(GuiGraphicsExtractor g, boolean preview) {
      Config c = c();
      Font f = Minecraft.getInstance().font;
      String[] l = this.lines(preview);
      int[] sz = this.size(preview);
      if (c.background || HudStyle.themed()) {
         HudStyle.box(g, sz[0], sz[1], c.background ? c.opacity : 0, c.outline);
      }
      int x = HudStyle.padX();
      int y = HudStyle.PAD_Y;
      int color = Colors.argb(c.textColor);
      for (int i = 0; i < l.length; i++) {
         if (HudStyle.themed()) {
            HudStyle.text(g, f, l[i], x, y + i * 11, color);
         } else {
            Fonts.text(g, f, l[i], x, y + i * 11, color, c.textShadow);
         }
      }
   }

   public static final class Config {
      private static Config instance;
      public boolean chat = true;
      public boolean pbMessage = true;
      public boolean failMessage = true;
      public boolean hud = true;
      public boolean hideIdle = false;
      public boolean bossName = true;
      public int textColor = 15;
      public boolean background = true;
      public int opacity = 60;
      public boolean outline = true;
      public boolean textShadow = true;
      public HudPos pos = new HudPos(0.02F, 0.35F);
      /** Fastest boss kill (ms) per boss and tier, e.g. "Revenant Horror IV". */
      public Map<String, Long> bests = new HashMap<>();

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("slayertimer", Config.class, Config::new);
            if (instance.pos == null) instance.pos = new Config().pos;
            if (instance.bests == null) instance.bests = new HashMap<>();
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("slayertimer", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Slayer Timer", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Chat"));
         this.rows.add(new Toggle("Send times in chat", () -> c.chat, v -> c.chat = v));
         this.rows.add(new Toggle("Personal best message", () -> c.pbMessage, v -> c.pbMessage = v));
         this.rows.add(new Toggle("Failed quest message", () -> c.failMessage, v -> c.failMessage = v));
         this.rows.add(new Link("Personal bests", () -> c.bests.isEmpty() ? "none yet" : "Reset (" + c.bests.size() + ")", () -> {
            c.bests.clear();
            c.save();
            this.rebuild();
            return null;
         }));
         this.rows.add(new Header("HUD"));
         this.rows.add(new Toggle("Show HUD", () -> c.hud, v -> c.hud = v));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Toggle("Hide when no quest", () -> c.hideIdle, v -> c.hideIdle = v));
         this.rows.add(new Toggle("Boss name", () -> c.bossName, v -> c.bossName = v));
         this.rows.add(new ColorPicker("Text color", () -> c.textColor, v -> c.textColor = v));
         this.rows.add(new Toggle("Background", () -> c.background, v -> c.background = v));
         this.rows.add(new Slider("Background opacity", 0.0, 100.0, 5.0, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Outline", () -> c.outline, v -> c.outline = v));
         this.rows.add(new Toggle("Text shadow", () -> c.textShadow, v -> c.textShadow = v));
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         java.util.Map<String, Long> keep = Config.get().bests;
         JsonConfig.assign(Config.get(), new Config());
         Config.get().bests = keep;
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
