package com.fluffyaddons.features.diana;

import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.tunnelmaps.Area;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;

/**
 * The numbers behind the Diana trackers: drops, coins, mobs, burrows and crown coins, kept three times over (this
 * session, this Diana event, all time) in diana_stats.json. Counts while at least one tracker is on and you do Diana.
 */
final class DianaStats {
   static final String[] VIEWS = {"Session", "Event", "Total"};

   static final class Stats {
      Map<String, Long> items = new LinkedHashMap<>();
      Map<String, Integer> mobs = new HashMap<>();
      /** Mobs dug since the last one of each rare mob. */
      Map<String, Integer> since = new HashMap<>();
      /** The part of items, and the rare mobs, that came from loot share. */
      Map<String, Long> shared = new HashMap<>();
      Map<String, Integer> sharedMobs = new HashMap<>();
      long burrows;
      long digCoins;
      long scavengerCoins;
      long profitMs;
      long mobsMs;
      long crownCoins;
      long crownDug;
      long crownMs;
      int crownsMaxed;

      void fix() {
         if (this.items == null) this.items = new LinkedHashMap<>();
         if (this.mobs == null) this.mobs = new HashMap<>();
         if (this.since == null) this.since = new HashMap<>();
         if (this.shared == null) this.shared = new HashMap<>();
         if (this.sharedMobs == null) this.sharedMobs = new HashMap<>();
      }

      boolean empty() {
         return this.burrows == 0L && this.items.isEmpty() && this.mobs.isEmpty() && this.sharedMobs.isEmpty();
      }
   }

   static final class Data {
      Stats[] stats = {new Stats(), new Stats(), new Stats()};
      /** Which SkyBlock mayor term the event numbers belong to. */
      long term;
      Map<String, Integer> view = new HashMap<>();
      String crownUuid = "";
      long crownLast = -1L;
      /** Earlier Diana events, newest first. */
      List<Past> past = new ArrayList<>();
      /** Mobs since the last drop, by item: the ones you dug out, and the ones you had loot share on. */
      Map<String, Integer> dropSince = new HashMap<>();
      Map<String, Integer> sharedSince = new HashMap<>();
      /** Highest Magic Find a drop came with. */
      Map<String, Integer> magicFind = new HashMap<>();
      String lastFind = "";
      int lastFindAmount;
      /** Fastest kill of each rare mob, in milliseconds. */
      Map<String, Long> killTimes = new HashMap<>();
      /** All kill times added up and how many, for the average. */
      Map<String, Long> killSums = new HashMap<>();
      Map<String, Integer> killCounts = new HashMap<>();
   }

   static final class Past {
      long term;
      Stats stats;
   }

   /** The drops worth counting towards, and the mob that has them. */
   static final Map<String, Diana.Mob> CHASED = new LinkedHashMap<>();
   private static final int MAX_PAST = 40;

   static {
      CHASED.put("ULTIMATE_CHIMERA;1", Diana.Mob.INQUISITOR);
      CHASED.put("SHIMMERING_WOOL", Diana.Mob.KING);
      CHASED.put("MANTI_CORE", Diana.Mob.MANTICORE);
      CHASED.put("FATEFUL_STINGER", Diana.Mob.MANTICORE);
      CHASED.put("BRAIN_FOOD", Diana.Mob.SPHINX);
      CHASED.put("LOOTING_NEW;7", Diana.Mob.SPHINX);
      CHASED.put("MINOS_RELIC", Diana.Mob.CHAMPION);
      CHASED.put("DAEDALUS_STICK", Diana.Mob.MINOTAUR);
   }

   /** Diana's drops by the name chat and sacks use. QUIET ones never get a drop message. */
   private static final Map<String, String> CHAT = new HashMap<>();
   private static final Map<String, String> QUIET = Map.of(
      "ancient claw", "ANCIENT_CLAW", "enchanted ancient claw", "ENCHANTED_ANCIENT_CLAW",
      "enchanted gold", "ENCHANTED_GOLD", "enchanted gold ingot", "ENCHANTED_GOLD",
      "enchanted iron", "ENCHANTED_IRON", "enchanted iron ingot", "ENCHANTED_IRON");
   private static final Map<String, String> LABELS = new HashMap<>();

