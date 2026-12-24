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
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.sounds.SoundEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Score Calculator: the dungeon score as it would be right now, from what the tab list, the sidebar and the chat say.
 * Hypixel gives up to 40 points for secrets, 60 for rooms, 100 for skill, 100 for speed, and a few bonus points.
 */
public final class ScoreCalculator extends Feature {
   public static final ScoreCalculator INSTANCE = new ScoreCalculator();
   private static final int S = 270;
   private static final int S_PLUS = 300;
   private static final Pattern COLOUR_CODE = Pattern.compile("[&§][0-9a-fk-orA-FK-OR]");
   /** Rooms on a floor while the sidebar can't tell yet. */
   private static final int USUAL_ROOMS = 36;

   public record Score(int secrets, int rooms, int skill, int speed, int bonus) {
      public int total() {
         return this.secrets + this.rooms + this.skill + this.speed + this.bonus;
      }
   }

   /** Hypixel counts the blood room a few seconds after the Watcher's last words. Waiting ends after this long either way. */
   private static final long BLOOD_MS = 8000L;
   /** Tab list and sidebar don't change at the same moment: a new room total must hold this long. */
   private static final long SETTLE_MS = 1000L;
   /** Readings (two a second) a score must hold before its alert. */
   private static final int HOLD = 3;
   private static final Logger LOG = LoggerFactory.getLogger("fluffyaddons");

   /** Everything known about one run. A new run gets a new one. */
   private static final class Run {
      // Tab list
      double secretPercent;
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
      boolean blazeDone;
      /** When the Watcher let you pass, and the completed rooms then. */
      long watcherAt;
      int watcherRooms;
      boolean bloodCounted;
      /** What Hypixel said at the end, or -1. */
      int finalScore = -1;
      // Kept, because the sidebar can miss the floor for a moment and the Entrance's rules are much easier
      int floor = -1;
      boolean master;
      int allRooms = USUAL_ROOMS;
      long unsettledAt;
      /** The highest alert reached. */
      int announced;
      /** How many readings in a row were high enough for the next alert. */
      int high;
      /** The number behind "Cleared" on the sidebar, Hypixel's own count so far. Only for the log. */
      int sidebarScore = -1;
   }

   private final Bubble bubble = new Bubble("★", () -> Config.get().bubble, () -> Config.get().bubblePos);
   private Run run = new Run();
   /** The world the run is in. Every run is a new one, also when you requeue straight from the last. */
   private Object level;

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

   /** The Mimic died near you or was charmed: counts even when nobody writes it in party chat. Works with Mimic Detection off too. */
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
               // The tab list ticks the Blaze puzzle only once its chest is opened, so players announce it.
               if (value.startsWith("[✔]") || run.blazeDone && line.startsWith("Higher Or Lower: ") && !value.startsWith("[✖]")) solved++;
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
            int open = line.indexOf('(', end);
            int close = open < 0 ? -1 : line.indexOf(')', open);
            if (close > 0) run.sidebarScore = number(line.substring(open + 1, close), run.sidebarScore);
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

   private static double percent(String text, double otherwise) {
      try {
         return Double.parseDouble(text.substring(0, text.length() - 1));
      } catch (NumberFormatException e) {
         return otherwise;
      }
   }

   private void onChat(String line) {
      if (line.toLowerCase(Locale.ROOT).contains("blaze done")) this.run.blazeDone = true;
      if (line.startsWith("Party > ")) {
         int colon = line.indexOf(": ");
         if (colon < 0) return;
         String said = line.substring(colon + 2).trim().toLowerCase(Locale.ROOT);
         this.run.mimic |= saysDead(said, "mimic");
         this.run.prince |= saysDead(said, "prince");
         this.run.bat |= saysDead(said, "bat");
      } else if (line.startsWith("A Prince falls. +1 Bonus Score")) {
         this.run.prince = true;
      } else if (line.startsWith("A Bat has been slain. +1 Bonus Score")) {
         this.run.bat = true;
      } else if (line.equals("[BOSS] The Watcher: You have proven yourself. You may pass.")) {
         this.run.watcherAt = System.currentTimeMillis();
         this.run.watcherRooms = this.run.rooms;
      } else if (line.startsWith("Team Score: ") && this.run.finalScore < 0) {
         this.finished(line);
      }
   }

