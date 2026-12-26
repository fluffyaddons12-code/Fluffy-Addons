package com.fluffyaddons.features.fishing;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.diana.DianaSounds;
import com.fluffyaddons.features.diana.PanelHud;
import com.fluffyaddons.features.itemvalue.ItemValue;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.screens.Screen;

/** The fishing counters: sea creatures, rare catches, speed, treasures, Magma Cores and Archfiend Dice. */
public final class FishingTrackers {
   private static final String[] VIEWS = {"Session", "Total"};
   private static final int RED = 0xFFFF7B7B;
   /** Seconds without your bobber in water or lava before a timer pauses; long enough to kill what you caught. */
   private static final int IDLE = 180;

   private FishingTrackers() {
   }

   private static FishingData data() {
      return Fishing.data();
   }

   private static boolean total(String id) {
      return data().total(id);
   }

   private static String badge(String id, boolean preview) {
      return VIEWS[!preview && total(id) ? 1 : 0];
   }

   private static void flip(String id) {
      data().flip(id);
      Fishing.changed();
   }

   private static int idle(String id) {
      return Opts.i(id, "idle", IDLE);
   }

   /** Starts every counter's session again; totals stay. */
   static void resetSessions() {
      Creatures.session = new TreeMap<>();
      java.util.Arrays.fill(Speed.n, 0);
      Speed.seconds = 0;
      Treasures.session = new FishingData.Treasure();
      Cores.session = new FishingData.Cores();
      DiceRolls.session = new FishingData.Dice();
      FishingProfit.reset(false);
   }

   static void idleRow(OptsScreen s) {
      s.slider("idle", "Pause the timer after", 30, 300, 10, IDLE, v -> Fishing.time(Math.round(v)) + " idle");
   }

   // ---------------------------------------------------------------- sea creatures

   /** Sea Creature Tracker: how often you caught each one. */
   public static final class Creatures extends Feature {
      public static final Creatures INSTANCE = new Creatures();
      private static final String ID = "seacreaturetracker";
      private static final String[] SORT = {"Most caught", "Least caught", "Rarest", "Most common"};
      private static Map<String, int[]> session = new TreeMap<>();
      private PanelHud hud;

      private Creatures() {
         super(ID, "Sea Creature Tracker", "Counts every sea creature you catch, with its share, Double Hooks and cocoons, for this session and in total", Category.FISHING, false);
      }

      @Override
      public String icon() {
         return "🦑";
      }

      @Override
      public void init() {
         Fishing.use(this, false);
         Fishing.CATCHES.add(c -> {
            if (!this.isEnabled() || !c.creature().dh() && c.creature().name().equals("Vanquisher")) return;
            add(session, c.creature().name(), 0, c.count());
            add(data().creatures, c.creature().name(), 0, c.count());
            if (c.dbl()) {
               add(session, c.creature().name(), 1, 1);
               add(data().creatures, c.creature().name(), 1, 1);
            }
            Fishing.changed();
            this.hud.refresh();
         });
         Fishing.COCOONS.add(c -> {
            if (!this.isEnabled() || c.name().equals("Vanquisher")) return;
            add(session, c.name(), 2, 1);
            add(data().creatures, c.name(), 2, 1);
            Fishing.changed();
         });
         this.hud = PanelHud.register(this, "Sea Creature Tracker", ID, 4, 160, 0xFF55AAFF, () -> Fishing.fished(300) && !Fishing.trophyArmor(), Creatures::panel)
            .onBadge(() -> flip(ID)).onReset(Creatures::reset);
      }

      private static void add(Map<String, int[]> to, String name, int at, int n) {
         to.computeIfAbsent(name, k -> new int[3])[at] += n;
      }

      private static void reset() {
         if (total(ID)) {
            data().creatures.clear();
            Fishing.changed();
         } else {
            session = new TreeMap<>();
         }
      }

      /** Double Hooks out of all catches, for the party command. */
      static String doubleHooks() {
         int[] n = sum(session);
         int catches = n[0] - n[1];
         return n[0] == 0 ? null : "Double Hook: " + n[1] + " of " + catches + " catches (" + percent(n[1], catches) + ") [Session]";
      }

