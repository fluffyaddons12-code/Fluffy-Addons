package com.fluffyaddons.features.warnings;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.hud.Bubble;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.TabLines;
import com.fluffyaddons.core.util.Ticks;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.sounds.SoundEvents;

/** God Potion Warning: reads "You have a God Potion active! 12 Hours" under the tab list. */
public final class GodPotionWarning extends Feature {
   static final GodPotionWarning INSTANCE = new GodPotionWarning();
   private static final String LINE = "You have a God Potion active!";
   private static final Pattern PART = Pattern.compile("(\\d+)\\s*([dhms])", Pattern.CASE_INSENSITIVE);
   /** The last warning before it ends, in minutes. */
   private static final long LAST_CALL = 5;
   /** Checks in a row (one a second) without the potion before it counts as over: the footer is rebuilt after a server switch. */
   private static final int GONE_CHECKS = 5;

   private final Bubble bubble = new Bubble("⚗", () -> Warnings.Cfg.get().potionBubble, () -> Warnings.Cfg.get().potion);
   /** Minutes left at the last look, -1 when there was no potion. */
   private long left = -1;
   private int missing;
   private boolean warned, lastCall;

   private GodPotionWarning() {
      super("godpotion", "God Potion Warning", "Warns before your God Potion runs out, and when it has", Category.ALERTS, false);
   }

   @Override
   public String icon() {
      return "⚗";
   }

   /** Minutes left, -1 when the list of effects has no God Potion, -2 when there is no list of effects to read. */
   private static long minutesLeft() {
      List<String> lines = TabLines.footer();
      boolean effects = false;
      for (int i = 0; i < lines.size(); i++) {
         String l = lines.get(i);
         if (l.equals("Active Effects")) effects = true;
         if (!l.startsWith(LINE)) continue;
         long secs = 0;
         Matcher m = PART.matcher(l.substring(LINE.length()));
         boolean any = false;
         while (m.find()) {
            any = true;
            long n = Long.parseLong(m.group(1));
            secs += switch (Character.toLowerCase(m.group(2).charAt(0))) {
               case 'd' -> n * 86400L;
               case 'h' -> n * 3600L;
               case 'm' -> n * 60L;
               default -> n;
            };
         }
         return any ? secs / 60 : -2;
      }
      return effects ? -1 : -2;
   }

   @Override
   public void init() {
      this.bubble.register("God Potion warning", "god_potion_warning", this::isEnabled, () -> Warnings.Cfg.get().save(), "God Potion", "30 min left", Warnings.potionPos());
      Guard.endTick(mc -> {
         if (!this.isEnabled() || mc.player == null || Ticks.now() % 20 != 0 || !Skyblock.inSkyblock()) return;
         this.check(minutesLeft());
      });
   }

   private void check(long now) {
      if (now == -2) {
         this.missing = 0;
         return;
      }
      if (now == -1) {
         if (this.left < 0 || ++this.missing < GONE_CHECKS) return;
         // Far from its end it did not run out: this is another profile, or a place that hides it.
         if (this.left <= 60) this.warn("It has run out", "§cYour God Potion has run out.");
         this.left = -1;
         return;
      }
      this.missing = 0;
      this.left = now;
      int from = Opts.i("godpotion", "minutes", 30);
      if (now >= from) {
         this.warned = false;
         this.lastCall = false;
      } else if (now < LAST_CALL && !this.lastCall || !this.warned) {
         this.warned = true;
         this.lastCall = now < LAST_CALL;
         String time = now < 1 ? "less than a minute" : now + " min";
         this.warn(time + " left", "§eYour God Potion runs out in §6" + time + "§e.");
      }
   }

   private void warn(String sub, String chat) {
      this.bubble.show("God Potion", sub);
      if (Opts.b("godpotion", "chat", true)) Chat.mod(chat);
      ModSounds.play("godpotion", SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F, 0.8F);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
            .slider("minutes", "Warn when less than", 5, 180, 5, 30, v -> (int) v + " min left")
            .toggle("chat", "Also write it in chat", true)
            .button("Test", "Show", () -> this.bubble.show("God Potion", "30 min left"))
            .bubble(Warnings.Cfg.get().potionBubble))
         .onSave(() -> Warnings.Cfg.get().save()).onReset(() -> Warnings.Cfg.get().potionBubble = Warnings.Cfg.style());
   }
}
