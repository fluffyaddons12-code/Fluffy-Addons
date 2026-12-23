package com.fluffyaddons.features.dungeons;

import com.fluffyaddons.core.Api;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.F7;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.Http;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Ticks;
import com.fluffyaddons.features.dungeons.rooms.DungeonRooms;
import com.fluffyaddons.features.dungeons.rooms.Floorplan;
import com.fluffyaddons.features.dungeons.rooms.MapPlayer;
import com.fluffyaddons.features.dungeons.rooms.Room;
import com.fluffyaddons.features.dungeons.rooms.RoomType;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

/**
 * Dungeon Recap: who cleared which room, your best time per room and how much of the run was lost to lag, shown in chat
 * when the run ends. Rooms and teammates come from the Dungeon Map's scanner. The map doesn't say who cleared a room,
 * so it goes to whoever spent the most time in it before its checkmark, and to anyone who was there for a good part of
 * that time. Secrets are each player's total from Hypixel at the end of the run minus their total at its start.
 */
public final class DungeonRecap extends Feature {
   public static final DungeonRecap INSTANCE = new DungeonRecap();
   private static final String ID = "dungeonrecap";
   private static final Pattern START = Pattern.compile("^\\[NPC] Mort: (?:Here, I found this map when I first entered the dungeon\\.|Right-click the Orb for spells, and Left-click \\(or Drop\\) to use your Ultimate!)$");
   private static final Pattern END = Pattern.compile("^\\s*(?:> EXTRA STATS <|☠ Defeated .+ in 0?[\\dhms ]+?\\s*(?:\\(NEW RECORD!\\))?)$");
   /** Part of the longest stay in a room that counts as having helped clear it. */
   private static final double HELPED = 0.3;
   private static final int EVERY = 2;
   /** A gap this long between two of your own game ticks is a freeze. */
   private static final long FREEZE_MS = 250L;

   private record Clear(String room, long ms, List<String> by) {
   }

   private record Beaten(String room, long ms, long before) {
   }

   private static final class Run {
      String floor = "";
      String me = "";
      /** 0 until the run starts. */
      long startMs;
      long startTicks;
      long endMs;
      long endTicks;
      long frozenMs;
      final List<Clear> clears = new ArrayList<>();
      final Map<String, Beaten> beaten = new LinkedHashMap<>();
      /** Name to class of everyone seen in this run. */
      final Map<String, String> team = new LinkedHashMap<>();
      /** Total secrets by lower case name; null until the server answered. */
      Map<String, Integer> secretsBefore;
      Map<String, Integer> secretsAfter;
      boolean secretsAsked;

      /** Secrets found in this run, or -1 if unknown. */
      int secrets(String name) {
         String k = name.toLowerCase(Locale.ROOT);
         Integer a = this.secretsBefore == null ? null : this.secretsBefore.get(k);
         Integer b = this.secretsAfter == null ? null : this.secretsAfter.get(k);
         return a == null || b == null ? -1 : Math.max(0, b - a);
      }
   }

   private Run run = new Run();
   private Run last;
   private ClientLevel level;
   private int ticks;
   private long sampledAt;
   private long tickAt;
   private boolean dirty;

