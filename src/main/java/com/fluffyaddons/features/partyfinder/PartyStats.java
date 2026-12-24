package com.fluffyaddons.features.partyfinder;

import com.fluffyaddons.core.util.ProfileLookup;
import com.fluffyaddons.features.profileviewer.PvLevels;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

/**
 * Dungeon stats of Party Finder members. A lookup costs the server several Hypixel requests, so only the party the mouse
 * rests on is looked up, two players at a time, and answers are kept for ten minutes. Players who join your party
 * ({@link PartyJoinProfile}) go first. Main thread only, apart from the parsing.
 */
final class PartyStats {
   private static final long REST_MS = 450;
   private static final long KEEP_MS = 600_000;
   private static final long PAUSE_MS = 60_000;
   private static final int AT_ONCE = 2;

   /** pbs: best S+ seconds of floors 0-7, then of master floors 0-7 (0 = none); sTimes: the same for S; runs: times each of those floors was completed.
    * clazz: the class they have selected, or empty; classLevels in the order of PartyFinderHelper.CLASSES.
    * armor and inventory: Hypixel's packed items, empty if their inventory API is off. Unpacked only when shown.
    */
   record Stats(int cata, double secrets, double perRun, int mp, int[] pbs, int[] sTimes, int[] runs, String armor, String inventory, String clazz, int[] classLevels) {
   }

   /** stats is null while loading and after a failure. */
   private record Entry(Stats stats, boolean loading, long until) {
   }

   private static final Map<String, Entry> KNOWN = new HashMap<>();
   private static final ArrayDeque<String> WAITING = new ArrayDeque<>();
   private static final ArrayDeque<String> JOINED = new ArrayDeque<>();
   private static final Map<String, List<Consumer<Stats>>> ASKED = new HashMap<>();
   private static int running;
   private static long pausedUntil;
   private static String resting = "";
   private static long restingSince;

   private PartyStats() {
   }

   /** Call every frame while the mouse is on a party. */
   static void want(PartyFinderHelper.Party p) {
      long now = System.currentTimeMillis();
      if (!p.leader().equals(resting)) {
         resting = p.leader();
         restingSince = now;
         WAITING.clear();
         return;
      }
      if (now - restingSince < REST_MS || now < pausedUntil) {
         return;
      }
      for (PartyFinderHelper.Member m : p.members()) {
         String key = m.name().toLowerCase(Locale.ROOT);
         Entry e = KNOWN.get(key);
         if (!m.clazz().isEmpty() && (e == null || !e.loading() && now > e.until()) && !WAITING.contains(key)) {
            WAITING.add(key);
         }
      }
      next();
   }

   /** Stats of one player, ahead of the hovered party. Answers null when they can't be read. */
   static void lookup(String player, Consumer<Stats> done) {
      String key = player.toLowerCase(Locale.ROOT);
      long now = System.currentTimeMillis();
      Entry e = KNOWN.get(key);
      boolean loading = e != null && e.loading();
      if (e != null && !loading && now <= e.until() || !loading && now < pausedUntil) {
         done.accept(e == null ? null : e.stats());
         return;
      }
      ASKED.computeIfAbsent(key, k -> new ArrayList<>()).add(done);
      if (!loading && !JOINED.contains(key)) {
         WAITING.remove(key);
         JOINED.add(key);
      }
      next();
   }

   private static void answer(String key, Stats stats) {
      List<Consumer<Stats>> asked = ASKED.remove(key);
      if (asked != null) {
         asked.forEach(c -> c.accept(stats));
      }
   }

   private static void next() {
      while (running < AT_ONCE && !(JOINED.isEmpty() && WAITING.isEmpty()) && System.currentTimeMillis() >= pausedUntil) {
         String name = JOINED.isEmpty() ? WAITING.poll() : JOINED.poll();
         running++;
         if (KNOWN.size() > 200) {
            KNOWN.values().removeIf(e -> !e.loading());
         }
         KNOWN.put(name, new Entry(null, true, 0));
         ProfileLookup.get(name).whenComplete((res, err) -> {
            Stats s = null;
            boolean busy = false;
            try {
               if (err == null) {
                  busy = res.statusCode() == 429 || res.statusCode() >= 500;
                  s = parse(res.body());
               }
            } catch (RuntimeException ignored) {
               // Not a profile: shown as "no stats".
            }
            Stats got = s;
            boolean pause = busy;
            Minecraft.getInstance().execute(() -> {
               running--;
               long now = System.currentTimeMillis();
               if (pause) {
                  pausedUntil = now + PAUSE_MS;
                  WAITING.clear();
               }
               KNOWN.put(name, new Entry(got, false, now + (got == null ? PAUSE_MS : KEEP_MS)));
               answer(name, got);
               while (pause && !JOINED.isEmpty()) {
                  answer(JOINED.poll(), null);
               }
               next();
            });
         });
      }
   }

