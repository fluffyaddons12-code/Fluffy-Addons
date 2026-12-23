package com.fluffyaddons.features.partyfinder;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PartyTracker;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.features.diana.PanelHud;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.screens.Screen;

/**
 * Party Queue Display: from queueing in the dungeon Party Finder until the run starts, a box with every party member's
 * class, class level and Catacombs level. Class changes come from chat, the rest from one profile lookup per player.
 */
public final class PartyQueueDisplay extends Feature {
   public static final PartyQueueDisplay INSTANCE = new PartyQueueDisplay();
   private static final String ID = "partyqueue";
   private static final int ACCENT = 0xFF6FDCF5;
   private static final Pattern CLASS = Pattern.compile("^Party Finder > (\\w{1,16}) (?:joined the dungeon group! \\(|set their class to )(\\w+) Level (\\d+)[)!]");
   private static final String QUEUED = "Party Finder > Your party has been queued in the dungeon finder!";
   private static final String FULL = "Party Finder > Your dungeon group is full!";
   private static final Pattern ENDED = Pattern.compile("^Party Finder > Your group has been (?:de-listed|removed from the party finder)!");
   /** A player without an answer (API busy) is asked for again after this. */
   private static final long AGAIN_MS = 65_000;

   /** What is known of one member. The class from chat is newer than the one in their profile. */
   private static final class Info {
      String clazz = "";
      int level;
      PartyStats.Stats stats;
      boolean asking;
      long askAgain;
   }

   private final Map<String, Info> infos = new HashMap<>();
   private boolean queued;
   private boolean full;
   private boolean wasInDungeon;
   private int ticks;

   private PartyQueueDisplay() {
      super(ID, "Party Queue Display", "While your party is queued in the dungeon Party Finder, shows each player's class, class level and Catacombs level", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "☰";
   }

   @Override
   public int iconColor() {
      return ACCENT;
   }

   @Override
   public void init() {
      PartyTracker.register(); // first, so it knows of a join before the lines below read it
      BooleanSupplier others = PartyTracker.alsoWanted;
      PartyTracker.alsoWanted = () -> others.getAsBoolean() || this.isEnabled();
      ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled()) {
            String text = PlainText.of(message);
            if (text.contains("Party Finder > ")) {
               text.lines().forEach(l -> this.onLine(l.trim()));
            }
         }
      });
      Guard.endTick(mc -> {
         if (this.queued && ++this.ticks % 20 == 0) {
            this.everySecond();
         }
      });
      PanelHud.register(this, "Party Queue", ID, 8, 120, ACCENT, () -> this.queued, this::panel);
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.queued = false;
      this.infos.clear();
   }

   private void start() {
      if (!this.queued) {
         this.queued = true;
         this.full = false;
         this.ticks = 18; // the first lookups come almost at once
         this.wasInDungeon = Dungeon.inDungeon();
         for (Info i : this.infos.values()) {
            i.stats = null; // levels may have gone up since the last queue
            i.askAgain = 0L;
         }
      }
   }

   /** Classes are kept: queueing again with the same party doesn't announce them again. */
   private void stop() {
      this.queued = false;
   }

   private void onLine(String line) {
      Matcher m = CLASS.matcher(line);
      if (m.find()) {
         if (line.contains("joined the dungeon group!")) {
            this.start();
         }
         if (PartyFinderHelper.classIndex(m.group(2)) >= 0) {
            Info i = this.info(m.group(1));
            i.clazz = m.group(2);
            i.level = Integer.parseInt(m.group(3));
         }
      } else if (line.startsWith(QUEUED)) {
         this.start();
      } else if (line.startsWith(FULL)) {
         this.full = true;
      } else if (!this.full && ENDED.matcher(line).find()) {
         // A full group is taken off the list too, but its party is still waiting to start.
         this.stop();
      }
   }

   private Info info(String name) {
      return this.infos.computeIfAbsent(name, n -> new Info());
   }

   private void everySecond() {
      boolean in = Dungeon.inDungeon();
      if (!PartyTracker.inParty || in && !this.wasInDungeon) {
         this.stop();
         return;
      }
      this.wasInDungeon = in;
      this.full &= PartyTracker.MEMBERS.size() >= 5;
      this.infos.keySet().retainAll(PartyTracker.MEMBERS);
      long now = System.currentTimeMillis();
      for (String name : PartyTracker.MEMBERS) {
         Info i = this.info(name);
         if (i.stats == null && !i.asking && now >= i.askAgain) {
            i.asking = true;
            PartyStats.lookup(name, s -> {
               i.asking = false;
               i.stats = s;
               i.askAgain = System.currentTimeMillis() + AGAIN_MS;
            });
         }
      }
   }

   private PanelHud.Panel panel(boolean preview) {
      if (preview) {
         PanelHud.Panel p = new PanelHud.Panel("Party 3/5");
         row(p, "Akame", "Mage", 45, "48");
         row(p, "Tobii", "Archer", 50, "52");
         row(p, "Luna", "Healer", 38, "41");
         return p;
      }
      List<String> members = PartyTracker.MEMBERS;
      PanelHud.Panel p = new PanelHud.Panel("Party " + members.size() + "/5");
      for (String name : members) {
         Info i = this.infos.get(name);
         PartyStats.Stats s = i == null ? null : i.stats;
         String clazz = i == null ? "" : i.clazz;
         int level = i == null ? 0 : i.level;
         if (clazz.isEmpty() && s != null && !s.clazz().isEmpty()) {
            clazz = s.clazz();
            level = s.classLevels()[PartyFinderHelper.classIndex(clazz)];
         }
         row(p, name, clazz, level, s != null ? String.valueOf(s.cata()) : i == null || i.asking ? "..." : "?");
      }
      return p;
   }

   private static void row(PanelHud.Panel p, String name, String clazz, int level, String cata) {
      int c = PartyFinderHelper.classIndex(clazz);
      p.row(name, c < 0 ? "-" : clazz + " " + level, "§7Cata §f" + cata, c < 0 ? PanelHud.DIM : PartyFinderHelper.COLORS[c]);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.header("HUD");
         PanelHud.options(s, ID, ACCENT);
      });
   }
}
