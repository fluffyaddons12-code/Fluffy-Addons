package com.fluffyaddons.features.calendartime;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.Skyblock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.network.chat.Component;

/** Calendar Real Time: under "Starts in:"/"Ends in:" countdowns in item tooltips, shows the real local date and time from the PC clock. */
public final class CalendarTime extends Feature {
   public static final CalendarTime INSTANCE = new CalendarTime();
   private static final Pattern LINE = Pattern.compile("(Starts|Ends) in:?\\s*((?:\\d+\\s*[ydhms]\\s*)+)", Pattern.CASE_INSENSITIVE);
   private static final Pattern PART = Pattern.compile("(\\d+)\\s*([ydhms])", Pattern.CASE_INSENSITIVE);
   private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("EEE d MMM yyyy, HH:mm", Locale.ENGLISH);

   private CalendarTime() {
      super("calendartime", "Calendar Real Time", "Shows the real date and time under Starts in / Ends in timers in SkyBlock tooltips", Category.LORE, true);
   }

   @Override
   public String icon() {
      return "⌚";
   }

   @Override
   public void init() {
      ItemTooltipCallback.EVENT.register((stack, ctx, flag, lines) -> {
         try {
            if (this.isEnabled() && Skyblock.inSkyblock()) {
               add(lines);
            }
         } catch (Throwable ignored) {
         }
      });
   }

   private static void add(List<Component> lines) {
      for (int i = 0; i < lines.size(); i++) {
         Matcher m = LINE.matcher(Skyblock.strip(lines.get(i).getString()));
         if (!m.find()) continue;
         long secs = 0;
         Matcher p = PART.matcher(m.group(2));
         while (p.find()) {
            long n = Long.parseLong(p.group(1));
            secs += switch (Character.toLowerCase(p.group(2).charAt(0))) {
               case 'y' -> n * 31536000L;
               case 'd' -> n * 86400L;
               case 'h' -> n * 3600L;
               case 'm' -> n * 60L;
               default -> n;
            };
         }
         String word = m.group(1).equalsIgnoreCase("Ends") ? "Ends" : "Starts";
         lines.add(i + 1, Component.literal("§7" + word + " at: §b" + LocalDateTime.now().plusSeconds(secs).format(FMT)));
         i++;
      }
   }
}
