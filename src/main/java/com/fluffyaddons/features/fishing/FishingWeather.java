package com.fluffyaddons.features.fishing;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.TabLines;
import com.fluffyaddons.features.diana.DianaSounds;
import com.fluffyaddons.features.diana.PanelHud;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.screens.Screen;

/** Weather Timer: the weather event from the tab list, when it starts or ends, and the times of the next ones. */
public final class FishingWeather extends Feature {
   public static final FishingWeather INSTANCE = new FishingWeather();
   private static final String ID = "weathertimer";
   private static final Map<String, Integer> EVENTS = Map.ofEntries(
      Map.entry("Tropical Rain", 0xFF55FFFF), Map.entry("Acid Rain", 0xFF7CFC5B), Map.entry("Rain", 0xFF7FB8FF), Map.entry("Thunderstorm", 0xFFFFE066),
      Map.entry("Thunder", 0xFFFFE066), Map.entry("Snowstorm", 0xFFE8F6FF), Map.entry("Hellstorm", 0xFFFF6B4A), Map.entry("Voidstorm", 0xFFB57BFF),
      Map.entry("Wispfall", 0xFF9CE8FF), Map.entry("Ashfall", 0xFFBDBDBD), Map.entry("Moonfall", 0xFFC9BCFB), Map.entry("Rockfall", 0xFFC9A27A),
      Map.entry("Blossoming", 0xFFFFB3DA), Map.entry("Blooming", 0xFFFFB3DA), Map.entry("Blizzard", 0xFFE8F6FF), Map.entry("Breeze", 0xFFBDF5E0),
      Map.entry("Mist", 0xFFD5DDE5), Map.entry("Smog", 0xFF9AA58A));
   private static final Pattern LINE = Pattern.compile("^([A-Z][a-z]+(?: Rain)?): (?:(in|for) )?(?:(\\d+)m)?\\s*(?:(\\d+)s)?(?: left)?$");
   /** Weather runs on a fixed schedule: 40 minutes clear, then 20 minutes of weather, every third one extreme. */
   private static final long EPOCH = 1_560_275_700L;
   private static final long CYCLE = 3600L;
   private static final long CLEAR = 2400L;

   private String event = "";
   private boolean active;
   private long endsAt;
   private int lastRead = -1;
   private long startTold;
   private long endTold;

   private FishingWeather() {
      super(ID, "Weather Timer", "Shows the weather event of your island and when it starts or ends, with alerts and the next times", Category.FISHING, false);
   }

   @Override
   public String icon() {
      return "☂";
   }

   @Override
   public void init() {
      Fishing.use(this, false);
      Fishing.WORLD_CHANGES.add(() -> {
         this.event = "";
         this.lastRead = -1;
         this.startTold = this.endTold = 0L;
      });
      Fishing.SECONDS.add(() -> {
         if (this.isEnabled()) this.read();
      });
      PanelHud.register(this, "Weather Timer", ID, 4, 108, 0xFF7FB8FF, () -> !this.event.isEmpty() && Fishing.here(), preview -> {
         if (preview) return new PanelHud.Panel("Weather").row("Rain", "2m 30s", "left", 0xFF7FB8FF);
         long left = this.left();
         return left <= 0 ? null : new PanelHud.Panel("Weather").row(this.event, (this.active ? "" : "in ") + Fishing.time(left), this.active ? "left" : null, this.active && left <= 10 ? 0xFFFF7B7B : EVENTS.getOrDefault(this.event, PanelHud.VALUE));
      });
   }

   private long left() {
      return Math.round((this.endsAt - Fishing.now()) / 1000.0);
   }

   private void read() {
      boolean found = false;
      for (String raw : TabLines.lines()) {
         String l = Skyblock.strip(raw).trim();
         Matcher m = LINE.matcher(l);
         if (!m.matches() || !EVENTS.containsKey(m.group(1)) || m.group(3) == null && m.group(4) == null) continue;
         found = true;
         int secs = (m.group(3) == null ? 0 : Integer.parseInt(m.group(3)) * 60) + (m.group(4) == null ? 0 : Integer.parseInt(m.group(4)));
         boolean now = !"in".equals(m.group(2));
         // The tab list only changes every few seconds: count down between two readings.
         if (secs != this.lastRead || now != this.active || !m.group(1).equals(this.event)) {
            this.lastRead = secs;
            this.active = now;
            this.event = m.group(1);
            this.endsAt = Fishing.now() + secs * 1000L;
         }
         break;
      }
      if (!found) {
         this.event = "";
         this.lastRead = -1;
         return;
      }
      long left = this.left();
      long now = Fishing.now();
      if (left <= 0) return;
      if (!this.active && left <= 30 && now - this.startTold > 60_000L && Opts.b(ID, "start", true)) {
         this.startTold = now;
         Fishing.alert(ID, "§b" + this.event, "§fstarts soon");
      } else if (this.active && left <= 10 && now - this.endTold > 60_000L && Opts.b(ID, "end", false)) {
         this.endTold = now;
         Fishing.alert(ID, "§b" + this.event, "§cends soon");
      }
   }

   /** Also /fluffy fishing weather. */
   static void schedule() {
      long now = System.currentTimeMillis() / 1000L;
      long cycle = Math.floorDiv(now - EPOCH, CYCLE);
      Chat.mod("§bNext weather events");
      for (int i = 0; i < 6; i++) {
         long start = EPOCH + (cycle + i) * CYCLE + CLEAR;
         long end = start + CYCLE - CLEAR;
         boolean extreme = Math.floorMod(cycle + i, 3) == 2;
         String kind = extreme ? "§cExtreme weather" : "§fWeather";
         if (now >= start) Chat.mod(kind + " §ais on now§7, §f" + Fishing.time(end - now) + " §7left");
         else Chat.mod(kind + " §7in §f" + Fishing.time(start - now) + " §8(" + java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochSecond(start), java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) + ")");
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         PanelHud.options(s, ID, 0xFF7FB8FF);
         s.header("Alerts")
            .toggle("start", "30 seconds before it starts", true)
            .toggle("end", "10 seconds before it ends", false);
         DianaSounds.options(s, ID, "sound", "Sound", DianaSounds.PLING, 1.0);
         s.button("Next weather events in chat", "Show", FishingWeather::schedule);
      });
   }
}
