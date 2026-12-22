package com.fluffyaddons.features.fishing;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.HudMessage;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.FishingRodItem;

/** Shark Counter (Fishing Festival) and Fishing Bests. Both read your own catch messages in chat. */
public final class FishingRecords {
   /** Start of SkyBlock year 1, and the length of a SkyBlock day and month, in real milliseconds. */
   private static final long EPOCH = 1_560_275_700_000L;
   private static final long DAY = 20 * 60_000L;
   private static final long MONTH = 31 * DAY;
   /** The festival runs on the first 3 days of a SkyBlock month: one real hour. */
   private static final long FESTIVAL = 3 * DAY;

   private static final String[] SHARKS = {"Nurse Shark", "Blue Shark", "Tiger Shark", "Great White Shark"};
   private static final String[] SHARK_MESSAGES = {
      "A tiny fin emerges from the water, you've caught a Nurse Shark.",
      "You spot a fin as blue as the water it came from, it's a Blue Shark.",
      "A striped beast bounds from the depths, the wild Tiger Shark!",
      "Hide no longer, a Great White Shark has tracked your scent and thirsts for your blood!"
   };
   private static final String[] COLORS = {"§a", "§9", "§5", "§6"};
   private static final Pattern TREASURE = Pattern.compile("^\\W*(GOOD|GREAT|OUTSTANDING) CATCH! You caught ");

   private static long doubleHookAt;
   private static int doubleStreak, treasureStreak, greatStreak;

   private FishingRecords() {
   }

