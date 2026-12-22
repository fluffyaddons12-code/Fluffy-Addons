package com.fluffyaddons.features.fishing;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PartyTracker;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.Ticks;
import com.fluffyaddons.features.diana.DianaSounds;
import com.fluffyaddons.features.diana.PanelHud;
import com.fluffyaddons.features.tunnelmaps.Area;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.sniffer.Sniffer;
import net.minecraft.world.entity.item.ItemEntity;

/** Fishing Alerts: the smaller things worth a title while fishing, from a charged bottle to where Nessie swims. */
public final class FishingAlerts extends Feature {
   public static final FishingAlerts INSTANCE = new FishingAlerts();
   private static final String ID = "fishingalerts";
   private static final long DUCK_MS = 60 * 60_000L;
   private static final Pattern SALT = Pattern.compile("^SALT: Your (.*?) has expired!$");
   private static final Pattern DUCK = Pattern.compile("^Moby-Duck expires in (\\d+)s.*$");
   private static final Pattern DEATH = Pattern.compile("^☠ You were killed by (Ragnarok|Thunder|Lord Jawbus|Jawbus Follower|Wiki Tiki|Wiki Tiki Laser Totem|Titanoboa|Nessie|Torrid|Silkbreeze|Giant Isopod)\\.$");
   private static final Pattern PET = Pattern.compile("^Your (.+?) leveled up to level (100|200)!$");
   private static final Pattern PARTY = Pattern.compile("^Party > (?:\\[[^]]*] ?)?(\\w{1,16})[^:]{0,4}: (.+)$");
   private static final Pattern CLOCK = Pattern.compile("^\\d{1,2}:\\d{2}(?:am|pm)\\b.*", Pattern.CASE_INSENSITIVE);
   private static final String DIED = "--> I was killed, please wait for me until I come back <--";
   private static final int[][] DRIPTOAD = {
      {-663, 71, 12}, {-665, 71, 20}, {-666, 69, 17}, {-675, 63, 40}, {-674, 81, 44}, {-680, 70, 51}, {-674, 59, 30}, {-675, 62, 39},
      {-678, 65, 47}, {-682, 68, 54}, {-686, 74, 60}
   };
   private static final int[][] JADE = {
      {-660, 71, 0}, {-637, 60, -7}, {-660, 68, -2}, {-656, 55, -12}, {-648, 54, -13}, {-640, 53, -10}, {-638, 51, -4}, {-634, 50, -10},
      {-627, 50, -5}, {-620, 48, 5}, {-620, 47, 13}, {-626, 47, 19}, {-636, 47, 7}, {-640, 45, 13}, {-644, 44, 15}
   };

   private KeyMapping lootshareKey;
   private long duckEnd;
   private boolean duckTold = true;
   private int phase;
   private boolean gasping;
   private int world;
   private final Set<Integer> told = new HashSet<>();

   private FishingAlerts() {
      super(ID, "Fishing Alerts", "Titles for smaller fishing moments: Lootshare calls, charged bottles, Moby-Duck and Salt running out, max level pets, deaths, discoveries, Nessie's way and more", Category.FISHING, false);
   }

   @Override
   public String icon() {
      return "⚠";
   }

   private static boolean b(String key) {
      return Opts.b(ID, key, true);
   }

   private static void alert(String title, String sub) {
      Fishing.alert(ID, title, sub);
   }

