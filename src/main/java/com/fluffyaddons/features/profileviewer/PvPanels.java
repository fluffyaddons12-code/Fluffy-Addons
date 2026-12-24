package com.fluffyaddons.features.profileviewer;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The boxes of the Skills, Dungeons, Crimson Isle and Rift pages, and the Kills and Deaths lists, read from a profile once. */
final class PvPanels {
   /** A line with something on each side; a bar from 0 to 1 below it, or none when negative. */
   record Row(String left, String right, double bar) {
   }

   /** One of a page's main figures; the bar is left out when negative. */
   record Tile(String label, String value, String note, double bar) {
   }

   record Panel(String title, Item icon, List<Row> rows) {
      Panel row(String left, String right) {
         this.rows.add(new Row(left, right, -1));
         return this;
      }

      Panel bar(String left, String right, double frac) {
         this.rows.add(new Row(left, right, Math.max(0, Math.min(1, frac))));
         return this;
      }
   }

   /** One kind of mob (or cause of death), its levels added together. */
   record Count(String name, ItemStack icon, double amount) {
   }

   static final long[] HOTM = {0, 3000, 9000, 25000, 60000, 100000, 150000, 210000, 290000, 400000};
   private final JsonObject m;

   PvPanels(JsonObject member) {
      this.m = member;
   }

   private static Panel panel(String title, Item icon) {
      return new Panel(title, icon, new ArrayList<>());
   }

   private JsonElement at(String path) {
      return PvScreen.at(this.m, path);
   }

   private double num(String path) {
      return number(this.at(path));
   }

   private static double number(JsonElement e) {
      try {
         return e != null && e.isJsonPrimitive() ? e.getAsDouble() : 0;
      } catch (Exception ex) {
         return 0;
      }
   }

   private JsonObject obj(String path) {
      JsonElement e = this.at(path);
      return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
   }

   private int size(String path) {
      JsonElement e = this.at(path);
      return e != null && e.isJsonArray() ? e.getAsJsonArray().size() : 0;
   }

   private String text(String path) {
      JsonElement e = this.at(path);
      return e != null && e.isJsonPrimitive() && !e.getAsString().isEmpty() ? PvScreen.nice(e.getAsString()) : "None";
   }

   private static String fmt(double v) {
      return PvLevels.fmt(v);
   }

   private String amount(String path) {
      return "§f" + fmt(this.num(path));
   }

   private static String of(int got, int all) {
      return (got >= all ? "§a" : "§f") + got + "§8/" + all;
   }

   private static String ago(double ms) {
      if (ms <= 0) {
         return "§8Never";
      }
      long h = Math.max(0, (long) (System.currentTimeMillis() - ms)) / 3_600_000L;
      return "§f" + (h < 1 ? "just now" : h < 48 ? h + "h ago" : h / 24 + "d ago");
   }

