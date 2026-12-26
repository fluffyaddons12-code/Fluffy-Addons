package com.fluffyaddons.features.dungeonrun;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.Bubble;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.F7;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PlainText;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Splits: how long each part of a dungeon run took. A run is a row of parts, and each part begins when Hypixel writes a
 * certain line in chat. Every boss has its own parts between the portal and the end of the run.
 */
public final class Splits extends Feature {
   public static final Splits INSTANCE = new Splits();
   private static final String MORT = "[NPC] Mort: ";
   private static final String WATCHER = "[BOSS] The Watcher: ";
   private static final int PORTAL = 2;

   /** A part of the run: its label, and the chat lines that begin it. The last part, the total, begins when the boss is defeated. */
   private record Part(String label, Set<String> lines) {
      static Part of(String label, String... lines) {
         return new Part(label, Set.of(lines));
      }

      boolean begins(String line) {
         return this.lines.isEmpty() ? isRunOver(line) : this.lines.contains(line);
      }
   }

   private static final Part BLOOD_OPEN = Part.of("§4Blood Open",
      MORT + "Here, I found this map when I first entered the dungeon.",
      MORT + "Right-click the Orb for spells, and Left-click (or Drop) to use your Ultimate!");
   private static final Part WATCHER_CLEAR = Part.of("§cWatcher Clear",
      "The BLOOD DOOR has been opened!",
      WATCHER + "Congratulations, you made it through the Entrance.",
      WATCHER + "Ah, you've finally arrived.",
      WATCHER + "Ah, we meet again...",
      WATCHER + "So you made it this far... interesting.",
      WATCHER + "You've managed to scratch and claw your way here, eh?",
      WATCHER + "I'm starting to get tired of seeing you around here...",
      WATCHER + "Oh.. hello?",
      WATCHER + "Things feel a little more roomy now, eh?");
   private static final Part PORTAL_OPEN = Part.of("§dPortal", WATCHER + "You have proven yourself. You may pass.");
   private static final Part TOTAL = Part.of("§aTotal");
   private static final String NECRON_END = "[BOSS] Necron: All this, for nothing...";

   private final Bubble bubble = new Bubble(() -> Config.get().bubble, () -> Config.get().bubblePos).withDetail("§fBoss: 1m 40.20s");
   private List<Part> run = List.of();
   /** When each part began: the clock and the server's tick count. 0 = not yet. */
   private long[] clock = {};
   private long[] ticks = {};
   private ClientLevel level;
   private long changedAt;