   /** Whether a party message is a mod (or a player) telling that this one died: "Mimic Killed!", "[Mod] Prince dead". */
   static boolean saysDead(String said, String who) {
      // What Skytils users send.
      if (said.contains("$skytils-dungeon-score-" + who + "$")) return true;
      String s = said.endsWith("!") ? said.substring(0, said.length() - 1) : said;
      for (String dead : new String[]{" dead", " killed", " slain", " destroyed", " obliterated", " exorcised"}) {
         String end = who + dead;
         if (s.endsWith(end) && (s.length() == end.length() || s.charAt(s.length() - end.length() - 1) == ' ')) return true;
      }
      return false;
   }

   /** Everything the score was made from, so a wrong one can be explained afterwards. A few lines per run. */
   private void log(String why) {
      Run r = this.run;
      Score s = this.score();
      LOG.info("Score Calculator: {}, ours {}, sidebar {} | {}{} {} | secrets {}% ({}), rooms {} of {} ({}%), blood {}, boss {}, puzzles {}/{}, deaths {}, crypts {}, mimic {}, prince {}, bat {}, {}s, EZPZ {}",
         why, s.total(), r.sidebarScore, r.master ? "M" : "F", r.floor, s, r.secretPercent, r.secrets, r.rooms, r.allRooms, r.clearedPercent, r.bloodCounted, Dungeon.inBoss(),
         r.solved, r.puzzles, r.deaths, r.crypts, r.mimic, r.prince, r.bat, r.seconds, Mayor.hasPerk("EZPZ"));
   }

   /** "Team Score: 305 (S+)": from here on Hypixel's own number is shown. */
   private void finished(String line) {
      int from = "Team Score: ".length();
      int end = line.indexOf(' ', from);
      int real = number(end < 0 ? line.substring(from) : line.substring(from, end), -1);
      if (real < 0) return;
      Run r = this.run;
      if (this.isEnabled() && r.seconds > 0) {
         this.log("run over, Hypixel says " + real);
      }
      r.finalScore = real;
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
      return score(this.run, Dungeon.inBoss(), Config.get().spiritPet, Config.get().forcePaul || Mayor.hasPerk("EZPZ"));
   }

   /** Things that depend on when something was read, not only on what it says. */
   private static void settle(Run run, long now) {
      if (Dungeon.floor() >= 0) {
         run.floor = Dungeon.floor();
         run.master = Dungeon.master();
      }
      if (run.watcherAt > 0L && (run.rooms > run.watcherRooms || now - run.watcherAt > BLOOD_MS)) run.bloodCounted = true;
      int fits = roomsOnFloor(run.rooms, run.clearedPercent);
      if (fits == run.allRooms) {
         run.unsettledAt = 0L;
      } else if (run.unsettledAt == 0L) {
         run.unsettledAt = now;
      } else if (now - run.unsettledAt >= SETTLE_MS) {
         run.allRooms = fits;
         run.unsettledAt = 0L;
      }
   }

   /** The floor's room count that fits the sidebar's percentage. That is a whole number, so a fraction over .6 is more likely the next room. */
   static int roomsOnFloor(int completed, int clearedPercent) {
      if (completed <= 0 || clearedPercent <= 0) return USUAL_ROOMS;
      return Math.max(completed, (int)(completed * 100.0 / clearedPercent + 0.4));
   }