      private static int[] sum(Map<String, int[]> map) {
         int[] n = new int[3];
         for (int[] v : map.values()) for (int i = 0; i < 3; i++) n[i] += v[i];
         return n;
      }

      private static String percent(double part, double all) {
         return all <= 0 ? "0%" : String.format(Locale.ROOT, "%.1f%%", part * 100.0 / all);
      }

      private static PanelHud.Panel panel(boolean preview) {
         Map<String, int[]> map = total(ID) ? data().creatures : session;
         if (preview) {
            map = new TreeMap<>(Map.of("Thunder", new int[]{12, 1, 0}, "Lord Jawbus", new int[]{3, 0, 1}, "Fire Eel", new int[]{140, 11, 0}));
         } else if (map.isEmpty()) {
            return null;
         }
         boolean onlyRare = Opts.b(ID, "rare", false);
         List<Map.Entry<String, int[]>> list = new ArrayList<>();
         for (Map.Entry<String, int[]> e : map.entrySet()) {
            Fishing.Creature c = Fishing.creature(e.getKey());
            if (c != null && (!onlyRare || c.rare())) list.add(e);
         }
         Comparator<Map.Entry<String, int[]>> count = Comparator.comparingInt(e -> e.getValue()[0]);
         Comparator<Map.Entry<String, int[]>> rarity = Comparator.comparingInt(e -> "fa956d".indexOf(Fishing.creature(e.getKey()).color()));
         int sort = Opts.i(ID, "sort", 0);
         list.sort(sort == 0 ? count.reversed() : sort == 1 ? count : sort == 2 ? rarity.thenComparing(count).reversed() : rarity.thenComparing(count.reversed()));
         int[] all = sum(map);
         PanelHud.Panel p = new PanelHud.Panel("Sea Creatures");
         p.badge = badge(ID, preview);
         int max = Opts.i(ID, "lines", 8);
         int left = 0;
         for (int i = 0; i < list.size(); i++) {
            int[] n = list.get(i).getValue();
            if (i >= max) {
               left += n[0];
               continue;
            }
            boolean share = Opts.b(ID, "percent", true);
            StringBuilder extra = new StringBuilder(share ? percent(n[0], all[0]) : "");
            if (n[1] > 0 && Opts.b(ID, "dh", true)) extra.append(extra.isEmpty() ? "§b(" : " §b(").append(n[1]).append(" DH)");
            if (n[2] > 0 && Opts.b(ID, "cocoon", true)) extra.append(extra.isEmpty() ? "§f(" : " §f(").append(n[2]).append(" cocoon)");
            p.row(Fishing.creature(list.get(i).getKey()).shown(), Fishing.num(n[0]), extra.isEmpty() ? null : extra.toString());
         }
         if (left > 0) p.row("Others", Fishing.num(left), Opts.b(ID, "percent", true) ? percent(left, all[0]) : null);
         p.row("Total", Fishing.num(all[0]), percent(all[1], all[0] - all[1]) + " DH", PanelHud.GOOD);
         return p;
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, s -> {
            PanelHud.options(s, ID, 0xFF55AAFF);
            s.dropdown("sort", "Order", SORT, 0)
               .toggle("rare", "Only rare ones", false)
               .slider("lines", "Lines", 3, 30, 1, 8, v -> String.valueOf(Math.round(v)))
               .toggle("percent", "Show the share of each", true)
               .toggle("dh", "Show Double Hooks", true)
               .toggle("cocoon", "Show cocoons", true);
            PanelHud.clickRow(s, "Reset or change the view");
         });
      }
   }

   // ---------------------------------------------------------------- rare catches

   /** Rare Catch Tracker: catches since the last Thunder, Jawbus, Yeti and so on, with averages, per island. */
   public static final class Rare extends Feature {
      public static final Rare INSTANCE = new Rare();
      private static final String ID = "rarecatchtracker";
      /** Place and its creatures, then drops as "drop=creature it comes from". */
      private static final String[][] PLACES = {
         {"Crimson Isle", "Thunder", "Lord Jawbus", "Fiery Scuttler", "Ragnarok", "Plhlegblast", "Radioactive Vial=Lord Jawbus"},
         {"Jerry's Workshop", "Yeti", "Reindrake"},
         {"Backwater Bayou", "Titanoboa", "Titanoboa Shed=Titanoboa", "Snake Eyes=Titanoboa"},
         {"Moonglade", "The Loch Emperor", "Nessie"},
         {"Torrhus Canyon", "Silkbreeze", "Giant Isopod"},
         {"Lotus Atoll", "Puddle Jumper", "Frog Prince", "Prince's Crown Jewel=Frog Prince"},
         {"Hub", "Hub Guardian", "Water Hydra"}
      };
      private static final String[] HOTSPOT = {"", "Wiki Tiki", "Tiki Mask=Wiki Tiki"};
      private PanelHud hud;

      private Rare() {
         super(ID, "Rare Catch Tracker", "Shows how many catches ago your last Thunder, Lord Jawbus, Yeti, Titanoboa, Nessie and other rare sea creatures and their drops were, with your average", Category.FISHING, false);
      }

      @Override
      public String icon() {
         return "◎";
      }

      private static String[] place() {
         for (String[] p : PLACES) if (Fishing.on(p[0]) || p[0].equals("Moonglade") && Fishing.moonglade()) return p;
         return null;
      }

      /** Whether this creature can bite right now, so that only those catches count for it. */
      private static boolean possible(String name) {
         return switch (name) {
            case "Fiery Scuttler", "Ragnarok" -> Fishing.inHotspot();
            case "Plhlegblast" -> Fishing.area().contains("Plhlegblast Pool");
            default -> true;
         };
      }

      private static boolean waterHotspot() {
         return Fishing.inHotspot() && !Fishing.on("Crimson Isle");
      }

      @Override
      public void init() {
         Fishing.use(this, false);
         Fishing.CATCHES.add(c -> {
            if (!this.isEnabled() || c.creature().name().equals("Vanquisher")) return;
            boolean lava = c.creature().types().contains("CRIMSON_ISLE_LAVA");
            if (c.creature().types().contains("MOONGLADE_MARSH_LAVA") || Fishing.on("Crimson Isle") && !lava) return;
            String[] p = place();
            if (p != null) caught(p, c);
            if (waterHotspot()) caught(HOTSPOT, c);
            Fishing.changed();
            this.hud.refresh();
         });
         Fishing.DROPS.add(d -> {
            if (!this.isEnabled() || d.change() < 0) return;
            String[] p = place();
            if (p != null) dropped(p, d);
            if (!Fishing.on("Crimson Isle")) dropped(HOTSPOT, d);
         });
         this.hud = PanelHud.register(this, "Rare Catch Tracker", ID, 4, 230, 0xFFFFB454, () -> Fishing.fished(300) && !Fishing.trophyArmor(), Rare::panel).onReset(Rare::reset);
      }

      private static FishingData.Since since(String name) {
         return data().since.computeIfAbsent(name, k -> new FishingData.Since());
      }

      private static void caught(String[] p, Fishing.Catch c) {
         String name = c.creature().name();
         for (int i = 1; i < p.length; i++) {
            int drop = p[i].indexOf('=');
            if (drop > 0) {
               if (p[i].substring(drop + 1).equals(name)) since(p[i].substring(0, drop)).catches += c.count();
            } else if (p[i].equals(name)) {
               found(since(name), c.creature().shown(), "catch", "catches");
            } else if (possible(p[i])) {
               FishingData.Since s = since(p[i]);
               s.catches++;
               if (p[i].equals("Lord Jawbus") && s.catches % 1000 == 0 && Opts.b(ID, "dry", true)) {
                  Fishing.alert(ID, "", "§cNo §dLord Jawbus §cfor " + Fishing.num(s.catches) + " catches");
                  Chat.mod("§cYikes! No §dLord Jawbus §cfor " + Fishing.num(s.catches) + " catches...");
               }
            }
         }
      }

      private static void dropped(String[] p, Fishing.Drop d) {
         for (int i = 1; i < p.length; i++) {
            int drop = p[i].indexOf('=');
            if (drop < 0 || !p[i].substring(0, drop).equals(d.name())) continue;
            String from = p[i].substring(drop + 1);
            FishingData.Since s = since(d.name());
            // Two at once from one creature.
            if (s.catches == 0 && s.times > 0) {
               s.times++;
               continue;
            }
            found(s, "§6" + d.name(), from, from + (from.endsWith("s") ? "es" : "s"));
            Fishing.changed();
         }
      }

      private static void found(FishingData.Since s, String shown, String one, String many) {
         // The catch itself counts too; for a drop its creature was already counted.
         if (one.equals("catch")) s.catches++;
         long now = Fishing.now();
         if (Opts.b(ID, "chat", true)) {
            Chat.mod((s.catches == 1 ? "§c§lB2B! " : "") + "§7It took §f" + Fishing.num(s.catches) + " §7" + (s.catches == 1 ? one : many)
               + (s.lastAt > 0 ? " (§f" + Fishing.time((now - s.lastAt) / 1000) + "§7)" : "") + " to get " + shown + "§7.");
         }
         s.times++;
         s.sum += s.catches;
         s.catches = 0;
         s.lastAt = now;
      }

      private static void reset() {
         String[] p = place();
         if (p != null) remove(p);
         if (waterHotspot()) remove(HOTSPOT);
         Fishing.changed();
      }

      private static void remove(String[] p) {
         for (int i = 1; i < p.length; i++) data().since.remove(p[i].contains("=") ? p[i].substring(0, p[i].indexOf('=')) : p[i]);
      }

      private static PanelHud.Panel panel(boolean preview) {
         PanelHud.Panel p = new PanelHud.Panel("Rare Catches");
         if (preview) return p.row("§6Thunder", "87 ago", "avg 104  12m 05s").row("§dLord Jawbus", "412 ago", "avg 640  1h 20m").row("§dRadioactive Vial", "9 ago", "2 found");
         boolean any = false;
         String[] at = place();
         if (at != null) any = rows(p, at);
         if (waterHotspot()) any |= rows(p, HOTSPOT);
         return any ? p : null;
      }

      private static boolean rows(PanelHud.Panel p, String[] at) {
         boolean any = false;
         for (int i = 1; i < at.length; i++) {
            int drop = at[i].indexOf('=');
            String name = drop < 0 ? at[i] : at[i].substring(0, drop);
            FishingData.Since s = data().since.get(name);
            if (s == null || s.catches == 0 && s.lastAt == 0 || drop < 0 && !possible(name)) continue;
            any = true;
            String when = s.lastAt == 0 || !Opts.b(ID, "time", true) ? "" : "  " + Fishing.time((Fishing.now() - s.lastAt) / 1000);
            Fishing.Creature c = Fishing.creature(name);
            p.row(c == null ? "§6" + name : c.shown(), Fishing.num(s.catches) + " ago", (drop > 0 ? s.times + " found" : s.times == 0 ? "avg ?" : "avg " + Fishing.num(s.sum / s.times)) + when);
         }
         return any;
      }

      /** /fluffy fishing since "name" catches [times]: to bring your own numbers in. */
      static boolean set(String name, int catches, int times) {
         String real = null;
         List<String[]> all = new ArrayList<>(List.of(PLACES));
         all.add(HOTSPOT);
         for (String[] p : all) {
            for (int i = 1; i < p.length; i++) {
               String n = p[i].contains("=") ? p[i].substring(0, p[i].indexOf('=')) : p[i];
               if (n.equalsIgnoreCase(name)) real = n;
            }
         }
         if (real == null) return false;
         FishingData.Since s = since(real);
         s.catches = catches;
         if (times >= 0) s.times = times;
         Fishing.changed();
         return true;
      }

      static List<String> names() {
         List<String> out = new ArrayList<>();
         for (String[] p : PLACES) for (int i = 1; i < p.length; i++) out.add(p[i].contains("=") ? p[i].substring(0, p[i].indexOf('=')) : p[i]);
         out.add("Wiki Tiki");
         out.add("Tiki Mask");
         return out;
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, s -> {
            PanelHud.options(s, ID, 0xFFFFB454);
            s.toggle("time", "Show how long ago", true)
               .toggle("chat", "Chat line when you get one", true)
               .toggle("dry", "Alert every 1,000 catches without Lord Jawbus", true);
            DianaSounds.options(s, ID, "sound", "Sound", DianaSounds.PLING, 1.0);
            PanelHud.clickRow(s, "Reset this island");
         });
      }
   }

   // ---------------------------------------------------------------- speed

   /** Fishing Speed: catches and sea creatures per hour. */
   public static final class Speed extends Feature {
      public static final Speed INSTANCE = new Speed();
      private static final String ID = "fishingspeed";
      /** All reels, sea creature catches, creatures with Double Hooks, and with cocoons too. */
      private static final int[] n = new int[4];
      private static final String[] LABELS = {"Catches", "Sea creature catches", "Sea creatures", "With cocoons"};
      private static final String[] KEYS = {"all", "catches", "creatures", "cocoons"};
      private static long seconds;

      private Speed() {
         super(ID, "Fishing Speed", "Shows your catches and sea creatures per hour, with a timer that pauses when you stop fishing", Category.FISHING, false);
      }

      @Override
      public String icon() {
         return "»";
      }

      @Override
      public void init() {
         Fishing.use(this, false);
         Fishing.REELS.add(() -> {
            if (this.isEnabled()) n[0]++;
         });
         Fishing.CATCHES.add(c -> {
            if (!this.isEnabled() || c.creature().name().equals("Vanquisher")) return;
            n[1]++;
            n[2] += c.count();
            n[3] += c.count();
         });
         Fishing.COCOONS.add(c -> {
            if (this.isEnabled() && !c.name().equals("Vanquisher")) n[3]++;
         });
         Fishing.SECONDS.add(() -> {
            if (this.isEnabled() && Fishing.counting(idle(ID))) seconds++;
         });
         PanelHud.register(this, "Fishing Speed", ID, 4, 270, 0xFF5BE584, () -> seconds > 0 && Fishing.fished(300), preview -> {
            PanelHud.Panel p = new PanelHud.Panel("");
            int[] v = preview ? new int[]{310, 92, 104, 109} : n;
            long s = preview ? 1800 : seconds;
            for (int i = 0; i < 4; i++) {
               if (Opts.b(ID, KEYS[i], true) && (i == 0 || !Fishing.trophyArmor())) p.row(LABELS[i], Fishing.num(Fishing.perHour(v[i], s)) + "/h", Opts.b(ID, "raw", true) ? Fishing.num(v[i]) : null);
            }
            return p.row("Time", Fishing.time(s), preview || Fishing.counting(idle(ID)) ? null : "paused");
         }).onReset(() -> {
            java.util.Arrays.fill(n, 0);
            seconds = 0;
         });
      }

      static String perHour(int stat) {
         if (!INSTANCE.isEnabled() || seconds == 0 || n[stat] == 0) return null;
         return Fishing.num(Fishing.perHour(n[stat], seconds)) + (stat == 0 ? " catches/h (" : " sea creatures/h (") + Fishing.num(n[stat]) + " total in " + Fishing.time(seconds) + ")";
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, s -> {
            PanelHud.options(s, ID, 0);
            for (int i = 0; i < 4; i++) s.toggle(KEYS[i], LABELS[i] + " per hour", true);
            s.toggle("raw", "Counts beside the rates", true);
            idleRow(s);
            PanelHud.clickRow(s, "Reset");
         });
      }
   }

   // ---------------------------------------------------------------- treasure

   /** Treasure Tracker: treasure catches by quality and the Treasure Dye meter. */
   public static final class Treasures extends Feature {
      public static final Treasures INSTANCE = new Treasures();
      private static final String ID = "treasuretracker";
      private static final Pattern CATCH = Pattern.compile("^\\W*(GOOD|GREAT|OUTSTANDING)( JUNK)? CATCH!.*$");
      private static FishingData.Treasure session = new FishingData.Treasure();
      private static long lastAt;

      private Treasures() {
         super(ID, "Treasure Tracker", "Counts good, great and outstanding treasure catches and junk, Treasure Dyes, and shows how full the Treasure Dye meter is", Category.FISHING, false);
      }

      @Override
      public String icon() {
         return "◆";
      }

      @Override
      public void init() {
         Fishing.use(this, false);
         Fishing.CHAT.add(s -> {
            if (!this.isEnabled()) return;
            if (s.contains("Treasure Dye") && s.contains("WOW! ") && s.contains(Fishing.self())) {
               for (FishingData.Treasure t : both()) {
                  t.dyes++;
                  t.meterGood = t.meterGreat = t.meterOutstanding = 0;
               }
               lastAt = Fishing.now();
               Fishing.changed();
               return;
            }
            if (!s.contains(" CATCH!")) return;
            Matcher m = CATCH.matcher(s);
            if (!m.matches()) return;
            boolean junk = m.group(2) != null;
            for (FishingData.Treasure t : both()) {
               switch (m.group(1)) {
                  case "GOOD" -> {
                     if (junk) t.goodJunk++;
                     else t.good++;
                     t.meterGood++;
                  }
                  case "GREAT" -> {
                     if (junk) t.greatJunk++;
                     else t.great++;
                     t.meterGreat++;
                  }
                  default -> {
                     if (junk) t.outstandingJunk++;
                     else t.outstanding++;
                     t.meterOutstanding++;
                  }
               }
            }
            lastAt = Fishing.now();
            Fishing.changed();
         });
         PanelHud.register(this, "Treasure Tracker", ID, 4, 310, 0xFFFFC94D, () -> Fishing.now() - lastAt < 120_000L && Fishing.here(), Treasures::panel).onBadge(() -> flip(ID)).onReset(() -> {
            if (total(ID)) {
               data().treasure = new FishingData.Treasure();
               Fishing.changed();
            } else {
               session = new FishingData.Treasure();
            }
         });
      }

      private static FishingData.Treasure[] both() {
         return new FishingData.Treasure[]{session, data().treasure};
      }

      private static PanelHud.Panel panel(boolean preview) {
         FishingData.Treasure t = total(ID) ? data().treasure : session;
         if (preview) {
            t = new FishingData.Treasure();
            t.good = 420;
            t.great = 61;
            t.outstanding = 4;
            t.meterGreat = 61;
            t.meterOutstanding = 4;
         }
         PanelHud.Panel p = new PanelHud.Panel("");
         p.badge = badge(ID, preview);
         int all = Opts.b(ID, "percent", true) ? Math.max(1, t.good + t.great + t.outstanding + t.goodJunk + t.greatJunk + t.outstandingJunk) : 0;
         row(p, "§6Good", t.good + t.goodJunk, all, t.goodJunk);
         row(p, "§5Great", t.great + t.greatJunk, all, t.greatJunk);
         row(p, "§dOutstanding", t.outstanding + t.outstandingJunk, all, t.outstandingJunk);
         p.row("Dyes", String.valueOf(t.dyes));
         if (Opts.b(ID, "meter", true)) {
            // What one catch of each quality adds: 1 in 1,000,000, 100,000 and 10,000.
            double meter = t.meterOutstanding / 1e4 + t.meterGreat / 1e5 + t.meterGood / 1e6;
            p.row("Dye meter", String.format(Locale.ROOT, "%.3f%%", meter * 100.0));
         }
         return p;
      }

      private static void row(PanelHud.Panel p, String label, int n, int all, int junk) {
         String share = all > 0 ? String.format(Locale.ROOT, "%.1f%%", n * 100.0 / all) : "";
         String extra = junk > 0 ? share + (share.isEmpty() ? "" : "  ") + junk + " junk" : share;
         p.row(label, Fishing.num(n), extra.isEmpty() ? null : extra);
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, s -> {
            PanelHud.options(s, ID, 0);
            s.toggle("percent", "Show the share of each", true)
               .toggle("meter", "Treasure Dye meter", true);
            PanelHud.clickRow(s, "Reset or change the view");
         });
      }
   }

   // ---------------------------------------------------------------- magma cores

   /** Magma Core Tracker: cores and coins from lava fishing in the Crystal Hollows. */
   public static final class Cores extends Feature {
      public static final Cores INSTANCE = new Cores();
      private static final String ID = "magmacoretracker";
      private static FishingData.Cores session = new FishingData.Cores();
      private static long lastAt;

      private Cores() {
         super(ID, "Magma Core Tracker", "Crystal Hollows lava fishing: counts sea creatures and Magma Cores, with cores and coins per hour", Category.FISHING, false);
      }

      @Override
      public String icon() {
         return "●";
      }

      @Override
      public int iconColor() {
         return 0xFFFF7A3D;
      }

      @Override
      public void init() {
         Fishing.use(this, false);
         Fishing.CATCHES.add(c -> {
            if (!this.isEnabled() || !Fishing.on("Crystal Hollows") || !c.creature().types().contains("MAGMA_FIELDS")) return;
            lastAt = Fishing.now();
            session.creatures += c.count();
            data().cores.creatures += c.count();
            Fishing.changed();
         });
         Fishing.DROPS.add(d -> {
            if (!this.isEnabled() || !d.name().equals("Magma Core") || !Fishing.on("Crystal Hollows") || lastAt == 0) return;
            session.cores += d.amount() * d.change();
            data().cores.cores += d.amount() * d.change();
            Fishing.changed();
         });
         Fishing.SECONDS.add(() -> {
            if (!this.isEnabled() || lastAt == 0 || Fishing.now() - lastAt > idle(ID) * 1000L || !Fishing.on("Crystal Hollows") || !Fishing.counting(300)) return;
            session.seconds++;
            data().cores.seconds++;
            Fishing.changed();
         });
         PanelHud.register(this, "Magma Core Tracker", ID, 4, 350, 0xFFFF7A3D, () -> Fishing.now() - lastAt < 300_000L && Fishing.on("Crystal Hollows"), Cores::panel).onBadge(() -> flip(ID)).onReset(() -> {
            if (total(ID)) {
               data().cores = new FishingData.Cores();
               Fishing.changed();
            } else {
               session = new FishingData.Cores();
            }
         });
      }

      private static PanelHud.Panel panel(boolean preview) {
         FishingData.Cores c = total(ID) ? data().cores : session;
         if (preview) {
            c = new FishingData.Cores();
            c.creatures = 122;
            c.cores = 14;
            c.seconds = 1800;
         }
         double coins = c.cores * ItemValue.unitPrice("MAGMA_CORE", Opts.b(ID, "offer", true));
         PanelHud.Panel p = new PanelHud.Panel("");
         p.badge = badge(ID, preview);
         return p.row("Sea creatures", Fishing.num(c.creatures), Fishing.num(Fishing.perHour(c.creatures, c.seconds)) + "/h")
            .row("Magma Cores", Fishing.num(c.cores), Fishing.num(Fishing.perHour(c.cores, c.seconds)) + "/h")
            .row("Coins", ItemValue.shortNum(coins), ItemValue.shortNum(Fishing.perHour(coins, c.seconds)) + "/h", PanelHud.WARN)
            .row("Time", Fishing.time(c.seconds));
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, s -> {
            PanelHud.options(s, ID, 0);
            s.toggle("offer", "Use Bazaar sell offer prices", true);
            idleRow(s);
            PanelHud.clickRow(s, "Reset or change the view");
         });
      }
   }

   // ---------------------------------------------------------------- dice

   /** Archfiend Dice Tracker: rolls, wins and profit. */
   public static final class DiceRolls extends Feature {
      public static final DiceRolls INSTANCE = new DiceRolls();
      private static final String ID = "dicetracker";
      private static final Pattern ROLL = Pattern.compile("^Your (High Class )?Archfiend Dice rolled a (\\d)!.*$");
      private static final double[] COST = {666_000, 6_600_000};
      private static final double[] WIN = {15_000_000, 100_000_000};
      private static final String[] IDS = {"ARCHFIEND_DICE", "HIGH_CLASS_ARCHFIEND_DICE"};
      private static final String[] NAMES = {"§5Archfiend Dice", "§6High Class Dice"};
      private static FishingData.Dice session = new FishingData.Dice();
      private static long lastAt;

      private DiceRolls() {
         super(ID, "Archfiend Dice Tracker", "Counts your Archfiend and High Class Archfiend Dice rolls, sixes and sevens, and your profit or loss", Category.GAMBLING, false);
      }

      @Override
      public String icon() {
         return "⚅";
      }

      @Override
      public void init() {
         // Dice are rolled anywhere, so this one listens on its own.
         com.fluffyaddons.core.util.ChatBus.listen((msg, overlay) -> {
            if (overlay || !this.isEnabled() || !Skyblock.inSkyblock()) return;
            String s = PlainText.trimmed(msg);
            if (!s.startsWith("Your ") || !s.contains("Archfiend Dice rolled")) return;
            Matcher m = ROLL.matcher(s);
            if (m.matches()) roll(m.group(1) == null ? 0 : 1, Integer.parseInt(m.group(2)));
         });
         PanelHud.register(this, "Archfiend Dice", ID, -4, 60, 0xFFB57BFF, () -> Fishing.now() - lastAt < 60_000L, DiceRolls::panel).onBadge(() -> flip(ID)).onReset(() -> {
            if (total(ID)) {
               data().dice = new FishingData.Dice();
               Fishing.changed();
            } else {
               session = new FishingData.Dice();
            }
         });
      }

      private static void roll(int kind, int number) {
         lastAt = Fishing.now();
         double won = -COST[kind];
         // A six or a seven uses the dice up.
         if (number >= 6) won -= ItemValue.unitPrice(IDS[kind], false);
         if (number == 6) won += WIN[kind];
         if (number == 7) won += ItemValue.unitPrice("DYE_ARCHFIEND", false);
         for (FishingData.Dice d : new FishingData.Dice[]{session, data().dice}) {
            d.n[kind * 3]++;
            if (number >= 6) d.n[kind * 3 + number - 5]++;
            d.profit[kind] += won;
         }
         Fishing.changed();
         if (number >= 6 && Opts.b(ID, "chat", true)) Chat.mod("§7Your " + NAMES[kind] + " §7rolled a §d" + number + "§7: §6" + ItemValue.shortNum(won) + " coins");
      }

      private static PanelHud.Panel panel(boolean preview) {
         FishingData.Dice d = total(ID) ? data().dice : session;
         if (preview) {
            d = new FishingData.Dice();
            d.n = new int[]{42, 3, 0, 8, 0, 0};
            d.profit = new double[]{-1_200_000, -52_800_000};
         }
         PanelHud.Panel p = new PanelHud.Panel("");
         p.badge = badge(ID, preview);
         for (int k = 0; k < 2; k++) {
            if (d.n[k * 3] == 0) continue;
            p.row(NAMES[k], Fishing.num(d.n[k * 3]) + " rolls", d.n[k * 3 + 1] + "x 6  " + d.n[k * 3 + 2] + "x 7");
            p.row("Profit", ItemValue.shortNum(d.profit[k]), null, d.profit[k] < 0 ? RED : PanelHud.GOOD);
         }
         double all = d.profit[0] + d.profit[1];
         return d.n[0] > 0 && d.n[3] > 0 ? p.row("Both", ItemValue.shortNum(all), null, all < 0 ? RED : PanelHud.GOOD) : p;
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, s -> {
            PanelHud.options(s, ID, 0);
            s.toggle("chat", "Chat line for a six or seven", true);
            PanelHud.clickRow(s, "Reset or change the view");
         });
      }
   }
}