   // ----- skills -----
   List<Panel> skills() {
      List<Panel> out = new ArrayList<>();
      double hotm = this.num("skill_tree.experience.mining");
      double lvl = PvLevels.level(hotm, HOTM, 10, 0);
      Panel p = panel("Heart of the Mountain", Items.IRON_PICKAXE).bar("§7Tier", "§2" + (int) lvl + "§8/10", lvl >= 10 ? 1 : lvl - (int) lvl);
      p.row("§7XP", "§f" + fmt(hotm));
      String[][] powder = {{"mithril", "§2Mithril Powder"}, {"gemstone", "§dGemstone Powder"}, {"glacite", "§bGlacite Powder"}};
      for (String[] w : powder) {
         double left = this.num("mining_core.powder_" + w[0]);
         p.row(w[1], "§f" + fmt(left) + "§8/" + fmt(left + this.num("mining_core.powder_spent_" + w[0])));
      }
      p.row("§7Pickaxe Ability", "§f" + this.text("skill_tree.selected_ability.mining"));
      p.row("§7Nucleus Runs", this.amount("leveling.completions.NUCLEUS_RUNS"));
      out.add(p);

      p = panel("Glacite Tunnels", Items.PACKED_ICE).row("§7Mineshafts Entered", this.amount("glacite_player_data.mineshafts_entered"));
      for (String c : new String[]{"lapis", "umber", "tungsten", "vanguard"}) {
         p.row("§7" + PvScreen.nice(c) + " Corpses", this.amount("glacite_player_data.corpses_looted." + c));
      }
      int fossils = this.size("glacite_player_data.fossils_donated");
      p.bar("§7Fossils Donated", of(fossils, 8), fossils / 8.0);
      p.row("§7Fossil Dust", this.amount("glacite_player_data.fossil_dust"));
      out.add(p);

      p = panel("Farming", Items.GOLDEN_HOE);
      int contests = this.obj("jacobs_contest.contests").size();
      p.row("§7Jacob's Contests", "§f" + contests);
      p.row("§7Medals", "§6" + (int) this.num("jacobs_contest.medals_inv.gold") + " §f" + (int) this.num("jacobs_contest.medals_inv.silver") + " §c" + (int) this.num("jacobs_contest.medals_inv.bronze"));
      p.row("§7Unique Golds", "§6" + this.golds());
      p.row("§7Copper", this.amount("garden_player_data.copper"));
      p.row("§7Greenhouse Crops", "§f" + this.size("garden_player_data.discovered_greenhouse_crops"));
      p.row("§7Pesthunter Larva Eaten", this.amount("garden_player_data.larva_consumed"));
      out.add(p);

      List<Map.Entry<String, JsonElement>> best = numbers(this.obj("jacobs_contest.personal_bests"));
      if (!best.isEmpty()) {
         p = panel("Best Contests", Items.WHEAT);
         for (Map.Entry<String, JsonElement> e : best.subList(0, Math.min(10, best.size()))) {
            p.row("§7" + crop(e.getKey()), "§e" + fmt(e.getValue().getAsDouble()));
         }
         out.add(p);
      }

      p = panel("Fishing", Items.FISHING_ROD).row("§7Items Fished", this.amount("player_stats.items_fished.total"));
      p.row("§7Sea Creatures", this.amount("player_stats.sea_creature_kills"));
      p.row("§7Treasures", this.amount("player_stats.items_fished.treasure"));
      p.row("§7Great Treasures", this.amount("player_stats.items_fished.large_treasure"));
      p.row("§7Outstanding Treasures", this.amount("player_stats.items_fished.outstanding"));
      p.row("§7Trophy Fish", this.amount("trophy_fish.total_caught"));
      out.add(p);

      p = panel("Foraging", Items.JUNGLE_SAPLING).row("§7Heart of the Forest XP", this.amount("skill_tree.experience.foraging"));
      p.row("§7Forest Whispers", this.amount("foraging_core.whispers.forest.total"));
      p.row("§7Desert Whispers", this.amount("foraging_core.whispers.desert.total"));
      p.row("§7Fish Family", "§f" + this.size("foraging.fish_family"));
      for (Map.Entry<String, JsonElement> e : numbers(this.obj("foraging.starlyn.personal_bests"))) {
         p.row("§7Best " + PvScreen.nice(e.getKey()), "§e" + fmt(e.getValue().getAsDouble()));
      }
      out.add(p);

      p = panel("Experiments", Items.ENCHANTING_TABLE);
      String[][] games = {{"simon", "Chronomatron"}, {"numbers", "Ultrasequencer"}, {"pairings", "Superpairs"}};
      for (String[] game : games) {
         int top = 0, claims = 0;
         for (int t = 0; t <= 5; t++) {
            top = Math.max(top, (int) this.num("experimentation." + game[0] + ".best_score_" + t));
            claims += (int) this.num("experimentation." + game[0] + ".claims_" + t);
         }
         p.row("§7" + game[1], "§fbest " + top + " §8(" + claims + " done)");
      }
      p.bar("§7Metaphysical Serums", of((int) this.num("experimentation.serums_drank"), 3), this.num("experimentation.serums_drank") / 3);
      out.add(p);

      p = panel("Hunting", Items.LEAD).row("§7Unique Shards", this.amount("player_stats.unique_shards"));
      p.row("§7Shards Fused", this.amount("shards.fused"));
      for (String h : new String[]{"combat", "forest", "fishing", "salt"}) {
         p.row("§7" + PvScreen.nice(h) + " Hunts", this.amount("player_stats.shard_" + h + "_hunts"));
      }
      out.add(p);

      p = panel("Combat", Items.STONE_SWORD).row("§7Highest Damage", this.amount("player_stats.highest_damage"));
      p.row("§7Highest Critical Hit", this.amount("player_stats.highest_critical_damage"));
      p.row("§7Mythological Kills", this.amount("player_stats.mythos.kills"));
      p.row("§7Griffin Burrow Chains", this.amount("player_stats.mythos.burrows_chains_complete.total"));
      p.row("§7Zealot Loot Collected", this.amount("player_stats.end_island.special_zealot_loot_collected"));
      p.row("§7Best Dragon Damage", this.amount("player_stats.end_island.dragon_fight.most_damage.best"));
      out.add(p);

      Panel crystals = panel("Crystal Hollows Crystals", Items.AMETHYST_SHARD);
      for (String c : new String[]{"jade", "amber", "amethyst", "sapphire", "topaz", "jasper", "ruby", "opal", "aquamarine", "peridot", "onyx", "citrine"}) {
         crystals.row("§7" + PvScreen.nice(c), "§f" + (int) this.num("mining_core.crystals." + c + "_crystal.total_found") + " §8found");
      }
      out.add(crystals);

      p = panel("Taming", Items.BONE).row("§7Highest Pet Score", this.amount("leveling.highest_pet_score"));
      p.row("§7Pet XP Gained", this.amount("player_stats.pets.total_exp_gained"));
      p.row("§7Ore Milestone", this.amount("player_stats.pets.milestone.ores_mined"));
      p.row("§7Sea Creature Milestone", this.amount("player_stats.pets.milestone.sea_creatures_killed"));
      out.add(p);
      return out;
   }