   private static Score score(Run run, boolean inBoss, boolean spiritPet, boolean paul) {
      int floor = Math.max(0, run.floor);
      boolean master = run.master;
      // The blood room and the boss room will count too, once you're through them.
      int rooms = run.rooms;
      if (!run.bloodCounted) rooms++;
      if (!inBoss) rooms++;
      double cleared = Math.min(1.0, rooms / (double)run.allRooms);

      // The tiny extra keeps a score of exactly 21 from being worked out as 20.999.
      int secrets = (int)Math.clamp(Math.floor(run.secretPercent / secretsNeeded(floor, master) / 100.0 * 40.0 + 1.0E-9), 0.0, 40.0);
      int lost = 10 * Math.max(0, run.puzzles - run.solved);
      if (run.deaths > 0) lost += 2 * run.deaths - (spiritPet ? 1 : 0);
      int skill = Math.clamp(20 + (int)Math.floor(cleared * 80.0) - lost, 20, 100);

      int bonus = Math.min(5, run.crypts);
      if (floor >= 6 && run.mimic) bonus += 2;
      if (run.prince) bonus++;
      if (run.bat) bonus++;
      if (paul) bonus += 10;
      int explored = (int)Math.floor(cleared * 60.0);
      int speed = speed(floor, master, run.seconds);
      return new Score(secrets, explored, skill, speed, bonus);
   }

   /** How many more secrets would bring this score to 300. 0 when there is nothing to say or secrets alone can't do it. */
   private int secretsMissing(Score now) {
      int wanted = S_PLUS - now.total() + now.secrets();
      if (now.total() >= S_PLUS || wanted > 40 || this.run.secretPercent <= 0.0) return 0;
      int onFloor = (int)Math.round(this.run.secrets * 100.0 / this.run.secretPercent);
      double forAll = Math.ceil(onFloor * secretsNeeded(Math.max(0, this.run.floor), this.run.master));
      return Math.max(0, (int)Math.ceil(wanted / 40.0 * forAll) - this.run.secrets);
   }

   // ---------------------------------------------------------------- telling you

   private List<String> hud(boolean preview) {
      if (!preview && (this.run.seconds <= 0 || this.run.floor < 0 || !Dungeon.inDungeon())) return List.of();
      boolean over = !preview && this.run.finalScore >= 0;
      Score s = preview ? new Score(40, 60, 100, 100, 5) : this.score();
      int total = over ? this.run.finalScore : s.total();
      Config c = Config.get();
      List<String> lines = new ArrayList<>(4);
      lines.add("§eScore: " + (total >= S_PLUS ? "§a" + total + " §a(S+)" : total >= S ? "§e" + total + " §e(S)" : "§c" + total));
      if (c.breakdown && !over) {
         lines.add("§7Secrets §f" + s.secrets + " §7Rooms §f" + s.rooms);
         lines.add("§7Skill §f" + s.skill + " §7Speed §f" + s.speed + " §7Bonus §f" + s.bonus);
      }
      int missing = c.secretsNeeded && !preview && !over ? this.secretsMissing(s) : 0;
      if (missing > 0) lines.add("§7Secrets for 300: §b" + missing);
      return lines;
   }

   private void announce(int score) {
      Config c = Config.get();
      if (!(score == S ? c.alert270 : c.alert300)) return;
      String colour = score == S ? "§e" : "§a";
      String screen = (score == S ? c.screen270 : c.screen300).replace('&', '§').trim();
      if (!Skyblock.strip(screen).isBlank()) this.bubble.show(screen, score == S ? "§fS rank reached" : "§fS+ reached");
      if (c.chatAlert) {
         int secs = this.run.seconds;
         Chat.mod(colour + score + " score §freached in §6" + (secs < 60 ? "" : secs / 60 + "m ") + secs % 60 + "s" + floorName());
      }
      if (c.alertSound) ModSounds.play("scorecalculator", SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8F, 1.0F);
      String party = partyText(score == S ? c.partyText270 : c.partyText300);
      if ((score == S ? c.party270 : c.party300) && !party.isEmpty()) Chat.command("pc " + party);
   }

   /** Party chat takes no colours, and Hypixel kicks for a § in a message. */
   static String partyText(String text) {
      return COLOUR_CODE.matcher(text).replaceAll("").replace("§", "").trim();
   }

   private String floorName() {
      int floor = this.run.floor;
      return " §8| " + (this.run.master ? "§cM" + floor : floor > 0 ? "§aF" + floor : "§aEntrance");
   }

