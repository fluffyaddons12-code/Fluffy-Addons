package com.fluffyaddons.features.diana;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Ticks;
import com.fluffyaddons.features.itemvalue.ItemValue;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Diana Party Commands: answers !chim, !burrows, !profit, !since inq and the like in party and co-op chat with your own
 * Diana numbers. Command names and their short forms follow SkyBlock Overhaul (Apache-2.0).
 */
public final class DianaCommands extends Feature {
   public static final DianaCommands INSTANCE = new DianaCommands();
   private static final String ID = "dianacommands";
   private static final Pattern LINE = Pattern.compile("^(Party|Co-op) > (?:\\[[^]]*] ?)?(\\w{1,16})(?: [^\\w:]{1,3})?: ?!(\\w+)(?: +(\\w+))?.*$");
   /** Hypixel cuts chat at 256 characters. */
   private static final int MAX_LENGTH = 230;
   /** Ticks between two answers, so Hypixel doesn't say "slow down", and how many may wait. */
   private static final int GAP = 20;
   private static final int MAX_WAITING = 5;
   private static final int EVENT = 1;
   private static final String[] LIST = {
      "§e!chim !stick !relic !wool !core !stinger !food !looting !dye",
      "§e!inq !king !manti !sphinx §7(add ls for loot share: §e!inqls !chimls§7)",
      "§e!feathers !braided !claws !crown !shelmet !remedies !plushie !souvenir !myth !frags !urn !hilt !egold",
      "§e!kingshard !sphinxshard !minotaurshard !cretanshard !harpyshard",
      "§e!profit !burrows !mobs !playtime !coins !mf !pb",
      "§e!since <inq, king, manti, sphinx, chim, stick, relic, wool, core, stinger, food, looting> §7(also with ls)",
      "§e!stats [player] !sessionstats [player] !totalstats [player]"
   };

   private static final Map<String, Function<DianaStats.Stats, String>> ANSWERS = new HashMap<>();
   /** What !since counts, by every name for it: a rare mob, or an item id (with "ls:" in front for loot share). */
   private static final Map<String, Diana.Mob> SINCE_MOB = new HashMap<>();
   private static final Map<String, String> SINCE_ITEM = new HashMap<>();

   static {
      chased("Chimera", "ULTIMATE_CHIMERA;1", "chim", "chims", "chimera", "chimeras", "book", "books", "lootsharechim");
      chased("Relics", "MINOS_RELIC", "relic", "relics");
      chased("Sticks", "DAEDALUS_STICK", "stick", "sticks");
      chased("Cores", "MANTI_CORE", "core", "cores", "manticore");
      chased("Stingers", "FATEFUL_STINGER", "stinger", "stingers", "fatefulstinger");
      chased("Wool", "SHIMMERING_WOOL", "wool", "wools", "shimmering", "shimmeringwool");
      chased("Brain Food", "BRAIN_FOOD", "food", "brainfood", "brain");
      chased("Looting 7", "LOOTING_NEW;7", "looting", "looting7", "loot7");
      rare("Inquisitor", Diana.Mob.INQUISITOR, "inq", "inqs", "inquis", "inquisitor", "inquisitors");
      rare("King", Diana.Mob.KING, "king", "kings");
      rare("Manticore", Diana.Mob.MANTICORE, "manti", "mantis");
      rare("Sphinx", Diana.Mob.SPHINX, "sphinx", "sphinxs");
      ofMob("Myth the Fish", "MYTH_THE_FISH", Diana.Mob.SPHINX, "myth", "mythfish", "myththefish");
      ofMob("Urns", "CRETAN_URN", Diana.Mob.BULL, "urn", "urns", "cretanurn");
      ofMob("Hilts", "HILT_OF_REVELATIONS", Diana.Mob.HUNTER, "hilt", "hilts", "hiltofrevelations");
      ofMob("King Shards", "SHARD_KING_MINOS", Diana.Mob.KING, "kingshard", "kingshards");
      ofMob("Sphinx Shards", "SHARD_SPHINX", Diana.Mob.SPHINX, "sphinxshard", "sphinxshards");
      ofMob("Minotaur Shards", "SHARD_MINOTAUR", Diana.Mob.MINOTAUR, "minotaurshard", "minotaurshards", "mtshard", "mtshards");
      ofMob("Cretan Bull Shards", "SHARD_CRETAN_BULL", Diana.Mob.BULL, "cretanshard", "cretanshards", "bullshard", "bullshards");
      ofMob("Harpy Shards", "SHARD_HARPY", Diana.Mob.HARPY, "harpyshard", "harpyshards");
      plain("Feathers", "GRIFFIN_FEATHER", "feather", "feathers");
      plain("Braided Feathers", "BRAIDED_GRIFFIN_FEATHER", "braided", "braideds");
      plain("Shelmets", "DWARF_TURTLE_SHELMET", "shelmet", "shelmets", "dwarf", "turtle", "dwarfturtleshelmet");
      plain("Antique Remedies", "ANTIQUE_REMEDIES", "remedy", "remedies", "antiqueremedies");
      plain("Tiger Plushies", "CROCHET_TIGER_PLUSHIE", "plushie", "plushies", "tiger", "crochettigerplushie");
      plain("Crowns of Greed", "CROWN_OF_GREED", "crown", "crowns", "crownofgreed");
      plain("Washed-up Souvenirs", "WASHED_UP_SOUVENIR", "souvenir", "souvenirs", "washedupsouvenir");
      plain("Mythos Fragments", "MYTHOS_FRAGMENT", "frag", "frags", "mythofrag");
      plain("Enchanted Gold", "ENCHANTED_GOLD", "egold", "enchantedgold");
      put(s -> "Dyes: " + item(s, "DYE_MYTHOLOGICAL") + " (" + percent(item(s, "DYE_MYTHOLOGICAL"), mobs(s)) + ")", "dye", "dyes");
      put(s -> "Ancient Claws: " + Diana.num(item(s, "ANCIENT_CLAW")) + " | Enchanted: " + Diana.num(item(s, "ENCHANTED_ANCIENT_CLAW")), "claw", "claws", "ancientclaw", "ancientclaws");
      put(s -> "Burrows: " + count(s.burrows) + hourly(s.burrows, s.profitMs), "burrow", "burrows");
      put(s -> "Mobs: " + count(mobs(s)) + hourly(mobs(s), s.mobsMs), "mob", "mobs");
      put(s -> "Playtime: " + Diana.time(s.profitMs), "playtime");
      put(s -> "Coins: " + Diana.num(s.digCoins + s.scavengerCoins), "coin", "coins");
      put(DianaCommands::profit, "profit", "profits");
      put(s -> magicFind(), "mf", "magicfind");
      put(s -> bestTimes(), "pb", "pbs", "personalbest", "personalbests");
   }