   /** Crops with a gold medal or better in a contest. */
   private int golds() {
      java.util.Set<String> crops = new java.util.HashSet<>();
      for (String t : new String[]{"gold", "platinum", "diamond"}) {
         JsonElement e = this.at("jacobs_contest.unique_brackets." + t);
         if (e != null && e.isJsonArray()) {
            e.getAsJsonArray().forEach(c -> crops.add(c.getAsString()));
         }
      }
      return crops.size();
   }

   private static String crop(String id) {
      return switch (id) {
         case "INK_SACK:3" -> "Cocoa Beans";
         case "DOUBLE_PLANT" -> "Sunflower";
         case "CARROT_ITEM" -> "Carrot";
         case "POTATO_ITEM" -> "Potato";
         case "NETHER_STALK" -> "Nether Wart";
         case "MUSHROOM_COLLECTION" -> "Mushroom";
         default -> PvScreen.nice(id);
      };
   }

   /** The object's number entries, largest first. */
   private static List<Map.Entry<String, JsonElement>> numbers(JsonObject o) {
      List<Map.Entry<String, JsonElement>> l = new ArrayList<>(o.entrySet());
      l.removeIf(e -> !e.getValue().isJsonPrimitive() || !e.getValue().getAsJsonPrimitive().isNumber());
      l.sort((a, b) -> Double.compare(b.getValue().getAsDouble(), a.getValue().getAsDouble()));
      return l;
   }

   // ----- dungeons -----
   private static final String CATA = "dungeons.dungeon_types.catacombs.", MASTER = "dungeons.dungeon_types.master_catacombs.";
   static final String[] CLASSES = {"healer", "mage", "berserk", "archer", "tank"};

   private int runs(String type) {
      int n = 0;
      for (int f = 0; f <= 7; f++) {
         n += (int) this.num(type + "tier_completions." + f);
      }
      return n;
   }

   private static double toNext(double xp) {
      double left = xp;
      for (long need : PvLevels.DUNGEON) {
         if (left < need) {
            return need - left;
         }
         left -= need;
      }
      return 200_000_000 - left % 200_000_000;
   }

   /** Catacombs level, class average, secrets and runs. */
   List<Tile> dungeonTiles() {
      double xp = this.num(CATA + "experience");
      double cata = PvLevels.level(xp, PvLevels.DUNGEON, 99, 200_000_000L);
      double sum = 0;
      for (String c : CLASSES) {
         sum += PvLevels.level(this.num("dungeons.player_classes." + c + ".experience"), PvLevels.DUNGEON, 50, 0);
      }
      int normal = this.runs(CATA), master = this.runs(MASTER), runs = normal + master;
      double secrets = this.num("dungeons.secrets");
      return List.of(new Tile("Catacombs", String.valueOf((int) cata), fmt(toNext(xp)) + " XP left", cata - (int) cata),
         new Tile("Class Average", String.format(Locale.ROOT, "%.2f", sum / 5), this.text("dungeons.selected_dungeon_class"), -1),
         new Tile("Secrets", fmt(secrets), String.format(Locale.ROOT, "%.2f per run", runs == 0 ? 0 : secrets / runs), -1),
         new Tile("Runs", String.format(Locale.ROOT, "%,d", runs), fmt(master) + " master", -1));
   }