   /** Saved counts, bests and HUD positions. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos sharkHud = new HudPos(0.01F, 0.40F);
      public HudPos bestsHud = new HudPos(0.01F, 0.55F);
      /** Festival the counts belong to (SkyBlock month number), kept so a relog or server switch loses nothing. */
      public long festival = -1;
      public int[] sharks = new int[4];
      public boolean reported = true;
      /** Bests from before this festival, to tell whether it beat them. */
      public int oldBestSharks, oldBestGreatWhites;
      public int bestSharks, bestGreatWhites, bestDoubleHooks, bestTreasures, bestGreatTreasures;

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load("fishingrecords", Cfg.class, Cfg::new);
            if (instance.sharks == null || instance.sharks.length != 4) instance.sharks = new int[4];
         }
         return instance;
      }

      void save() {
         JsonConfig.save("fishingrecords", this);
      }

      int total() {
         return this.sharks[0] + this.sharks[1] + this.sharks[2] + this.sharks[3];
      }
   }

   private static long festivalNow() {
      return Math.floorDiv(System.currentTimeMillis() - EPOCH, MONTH);
   }

   /** Milliseconds until the end of a festival, negative once it is over. */
   private static long left(long festival) {
      return EPOCH + festival * MONTH + FESTIVAL - System.currentTimeMillis();
   }

   private static boolean active() {
      return SharkCounter.INSTANCE.isEnabled() || Bests.INSTANCE.isEnabled();
   }

   private static boolean holdingRod() {
      Minecraft mc = Minecraft.getInstance();
      return mc.player != null && mc.player.getMainHandItem().getItem() instanceof FishingRodItem;
   }

   private static void ping() {
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 1.0F)));
   }

   private static void onChat(String s) {
      if (s.startsWith("It's a Double Hook!")) {
         doubleHookAt = System.currentTimeMillis();
         return;
      }
      if (s.startsWith("FISHING FESTIVAL") && s.contains("concluded")) {
         report();
         return;
      }
      Matcher m = TREASURE.matcher(s);
      if (m.find()) {
         onTreasure(!m.group(1).equals("GOOD"));
         return;
      }
      int shark = -1;
      for (int i = 0; i < SHARK_MESSAGES.length; i++) {
         if (s.equals(SHARK_MESSAGES[i])) shark = i;
      }
      if (shark < 0 && !CREATURES.contains(s)) return;
      // The double hook line comes right before the creature's own line.
      boolean dbl = System.currentTimeMillis() - doubleHookAt < 1000L;
      doubleHookAt = 0;
      if (shark >= 0) onShark(shark, dbl ? 2 : 1);
      onCreature(dbl);
   }

   private static void onShark(int type, int amount) {
      Cfg c = Cfg.get();
      long now = festivalNow();
      if (c.festival != now) {
         c.festival = now;
         c.sharks = new int[4];
         c.oldBestSharks = c.bestSharks;
         c.oldBestGreatWhites = c.bestGreatWhites;
      }
      c.reported = false;
      c.sharks[type] += amount;
      c.bestSharks = Math.max(c.bestSharks, c.total());
      c.bestGreatWhites = Math.max(c.bestGreatWhites, c.sharks[3]);
      c.save();
   }

   /** End of the festival: one chat summary, with a note when it beat your best. */
   private static void report() {
      Cfg c = Cfg.get();
      if (c.reported) return;
      c.reported = true;
      c.save();
      int total = c.total();
      if (total == 0) return;
      if (SharkCounter.INSTANCE.isEnabled() && Opts.b("sharkcounter", "summary", true)) {
         StringBuilder b = new StringBuilder("§bFishing Festival over! §fYou caught §e" + total + " §fshark" + (total == 1 ? "" : "s") + "§7:");
         for (int i = 0; i < 4; i++) {
            b.append(i == 0 ? " " : "§7, ").append(COLORS[i]).append(c.sharks[i]).append(' ').append(SHARKS[i].replace(" Shark", ""));
         }
         Chat.mod(b.toString());
      }
      boolean sharks = c.oldBestSharks > 0 && total > c.oldBestSharks;
      boolean whites = c.oldBestGreatWhites > 0 && c.sharks[3] > c.oldBestGreatWhites;
      if (sharks) Chat.mod("§6New best! §fSharks in one festival: §e" + total + " §7(was " + c.oldBestSharks + ")");
      if (whites) Chat.mod("§6New best! §fGreat Whites in one festival: §e" + c.sharks[3] + " §7(was " + c.oldBestGreatWhites + ")");
      if (sharks || whites) ping();
   }

   private static void onCreature(boolean dbl) {
      treasureStreak = 0;
      if (!dbl) {
         doubleStreak = 0;
         return;
      }
      Cfg c = Cfg.get();
      doubleStreak++;
      if (doubleStreak > c.bestDoubleHooks) {
         announce("Double Hooks in a row", doubleStreak, c.bestDoubleHooks);
         c.bestDoubleHooks = doubleStreak;
         c.save();
      }
   }

   private static void onTreasure(boolean great) {
      Cfg c = Cfg.get();
      boolean changed = false;
      treasureStreak++;
      if (treasureStreak > c.bestTreasures) {
         announce("treasures in a row", treasureStreak, c.bestTreasures);
         c.bestTreasures = treasureStreak;
         changed = true;
      }
      greatStreak = great ? greatStreak + 1 : 0;
      if (greatStreak > c.bestGreatTreasures) {
         announce("great treasures in a row", greatStreak, c.bestGreatTreasures);
         c.bestGreatTreasures = greatStreak;
         changed = true;
      }
      if (changed) c.save();
   }

   /** Streaks below 3 are not worth an alert. */
   private static void announce(String what, int now, int old) {
      if (now < 3 || old == 0 || !Bests.INSTANCE.isEnabled() || !Opts.b("fishingbests", "alert", true)) return;
      HudMessage.show("§6§lNEW BEST! §f" + now + " " + what, 2500L);
      ping();
   }

   private static String clock(long ms) {
      long s = Math.max(0, ms / 1000);
      return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
   }

   // ---------------------------------------------------------------- shark counter
   /** Shark Counter: sharks caught in this Fishing Festival, by type. */
   public static final class SharkCounter extends Feature {
      public static final SharkCounter INSTANCE = new SharkCounter();
      private int wait;

      private SharkCounter() {
         super("sharkcounter", "Shark Counter", "Counts the sharks you catch in a Fishing Festival by type, with the time left, your best and a summary at the end", Category.FISHING, false);
      }

      @Override
      public String icon() {
         return "🦈";
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, s -> s
            .toggle("types", "Show each shark type", true)
            .toggle("time", "Show time left", true)
            .toggle("best", "Show your best festival", true)
            .toggle("rod", "Only while holding a rod", false)
            .toggle("summary", "Chat summary when the festival ends", true));
      }

      @Override
      public void init() {
         // One listener for both modules.
         ChatBus.listen((msg, overlay) -> {
            if (overlay || !active() || !Skyblock.inSkyblock()) return;
            onChat(PlainText.trimmed(msg));
         });
         // Fallback for when the end message was missed (server switch, offline).
         ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (++this.wait < 100) return;
            this.wait = 0;
            if (mc.player == null || !active()) return;
            Cfg c = Cfg.get();
            if (!c.reported && left(c.festival) < -15_000L && Skyblock.inSkyblock()) report();
         });
         TextHud.register("Shark Counter", "sharkcounter", () -> Cfg.get().sharkHud, new HudPos(0.01F, 0.40F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 140, this::lines);
      }

      private List<String> lines(boolean preview) {
         Cfg c = Cfg.get();
         long left = left(c.festival);
         if (!preview) {
            // Stays up for a minute after the end so you can read the result.
            if (left < -60_000L || c.total() == 0 || !Skyblock.inSkyblock()) return List.of();
            if (Opts.b("sharkcounter", "rod", false) && !holdingRod()) return List.of();
         }
         int[] n = preview ? new int[]{24, 15, 9, 3} : c.sharks;
         int total = n[0] + n[1] + n[2] + n[3];
         List<String> out = new java.util.ArrayList<>(8);
         out.add("§b§lFishing Festival");
         out.add("§7Sharks: §e" + total);
         if (Opts.b("sharkcounter", "types", true)) {
            for (int i = 3; i >= 0; i--) out.add(COLORS[i] + SHARKS[i] + "§7: §f" + n[i]);
         }
         if (Opts.b("sharkcounter", "best", true)) out.add("§7Best: §6" + (preview ? 72 : c.bestSharks) + " §7(§6" + (preview ? 5 : c.bestGreatWhites) + " §7Great White)");
         if (Opts.b("sharkcounter", "time", true)) out.add(preview ? "§7Time left: §a31:20" : left > 0 ? "§7Time left: §a" + clock(left) : "§7Time left: §cended");
         return out;
      }
   }

   // ---------------------------------------------------------------- personal bests
   /** Fishing Bests: your fishing records, with the streak you are on now. */
   public static final class Bests extends Feature {
      public static final Bests INSTANCE = new Bests();

      private Bests() {
         super("fishingbests", "Fishing Bests", "Keeps your fishing records: sharks per festival, Double Hook streak and treasure streaks, with an alert when you beat one", Category.FISHING, false);
      }

      @Override
      public String icon() {
         return "🏆";
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, s -> s
            .toggle("hud", "Show on screen while holding a rod", true)
            .toggle("alert", "Alert when you beat a streak", true)
            .button("Send my bests in chat", "Show", Bests::print)
            .button("Clear all bests", "Clear", Bests::clear));
      }

      @Override
      public void init() {
         TextHud.register("Fishing Bests", "fishingbests", () -> Cfg.get().bestsHud, new HudPos(0.01F, 0.55F), () -> this.isEnabled() && Opts.b("fishingbests", "hud", true), () -> Cfg.get().save(), () -> true, () -> 140, preview -> {
            if (preview) {
               return List.of("§6§lFishing Bests", "§7Double Hooks: §f2 §7/ §e5", "§7Treasures: §f1 §7/ §e4", "§7Great treasures: §f0 §7/ §e2", "§7Festival sharks: §e72", "§7Festival Great Whites: §e5");
            }
            if (!holdingRod() || !Skyblock.inSkyblock()) return List.of();
            Cfg c = Cfg.get();
            return List.of("§6§lFishing Bests",
               "§7Double Hooks: §f" + doubleStreak + " §7/ §e" + c.bestDoubleHooks,
               "§7Treasures: §f" + treasureStreak + " §7/ §e" + c.bestTreasures,
               "§7Great treasures: §f" + greatStreak + " §7/ §e" + c.bestGreatTreasures,
               "§7Festival sharks: §e" + c.bestSharks,
               "§7Festival Great Whites: §e" + c.bestGreatWhites);
         });
      }

      /** Also /fluffy fishingbests. */
      public static void print() {
         Cfg c = Cfg.get();
         Chat.mod("§6Your fishing bests");
         Chat.mod("§7Sharks in one festival: §e" + c.bestSharks);
         Chat.mod("§7Great Whites in one festival: §e" + c.bestGreatWhites);
         Chat.mod("§7Double Hooks in a row: §e" + c.bestDoubleHooks);
         Chat.mod("§7Treasures in a row: §e" + c.bestTreasures);
         Chat.mod("§7Great or Outstanding treasures in a row: §e" + c.bestGreatTreasures);
         Chat.mod("§7Moby-Ducks eaten: §e" + Fishing.num(Fishing.data().mobyDucks));
      }

      private static void clear() {
         Cfg c = Cfg.get();
         c.bestSharks = c.bestGreatWhites = c.oldBestSharks = c.oldBestGreatWhites = 0;
         c.bestDoubleHooks = c.bestTreasures = c.bestGreatTreasures = 0;
         doubleStreak = treasureStreak = greatStreak = 0;
         c.save();
         Fishing.data().mobyDucks = 0;
         Fishing.changed();
         Chat.mod("§7Fishing bests cleared.");
      }
   }

   /** What Hypixel says when you catch each sea creature (sharks are above), to tell a normal catch from a Double Hook. */
   private static final Set<String> CREATURES = """
      You caught a Sea Walker.
      You reeled in a Sea Archer.
      Gross! A Sea Leech!
      You have awoken the Outpost Protector, prepare for a battle!
      You've discovered a Hub Guardian of the sea.
      The Water Hydra has come to test your strength.
      Pitch darkness reveals a Night Squid.
      Your Chumcap Bucket trembles, it's an Agarimoo.
      Is this even a fish? It's the Carrot King!
      A Squid appeared.
      You stumbled upon a Sea Guardian.
      The Rider of the Deep has emerged.
      It looks like you've disrupted the Sea Witch's brewing session. Watch out, she's furious!
      Huh? A Catfish!
      Frozen Steve fell into the pond long ago, never to resurface...until now!
      It's a snowman! He looks harmless.
      The Grinch stole Jerry's Gifts...get them back!
      You found a forgotten Nutcracker laying beneath the ice.
      What is this creature!?
      A Reindrake forms from the depths.
      Phew! It's only a Scarecrow.
      You hear trotting from beneath the waves, you caught a Nightmare.
      It must be a full moon, a Werewolf appears.
      The spirit of a long lost Phantom Fisher has come to haunt you.
      This can't be! The manifestation of death himself!
      Watch out! It's Jumpin' Jack.
      An Oasis Sheep appears from the water.
      An Oasis Rabbit appears from the water.
      A leech of the mines surfaces... you've caught a Mithril Grubber.
      A leech of the mines surfaces... you've caught a Medium Mithril Grubber.
      A leech of the mines surfaces... you've caught a Large Mithril Grubber.
      A leech of the mines surfaces... you've caught a Bloated Mithril Grubber.
      A Lava Blaze has surfaced from the depths!
      A Lava Pigman arose from the depths!
      A Flaming Worm surfaces from the depths!
      A Water Worm surfaces!
      A Poisoned Water Worm surfaces!
      An Abyssal Miner breaks out of the water!
      You hear a faint Moo from the lava... A Moogma appears.
      From beneath the lava appears a Magma Slug.
      You feel the heat radiating as a Pyroclastic Worm surfaces.
      A Lava Flame flies out from beneath the lava.
      A Fire Eel slithers out from the depths.
      A small but fearsome Lava Leech emerges.
      Taurus and his steed emerge.
      You hear a massive rumble as Thunder emerges.
      You have angered a legendary creature... Lord Jawbus has arrived.
      WOAH! A Plhlegblast appeared.
      The Trash Gobbler is hungry for you!
      The desolate wail of a Banshee breaks the silence.
      A long snout breaks the surface of the water. It's an Alligator!
      A Dumpster Diver has emerged from the swamp!
      A swampy mass of slime emerges, the Bayou Sludge!
      A massive Titanoboa surfaces. Its body stretches as far as the eye can see.
      The sky darkens and the air thickens. The end times are upon us: Ragnarok is here.
      You feel a burning sensation as you reel in a Volcanic Snail!
      Trouble's brewing, it's a Fireproof Witch!
      Smells of burning. Must be a Fried Chicken.
      A Magma Pillar rises from the lava.
      A Fiery Scuttler inconspicuously waddles up to you, friends in tow.
      The water bubbles and froths. A massive form emerges- you have disturbed the Wiki Tiki! You shall pay the price.
      A garish set of tentacles arise. It's a Blue Ringed Octopus!
      A Snapping Turtle is coming your way, and it's ANGRY!
      Is it a frog? Is it a man? Well, yes, sorta, IT'S FROG MAN!!!!!!
      You get an inkling that you've caught... an Inkling!
      A majestic creature rises from the water. It's a Manta Ray.
      Look! A Wetwing emerges!
      You've hooked an Ent, as ancient as the forest itself.
      A gang of Liltads!
      You've hooked a Bogged!
      You caught a Stridersurfer.
      The Loch Emperor arises from the depths.
      You've caused a disturbance in the loch. Could it be... Nessie?
      An inquisitive Atoll Croaker takes the bait!
      A Lotus Guardian emerges, ready to protect the Atoll.
      What even is that?! A... gorF?
      A Drowned Captain takes hold of your bobber!
      A Puddle Jumper is preparing for liftoff—cast your rod into it and hold on tight!
      Bow down before the Frog Prince... or pay the hefty price!
      A Haggard stumbles to the shore, ready for a fight!
      A Brineling interrupts you with a stream of bubbles!
      A Sprawl emerges from the blue, and it's looking for you!
      The laughter of a Torrid echoes through the air.
      Something zips through the air - it's a Silkbreeze!
      A Giant Isopod was dredged up from the depths!
      """.lines().map(String::trim).filter(l -> !l.isEmpty()).collect(Collectors.toUnmodifiableSet());
}