   private long nextAt;

   private DianaCommands() {
      super(ID, "Diana Party Commands", "Answers !chim, !inq, !burrows, !profit, !since and more in party chat with your Diana numbers", Category.EVENTS, false);
   }

   @Override
   public String icon() {
      return "!";
   }

   @Override
   public int iconColor() {
      return 0xFF7FD4FF;
   }

   @Override
   public void init() {
      // Registering as a Diana module keeps the numbers counting while this is the only one on.
      Diana.init(this);
      DianaStats.init();
      RareMobs.init(this);
      ChatBus.listen((message, overlay) -> {
         if (overlay || !this.isEnabled()) return;
         String t = PlainText.trimmed(message);
         if (t.indexOf('!') > 0 && (t.startsWith("Party > ") || t.startsWith("Co-op > "))) this.onChat(t);
      });
      Diana.LISTENERS.add(new Diana.Listener() {
         @Override
         public void rareDied(RareMobs.Seen mob) {
            // The Rare Mob Helper notes the kill times itself.
            if (mob.own && DianaCommands.this.isEnabled() && !RareMobHelper.INSTANCE.isEnabled()) DianaStats.killTime(mob.mob, Diana.now() - mob.dugAt);
         }
      });
   }

   private void onChat(String line) {
      Matcher m = LINE.matcher(line);
      if (!m.matches()) return;
      boolean party = m.group(1).equals("Party");
      if (!Opts.b(ID, party ? "party" : "coop", true)) return;
      String command = m.group(3).toLowerCase(Locale.ROOT);
      String arg = m.group(4) == null ? "" : m.group(4).toLowerCase(Locale.ROOT);
      if (!known(command, arg)) return;
      // Asked now, so that a price list that isn't loaded yet has a moment to arrive.
      boolean needsPrices = command.startsWith("profit") || command.contains("stat");
      boolean loading = needsPrices && ItemValue.unitPrice("GRIFFIN_FEATHER", false) <= 0.0;
      long now = Ticks.now();
      if (this.nextAt > now + (long)GAP * MAX_WAITING) return;
      long at = Math.max(now + (loading ? 60 : 6), this.nextAt);
      this.nextAt = at + GAP;
      Ticks.later((int)(at - now), () -> {
         String answer = this.isEnabled() ? answer(command, arg) : null;
         if (answer != null) Chat.command((party ? "pc " : "cc ") + cut("Fluffy-Addons: " + answer));
      });
   }