   List<Panel> dungeons() {
      List<Panel> out = new ArrayList<>();
      String sel = this.text("dungeons.selected_dungeon_class");
      Panel cls = panel("Classes", Items.IRON_SWORD);
      for (String c : CLASSES) {
         double cx = this.num("dungeons.player_classes." + c + ".experience");
         double lv = PvLevels.level(cx, PvLevels.DUNGEON, 50, 0);
         cls.bar((PvScreen.nice(c).equals(sel) ? "§a" : "§7") + PvScreen.nice(c) + " §f" + (int) lv, "§8" + fmt(cx) + " xp", lv >= 50 ? 1 : lv - (int) lv);
      }
      out.add(cls);

      Panel p = panel("Dungeon Records", Items.DIAMOND_SWORD);
      p.row("§7Catacombs XP", "§f" + fmt(this.num(CATA + "experience")));
      p.row("§7Mobs Killed", "§f" + fmt(this.total(CATA + "mobs_killed") + this.total(MASTER + "mobs_killed")));
      p.row("§7Watcher Kills", "§f" + fmt(this.total(CATA + "watcher_kills") + this.total(MASTER + "watcher_kills")));
      p.row("§7Most Damage", "§c" + fmt(Math.max(this.mostDamage(CATA), this.mostDamage(MASTER))));
      p.row("§7Most Healing", "§a" + fmt(Math.max(this.most(CATA + "most_healing"), this.most(MASTER + "most_healing"))));
      p.row("§7Best Score", "§f" + (int) Math.max(this.most(CATA + "best_score"), this.most(MASTER + "best_score")));
      p.row("§7Highest Floor", "§aF" + (int) this.num(CATA + "highest_tier_completed") + " §8/ §cM" + (int) this.num(MASTER + "highest_tier_completed"));
      p.row("§7Journals Found", "§f" + this.size("dungeons.dungeon_journal.unlocked_journals"));
      out.add(p);
      return out;
   }

   private double total(String path) {
      double n = 0;
      for (int f = 0; f <= 7; f++) {
         n += this.num(path + "." + f);
      }
      return n;
   }

   /** The highest value of any floor. */
   private double most(String path) {
      double best = 0;
      for (int f = 0; f <= 7; f++) {
         best = Math.max(best, this.num(path + "." + f));
      }
      return best;
   }

   private double mostDamage(String type) {
      double best = 0;
      for (int f = 0; f <= 7; f++) {
         best = Math.max(best, this.mostDamage(type, f));
      }
      return best;
   }

   /** Most damage with any class on a floor. */
   private double mostDamage(String type, int floor) {
      double best = 0;
      for (String c : CLASSES) {
         best = Math.max(best, this.num(type + "most_damage_" + c + "." + floor));
      }
      return best;
   }

   static final String[] FLOOR_HEAD = {"§7Floor", "§7Runs", "§7Score", "§7Fastest", "§eS", "§bS+", "§7Damage"};

   /** One line per floor: name, runs, best score, fastest, fastest S and S+, most damage. */
   List<String[]> floors(boolean master) {
      String t = master ? MASTER : CATA;
      List<String[]> out = new ArrayList<>();
      int all = 0;
      for (int f = master ? 1 : 0; f <= 7; f++) {
         int n = (int) this.num(t + "tier_completions." + f);
         all += n;
         double score = this.num(t + "best_score." + f), dmg = this.mostDamage(t, f);
         out.add(new String[]{(master ? "§cM" : "§a") + (f == 0 ? "E" : (master ? "" : "F") + f), "§f" + n,
            score <= 0 ? "§8-" : (score >= 300 ? "§b" : score >= 270 ? "§e" : "§f") + (int) score, "§f" + PvLevels.time((long) this.num(t + "fastest_time." + f)),
            "§e" + PvLevels.time((long) this.num(t + "fastest_time_s." + f)), "§b" + PvLevels.time((long) this.num(t + "fastest_time_s_plus." + f)), dmg <= 0 ? "§8-" : "§c" + fmt(dmg)});
      }
      out.add(new String[]{"§fAll", "§f" + all, "", "", "", "", ""});
      return out;
   }

