package com.fluffyaddons.features.dungeonrun;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.Bubble;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.Mayor;
import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.tunnelmaps.Area;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.sounds.SoundEvents;

/**
 * Score Calculator: the dungeon score as it would be right now, from what the tab list, the sidebar and the chat say.
 * Hypixel gives up to 40 points for secrets, 60 for rooms, 100 for skill, 100 for speed, and a few bonus points.
 */
public final class ScoreCalculator extends Feature {
   public static final ScoreCalculator INSTANCE = new ScoreCalculator();
   private static final int S = 270;
   private static final int S_PLUS = 300;
   /** Rooms on a floor while the sidebar can't tell yet. */
   private static final int USUAL_ROOMS = 36;

   public record Score(int secrets, int rooms, int skill, int speed, int bonus) {
      public int total() {
         return this.secrets + this.rooms + this.skill + this.speed + this.bonus;
      }
   }

   /** Everything known about one run. A new run gets a new one. */
   private static final class Run {
      // Tab list
      float secretPercent;
      int secrets;
      int rooms;
      int puzzles;
      int solved;
      int deaths;
      int crypts;
      // Sidebar
      int clearedPercent;
      int seconds;
      // Chat
      boolean mimic;
      boolean prince;
      boolean bat;
      boolean watcherDone;
      /** The highest alert reached. */
      int announced;
   }

   private final Bubble bubble = new Bubble("★", () -> Config.get().bubble, () -> Config.get().bubblePos);
   private Run run = new Run();
   private boolean inside;