   static {
      drop("GRIFFIN_FEATHER", "Griffin Feather");
      drop("BRAIDED_GRIFFIN_FEATHER", "Braided Griffin Feather");
      drop("MYTHOS_FRAGMENT", "Mythos Fragment");
      drop("DAEDALUS_STICK", "Daedalus Stick");
      drop("MINOS_RELIC", "Minos Relic");
      drop("CROWN_OF_GREED", "Crown of Greed");
      drop("WASHED_UP_SOUVENIR", "Washed-up Souvenir");
      drop("DWARF_TURTLE_SHELMET", "Dwarf Turtle Shelmet");
      drop("CROCHET_TIGER_PLUSHIE", "Crochet Tiger Plushie");
      drop("ANTIQUE_REMEDIES", "Antique Remedies");
      drop("CRETAN_URN", "Cretan Urn");
      drop("MANTI_CORE", "Manti-core");
      drop("SHIMMERING_WOOL", "Shimmering Wool");
      drop("BRAIN_FOOD", "Brain Food");
      drop("FATEFUL_STINGER", "Fateful Stinger");
      drop("FABLED_STINGER", "Fabled Stinger");
      drop("MYTH_THE_FISH", "Myth the Fish");
      drop("DYE_MYTHOLOGICAL", "Mythological Dye");
      LABELS.put("ULTIMATE_CHIMERA;1", "Chimera I");
      LABELS.put("LOOTING_NEW;7", "Looting VII");
      LABELS.put("HILT_OF_REVELATIONS", "Hilt of Revelations");
      LABELS.put("ANCIENT_CLAW", "Ancient Claw");
      LABELS.put("ENCHANTED_ANCIENT_CLAW", "Ench. Ancient Claw");
      LABELS.put("ENCHANTED_GOLD", "Enchanted Gold");
      LABELS.put("ENCHANTED_IRON", "Enchanted Iron");
   }

   private static void drop(String id, String name) {
      CHAT.put(name.toLowerCase(Locale.ROOT), id);
      LABELS.put(id, name);
   }

   private static final Pattern SACK_LINE = Pattern.compile("^\\s*([+-])([\\d,]+) (.+?) \\(.+\\)\\s*$");
   private static final Pattern PURSE = Pattern.compile("^(?:Purse|Piggy): ([\\d,]+)");
   private static final Pattern SHARD = Pattern.compile("^(?:CHARM! You charmed the .+? and|LOOT SHARE You) received (\\d+) (.+?) Shards?\\b.*$");
   /** The High Class Archfiend Helmet doubles or deletes a drop, right after the message about it. */
   private static final Pattern HELMET = Pattern.compile("^(?:JACKPOT|WOMP WOMP)! You(?:r High Class Archfiend Helmet)? just (DOUBLED|DELETED) an? (.+?)(?: x[\\d,]+)?!$");
   private static final Pattern FIND = Pattern.compile("\\(\\+([\\d,]+)[^)]*Magic Find\\)");
   private static final Pattern SUPERCRAFT = Pattern.compile("^You Supercrafted Enchanted Ancient Claw(?: x([\\d,]+))?!?$");
   private static final Pattern DYE = Pattern.compile("^[A-Z ]*WOW! (.*?) \\w+ an? Mythological Dye\\b.*$");
   /** Bigger gains than this aren't scavenger coins but a sale or a trade. */
   private static final long MAX_SCAVENGER = 150_000L;
   private static final long IDLE_MS = 90_000L;
   private static final java.time.format.DateTimeFormatter TERM_DATE = java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
   private static final long COMBAT_MS = 90_000L;

   private static Data data;
   private static boolean ready;
   private static boolean dirty;
   private static long lastTick;
   private static long lastActivity;
   private static long lastMob;
   private static long purse = -1L;
   private static long gain;
   private static long gainAt;
   private static long expected;
   private static long expectedAt;
   private static long screenAt;
   private static int[] inventory;
   private static int supercrafted;
   /** The last mob you dug out, to tell a cocoon of it from one of somebody else's. */
   private static Diana.Mob lastDug;
   /** Somebody else's rare mob that just died. */
   private static RareMobs.Seen lastShared;
   private static long lastSharedAt;
   private static int tick;
   /** The last drop, as it was before it: the Archfiend Helmet can still double it or take it away. */
   private static String dropped;
   private static boolean droppedShared;
   private static int droppedSince;