   Panel recentRuns() {
      Panel p = panel("Recent Runs", Items.CLOCK);
      JsonElement e = this.at("dungeons.treasures.runs");
      if (e != null && e.isJsonArray()) {
         JsonArray a = e.getAsJsonArray();
         List<JsonObject> l = new ArrayList<>();
         a.forEach(r -> {
            if (r.isJsonObject()) {
               l.add(r.getAsJsonObject());
            }
         });
         l.sort((x, y) -> Double.compare(number(y.get("completion_ts")), number(x.get("completion_ts"))));
         for (JsonObject r : l.subList(0, Math.min(6, l.size()))) {
            boolean ms = r.has("dungeon_type") && r.get("dungeon_type").getAsString().startsWith("master");
            int tier = (int) number(r.get("dungeon_tier"));
            int team = r.has("participants") && r.get("participants").isJsonArray() ? r.getAsJsonArray("participants").size() : 0;
            p.row((ms ? "§cMaster " : "§aFloor ") + (tier == 0 ? "Entrance" : String.valueOf(tier)) + " §8" + team + " players", ago(number(r.get("completion_ts"))));
         }
      }
      return p;
   }

   // ----- crimson isle -----
   private static final String NETHER = "nether_island_player_data.";
   private static final String[] TROPHY = {"SULPHUR_SKITTER", "OBFUSCATED_FISH_1", "STEAMING_HOT_FLOUNDER", "GUSHER", "BLOBFISH", "OBFUSCATED_FISH_2", "SLUGFISH", "FLYFISH",
      "OBFUSCATED_FISH_3", "LAVA_HORSE", "MANA_RAY", "VOLCANIC_STONEFISH", "VANILLE", "SKELETON_FISH", "MOLDFIN", "SOUL_FISH", "KARATE_FISH", "GOLDEN_FISH"};