   private ScoreCalculator() {
      super("scorecalculator", "Score Calculator", "Live dungeon score with 270 / 300 alerts and secrets needed for S+", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "★";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD43B;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   /** The Mimic died near you: counts even when nobody writes it in party chat. */
   public void mimicKilled() {
      this.run.mimic = true;
   }

   // ---------------------------------------------------------------- reading

   private static void readTab(Run run, Iterable<PlayerInfo> entries) {
      int solved = 0;
      for (PlayerInfo entry : entries) {
         String line = PlainText.trimmed(entry.getTabListDisplayName());
         int colon = line.indexOf(": ");
         if (colon <= 0) continue;
         String value = line.substring(colon + 2);
         switch (line.substring(0, colon)) {
            // Two lines share this name: the share of the floor's secrets, and how many that is.
            case "Secrets Found" -> {
               if (value.endsWith("%")) run.secretPercent = percent(value, run.secretPercent);
               else run.secrets = number(value, run.secrets);
            }
            case "Completed Rooms" -> run.rooms = number(value, run.rooms);
            case "Team Deaths" -> run.deaths = number(value, run.deaths);
            case "Crypts" -> run.crypts = number(value, run.crypts);
            case "Puzzles" -> {
               if (value.startsWith("(") && value.endsWith(")")) run.puzzles = number(value.substring(1, value.length() - 1), run.puzzles);
            }
            default -> {
               if (value.startsWith("[✔]")) solved++;
            }
         }
      }
      run.solved = solved;
   }

   private static void readSidebar(Run run, List<String> lines) {
      for (String raw : lines) {
         String line = Skyblock.strip(raw).trim();
         int at = line.indexOf("Cleared: ");
         int end = at < 0 ? -1 : line.indexOf('%', at);
         if (end > 0) {
            run.clearedPercent = number(line.substring(at + "Cleared: ".length(), end), run.clearedPercent);
            continue;
         }
         for (String label : new String[]{"Time Elapsed: ", "Elapsed: ", "Time: "}) {
            at = line.indexOf(label);
            if (at < 0) continue;
            int seconds = duration(line.substring(at + label.length()));
            if (seconds > 0) run.seconds = seconds;
            break;
         }
      }
   }

   /** Seconds in "1h 02m 03s", with any of the three left out. Stops at the first thing that isn't a time. */
   static int duration(String text) {
      int total = 0;
      int digits = 0;
      int value = 0;
      for (int i = 0; i < text.length(); i++) {
         char ch = text.charAt(i);
         if (ch >= '0' && ch <= '9') {
            value = value * 10 + ch - '0';
            digits++;
         } else if (digits > 0 && (ch == 'h' || ch == 'm' || ch == 's')) {
            total += value * (ch == 'h' ? 3600 : ch == 'm' ? 60 : 1);
            value = 0;
            digits = 0;
         } else if (ch != ' ' || digits > 0) {
            break;
         }
      }
      return total;
   }

   private static int number(String text, int otherwise) {
      try {
         return Integer.parseInt(text);
      } catch (NumberFormatException e) {
         return otherwise;
      }
   }

   private static float percent(String text, float otherwise) {
      try {
         return Float.parseFloat(text.substring(0, text.length() - 1));
      } catch (NumberFormatException e) {
         return otherwise;
      }
   }

   private void onChat(String line) {
      if (line.startsWith("Party > ")) {
         String said = line.toLowerCase(Locale.ROOT);
         // The last one is what Skytils users send.
         for (String s : new String[]{"mimic dead", "mimic killed", "mimic slain", "$skytils-dungeon-score-mimic$"}) this.run.mimic |= said.contains(s);
      } else if (line.startsWith("A Prince falls. +1 Bonus Score")) {
         this.run.prince = true;
      } else if (line.startsWith("A Bat has been slain. +1 Bonus Score")) {
         this.run.bat = true;
      } else if (line.equals("[BOSS] The Watcher: You have proven yourself. You may pass.")) {
         this.run.watcherDone = true;
      }
   }

   // ---------------------------------------------------------------- the score

   /** The share of a floor's secrets that gives all 40 points. */
   private static double secretsNeeded(int floor, boolean master) {
      if (master) return 1.0;
      return switch (floor) {
         case 0, 1 -> 0.3;
         case 2 -> 0.4;
         case 3 -> 0.5;
         case 4 -> 0.6;
         case 5 -> 0.7;
         case 6 -> 0.85;
         default -> 1.0;
      };
   }

   /** How long a run may take before it costs speed points. */
   private static int freeSeconds(int floor, boolean master) {
      if (floor == 7) return 14 * 60;
      if (master) return floor == 6 ? 10 * 60 : 8 * 60;
      return floor == 4 || floor == 6 ? 12 * 60 : 10 * 60;
   }

   /** Being late costs points, by how many percent over the free time you are. The first percents cost the most. */
   static int speed(int floor, boolean master, int seconds) {
      int free = freeSeconds(floor, master);
      double late = (seconds - free) * 100.0 / free;
      if (late <= 0.0) return 100;
      double lost;
      if (late <= 20.0) lost = late / 2.0;
      else if (late <= 40.0) lost = 10.0 + (late - 20.0) / 3.5;
      else if (late <= 50.0) lost = 10.0 + 20.0 / 3.5 + (late - 40.0) / 4.0;
      else if (late <= 60.0) lost = 12.5 + 20.0 / 3.5 + (late - 50.0) / 5.0;
      else lost = 14.5 + 20.0 / 3.5 + (late - 60.0) / 6.0;
      return Math.max(0, (int)(100.0 - lost));
   }

   public Score score() {
      return score(this.run, Math.max(0, Dungeon.floor()), Dungeon.master(), Dungeon.inBoss(), Config.get().spiritPet, Config.get().forcePaul || Mayor.hasPerk("EZPZ"));
   }

   private static Score score(Run run, int floor, boolean master, boolean inBoss, boolean spiritPet, boolean paul) {
      int allRooms = run.clearedPercent > 0 ? Math.max(run.rooms, Math.round(run.rooms * 100.0F / run.clearedPercent)) : USUAL_ROOMS;
      // The blood room and the boss room will count too, once you're through them.
      int rooms = run.rooms;
      if (!run.watcherDone) rooms++;
      if (!inBoss) rooms++;
      double cleared = allRooms > 0 ? Math.min(1.0, rooms / (double)allRooms) : 0.0;

      int secrets = (int)Math.clamp(Math.floor(run.secretPercent / 100.0 / secretsNeeded(floor, master) * 40.0), 0.0, 40.0);
      int lost = 10 * Math.max(0, run.puzzles - run.solved);
      if (run.deaths > 0) lost += 2 * run.deaths - (spiritPet ? 1 : 0);
      int skill = Math.clamp(20 + (int)Math.floor(cleared * 80.0) - lost, 20, 100);

      int bonus = Math.min(5, run.crypts);
      if (run.mimic && floor >= 6) bonus += 2;
      if (run.prince) bonus++;
      if (run.bat) bonus++;
      if (paul) bonus += 10;
      return new Score(secrets, (int)Math.floor(cleared * 60.0), skill, speed(floor, master, run.seconds), bonus);
   }

   /** How many more secrets would bring this score to 300. 0 when there is nothing to say or secrets alone can't do it. */
   private int secretsMissing(Score now) {
      int wanted = S_PLUS - now.total() + now.secrets();
      if (now.total() >= S_PLUS || wanted > 40 || this.run.secretPercent <= 0.0F) return 0;
      int onFloor = Math.round(this.run.secrets * 100.0F / this.run.secretPercent);
      double forAll = Math.ceil(onFloor * secretsNeeded(Math.max(0, Dungeon.floor()), Dungeon.master()));
      return Math.max(0, (int)Math.ceil(wanted / 40.0 * forAll) - this.run.secrets);
   }

   // ---------------------------------------------------------------- telling you

   private List<String> hud(boolean preview) {
      if (!preview && (this.run.seconds <= 0 || !Dungeon.inDungeon())) return List.of();
      Score s = preview ? new Score(40, 60, 100, 100, 5) : this.score();
      int total = s.total();
      Config c = Config.get();
      List<String> lines = new ArrayList<>(4);
      lines.add("§eScore: " + (total >= S_PLUS ? "§a" + total + " §a(S+)" : total >= S ? "§e" + total + " §e(S)" : "§c" + total));
      if (c.breakdown) {
         lines.add("§7Secrets §f" + s.secrets + " §7Rooms §f" + s.rooms);
         lines.add("§7Skill §f" + s.skill + " §7Speed §f" + s.speed + " §7Bonus §f" + s.bonus);
      }
      int missing = c.secretsNeeded && !preview ? this.secretsMissing(s) : 0;
      if (missing > 0) lines.add("§7Secrets for 300: §b" + missing);
      return lines;
   }

   private void announce(int score) {
      Config c = Config.get();
      if (!(score == S ? c.alert270 : c.alert300)) return;
      String colour = score == S ? "§e" : "§a";
      this.bubble.show(colour + "§l" + score + " Score!", score == S ? "§fS rank reached" : "§fS+ reached");
      if (c.chatAlert) {
         int secs = this.run.seconds;
         Chat.mod(colour + score + " score §freached in §6" + (secs < 60 ? "" : secs / 60 + "m ") + secs % 60 + "s" + floorName());
      }
      if (c.alertSound) ModSounds.play("scorecalculator", SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8F, 1.0F);
      if (c.partyChat) Chat.command("pc " + score + " score reached!");
   }

   private static String floorName() {
      int floor = Dungeon.floor();
      if (floor < 0) return "";
      return " §8| " + (Dungeon.master() ? "§cM" + floor : floor > 0 ? "§aF" + floor : "§aEntrance");
   }

   private void update(Minecraft mc) {
      if (mc.getConnection() != null) readTab(this.run, mc.getConnection().getOnlinePlayers());
      readSidebar(this.run, Area.sidebarLines());
      if (this.run.seconds <= 0) return;
      int total = this.score().total();
      for (int score : new int[]{S, S_PLUS}) {
         if (total < score || this.run.announced >= score) continue;
         this.run.announced = score;
         this.announce(score);
      }
   }

   @Override
   public void init() {
      Config.get();
      this.bubble.register("Score Alerts", "scorecalc_bubble", this::isEnabled, () -> Config.get().save(), "§a§l300 Score!", "§fS+ reached", new HudPos(0.40F, 0.18F));
      TextHud.register("Dungeon Score", "scorecalc_hud", () -> Config.get().pos, new HudPos(0.01F, 0.30F), () -> this.isEnabled() && Config.get().hud,
         () -> Config.get().save(), () -> Config.get().box, () -> Config.get().opacity, this::hud);
      Guard.endTick(mc -> {
         if (this.inside != Dungeon.inDungeon()) {
            this.inside = !this.inside;
            this.run = new Run();
         }
         if (this.inside && mc.level != null && mc.level.getGameTime() % 10 == 0 && this.isEnabled()) this.update(mc);
      });
      ChatBus.listen((message, overlay) -> {
         if (!overlay && Dungeon.inDungeon()) this.onChat(PlainText.trimmed(message));
      });
   }

   public static final class Config {
      private static Config instance;
      public boolean hud = true;
      public boolean breakdown = false;
      public boolean secretsNeeded = true;
      public boolean box = true;
      public int opacity = 60;
      public HudPos pos = new HudPos(0.01F, 0.30F);
      public boolean alert270 = true;
      public boolean alert300 = true;
      public boolean partyChat = false;
      /** For when Hypixel's election page doesn't show the perk (Jerry's Perkpocalypse). */
      public boolean forcePaul = false;
      public boolean chatAlert = true;
      public boolean alertSound = true;
      public boolean spiritPet = true;
      public Bubble.Style bubble = new Bubble.Style();
      public HudPos bubblePos = new HudPos(0.40F, 0.18F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("scorecalculator", Config.class, Config::new);
            Config d = new Config();
            if (instance.pos == null) instance.pos = d.pos;
            if (instance.bubble == null) instance.bubble = d.bubble;
            if (instance.bubblePos == null) instance.bubblePos = d.bubblePos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("scorecalculator", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Score Calculator", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("HUD"));
         this.rows.add(new Toggle("Show score", () -> c.hud, v -> c.hud = v));
         this.rows.add(new Toggle("Score breakdown", () -> c.breakdown, v -> c.breakdown = v));
         this.rows.add(new Toggle("Secrets needed for 300", () -> c.secretsNeeded, v -> c.secretsNeeded = v));
         this.rows.add(new Toggle("Background box", () -> c.box, v -> c.box = v));
         this.rows.add(new Slider("Box opacity", 0, 100, 1, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Header("Score rules"));
         this.rows.add(new Toggle("Always add Paul's +10", () -> c.forcePaul, v -> c.forcePaul = v));
         this.rows.add(new Toggle("First death has a Spirit pet", () -> c.spiritPet, v -> c.spiritPet = v));
         this.rows.add(new Header("Alerts"));
         this.rows.add(new Toggle("270 alert", () -> c.alert270, v -> c.alert270 = v));
         this.rows.add(new Toggle("300 alert", () -> c.alert300, v -> c.alert300 = v));
         this.rows.add(new Toggle("Chat message (only you see it)", () -> c.chatAlert, v -> c.chatAlert = v));
         this.rows.add(new Toggle("Sound", () -> c.alertSound, v -> c.alertSound = v));
         this.rows.add(new Toggle("Also say it in party chat", () -> c.partyChat, v -> c.partyChat = v));
         Bubble.rows(this, this.rows, c.bubble);
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
