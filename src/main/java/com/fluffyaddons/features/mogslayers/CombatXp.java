package com.fluffyaddons.features.mogslayers;

import com.fluffyaddons.core.util.Skyblock;
import java.util.function.DoubleConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Combat XP you gain, read from the action bar's "+40 Combat (1,234/5,000)". Hypixel sends the same line again every
 * second for a while, so only a changed line is a new gain. In the "(12.3%)" form two equal gains can read the same, so
 * there a kill with no new line counts the last one again.
 */
final class CombatXp {
   private static final Pattern GAIN = Pattern.compile("\\+([\\d,]+(?:\\.\\d+)?) Combat \\(([^)]*)\\)");
   /** A line unseen this long is gone, so the same words mean a new gain. */
   private static final long GONE_MS = 3000L;
   /** Anything bigger in one go isn't a kill (a reward, say) and counts as this. */
   private static final double MOST = 5000;

   private final DoubleConsumer gain;
   private String line = "";
   private double last, total = -1;
   private long seenAt, gainAt, killAt;

   CombatXp(DoubleConsumer gain) {
      this.gain = gain;
   }

   void actionBar(String text) {
      if (text.indexOf("Combat") < 0) return;
      Matcher m = GAIN.matcher(Skyblock.strip(text));
      if (!m.find()) return;
      long now = System.currentTimeMillis();
      boolean shown = now - this.seenAt < GONE_MS;
      this.seenAt = now;
      if (shown && m.group().equals(this.line)) return;
      this.line = m.group();
      double value = number(m.group(1));
      // With exact totals, their difference also catches gains whose own line never showed.
      String of = m.group(2);
      int slash = of.indexOf('/');
      double now2 = slash < 0 || of.matches(".*[kMB].*") ? -1 : number(of.substring(0, slash));
      if (shown && this.total >= 0 && now2 - this.total > value) value = now2 - this.total;
      this.total = now2;
      this.last = Math.min(MOST, value);
      this.give(now);
   }

   /** A mob of yours died. */
   void killed() {
      if (this.total < 0) this.killAt = System.currentTimeMillis();
   }

   void tick() {
      if (this.killAt == 0L) return;
      long now = System.currentTimeMillis();
      if (now - this.killAt < 1000L) return;
      // Still the same line a second after the kill, and nothing new since just before it.
      if (this.total < 0 && this.gainAt < this.killAt - 1000L && this.seenAt > this.killAt - 1000L) this.give(now);
      this.killAt = 0L;
   }

   void forget() {
      this.line = "";
      this.total = -1;
      this.seenAt = this.killAt = 0L;
   }

   private void give(long now) {
      this.gainAt = now;
      if (this.last > 0) this.gain.accept(this.last);
   }

   private static double number(String s) {
      try {
         return Double.parseDouble(s.replace(",", "").trim());
      } catch (NumberFormatException e) {
         return -1;
      }
   }
}