   List<Panel> crimson() {
      List<Panel> out = new ArrayList<>();
      String[][] dojo = {{"mob_kb", "Force"}, {"wall_jump", "Stamina"}, {"archer", "Mastery"}, {"sword_swap", "Swiftness"}, {"snake", "Discipline"}, {"lock_head", "Tenacity"}, {"fireball", "Control"}};
      Panel p = panel("Dojo", Items.LEATHER_CHESTPLATE);
      int total = 0;
      for (String[] d : dojo) {
         int pts = (int) this.num(NETHER + "dojo.dojo_points_" + d[0]);
         total += Math.max(0, pts);
         p.bar("§7" + d[1] + " " + PvScreen.dojoGrade(pts), "§f" + pts, pts / 1000.0);
      }
      p.row("§7Total", "§f" + total + " §6" + PvScreen.belt(total));
      out.add(p);

      String[][] tiers = {{"none", "Basic"}, {"hot", "Hot"}, {"burning", "Burning"}, {"fiery", "Fiery"}, {"infernal", "Infernal"}};
      p = panel("Kuudra", Items.MAGMA_CREAM);
      int runs = 0;
      for (String[] t : tiers) {
         int c = (int) this.num(NETHER + "kuudra_completed_tiers." + t[0]), wave = (int) this.num(NETHER + "kuudra_completed_tiers.highest_wave_" + t[0]);
         runs += c;
         p.row("§7" + t[1], "§f" + c + " runs" + (wave > 0 ? " §8wave " + wave : ""));
      }
      p.row("§7Total Runs", "§f" + runs);
      out.add(p);

      p = panel("Reputation", Items.BLAZE_POWDER).row("§7Faction", "§f" + this.text(NETHER + "selected_faction"));
      p.row("§5Mages", this.amount(NETHER + "mages_reputation"));
      p.row("§cBarbarians", this.amount(NETHER + "barbarians_reputation"));
      double high = Math.max(this.num(NETHER + "mages_reputation_highest"), this.num(NETHER + "barbarians_reputation_highest"));
      if (high > 0) {
         p.row("§7Highest", "§f" + fmt(high));
      }
      out.add(p);

      JsonObject fish = this.obj("trophy_fish");
      int[] kinds = new int[4];
      String[] suffix = {"_bronze", "_silver", "_gold", "_diamond"}, colors = {"§c", "§7", "§6", "§b"};
      Panel list = panel("Trophy Fish", Items.TROPICAL_FISH);
      int found = 0;
      for (String id : TROPHY) {
         String k = id.toLowerCase(Locale.ROOT);
         StringBuilder b = new StringBuilder();
         boolean any = false;
         for (int i = 0; i < 4; i++) {
            int n = (int) number(fish.get(k + suffix[i]));
            if (n > 0) {
               kinds[i]++;
               any = true;
            }
            b.append(i == 0 ? "" : " ").append(n > 0 ? colors[i] : "§8").append(n);
         }
         found += any ? 1 : 0;
         list.row((any ? "§f" : "§8") + PvScreen.nice(id).replace("Fish 1", "1").replace("Fish 2", "2").replace("Fish 3", "3"), b.toString());
      }
      p = panel("Trophy Fishing", Items.FISHING_ROD).row("§7Caught", "§f" + fmt(number(fish.get("total_caught"))));
      p.bar("§7Kinds Found", of(found, 18), found / 18.0);
      String[] names = {"§cBronze", "§7Silver", "§6Gold", "§bDiamond"};
      for (int i = 0; i < 4; i++) {
         p.bar(names[i], of(kinds[i], 18), kinds[i] / 18.0);
      }
      out.add(p);

      p = panel("Miniboss Kills", Items.WITHER_SKELETON_SKULL);
      String[][] bosses = {{"bladesoul", "Bladesoul"}, {"barbarian_duke_x", "Barbarian Duke X"}, {"mage_outlaw", "Mage Outlaw"}, {"ashfang", "Ashfang"}, {"magma_boss", "Magma Boss"}};
      JsonObject kills = this.obj("player_stats.kills");
      for (String[] b : bosses) {
         double n = 0;
         for (Map.Entry<String, JsonElement> e : kills.entrySet()) {
            n += base(e.getKey()).equals(b[0]) ? number(e.getValue()) : 0;
         }
         p.row("§7" + b[1], "§f" + fmt(n));
      }
      out.add(p);
      out.add(list);

      p = panel("Around the Isle", Items.NETHERRACK).row("§7Heavy Pearls", this.amount(NETHER + "matriarch.pearls_collected"));
      p.row("§7Last Matriarch Visit", ago(this.num(NETHER + "matriarch.last_attempt")));
      p.row("§7Abiphone Contacts", "§f" + this.obj(NETHER + "abiphone.contact_data").size());
      p.row("§7Abiphone Active", "§f" + this.size(NETHER + "abiphone.active_contacts"));
      p.row("§7Last Pablo Gift", ago(this.num(NETHER + "quests.pablo_quest.pablo_last_give")));
      out.add(p);
      return out;
   }