   private DianaStats() {
   }

   static Data data() {
      if (data == null) {
         data = JsonConfig.load("diana_stats", Data.class, Data::new);
         if (data.stats == null || data.stats.length != 3) data.stats = new Data().stats;
         for (int i = 0; i < 3; i++) {
            if (data.stats[i] == null) data.stats[i] = new Stats();
            data.stats[i].fix();
         }
         if (data.view == null) data.view = new HashMap<>();
         if (data.crownUuid == null) data.crownUuid = "";
         if (data.past == null) data.past = new ArrayList<>();
         data.past.removeIf(p -> p == null || p.stats == null);
         for (Past p : data.past) p.stats.fix();
         if (data.dropSince == null) data.dropSince = new HashMap<>();
         if (data.sharedSince == null) data.sharedSince = new HashMap<>();
         if (data.magicFind == null) data.magicFind = new HashMap<>();
         if (data.lastFind == null) data.lastFind = "";
         if (data.killTimes == null) data.killTimes = new HashMap<>();
         if (data.killSums == null) data.killSums = new HashMap<>();
         if (data.killCounts == null) data.killCounts = new HashMap<>();
         if (Opts.b("dianaprofit", "freshSession", false)) data.stats[0] = new Stats();
      }
      return data;
   }

   static int view(String module) {
      return Math.max(0, Math.min(2, data().view.getOrDefault(module, 0)));
   }

   static void nextView(String module) {
      nextView(module, 3);
   }

   static void nextView(String module, int views) {
      data().view.put(module, (view(module) + 1) % views);
      dirty = true;
   }

   /** Notes a kill and returns the best time before it, or 0. */
   static long killTime(Diana.Mob mob, long ms) {
      long best = data().killTimes.getOrDefault(mob.key(), 0L);
      if (best == 0L || ms < best) {
         data().killTimes.put(mob.key(), ms);
      }
      data().killSums.merge(mob.key(), ms, Long::sum);
      data().killCounts.merge(mob.key(), 1, Integer::sum);
      dirty = true;
      return best;
   }

   /** "212/h", or null in the first minute, when it would jump around. */
   static String perHour(double n, long ms) {
      return ms >= 60_000L ? Diana.num(n / (ms / 3_600_000.0)) + "/h" : null;
   }

   static Stats shown(String module) {
      return data().stats[view(module)];
   }

   static Stats[] all() {
      dirty = true;
      return data().stats;
   }

   static void save() {
      JsonConfig.save("diana_stats", data());
      dirty = false;
   }

   static String label(String id) {
      String l = LABELS.get(id);
      if (l != null) return l;
      if (id.startsWith("SHARD_")) id = id.substring(6) + "_SHARD";
      StringBuilder sb = new StringBuilder();
      for (String w : id.split("_")) {
         if (!w.isEmpty()) sb.append(sb.isEmpty() ? "" : " ").append(w.charAt(0)).append(w.substring(1).toLowerCase(Locale.ROOT));
      }
      return sb.toString();
   }

   /** The item id of a Diana drop named in chat, or null when it isn't one. */
   static String dropId(String name) {
      String n = name.toLowerCase(Locale.ROOT).trim();
      if (n.contains("chimera")) return "ULTIMATE_CHIMERA;1";
      if (n.matches(".*looting (vii|7)\\b.*")) return "LOOTING_NEW;7";
      return CHAT.get(n);
   }

   static boolean active() {
      return Diana.doing && System.currentTimeMillis() - lastActivity < IDLE_MS;
   }

   static void touch() {
      lastActivity = System.currentTimeMillis();
   }