   private DungeonRecap() {
      super(ID, "Dungeon Recap", "After each run: who cleared which room, everyone's secrets, your new best room times and the time lost to lag", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "☰";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD43B;
   }

   @Override
   public void init() {
      Guard.endTick(this::tick);
      ChatBus.listen((msg, overlay) -> {
         if (overlay || !this.isEnabled() || !Dungeon.inDungeon()) {
            return;
         }
         String s = PlainText.of(msg);
         if (this.run.startMs == 0L) {
            if (START.matcher(s.trim()).matches()) {
               this.run.startMs = System.currentTimeMillis();
               this.run.startTicks = F7.serverTicks();
               this.askBefore(this.run);
            }
         } else if (this.run.endMs == 0L && END.matcher(s).matches()) {
            this.end();
         }
      });
   }

   // ---------------------------------------------------------------- following the run

   private void tick(Minecraft mc) {
      if (mc.level != this.level) {
         this.level = mc.level;
         this.run = new Run();
         this.sampledAt = this.tickAt = 0L;
         this.saveBests();
         return;
      }
      if (mc.player == null || !this.isEnabled() || this.run.endMs != 0L || !Dungeon.inDungeon()) {
         this.sampledAt = this.tickAt = 0L;
         return;
      }
      long now = System.currentTimeMillis();
      if (this.tickAt != 0L && this.run.startMs != 0L && now - this.tickAt >= FREEZE_MS) {
         this.run.frozenMs += now - this.tickAt - 50L;
      }
      this.tickAt = now;
      if (++this.ticks % EVERY != 0) {
         return;
      }
      if (Dungeon.inBoss()) {
         this.sampledAt = 0L;
         return;
      }
      if (this.sampledAt != 0L) {
         this.sample(now - this.sampledAt);
      }
      this.sampledAt = now;
      if (this.ticks % 10 == 0) {
         this.run.me = mc.player.getGameProfile().name();
         this.checkRooms();
      }
   }

   private static boolean cleared(Room r) {
      return r.state.isCleared();
   }

   private void sample(long ms) {
      for (MapPlayer m : DungeonRooms.players()) {
         if (m.dead) {
            continue;
         }
         Room r = m.room();
         if (r != null && !r.clearCounted && !cleared(r)) {
            r.timeIn.merge(m.name, ms, Long::sum);
         }
      }
   }

   private void checkRooms() {
      for (MapPlayer m : DungeonRooms.players()) {
         this.run.team.put(m.name, m.clazz);
      }
      for (Room r : Floorplan.rooms()) {
         // A room the scanner can't name yet waits until it can.
         if (r.clearCounted || !cleared(r) || !r.identified()) {
            continue;
         }
         r.clearCounted = true;
         if (r.info.type() == RoomType.ENTRANCE || r.info.type() == RoomType.FAIRY || r.timeIn.isEmpty()) {
            continue;
         }
         this.count(r);
      }
   }

   private void count(Room r) {
      long longest = Math.max(1L, Collections.max(r.timeIn.values()));
      List<Map.Entry<String, Long>> stays = new ArrayList<>(r.timeIn.entrySet());
      stays.sort(Map.Entry.<String, Long>comparingByValue().reversed());
      List<String> by = new ArrayList<>();
      for (Map.Entry<String, Long> e : stays) {
         if (e.getValue() >= longest * HELPED) {
            by.add(e.getKey());
         }
      }
      this.run.clears.add(new Clear(r.name(), longest, by));
      if (!by.contains(this.run.me)) {
         return;
      }
      boolean alone = by.size() == 1;
      long before = 0L;
      boolean best = false;
      if (alone || !Opts.b(ID, "aloneOnly", false)) {
         Best b = Bests.get().rooms.computeIfAbsent(r.name(), k -> new Best());
         before = b.ms;
         best = b.ms == 0L || longest < b.ms;
         if (best) {
            b.ms = longest;
         }
         b.type = r.info.type().name();
         b.clears++;
         this.dirty = true;
      }
      // The first time in a room is a record too, but not one worth announcing.
      boolean beaten = best && before > 0L;
      if (beaten) {
         this.run.beaten.put(r.name(), new Beaten(r.name(), longest, before));
      }
      if (Opts.b(ID, "eachRoom", false) || beaten && Opts.b(ID, "announceBest", true)) {
         Chat.mod("§e" + r.name() + " §7cleared in §f" + time(longest)
            + (beaten ? " §6§lNEW BEST §7(was " + time(before) + ")" : before > 0L ? " §7(best " + time(before) + ")" : ""));
      }
   }

   private void end() {
      // The last checkmark can come in together with the end of the run.
      this.checkRooms();
      Run r = this.run;
      r.endMs = System.currentTimeMillis();
      r.endTicks = F7.serverTicks();
      r.floor = floorName();
      this.last = r;
      this.saveBests();
      // After Hypixel's own summary, and once it had a moment to count the last secrets.
      Ticks.later(40, () -> {
         Runnable show = () -> {
            if (Opts.b(ID, "atEnd", true)) {
               this.print(r);
            }
         };
         if (r.secretsBefore == null) {
            show.run();
            return;
         }
         askSecrets(r.secretsBefore.keySet(), got -> {
            r.secretsAfter = got;
            show.run();
         });
      });
   }

   /** A little after the start, so the tab list has everyone. */
   private void askBefore(Run r) {
      if (!Opts.b(ID, "secrets", true)) {
         return;
      }
      r.secretsAsked = true;
      Ticks.later(40, () -> {
         List<String> names = new ArrayList<>();
         for (Dungeon.Teammate t : Dungeon.teammates()) {
            names.add(t.name());
         }
         if (r == this.run && !names.isEmpty()) {
            askSecrets(names, got -> r.secretsBefore = got);
         }
      });
   }

   /** Everyone's total secrets in one request. Answers on the main thread, with null when that failed. */
   private static void askSecrets(Collection<String> names, Consumer<Map<String, Integer>> done) {
      String list = String.join(",", names.stream().map(n -> n.toLowerCase(Locale.ROOT)).limit(5).toList());
      Http.CLIENT.sendAsync(Api.get("/v1/secrets?names=" + list).timeout(Duration.ofSeconds(6)).build(), HttpResponse.BodyHandlers.ofString())
         .thenApply(res -> {
            JsonObject o = res.statusCode() == 200 ? JsonParser.parseString(res.body()).getAsJsonObject().getAsJsonObject("secrets") : null;
            if (o == null || o.isEmpty()) {
               return null;
            }
            Map<String, Integer> out = new HashMap<>();
            for (Map.Entry<String, JsonElement> e : o.entrySet()) {
               out.put(e.getKey(), e.getValue().getAsInt());
            }
            return out;
         })
         .exceptionally(err -> null)
         .thenAccept(got -> Minecraft.getInstance().execute(() -> done.accept(got)));
   }

   private static String floorName() {
      int f = Dungeon.floor();
      return f < 0 ? "" : f == 0 ? "Entrance" : (Dungeon.master() ? "M" : "F") + f;
   }

   private void saveBests() {
      if (this.dirty) {
         this.dirty = false;
         JsonConfig.save("dungeonrecap", Bests.get());
      }
   }

   // ---------------------------------------------------------------- showing it

   /** /fluffy recap: the run so far, or the last one. */
   public void command() {
      if (!this.isEnabled()) {
         Chat.mod("§7Turn on §fDungeon Recap §7first.");
      } else if (this.run.startMs != 0L && this.run.endMs == 0L) {
         this.run.floor = floorName();
         this.print(this.run);
      } else if (this.last != null) {
         this.print(this.last);
      } else {
         Chat.mod("§7No dungeon run to show yet.");
      }
   }

   /** /fluffy roomtimes: opened a tick later, because the chat closes after the command. */
   public void openTimes() {
      Ticks.later(1, () -> Minecraft.getInstance().gui.setScreen(new TimesScreen(null)));
   }

   private void print(Run r) {
      for (Component c : lines(r)) {
         Chat.local(c);
      }
   }

   private static List<Component> lines(Run r) {
      List<Component> out = new ArrayList<>();
      long end = r.endMs != 0L ? r.endMs : System.currentTimeMillis();
      long ms = end - r.startMs;
      out.add(Component.literal("§d§lDungeon Recap §8» §f" + (r.floor.isEmpty() ? "" : r.floor + " §7in §f") + time(ms) + " §8| §f" + r.clears.size() + " §7rooms cleared"));

      Map<String, List<Clear>> byPlayer = new HashMap<>();
      for (String n : r.team.keySet()) {
         byPlayer.put(n, new ArrayList<>());
      }
      for (Clear c : r.clears) {
         for (String n : c.by()) {
            byPlayer.computeIfAbsent(n, k -> new ArrayList<>()).add(c);
         }
      }
      List<Map.Entry<String, List<Clear>>> order = new ArrayList<>(byPlayer.entrySet());
      order.sort((a, b) -> {
         int d = b.getValue().size() - a.getValue().size();
         return d != 0 ? d : Long.compare(alone(b.getValue()), alone(a.getValue()));
      });
      for (Map.Entry<String, List<Clear>> e : order) {
         out.add(player(r, e.getKey(), e.getValue()));
      }

      if (r.secretsAsked && r.endMs != 0L && (r.secretsBefore == null || r.secretsAfter == null)) {
         out.add(Component.literal(" §7Secrets couldn't be loaded for this run"));
      }
      if (!r.beaten.isEmpty()) {
         StringBuilder sb = new StringBuilder(" §6New best times: ");
         String sep = "";
         for (Beaten b : r.beaten.values()) {
            sb.append(sep).append("§e").append(b.room()).append(" §f").append(time(b.ms())).append(" §7(was ").append(time(b.before())).append(")");
            sep = "§7, ";
         }
         out.add(Component.literal(sb.toString()));
      }
      long serverTicks = (r.endMs != 0L ? r.endTicks : F7.serverTicks()) - r.startTicks;
      if (Opts.b(ID, "lag", true) && ms > 0L && serverTicks > 0L) {
         long lost = Math.max(0L, ms - serverTicks * 50L);
         String col = lost * 100 < ms * 2 ? "§a" : lost * 100 < ms * 6 ? "§e" : "§c";
         MutableComponent c = Component.literal(" §7Lost to server lag: " + col + time(lost) + " §7(" + String.format(Locale.ROOT, "%.1f%%", lost * 100.0 / ms) + ")"
            + (r.frozenMs >= 1000L ? " §8| §7Your game froze for §c" + time(r.frozenMs) : ""));
         out.add(hover(c, "§7The run took §f" + time(ms) + "§7.\n§7Without server lag: §f" + time(ms - lost)));
      }
      return out;
   }

   private static long alone(List<Clear> l) {
      return l.stream().filter(c -> c.by().size() == 1).count();
   }

   private static Component player(Run r, String name, List<Clear> clears) {
      int n = clears.size();
      long alone = alone(clears);
      MutableComponent line = Component.literal(" ");
      line.append(Component.literal(name).withColor(Dungeon.classColor(r.team.get(name)) & 0xFFFFFF));
      line.append(Component.literal(" §f" + n + (n == 1 ? " room" : " rooms")
         + (n == 0 ? "" : alone == n ? " §7(all alone)" : alone == 0 ? " §7(all shared)" : " §7(" + alone + " alone, " + (n - alone) + " shared)")));
      int secrets = r.secrets(name);
      if (secrets >= 0) {
         line.append(Component.literal(" §8| §b" + secrets + (secrets == 1 ? " secret" : " secrets")));
      }
      if (n == 0) {
         return line;
      }
      StringBuilder sb = new StringBuilder("§f").append(name).append("'s rooms");
      for (Clear c : clears) {
         sb.append("\n§e").append(c.room()).append(" §f").append(time(c.ms()));
         if (c.by().size() > 1) {
            List<String> others = new ArrayList<>(c.by());
            others.remove(name);
            sb.append(" §8with ").append(String.join(", ", others));
         }
      }
      return hover(line, sb.toString());
   }

   private static Component hover(MutableComponent c, String text) {
      return c.withStyle(s -> s.withHoverEvent(new HoverEvent.ShowText(Component.literal(text))));
   }

   /** 8.4s, 1m 05s. */
   static String time(long ms) {
      if (ms < 59950L) {
         return String.format(Locale.ROOT, "%.1fs", ms / 1000.0);
      }
      long s = Math.round(ms / 1000.0);
      return s / 60 + "m " + String.format(Locale.ROOT, "%02d", s % 60) + "s";
   }

   private void example() {
      Run r = new Run();
      String me = Minecraft.getInstance().getUser().getName();
      r.floor = "F7";
      r.me = me;
      r.startMs = 1L;
      r.endMs = 312_501L;
      r.endTicks = 6082L;
      r.team.put(me, "Mage");
      r.team.put("Teammate", "Archer");
      r.clears.add(new Clear("Water Board", 21_300L, List.of(me)));
      r.clears.add(new Clear("Market", 14_800L, List.of("Teammate", me)));
      r.clears.add(new Clear("Museum", 32_100L, List.of("Teammate")));
      r.beaten.put("Water Board", new Beaten("Water Board", 21_300L, 25_600L));
      r.secretsBefore = Map.of(me.toLowerCase(Locale.ROOT), 0, "teammate", 0);
      r.secretsAfter = Map.of(me.toLowerCase(Locale.ROOT), 12, "teammate", 9);
      this.print(r);
   }

   // ---------------------------------------------------------------- best times & settings

   public static final class Best {
      /** 0 while there is none. */
      public long ms;
      public int clears;
      public String type = "NORMAL";
   }

   public static final class Bests {
      private static Bests instance;
      public Map<String, Best> rooms = new TreeMap<>();

      static Bests get() {
         if (instance == null) {
            instance = JsonConfig.load("dungeonrecap", Bests.class, Bests::new);
            if (instance.rooms == null) {
               instance.rooms = new TreeMap<>();
            }
         }
         return instance;
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .toggle("atEnd", "Recap in chat after a run", true)
         .toggle("secrets", "Everyone's secrets", true)
         .toggle("lag", "Time lost to lag", true)
         .toggle("announceBest", "Tell me when I beat a room's best time", true)
         .toggle("eachRoom", "Tell me my time for every room", false)
         .toggle("aloneOnly", "Best times: only rooms done alone", false)
         .button("Best room times", "Open", () -> Minecraft.getInstance().gui.setScreen(new TimesScreen(s)))
         .button("Example recap in chat", "Show", this::example));
   }

   /** Your best time in every room, by kind of room. */
   static final class TimesScreen extends FluffyScreen {
      private static final String[][] KINDS = {{"PUZZLE", "Puzzles"}, {"NORMAL", "Rooms"}, {"RARE", "Rare rooms"},
         {"CHAMPION", "Miniboss rooms"}, {"TRAP", "Trap"}, {"BLOOD", "Blood"}};

      TimesScreen(Screen parent) {
         super("Best Room Times", parent);
      }

      @Override
      protected void buildRows() {
         for (String[] kind : KINDS) {
            boolean head = false;
            for (Map.Entry<String, Best> e : Bests.get().rooms.entrySet()) {
               Best b = e.getValue();
               if (b.ms <= 0L || !kind[0].equals(b.type)) {
                  continue;
               }
               if (!head) {
                  head = true;
                  this.rows.add(new Header(kind[1]));
               }
               String v = time(b.ms) + "  (" + b.clears + (b.clears == 1 ? " clear)" : " clears)");
               this.rows.add(new Row(e.getKey()) {
                  @Override
                  protected String value() {
                     return v;
                  }
               });
            }
         }
         if (this.rows.isEmpty()) {
            this.rows.add(new Header("No times yet, clear a room first"));
         }
      }
   }
}