   // ----- rift -----
   List<Panel> rift() {
      List<Panel> out = new ArrayList<>();
      Panel p = panel("Motes", Items.AMETHYST_SHARD).row("§7Motes", "§d" + fmt(this.num("currencies.motes_purse")));
      p.row("§7Lifetime Motes", "§d" + fmt(this.num("player_stats.rift.lifetime_motes_earned")));
      p.row("§7Rift Visits", this.amount("player_stats.rift.visits"));
      p.row("§7Motes Orbs", this.amount("player_stats.rift.motes_orb_pickup"));
      int burgers = (int) this.num("rift.castle.grubber_stacks");
      p.bar("§7McGrubber's Burgers", of(burgers, 5), burgers / 5.0);
      out.add(p);

      p = panel("Rift Progress", Items.ENDER_EYE);
      Object[][] goals = {{"Enigma Souls", this.size("rift.enigma.found_souls"), 52}, {"Timecharms", this.size("rift.gallery.secured_trophies"), 8},
         {"Montezuma Pieces", this.size("rift.dead_cats.found_cats"), 9}, {"Porhtal's Eyes", this.size("rift.wither_cage.killed_eyes"), 7},
         {"Mirrorverse Rooms", this.size("rift.west_village.mirrorverse.visited_rooms"), 8}, {"Hacked Terminals", this.size("rift.west_village.crazy_kloon.hacked_terminals"), 8}};
      for (Object[] g : goals) {
         int got = (int) g[1], all = Math.max((int) g[2], got);
         p.bar("§7" + g[0], of(got, all), got / (double) all);
      }
      out.add(p);

      Map<String, Integer> visits = new HashMap<>();
      JsonElement tro = this.at("rift.gallery.secured_trophies");
      if (tro != null && tro.isJsonArray()) {
         for (JsonElement e : tro.getAsJsonArray()) {
            if (e.isJsonObject() && e.getAsJsonObject().has("type")) {
               visits.put(e.getAsJsonObject().get("type").getAsString(), (int) number(e.getAsJsonObject().get("visits")));
            }
         }
      }
      p = panel("Timecharms", Items.CLOCK);
      String[][] charms = {{"wyldly_supreme", "Supreme"}, {"mirrored", "mrahcemiT esrevrorriM"}, {"chicken_n_egg", "Chicken N Egg"}, {"citizen", "SkyBlock Citizen"},
         {"lazy_living", "Living"}, {"slime", "Globulate"}, {"vampiric", "Vampiric"}, {"mountain", "Celestial"}};
      for (String[] c : charms) {
         Integer v = visits.get(c[0]);
         p.row((v != null ? "§a✔ §f" : "§c✖ §8") + c[1], v != null ? "§7visit " + v : "");
      }
      out.add(p);

      JsonObject cat = this.obj("rift.dead_cats.montezuma");
      p = panel("Montezuma", Items.BONE);
      if (cat.has("tier") && cat.get("tier").isJsonPrimitive()) {
         String tier = cat.get("tier").getAsString();
         p.row("§7Rarity", PvScreen.rarity(tier) + PvScreen.nice(tier));
         p.row("§7Level", "§f" + PvLevels.petLevel(number(cat.get("exp")), tier, 100));
         p.row("§7XP", "§f" + fmt(number(cat.get("exp"))));
      } else {
         p.row("§8Not unlocked yet", "");
      }
      out.add(p);

      double vx = this.num("slayer.slayer_bosses.vampire.xp");
      p = panel("Stillgore Château", Items.REDSTONE).row("§7Vampire Slayer", "§cLevel " + PvLevels.slayerLevel("vampire", vx));
      p.row("§7Slayer XP", "§d" + fmt(vx));
      p.row("§7Effigies Broken", this.amount("player_stats.rift.castle_effigy_broken"));
      p.row("§7Sent to Prison", this.amount("player_stats.rift.castle_sent_to_prison"));
      out.add(p);

      p = panel("Wyld Woods & Lagoon", Items.BROWN_MUSHROOM).row("§7Larva Killed", this.amount("player_stats.rift.woods_larva_killed"));
      p.row("§7Odonata Bottled", this.amount("player_stats.rift.woods_odonata_bottled"));
      p.row("§7Mushrooms Popped", this.amount("player_stats.rift.lagoon_mushroom_popped_out"));
      p.row("§7Leech Supremes", this.amount("player_stats.rift.lagoon_leech_supreme_killed"));
      out.add(p);

      p = panel("West Village & Dreadfarm", Items.COOKED_BEEF).row("§7Hot Dogs Given", this.amount("player_stats.rift.west_hot_dogs_given"));
      p.row("§7Cake Eaten", this.amount("player_stats.rift.west_cake_part_eaten"));
      p.row("§7Vermin Vacuumed", this.amount("player_stats.rift.west_vermin_vacuumed.total"));
      p.row("§7Wilted Berberis", this.amount("player_stats.rift.dreadfarm_wilted_harvested"));
      p.row("§7Caducous Stems", this.amount("player_stats.rift.dreadfarm_caducous_harvested"));
      p.row("§7Agaricus Caps", this.amount("player_stats.rift.dreadfarm_agaricus_harvested"));
      out.add(p);

      p = panel("Plaza, Cave & Colosseum", Items.HAY_BLOCK).row("§7Hay Eaten", this.amount("rift.village_plaza.cowboy.hay_eaten"));
      p.row("§7Horsezooka Shots", this.amount("player_stats.rift.plaza_horsezooka_shot"));
      p.row("§7Balloons Popped", this.amount("player_stats.rift.popped_balloons"));
      p.row("§7Snakes Collected", this.amount("player_stats.rift.living_cave_snake_collected"));
      p.row("§7Living Metal Maxed", this.amount("player_stats.rift.living_metal_piece_maxed"));
      p.row("§7Bacte Defeated", this.amount("player_stats.rift.colosseum_bacte_defeated"));
      p.row("§7Best Rift Race", "§f" + PvLevels.time((long) this.num("player_stats.races.rift_race_best_time")));
      out.add(p);
      return out;
   }