   private static String cut(String s) {
      return s.length() <= MAX_LENGTH ? s : s.substring(0, MAX_LENGTH);
   }

   private static boolean known(String command, String arg) {
      if (isStats(command)) {
         Minecraft mc = Minecraft.getInstance();
         return arg.isEmpty() || mc.player != null && arg.equalsIgnoreCase(mc.player.getGameProfile().name());
      }
      if (command.equals("since")) return SINCE_MOB.containsKey(arg) || SINCE_ITEM.containsKey(arg);
      return ANSWERS.containsKey(command);
   }

   private static boolean isStats(String command) {
      return switch (command) {
         case "stat", "stats", "totalstat", "totalstats", "sessionstat", "sessionstats" -> true;
         default -> false;
      };
   }

   /** The answer to a command {@link #known} said yes to. */
   static String answer(String command, String arg) {
      DianaStats.Stats[] all = DianaStats.data().stats;
      DianaStats.Stats s = all[Math.max(0, Math.min(2, Opts.i(ID, "numbers", EVENT)))];
      if (isStats(command)) return summary(command.startsWith("total") ? all[2] : command.startsWith("session") ? all[0] : s);
      if (command.equals("since")) return since(arg);
      Function<DianaStats.Stats, String> f = ANSWERS.get(command);
      return f == null ? null : f.apply(s);
   }

   // ---------------------------------------------------------------- the commands

   private static void put(Function<DianaStats.Stats, String> answer, String... names) {
      for (String n : names) ANSWERS.put(n, answer);
   }

   /** Every name also works with ls behind or in front of it. */
   private static void putShared(Function<DianaStats.Stats, String> answer, String... names) {
      for (String n : names) {
         ANSWERS.put(n + "ls", answer);
         ANSWERS.put("ls" + n, answer);
      }
   }

   private static void plain(String label, String id, String... names) {
      put(s -> label + ": " + count(item(s, id)), names);
   }

   private static void ofMob(String label, String id, Diana.Mob from, String... names) {
      put(s -> label + ": " + item(s, id) + " (" + percent(item(s, id), mob(s, from)) + ")", names);
   }

   /** A drop with a loot share part and a !since of its own. */
   private static void chased(String label, String id, String... names) {
      Diana.Mob from = DianaStats.CHASED.get(id);
      Function<DianaStats.Stats, String> shared = s -> label + " LS: " + shared(s, id) + " (" + percent(shared(s, id), s.sharedMobs.getOrDefault(from.key(), 0)) + ")";
      put(s -> {
         long own = item(s, id) - shared(s, id);
         return label + ": " + own + " (" + percent(own, mob(s, from)) + ")" + (shared(s, id) > 0L ? " +" + shared(s, id) + " LS" : "");
      }, names);
      putShared(shared, names);
      for (String n : names) {
         SINCE_ITEM.put(n, id);
         SINCE_ITEM.put(n + "ls", "ls:" + id);
         SINCE_ITEM.put("ls" + n, "ls:" + id);
      }
      if (id.equals("ULTIMATE_CHIMERA;1")) {
         ANSWERS.put("lootsharechim", shared);
         SINCE_ITEM.put("lootsharechim", "ls:" + id);
      }
   }

   private static void rare(String label, Diana.Mob mob, String... names) {
      put(s -> label + ": " + mob(s, mob) + " (" + percent(mob(s, mob), mobs(s)) + ")" + (s.sharedMobs.getOrDefault(mob.key(), 0) > 0 ? " +" + s.sharedMobs.get(mob.key()) + " LS" : ""), names);
      putShared(s -> label + " LS: " + s.sharedMobs.getOrDefault(mob.key(), 0), names);
      for (String n : names) SINCE_MOB.put(n, mob);
   }

   private static String since(String what) {
      DianaStats.Data d = DianaStats.data();
      Diana.Mob mob = SINCE_MOB.get(what);
      if (mob != null) return "Mobs since " + mob.label + ": " + d.stats[2].since.getOrDefault(mob.key(), 0);
      String id = SINCE_ITEM.get(what);
      if (id == null) return null;
      boolean ls = id.startsWith("ls:");
      if (ls) id = id.substring(3);
      return DianaSince.plural(DianaStats.CHASED.get(id)) + " since " + (ls ? "loot share " : "") + DianaStats.label(id) + ": " + (ls ? d.sharedSince : d.dropSince).getOrDefault(id, 0);
   }

   private static String profit(DianaStats.Stats s) {
      double total = DianaProfit.total(s);
      return "Profit: " + Diana.num(total) + hourly(total, s.profitMs);
   }