   @Override
   public void init() {
      Fishing.use(this, true);
      this.lootshareKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.fluffyaddons.lootshare", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), FluffyAddons.KEY_CATEGORY));
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         while (this.lootshareKey.consumeClick()) if (this.isEnabled() && Skyblock.inSkyblock() && PartyTracker.inParty) Chat.command("pc Lootshare!");
      });
      PartyTracker.register();
      Fishing.CHAT.add(s -> {
         if (this.isEnabled()) this.chat(s);
      });
      Fishing.SECONDS.add(() -> {
         if (this.isEnabled()) this.second(Minecraft.getInstance());
      });
      Fishing.WORLD_CHANGES.add(() -> {
         this.world++;
         this.told.clear();
         this.gasping = false;
      });
      Fishing.CATCHES.add(c -> {
         if (!this.isEnabled() || !b("jumper") || !c.creature().name().equals("Puddle Jumper")) return;
         int now = this.world;
         Ticks.later(Opts.i(ID, "jumperTime", 45) * 20, () -> {
            if (now == this.world && this.isEnabled()) alert("§6Puddle Jumper", "§farrives soon");
         });
      });
      PanelHud.register(this, "Moby-Duck Timer", "mobyduck", 4, 60, 0xFFB57BFF, () -> this.duckEnd > 0 && Fishing.here(), preview -> {
         if (!preview && this.duckEnd == 0) return null;
         long left = preview ? 3000 : (this.duckEnd - Fishing.now()) / 1000;
         return new PanelHud.Panel("Moby-Duck").row("Time left", left <= 5 ? "Soon" : Fishing.time(left), null, left <= 60 ? 0xFFFF7B7B : PanelHud.VALUE);
      });
   }

   private void chat(String s) {
      switch (s) {
         case "Automatically picked up the Chum Bucket you left back there!" -> {
            if (b("chum")) alert("§eChum Bucket", "§fwas picked up");
            return;
         }
         case "You spot a Golden Fish surface from beneath the lava!" -> {
            if (b("golden")) alert("§6Golden Fish", "§fsurfaced!");
            return;
         }
         case "> Your bottle of thunder has fully charged!", "> Your Storm in a Bottle has fully charged!", "> Your Hurricane in a Bottle has fully charged!" -> {
            if (b("bottle")) alert(s.contains("thunder") ? "§5Thunder in a Bottle" : s.contains("Storm") ? "§5Storm in a Bottle" : "§6Hurricane in a Bottle", "§ais fully charged!");
            return;
         }
         case "Moby-Duck has expired!" -> {
            this.duckEnd = 0L;
            return;
         }
         default -> {
         }
      }
      if (s.startsWith("Party > ")) {
         Matcher p = PARTY.matcher(s);
         if (!p.matches() || p.group(1).equalsIgnoreCase(Fishing.self())) return;
         if (p.group(2).equalsIgnoreCase("Lootshare!") && b("lootshare")) alert("§eLootshare!", "§f" + p.group(1));
         else if (p.group(2).startsWith(DIED) && b("partyDeath")) alert("§f" + p.group(1) + " §cwas killed", "§7Wait for them to come back");
      } else if (s.startsWith("You consumed a Moby-Duck")) {
         this.duckEnd = Fishing.now() + DUCK_MS;
         this.duckTold = false;
      } else if (s.startsWith("Moby-Duck expires in ")) {
         Matcher m = DUCK.matcher(s);
         if (!m.matches()) return;
         int left = Fishing.amount(m.group(1));
         this.duckEnd = Fishing.now() + left * 1000L;
         if (left <= 10 && !this.duckTold && b("duck")) {
            this.duckTold = true;
            alert("§5Moby-Duck", "§cexpires soon");
         }
      } else if (s.startsWith("SALT: ")) {
         Matcher m = SALT.matcher(s);
         if (m.matches() && b("salt")) alert("§e" + m.group(1), "§cexpired");
      } else if (s.startsWith("☠ You were killed by ")) {
         Matcher m = DEATH.matcher(s);
         if (!m.matches()) return;
         if (b("death")) alert("§cYou were killed", "§7by " + m.group(1));
         if (Opts.b(ID, "deathParty", false) && PartyTracker.inParty) Chat.command("pc " + DIED);
         if (m.group(1).equals("Nessie")) SeaCreatureAlerts.warp("Murkwater Loch", "warp murk");
      } else if (s.startsWith("NEW DISCOVERY: ")) {
         this.discovery(s.substring(15));
      } else if (s.startsWith("Your ") && s.endsWith("!") && b("pet")) {
         Matcher m = PET.matcher(s);
         if (m.matches() && (longPet(m.group(1)) == m.group(2).equals("200"))) alert("§a" + m.group(1), "§fis now level " + m.group(2));
      }
   }

   /** Pets that go to level 200. */
   static boolean longPet(String name) {
      return name.contains("Golden Dragon") || name.contains("Rose Dragon") || name.contains("Jade Dragon");
   }

   private void discovery(String what) {
      boolean frog = Fishing.on("Lotus Atoll");
      // Other things are discovered with the same words elsewhere; Obfuscated 1 is the only fish that can come from anywhere.
      boolean fish = Fishing.on("Crimson Isle") || what.startsWith("Obfuscated 1") || what.startsWith("Obfuscated-1");
      if (!frog && !fish) return;
      if (b("discovery")) alert(frog && !fish ? "§aNew Trophy Frog!" : "§6New Trophy Fish!", "§f" + what);
      if (Opts.b(ID, "discoveryParty", false) && PartyTracker.inParty) Chat.command("pc " + (frog && !fish ? "FROG" : "TROPHY FISH") + " DISCOVERED! " + what);
   }

   private void second(Minecraft mc) {
      if (this.duckEnd > 0) {
         long left = this.duckEnd - Fishing.now();
         // The server's clock can run a little behind this one, so wait for its own message for five minutes.
         if (left < -5 * 60_000L) this.duckEnd = 0L;
      }
      if (b("daynight") && Fishing.fished(300)) this.dayNight();
      if (b("air") && (Fishing.moonglade() || Fishing.on("Torrhus Canyon"))) {
         boolean low = mc.player.getAirSupply() <= mc.player.getMaxAirSupply() * 0.15 && mc.player.isUnderWater();
         if (low && !this.gasping) alert("§bOut of air!", "§fSwim up");
         this.gasping = low;
      }
      if (b("nessie") && Fishing.moonglade()) this.nessie(mc);
      if (b("worm") && mc.player.getMainHandItem().getHoverName().getString().contains("Dirt Rod")) {
         for (ItemEntity e : mc.level.getEntitiesOfClass(ItemEntity.class, mc.player.getBoundingBox().inflate(10.0))) {
            if (ItemData.id(e.getItem()).equals("WORM_THE_FISH") && this.told.add(e.getId())) alert("§cWorm the Fish", "§fPick it up!");
         }
      }
   }

   private void dayNight() {
      for (String raw : Area.sidebarLines()) {
         String l = Skyblock.strip(raw).trim();
         if (!CLOCK.matcher(l).matches()) continue;
         int now = l.regionMatches(true, 0, "6:00am", 0, 6) ? 1 : l.regionMatches(true, 0, "7:00pm", 0, 6) ? 2 : 0;
         if (now != this.phase && now != 0) alert(now == 1 ? "§e§lDay started" : "§9§lNight started", "");
         this.phase = now;
         return;
      }
   }

   private void nessie(Minecraft mc) {
      for (Fishing.Tag t : Fishing.tags()) {
         if (!t.name().equals("Nessie")) continue;
         Entity e = mc.level.getEntity(t.stand().getId() - 1);
         if (!(e instanceof Sniffer) || this.told.contains(e.getId())) continue;
         String to = near(e, DRIPTOAD) ? "Driptoad Delve" : near(e, JADE) ? "Jade Dragon" : null;
         if (to == null) continue;
         this.told.add(e.getId());
         alert("§dNessie", "§fgoes to the §a" + to + " §fcave");
         if (Opts.b(ID, "nessieParty", false) && PartyTracker.inParty) Chat.command("pc Nessie is swimming to the " + to + " cave.");
      }
   }

   private static boolean near(Entity e, int[][] spots) {
      for (int[] p : spots) if (e.distanceToSqr(p[0], p[1], p[2]) <= 25.0) return true;
      return false;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.button("Test", "▶ Play", () -> alert("§eLootshare!", "§fFluffy"));
         DianaSounds.options(s, ID, "sound", "Sound", DianaSounds.PLING, 1.0);
         s.header("Party")
            .toggle("lootshare", "Party member calls Lootshare", true)
            .key("Key to call Lootshare", this.lootshareKey)
            .toggle("partyDeath", "Party member was killed", true)
            .header("You")
            .toggle("death", "Killed by a sea creature", true)
            .toggle("deathParty", "Tell your party when killed", false)
            .toggle("pet", "Pet reaches its max level", true)
            .toggle("air", "Almost out of air", true)
            .toggle("discovery", "New Trophy Fish or Trophy Frog", true)
            .toggle("discoveryParty", "Tell your party about discoveries", false)
            .header("Items")
            .toggle("bottle", "Thunder, Storm or Hurricane Bottle charged", true)
            .toggle("duck", "Moby-Duck runs out", true)
            .toggle("salt", "Salt expired", true)
            .toggle("chum", "Chum Bucket picked up", true)
            .toggle("worm", "Worm the Fish on the ground (Dirt Rod)", true)
            .header("World")
            .toggle("golden", "Golden Fish surfaces", true)
            .toggle("daynight", "Day and night start (after fishing)", true)
            .toggle("nessie", "Which cave Nessie swims to", true)
            .toggle("nessieParty", "Tell your party Nessie's cave", false)
            .toggle("jumper", "Puddle Jumper arrives soon", true)
            .slider("jumperTime", "Puddle Jumper alert after", 30, 60, 1, 45, v -> Math.round(v) + "s")
            .header("Moby-Duck timer");
         PanelHud.options(s, "mobyduck", 0xFFB57BFF);
      });
   }
}