   private static double num(JsonObject o, String... path) {
      JsonElement e = o;
      for (String k : path) {
         e = e != null && e.isJsonObject() ? e.getAsJsonObject().get(k) : null;
      }
      return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : 0.0;
   }

   private static String items(JsonObject mem, String bag) {
      JsonElement e = mem;
      for (String k : new String[]{"inventory", bag, "data"}) {
         e = e != null && e.isJsonObject() ? e.getAsJsonObject().get(k) : null;
      }
      return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
   }

   private static Stats parse(String body) {
      JsonObject o = JsonParser.parseString(body).getAsJsonObject();
      if (!o.has("ok") || !o.get("ok").getAsBoolean()) {
         return null;
      }
      JsonObject mem = null;
      for (JsonElement e : o.getAsJsonArray("profiles")) {
         JsonObject p = e.getAsJsonObject();
         boolean selected = p.has("selected") && p.get("selected").getAsBoolean();
         if ((mem == null || selected) && p.has("member") && p.get("member").isJsonObject()) {
            mem = p.getAsJsonObject("member");
         }
      }
      if (mem == null) {
         return null;
      }
      String[] types = {"catacombs", "master_catacombs"};
      int[] pbs = new int[16];
      int[] sTimes = new int[16];
      int[] comps = new int[16];
      double runs = 0;
      for (int t = 0; t < 2; t++) {
         for (int f = 0; f < 8; f++) {
            comps[t * 8 + f] = (int)num(mem, "dungeons", "dungeon_types", types[t], "tier_completions", String.valueOf(f));
            runs += comps[t * 8 + f];
            pbs[t * 8 + f] = (int)(num(mem, "dungeons", "dungeon_types", types[t], "fastest_time_s_plus", String.valueOf(f)) / 1000.0);
            sTimes[t * 8 + f] = (int)(num(mem, "dungeons", "dungeon_types", types[t], "fastest_time_s", String.valueOf(f)) / 1000.0);
         }
      }
      int[] classLevels = new int[PartyFinderHelper.CLASSES.length];
      for (int i = 0; i < classLevels.length; i++) {
         classLevels[i] = (int)PvLevels.level(num(mem, "dungeons", "player_classes", PartyFinderHelper.CLASSES[i].toLowerCase(Locale.ROOT), "experience"), PvLevels.DUNGEON, 50, 0);
      }
      JsonElement picked = mem.has("dungeons") && mem.get("dungeons").isJsonObject() ? mem.getAsJsonObject("dungeons").get("selected_dungeon_class") : null;
      int clazz = picked != null && picked.isJsonPrimitive() ? PartyFinderHelper.classIndex(picked.getAsString()) : -1;
      double secrets = num(mem, "dungeons", "secrets");
      int cata = (int)PvLevels.level(num(mem, "dungeons", "dungeon_types", "catacombs", "experience"), PvLevels.DUNGEON, 99, 200_000_000L);
      return new Stats(cata, secrets, runs == 0 ? 0 : secrets / runs, (int)num(mem, "accessory_bag_storage", "highest_magical_power"), pbs, sTimes, comps, items(mem, "inv_armor"), items(mem, "inv_contents"),
         clazz < 0 ? "" : PartyFinderHelper.CLASSES[clazz], classLevels);
   }

   /** "C52 80.1k (12.4) MP 1650 5:12" in colours; the last one is the S+ PB on that floor. */
   static String line(String name, boolean master, int floor) {
      Entry e = KNOWN.get(name.toLowerCase(Locale.ROOT));
      if (e == null || e.loading()) {
         return System.currentTimeMillis() < pausedUntil ? "§8Stats busy, try again soon" : "§8Loading...";
      }
      Stats s = e.stats();
      if (s == null) {
         return "§8No stats";
      }
      String secrets = s.secrets() >= 1000 ? String.format(Locale.ROOT, "%.1fk", s.secrets() / 1000.0) : String.valueOf((int)s.secrets());
      int pb = floor < 0 ? 0 : s.pbs()[(master ? 8 : 0) + floor];
      return "§7C§b" + s.cata() + " §a" + secrets + " §8(§a" + String.format(Locale.ROOT, "%.1f", s.perRun()) + "§8) §7MP §d" + s.mp()
         + (pb > 0 ? " §e" + pb / 60 + ":" + String.format(Locale.ROOT, "%02d", pb % 60) : " §8no S+");
   }
}