   private Splits() {
      super("splits", "Splits", "Dungeon run splits: blood, portal and every boss phase, with real and server tick times", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "⌚";
   }

   @Override
   public int iconColor() {
      return 0xFF4C6EF5;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   private static List<Part> bossParts(int floor, boolean master) {
      return switch (floor) {
         case 0 -> List.of();
         case 1 -> List.of(
            Part.of("§aBonzo's Sike", "[BOSS] Bonzo: Gratz for making it this far, but I'm basically unbeatable."),
            Part.of("§cBonzo's Last Act", "[BOSS] Bonzo: Oh I'm dead!"));
         case 2 -> List.of(
            Part.of("§aScarf's Minions", "[BOSS] Scarf: This is where the journey ends for you, Adventurers."),
            Part.of("§cScarf", "[BOSS] Scarf: Did you forget? I was taught by the best! Let's dance."));
         case 3 -> List.of(
            Part.of("§aGuardians", "[BOSS] The Professor: I was burdened with terrible news recently..."),
            Part.of("§cThe Professor", "[BOSS] The Professor: Oh? You found my Guardians' one weakness?"),
            Part.of("§2Cleared", "[BOSS] The Professor: What?! My Guardian power is unbeatable!"));
         case 4 -> List.of(
            Part.of("§2Cleared", "[BOSS] Thorn: Welcome Adventurers! I am Thorn, the Spirit! And host of the Vegan Trials!"));
         case 5 -> List.of(
            Part.of("§2Cleared", "[BOSS] Livid: Welcome, you've arrived right on time. I am Livid, the Master of Shadows."));
         case 6 -> List.of(
            Part.of("§dTerracottas", "[BOSS] Sadan: So you made it all the way here... Now you wish to defy me? Sadan?!"),
            Part.of("§aGiants", "[BOSS] Sadan: ENOUGH!"),
            Part.of("§cSadan", "[BOSS] Sadan: You did it. I understand now, you have earned my respect."));
         default -> List.of(
            Part.of("§bMaxor", "[BOSS] Maxor: WELL! WELL! WELL! LOOK WHO'S HERE!"),
            Part.of("§cStorm", "[BOSS] Storm: Pathetic Maxor, just like expected."),
            Part.of("§eTerminals", "[BOSS] Goldor: Who dares trespass into my domain?"),
            Part.of("§6Goldor", "The Core entrance is opening!"),
            Part.of("§4Necron", "[BOSS] Necron: You went further than any human before, congratulations."),
            master ? Part.of("§5Wither King", NECRON_END) : Part.of("§2Cleared", NECRON_END));
      };
   }

   /** "☠ Defeated Sadan in 07m 12s (NEW RECORD!)" */
   static boolean isRunOver(String line) {
      if (!line.startsWith("☠ Defeated ")) return false;
      int in = line.lastIndexOf(" in ");
      if (in <= "☠ Defeated".length()) return false;
      String time = line.substring(in + 4);
      if (time.endsWith("(NEW RECORD!)")) time = time.substring(0, time.length() - "(NEW RECORD!)".length());
      return !time.isBlank() && time.chars().allMatch(ch -> ch >= '0' && ch <= '9' || ch == 'h' || ch == 'm' || ch == 's' || ch == ' ');
   }

   private void forget() {
      this.run = List.of();
      this.clock = new long[0];
      this.ticks = new long[0];
   }

   /** Lays out the parts once the floor is known. */
   private void layOut() {
      int floor = Dungeon.floor();
      if (floor < 0) return;
      List<Part> parts = new ArrayList<>(List.of(BLOOD_OPEN, WATCHER_CLEAR, PORTAL_OPEN));
      parts.addAll(bossParts(floor, Dungeon.master()));
      parts.add(TOTAL);
      this.clock = new long[parts.size()];
      this.ticks = new long[parts.size()];
      this.run = parts;
   }

   private void onChat(String line) {
      if (this.run.isEmpty()) this.layOut();
      int end = this.run.size() - 1;
      for (int i = 0; i <= end; i++) {
         if (this.clock[i] != 0L || !this.run.get(i).begins(line)) continue;
         this.clock[i] = System.currentTimeMillis();
         this.ticks[i] = F7.serverTicks();
         if (i == end && this.clock[0] != 0L && Config.get().endBubble) {
            long boss = this.clock[PORTAL] != 0L ? this.clock[PORTAL] : this.clock[0];
            this.bubble.detail("§a§lRun: " + text(this.clock[end] - this.clock[0]), "§fBoss: " + text(this.clock[end] - boss));
         }
         return;
      }
   }

   private static String text(long millis) {
      String seconds = "%." + Math.clamp(Config.get().decimals, 0, 3) + "fs";
      double all = millis / 1000.0;
      int minutes = (int)(all / 60.0);
      return minutes < 1 ? String.format(Locale.ROOT, seconds, all) : minutes + "m " + String.format(Locale.ROOT, seconds, all - minutes * 60);
   }

   /** The moment part i ended: the next one began, else the run ended, else it is still going. */
   private static long endOf(long[] began, int i, long now) {
      if (began[i + 1] != 0L) return began[i + 1];
      long over = began[began.length - 1];
      return over != 0L ? over : now;
   }

   private List<String> hud(boolean preview) {
      if (preview) {
         return List.of("§4Blood Open: §f32.10s", "§cWatcher Clear: §f1m 4.50s", "§dPortal: §f5.20s", "§bMaxor: §f38.75s", "§aTotal: §f2m 20.55s");
      }
      if (this.run.isEmpty() || this.clock[0] == 0L) return List.of();
      Config c = Config.get();
      long now = System.currentTimeMillis();
      int end = this.run.size() - 1;
      List<String> lines = new ArrayList<>();
      for (int i = 0; i < end; i++) {
         String label = this.run.get(i).label;
         if (this.clock[i] == 0L) {
            if (!c.hideNotStarted) lines.add(label + ": §7—");
            continue;
         }
         String line = label + ": §f" + text(endOf(this.clock, i, now) - this.clock[i]);
         if (c.tickTime) {
            // Which moment ends the part is decided by the clock: a tick count can really be 0.
            long until = this.clock[i + 1] != 0L ? this.ticks[i + 1] : this.clock[end] != 0L ? this.ticks[end] : F7.serverTicks();
            line += String.format(Locale.ROOT, " §7(§a%.2f§7)", (until - this.ticks[i]) / 20.0);
         }
         lines.add(line);
         if (i == PORTAL && c.bossEntry) {
            lines.add("§9Boss Entry: §f" + text((this.clock[PORTAL + 1] != 0L ? this.clock[PORTAL + 1] : now) - this.clock[0]));
         }
      }
      lines.add(TOTAL.label + ": §f" + text((this.clock[end] != 0L ? this.clock[end] : now) - this.clock[0]));
      return lines;
   }

   @Override
   public void init() {
      Config.get();
      this.bubble.register("Splits", "splits_bubble", this::isEnabled, () -> Config.get().save(), "§a§lRun: 4m 12.30s", "", new HudPos(0.40F, 0.20F));
      TextHud.register("Splits", "splits_hud", () -> Config.get().pos, new HudPos(0.01F, 0.45F), () -> this.isEnabled() && Config.get().hud,
         () -> Config.get().save(), () -> Config.get().box, () -> Config.get().opacity, this::hud);
      Guard.endTick(mc -> {
         // Every run has its own world. A requeue goes from one dungeon straight into the next, so leaving the
         // Catacombs is no sign of a new run.
         if (mc.level != this.level) {
            this.level = mc.level;
            this.changedAt = System.currentTimeMillis();
            this.forget();
         }
         // The sidebar needs a moment to name the floor.
         if (this.run.isEmpty() && Dungeon.inDungeon() && System.currentTimeMillis() > this.changedAt + 1000L) this.layOut();
      });
      ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled() && Dungeon.inDungeon()) this.onChat(PlainText.trimmed(message));
      });
   }

   public static final class Config {
      private static Config instance;
      public boolean hud = true;
      public boolean bossEntry = true;
      public boolean hideNotStarted = true;
      public boolean tickTime = false;
      public int decimals = 2;
      public boolean box = true;
      public int opacity = 60;
      public HudPos pos = new HudPos(0.01F, 0.45F);
      public boolean endBubble = true;
      public Bubble.Style bubble = new Bubble.Style();
      public HudPos bubblePos = new HudPos(0.40F, 0.20F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("splits", Config.class, Config::new);
            Config d = new Config();
            if (instance.pos == null) instance.pos = d.pos;
            if (instance.bubble == null) instance.bubble = d.bubble;
            if (instance.bubblePos == null) instance.bubblePos = d.bubblePos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("splits", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Splits", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Show splits HUD", () -> c.hud, v -> c.hud = v));
         this.rows.add(new Toggle("Boss entry split", () -> c.bossEntry, v -> c.bossEntry = v));
         this.rows.add(new Toggle("Hide splits not started", () -> c.hideNotStarted, v -> c.hideNotStarted = v));
         this.rows.add(new Toggle("Show server tick time", () -> c.tickTime, v -> c.tickTime = v));
         this.rows.add(new Slider("Decimals", 0, 3, 1, () -> c.decimals, v -> c.decimals = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         this.rows.add(new Toggle("Background box", () -> c.box, v -> c.box = v));
         this.rows.add(new Slider("Box opacity", 0, 100, 1, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Run done bubble", () -> c.endBubble, v -> c.endBubble = v));
         this.rows.add(new Toggle("Boss time under the run time", () -> c.bubble.details, v -> c.bubble.details = v));
         Bubble.rows(this, this.rows, c.bubble);
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