   private void update(Minecraft mc) {
      if (mc.getConnection() != null) readTab(this.run, mc.getConnection().getOnlinePlayers());
      readSidebar(this.run, Area.sidebarLines());
      settle(this.run, System.currentTimeMillis());
      if (this.run.seconds <= 0 || this.run.floor < 0 || this.run.finalScore >= 0) return;
      int total = this.score().total();
      int next = this.run.announced < S ? S : S_PLUS;
      if (this.run.announced >= S_PLUS || total < next) {
         this.run.high = 0;
         return;
      }
      // Tab list and sidebar change one after the other, so a single high reading doesn't count yet.
      if (++this.run.high < HOLD) return;
      for (int score : new int[]{S, S_PLUS}) {
         if (total < score || this.run.announced >= score) continue;
         this.run.announced = score;
         this.log(score + " reached");
         this.announce(score);
      }
      this.run.high = 0;
   }

   @Override
   public void init() {
      Config.get();
      this.bubble.register("Score Alerts", "scorecalc_bubble", this::isEnabled, () -> Config.get().save(), "§a§l300 Score!", "§fS+ reached", new HudPos(0.40F, 0.18F));
      TextHud.register("Dungeon Score", "scorecalc_hud", () -> Config.get().pos, new HudPos(0.01F, 0.30F), () -> this.isEnabled() && Config.get().hud,
         () -> Config.get().save(), () -> Config.get().box, () -> Config.get().opacity, this::hud);
      Guard.endTick(mc -> {
         if (mc.level != null && mc.level != this.level) {
            this.level = mc.level;
            this.run = new Run();
         }
         if (mc.level != null && mc.level.getGameTime() % 10 == 0 && this.isEnabled() && Dungeon.inDungeon()) this.update(mc);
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
      /** Older versions: one party switch for both scores. */
      public boolean partyChat = false;
      public Boolean party270;
      public Boolean party300;
      public String screen270 = "&e&l270 Score!";
      public String screen300 = "&a&l300 Score!";
      public String partyText270 = "270 score reached!";
      public String partyText300 = "300 score reached!";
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
            if (instance.party270 == null) instance.party270 = instance.partyChat;
            if (instance.party300 == null) instance.party300 = instance.partyChat;
            if (instance.screen270 == null) instance.screen270 = d.screen270;
            if (instance.screen300 == null) instance.screen300 = d.screen300;
            if (instance.partyText270 == null) instance.partyText270 = d.partyText270;
            if (instance.partyText300 == null) instance.partyText300 = d.partyText300;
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
         this.rows.add(new Header("At 270 score"));
         this.rows.add(new Toggle("270 alert", () -> c.alert270, v -> c.alert270 = v));
         this.rows.add(new TextInput("Text on screen", "&e&l270 Score!", 60, () -> c.screen270, v -> c.screen270 = v));
         this.rows.add(new Toggle("Send to party chat", () -> c.party270, v -> c.party270 = v));
         this.rows.add(new TextInput("Party message", "270 score reached!", 100, () -> c.partyText270, v -> c.partyText270 = v));
         this.rows.add(new Header("At 300 score"));
         this.rows.add(new Toggle("300 alert", () -> c.alert300, v -> c.alert300 = v));
         this.rows.add(new TextInput("Text on screen", "&a&l300 Score!", 60, () -> c.screen300, v -> c.screen300 = v));
         this.rows.add(new Toggle("Send to party chat", () -> c.party300, v -> c.party300 = v));
         this.rows.add(new TextInput("Party message", "300 score reached!", 100, () -> c.partyText300, v -> c.partyText300 = v));
         this.rows.add(new Header("Both alerts"));
         this.rows.add(new Toggle("Chat message (only you see it)", () -> c.chatAlert, v -> c.chatAlert = v));
         this.rows.add(new Toggle("Sound", () -> c.alertSound, v -> c.alertSound = v));
         Bubble.rows(this, this.rows, c.bubble);
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