   static void init() {
      if (ready) return;
      ready = true;
      Guard.endTick(DianaStats::onTick);
      Diana.LISTENERS.add(new Diana.Listener() {
         @Override
         public void burrow(int k, int n, BlockPos pos) {
            touch();
            for (Stats s : all()) s.burrows++;
         }

         @Override
         public void mob(Diana.Mob mob, BlockPos pos) {
            touch();
            lastMob = System.currentTimeMillis();
            lastDug = mob;
            count(mob);
         }

         @Override
         public void cocoon(Diana.Mob mob) {
            // It hatches as one more mob of yours.
            if (mob == lastDug) count(mob);
         }

         @Override
         public void rareDied(RareMobs.Seen mob) {
            if (mob.own) return;
            lastShared = mob;
            lastSharedAt = System.currentTimeMillis();
            if (Diana.gotShare()) countShared();
         }

         @Override
         public void treasure(String item, long coins, BlockPos pos) {
            touch();
            if (coins > 0L) {
               expected += coins;
               expectedAt = System.currentTimeMillis();
               boolean crown = CrownTracker.consuming();
               for (Stats s : all()) {
                  if (crown) s.crownDug += coins;
                  else s.digCoins += coins;
               }
            } else if (item != null) {
               String id = dropId(item);
               if (id != null) add(id, 1);
            }
         }

         @Override
         public void drop(String name, Component message, boolean lootShare) {
            String id = dropId(name);
            if (id == null) return;
            touch();
            Data d = data();
            long had = d.stats[2].items.getOrDefault(id, 0L);
            long hadShared = d.stats[2].shared.getOrDefault(id, 0L);
            add(id, 1);
            if (lootShare) for (Stats s : all()) s.shared.merge(id, 1L, Long::sum);
            Matcher m = FIND.matcher(PlainText.of(message));
            int find = m.find() ? Integer.parseInt(m.group(1).replace(",", "")) : 0;
            if (find > 0) {
               d.lastFind = id;
               d.lastFindAmount = find;
               d.magicFind.merge(id, find, Math::max);
            }
            Map<String, Integer> since = lootShare ? d.sharedSince : d.dropSince;
            dropped = id;
            droppedShared = lootShare;
            droppedSince = since.getOrDefault(id, 0);
            if (!CHASED.containsKey(id)) return;
            DianaSince.dropped(id, since.getOrDefault(id, 0), lootShare, find, lootShare ? hadShared > 0L : had > hadShared);
            since.put(id, 0);
         }

         @Override
         public void chat(String t, Component message) {
            onChat(t, message);
         }

         @Override
         public void world() {
            purse = -1L;
            gain = 0L;
            expected = 0L;
            inventory = null;
            if (dirty) save();
         }
      });
   }

   private static void count(Diana.Mob mob) {
      Data d = data();
      if (mob.rare) DianaSince.dug(mob, d.stats[2].since.getOrDefault(mob.key(), 0) + 1, d.stats[2].mobs.getOrDefault(mob.key(), 0) > 0);
      for (Stats s : all()) {
         s.mobs.merge(mob.key(), 1, Integer::sum);
         for (Diana.Mob m : Diana.Mob.values()) if (m.rare) s.since.merge(m.key(), 1, Integer::sum);
         if (mob.rare) s.since.put(mob.key(), 0);
      }
      CHASED.forEach((id, from) -> {
         if (from == mob) d.dropSince.merge(id, 1, Integer::sum);
      });
   }

   /** A rare mob of somebody else died and you got loot share: once per mob. */
   private static void countShared() {
      RareMobs.Seen s = lastShared;
      long now = System.currentTimeMillis();
      if (s == null || now - lastSharedAt > 3000L) return;
      lastShared = null;
      touch();
      lastMob = now;
      for (Stats st : all()) st.sharedMobs.merge(s.mob.key(), 1, Integer::sum);
      CHASED.forEach((id, from) -> {
         if (from == s.mob) data().sharedSince.merge(id, 1, Integer::sum);
      });
   }

   static void add(String id, long n) {
      if (n <= 0L) return;
      for (Stats s : all()) s.items.merge(id, n, Long::sum);
   }

   /** 160 claws became one enchanted claw: keep the value, change the shape. */
   private static void compact(int enchanted) {
      for (Stats s : all()) {
         long have = s.items.getOrDefault("ANCIENT_CLAW", 0L);
         long n = Math.min(enchanted, have / 160L);
         if (n <= 0L) continue;
         s.items.put("ANCIENT_CLAW", have - n * 160L);
         s.items.merge("ENCHANTED_ANCIENT_CLAW", n, Long::sum);
      }
   }

