package com.fluffyaddons.features.timechanger;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import java.time.LocalTime;
import java.util.Locale;
import net.minecraft.client.gui.screens.Screen;

/**
 * Time Changer: picks the time of day you see (sky, sun, moon, light). Only the values the sky and light are drawn
 * from change; the level's real clock stays as the server sent it, so nothing that reads the time is affected.
 */
public final class TimeChanger extends Feature {
   private static final String ID = "timechanger";
   public static final TimeChanger INSTANCE = new TimeChanger();
   private static final long DAY = 24000L;
   private static final String[] TIMES = {"Sunrise", "Day", "Noon", "Sunset", "Night", "Midnight", "Custom time", "My PC's clock", "Moving"};
   private static final int[] TICKS = {23500, 1000, 6000, 12500, 14000, 18000};
   private static final int CUSTOM = 6;
   private static final int PC_CLOCK = 7;
   private static final int MOVING = 8;
   private static final int DEFAULT = 2;
   /** Index - 1 is the day in the game's 8-day moon cycle. */
   private static final String[] MOONS = {
      "Server's", "Full moon", "Waning gibbous", "Last quarter", "Waning crescent", "New moon", "Waxing crescent", "First quarter", "Waxing gibbous"
   };

   private TimeChanger() {
      super(ID, "Time Changer", "Pick the time of day you see in the world. Only changes your screen", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "☀";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD166;
   }

   @Override
   public void init() {
   }

   /** The clock value to draw the sky and light with. Called a few times per tick, not per frame. */
   public static long ticks(long server) {
      if (!INSTANCE.isEnabled()) {
         return server;
      }
      long day = Math.floorDiv(server, DAY);
      int moon = Opts.i(ID, "moon", 0);
      if (moon > 0 && moon < MOONS.length) {
         day = Math.floorDiv(day, 8L) * 8L + moon - 1;
      }
      return day * DAY + timeOfDay();
   }

   private static long timeOfDay() {
      int mode = Opts.i(ID, "time", DEFAULT);
      if (mode == CUSTOM) {
         return fromHour(Opts.n(ID, "hour", 12));
      }
      if (mode == PC_CLOCK) {
         return fromHour(LocalTime.now().toSecondOfDay() / 3600.0);
      }
      if (mode == MOVING) {
         long length = Math.max(1L, Math.round(Opts.n(ID, "minutes", 5) * 60000.0));
         return System.currentTimeMillis() % length * DAY / length;
      }
      return TICKS[mode >= 0 && mode < TICKS.length ? mode : DEFAULT];
   }

   /** Minecraft's day starts at 6:00. */
   private static long fromHour(double hour) {
      return Math.floorMod(Math.round((hour - 6.0) * 1000.0), DAY);
   }

   private static String clock(double hour) {
      int minutes = (int)Math.round(hour * 60.0);
      return String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .header("Time")
         .dropdown("time", "Time of day", TIMES, DEFAULT)
         .slider("hour", "Custom time", 0, 23.75, 0.25, 12, TimeChanger::clock)
         .slider("minutes", "Moving: length of a day", 1, 60, 1, 5, v -> Math.round(v) + " min")
         .header("Moon")
         .dropdown("moon", "Moon phase", MOONS, 0));
   }
}