   // ----- kills and deaths -----
   /** The mob without the level Hypixel adds to its id: zombie_soldier_83 is a zombie_soldier. */
   private static String base(String id) {
      return id.replaceFirst("_\\d+$", "").replaceFirst("^master_", "");
   }

   /** Kills or deaths, each mob once with all its levels, most first. */
   List<Count> counts(String path) {
      Map<String, PvBestiary.Mob> mobs = new HashMap<>();
      for (PvBestiary.Island is : PvBestiary.islands()) {
         for (PvBestiary.Mob mob : is.mobs()) {
            for (String id : mob.ids()) {
               mobs.putIfAbsent(id, mob);
               mobs.putIfAbsent(base(id), mob);
            }
         }
      }
      Map<String, Double> sums = new HashMap<>();
      Map<String, ItemStack> icons = new HashMap<>();
      for (Map.Entry<String, JsonElement> e : numbers(this.obj(path))) {
         String id = e.getKey(), b = base(id);
         if (id.equals("total")) {
            continue;
         }
         PvBestiary.Mob mob = mobs.getOrDefault(id, mobs.get(b));
         String name = mob != null ? mob.plain() : PvScreen.nice(b);
         sums.merge(name, e.getValue().getAsDouble(), Double::sum);
         icons.computeIfAbsent(name, n -> mob != null && !mob.icon().is(Items.PAPER) ? mob.icon() : new ItemStack(stand(b)));
      }
      List<Count> out = new ArrayList<>();
      sums.forEach((n, v) -> out.add(new Count(n, icons.get(n), v)));
      out.sort((a, b) -> Double.compare(b.amount(), a.amount()));
      return out;
   }

   private static final Object[][] MOB_ICONS = {{"void", Items.ENDER_PEARL}, {"fall", Items.FEATHER}, {"fire", Items.FLINT_AND_STEEL}, {"drown", Items.WATER_BUCKET}, {"trap", Items.TRIPWIRE_HOOK},
      {"player", Items.PLAYER_HEAD}, {"suffocation", Items.SAND}, {"cactus", Items.CACTUS}, {"unknown", Items.SKELETON_SKULL}, {"wither", Items.WITHER_SKELETON_SKULL}, {"skelet", Items.SKELETON_SKULL},
      {"archer", Items.BOW}, {"zombie", Items.ZOMBIE_HEAD}, {"undead", Items.ZOMBIE_HEAD}, {"crypt", Items.ZOMBIE_HEAD}, {"spider", Items.SPIDER_EYE}, {"brood", Items.SPIDER_EYE},
      {"wolf", Items.BONE}, {"ender", Items.ENDER_PEARL}, {"dragon", Items.DRAGON_HEAD}, {"creeper", Items.CREEPER_HEAD}, {"blaze", Items.BLAZE_ROD}, {"magma", Items.MAGMA_CREAM},
      {"slime", Items.SLIME_BALL}, {"ghast", Items.GHAST_TEAR}, {"pigman", Items.GOLD_NUGGET}, {"goblin", Items.GOLD_NUGGET}, {"guardian", Items.PRISMARINE_SHARD}, {"bat", Items.BAT_SPAWN_EGG},
      {"golem", Items.IRON_BLOCK}, {"witch", Items.POTION}, {"silverfish", Items.STONE_BRICKS}, {"pig", Items.PORKCHOP}, {"cow", Items.BEEF}, {"chicken", Items.CHICKEN}, {"sheep", Items.MUTTON},
      {"rabbit", Items.RABBIT}, {"squid", Items.INK_SAC}, {"shark", Items.PRISMARINE_SHARD}, {"minos", Items.GOLDEN_AXE}, {"mino", Items.GOLDEN_AXE}, {"ice", Items.ICE}, {"frozen", Items.ICE},
      {"snow", Items.SNOWBALL}, {"vampire", Items.REDSTONE}, {"leech", Items.REDSTONE}};

   private static Item stand(String id) {
      for (Object[] w : MOB_ICONS) {
         if (id.contains((String) w[0])) {
            return (Item) w[1];
         }
      }
      return Items.IRON_SWORD;
   }
}