   private static void onChat(String t, Component message) {
      if (t.startsWith("[Sacks]")) {
         if (active()) onSacks(message);
         return;
      }
      if (t.startsWith("CHARM!") || t.startsWith("LOOT SHARE")) {
         Matcher m = SHARD.matcher(t);
         if (m.matches()) {
            Diana.Mob mob = Diana.Mob.of(m.group(2));
            if (mob != null) add("SHARD_" + mob.label.toUpperCase(Locale.ROOT).replace(' ', '_'), Integer.parseInt(m.group(1)));
         }
         if (Diana.doing) lastMob = System.currentTimeMillis();
         if (Diana.gotShare()) countShared();
         return;
      }
      if (t.contains("just D")) {
         Matcher m = HELMET.matcher(t);
         String id = m.matches() ? dropId(m.group(2)) : null;
         if (id != null) helmet(id, m.group(1).equals("DOUBLED"));
         return;
      }
      if (t.startsWith("You Supercrafted")) {
         Matcher m = SUPERCRAFT.matcher(t);
         if (m.matches()) {
            int n = m.group(1) == null ? 1 : Integer.parseInt(m.group(1).replace(",", ""));
            compact(n);
            supercrafted += n;
         }
         return;
      }
      if (isMythTheFish(t)) add("MYTH_THE_FISH", 1);
      else if (isOwnDye(t)) add("DYE_MYTHOLOGICAL", 1);
   }

   /** One more of a drop, or the one you just got is gone again. */
   private static void helmet(String id, boolean doubled) {
      boolean last = id.equals(dropped);
      dropped = null;
      for (Stats s : all()) {
         change(s.items, id, doubled);
         if (last && droppedShared) change(s.shared, id, doubled);
      }
      if (last && !doubled && CHASED.containsKey(id)) (droppedShared ? data().sharedSince : data().dropSince).put(id, droppedSince);
   }

   private static void change(Map<String, Long> counts, String id, boolean up) {
      long n = counts.getOrDefault(id, 0L) + (up ? 1L : -1L);
      if (n > 0L) counts.put(id, n);
      else counts.remove(id);
   }

   static boolean isMythTheFish(String t) {
      return t.contains("You just dug out") && t.contains("Myth the Fish");
   }

   /** The server-wide dye message, only when it names you. */
   static boolean isOwnDye(String t) {
      if (!t.contains("WOW!")) return false;
      Matcher m = DYE.matcher(t);
      Minecraft mc = Minecraft.getInstance();
      if (!m.matches() || mc.player == null) return false;
      // "[MVP+] Steve": the last word is the name.
      String who = m.group(1).trim();
      return who.substring(who.lastIndexOf(' ') + 1).equals(mc.player.getGameProfile().name());
   }

   private static int takeSupercrafted(int n) {
      int k = Math.min(n, supercrafted);
      supercrafted -= k;
      return n - k;
   }

   private static void onSacks(Component message) {
      List<Component> hovers = new ArrayList<>();
      hovers(message, hovers);
      Map<String, Integer> plus = new HashMap<>();
      int claws = 0;
      for (Component hover : hovers) {
         for (String line : Skyblock.strip(hover.getString()).split("\n")) {
            Matcher m = SACK_LINE.matcher(line);
            if (!m.find()) continue;
            String id = QUIET.get(m.group(3).trim().toLowerCase(Locale.ROOT));
            if (id == null) continue;
            int n = Integer.parseInt(m.group(2).replace(",", ""));
            if (m.group(1).equals("+")) plus.merge(id, n, Integer::sum);
            else if (id.equals("ANCIENT_CLAW")) claws += n;
         }
      }
      int enchanted = takeSupercrafted(plus.getOrDefault("ENCHANTED_ANCIENT_CLAW", 0));
      int compacted = Math.min(enchanted, claws / 160);
      if (compacted > 0) compact(compacted);
      plus.put("ENCHANTED_ANCIENT_CLAW", enchanted - compacted);
      plus.forEach(DianaStats::add);
   }

   private static void add(String id, Integer n) {
      add(id, n.longValue());
   }

   private static void hovers(Component c, List<Component> out) {
      if (c.getStyle().getHoverEvent() instanceof HoverEvent.ShowText st && !out.contains(st.value())) out.add(st.value());
      for (Component s : c.getSiblings()) hovers(s, out);
   }