   private static String magicFind() {
      DianaStats.Data d = DianaStats.data();
      List<String> parts = new ArrayList<>();
      for (String id : DianaStats.CHASED.keySet()) {
         int best = d.magicFind.getOrDefault(id, 0);
         if (best > 0) parts.add(DianaStats.label(id) + " +" + best);
      }
      return "Best Magic Find: " + (parts.isEmpty() ? "none yet" : String.join(", ", parts));
   }

   private static String bestTimes() {
      DianaStats.Data d = DianaStats.data();
      List<String> parts = new ArrayList<>();
      for (Diana.Mob m : Diana.Mob.values()) {
         long best = d.killTimes.getOrDefault(m.key(), 0L);
         if (best <= 0L) continue;
         int kills = d.killCounts.getOrDefault(m.key(), 0);
         parts.add(m.label + " " + RareMobHelper.seconds(best) + (kills > 0 ? " (avg " + RareMobHelper.seconds(d.killSums.getOrDefault(m.key(), 0L) / kills) + ")" : ""));
      }
      return "Best kill times: " + (parts.isEmpty() ? "none yet" : String.join(", ", parts));
   }

   /** Everything worth telling in one line; what you don't have yet is left out. */
   private static String summary(DianaStats.Stats s) {
      double total = DianaProfit.total(s);
      List<String> parts = new ArrayList<>();
      parts.add("Time " + Diana.time(s.profitMs));
      parts.add("Profit " + Diana.num(total) + hourly(total, s.profitMs));
      parts.add("Burrows " + count(s.burrows) + hourly(s.burrows, s.profitMs));
      parts.add("Mobs " + count(mobs(s)) + hourly(mobs(s), s.mobsMs));
      both(parts, "Inq", mob(s, Diana.Mob.INQUISITOR), s.sharedMobs.getOrDefault(Diana.Mob.INQUISITOR.key(), 0));
      both(parts, "King", mob(s, Diana.Mob.KING), s.sharedMobs.getOrDefault(Diana.Mob.KING.key(), 0));
      both(parts, "Manti", mob(s, Diana.Mob.MANTICORE), s.sharedMobs.getOrDefault(Diana.Mob.MANTICORE.key(), 0));
      both(parts, "Sphinx", mob(s, Diana.Mob.SPHINX), s.sharedMobs.getOrDefault(Diana.Mob.SPHINX.key(), 0));
      drop(parts, s, "Chim", "ULTIMATE_CHIMERA;1");
      drop(parts, s, "Wool", "SHIMMERING_WOOL");
      drop(parts, s, "Core", "MANTI_CORE");
      drop(parts, s, "Relic", "MINOS_RELIC");
      drop(parts, s, "Stick", "DAEDALUS_STICK");
      drop(parts, s, "Dye", "DYE_MYTHOLOGICAL");
      return String.join(", ", parts);
   }

   private static void drop(List<String> parts, DianaStats.Stats s, String label, String id) {
      both(parts, label, item(s, id) - shared(s, id), shared(s, id));
   }

   private static void both(List<String> parts, String label, long own, long shared) {
      if (own > 0L || shared > 0L) parts.add(label + " " + own + (shared > 0L ? "+" + shared + " LS" : ""));
   }

   // ---------------------------------------------------------------- numbers

   private static long item(DianaStats.Stats s, String id) {
      return s.items.getOrDefault(id, 0L);
   }

   private static long shared(DianaStats.Stats s, String id) {
      return Math.min(item(s, id), s.shared.getOrDefault(id, 0L));
   }

   private static int mob(DianaStats.Stats s, Diana.Mob mob) {
      return s.mobs.getOrDefault(mob.key(), 0);
   }

   private static int mobs(DianaStats.Stats s) {
      int n = 0;
      for (int k : s.mobs.values()) n += k;
      return n;
   }

   private static String count(long n) {
      return String.format(Locale.ROOT, "%,d", n);
   }

   private static String percent(long n, long of) {
      return String.format(Locale.ROOT, "%.2f%%", of <= 0L ? 0.0 : 100.0 * n / of);
   }

   /** " (212/h)", or nothing in the first minute. */
   private static String hourly(double n, long ms) {
      String h = DianaStats.perHour(n, ms);
      return h == null ? "" : " (" + h + ")";
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.dropdown("numbers", "Answer with the numbers of", new String[]{"This session", "This Diana event", "All time"}, EVENT)
         .toggle("party", "Answer in party chat", true)
         .toggle("coop", "Answer in co-op chat", true)
         .button("All commands", "Show in chat", () -> {
            Chat.mod("§bDiana party commands:");
            for (String l : LIST) Chat.mod(l);
         }));
   }
}