   private static void onTick(Minecraft mc) {
      long now = System.currentTimeMillis();
      long dt = lastTick == 0L ? 0L : Math.min(1000L, now - lastTick);
      lastTick = now;
      if (!Diana.doing || mc.player == null) {
         inventory = null;
         purse = -1L;
         return;
      }
      if (now - lastActivity < IDLE_MS) {
         boolean crown = CrownTracker.worn();
         for (Stats s : data().stats) {
            s.profitMs += dt;
            s.mobsMs += dt;
            if (crown) s.crownMs += dt;
         }
         dirty = true;
      }
      if (mc.gui.screen() != null && !(mc.gui.screen() instanceof ChatScreen)) screenAt = now;
      if (++tick % 5 == 0) {
         checkTerm(now);
         readPurse(now);
         readInventory(mc, now);
      }
      if (dirty && tick % 600 == 0) save();
   }

   /** The SkyBlock year whose election started this term, and when that was. */
   static String termName(long term) {
      long start = 1_560_275_700_000L + 88L * 1_200_000L + term * 446_400_000L;
      return "Year " + (term + 1L) + " §7· " + java.time.Instant.ofEpochMilli(start).atZone(java.time.ZoneId.systemDefault()).format(TERM_DATE);
   }

   /** The event numbers start over with each mayor term (a SkyBlock year, starting on Late Spring 27th). */
   private static void checkTerm(long now) {
      long term = Math.floorDiv(now - 1_560_275_700_000L - 88L * 1_200_000L, 446_400_000L);
      Data d = data();
      if (d.term == term) return;
      if (d.term != 0L) {
         if (!d.stats[1].empty()) {
            Past p = new Past();
            p.term = d.term;
            p.stats = d.stats[1];
            d.past.add(0, p);
            if (d.past.size() > MAX_PAST) d.past.remove(d.past.size() - 1);
         }
         d.stats[1] = new Stats();
      }
      d.term = term;
      dirty = true;
   }

   // ---------------------------------------------------------------- coins and items without a message

   private static void readPurse(long now) {
      long p = -1L;
      for (String raw : Area.sidebarLines()) {
         Matcher m = PURSE.matcher(Skyblock.strip(raw).trim());
         if (m.find()) {
            p = Long.parseLong(m.group(1).replace(",", ""));
            break;
         }
      }
      if (p < 0L) return;
      if (purse >= 0L && p > purse && now - screenAt > 1500L) {
         if (gain == 0L) gainAt = now;
         gain += p - purse;
      }
      purse = p;
      // Wait a moment, so a treasure burrow's coins (they have their own message) can be taken off first.
      if (gain > 0L && now - gainAt > 1200L) {
         long g = gain;
         gain = 0L;
         if (now - expectedAt < 5000L) g -= Math.min(g, expected);
         expected = 0L;
         if (g > 0L && g <= MAX_SCAVENGER && now - lastMob < COMBAT_MS && !CrownTracker.consuming()) {
            long coins = g;
            touch();
            for (Stats s : all()) s.scavengerCoins += coins;
         }
      }
      if (expected > 0L && now - expectedAt > 5000L) expected = 0L;
   }

   private static final String[] WATCH = {"ANCIENT_CLAW", "ENCHANTED_ANCIENT_CLAW", "ENCHANTED_GOLD", "ENCHANTED_IRON", "HILT_OF_REVELATIONS"};

   private static void readInventory(Minecraft mc, long now) {
      int[] count = new int[WATCH.length];
      for (int i = 0; i < 36; i++) {
         ItemStack st = mc.player.getInventory().getItem(i);
         if (st.isEmpty()) continue;
         String id = ItemData.id(st);
         for (int k = 0; k < WATCH.length; k++) if (WATCH[k].equals(id)) count[k] += st.getCount();
      }
      int[] old = inventory;
      inventory = count;
      // Moving things around in a menu isn't a drop.
      if (old == null || now - screenAt < 600L || now - lastMob > COMBAT_MS) return;
      int enchanted = takeSupercrafted(Math.max(0, count[1] - old[1]));
      int compacted = Math.min(enchanted, Math.max(0, old[0] - count[0]) / 160);
      if (compacted > 0) compact(compacted);
      add(WATCH[1], (long)enchanted - compacted);
      for (int k = 0; k < WATCH.length; k++) if (k != 1) add(WATCH[k], (long)count[k] - old[k]);
   }
}
