package com.fluffyaddons.features.fun;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.floor7.F7Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvents;

/** How long you've been in Limbo, your record and your total. */
public final class LimboTimer extends Feature {
   public static final LimboTimer INSTANCE = new LimboTimer();
   private static final Set<String> JOINED = Set.of(
      "You were spawned in Limbo.",
      "You are AFK. Move around to return from AFK.",
      "/limbo for more information.",
      "An exception occurred in your connection, so you have been routed to limbo!");
   /** The message can arrive just before the Limbo world does. */
   private static final long WORLD_GRACE_MS = 4000L;
   /** When you got to Limbo; 0 = not there. */
   private long since;
   private ClientLevel level;
   private long record;
   private boolean cheered;

   private LimboTimer() {
      super("limbotimer", "Limbo Timer", "Counts your time in Limbo, keeps your personal best and celebrates a new record", Category.FUN, false);
   }

   @Override
   public String icon() {
      return "⏳";
   }

   @Override
   public int iconColor() {
      return 0xFFB48CFF;
   }

   @Override
   protected void onToggle(boolean enabled) {
      // Turned off: the visit still counts up to now.
      if (!enabled) this.leave();
   }

   static String time(long ms) {
      long s = ms / 1000;
      long d = s / 86400, h = s / 3600 % 24, m = s / 60 % 60;
      if (d > 0) return d + "d " + h + "h " + m + "m";
      if (h > 0) return h + "h " + m + "m " + s % 60 + "s";
      return m > 0 ? m + "m " + s % 60 + "s" : s + "s";
   }

   @Override
   public void init() {
      Cfg.get();
      TextHud.register("Limbo Timer", "limbo_timer", () -> Cfg.get().pos, new HudPos(0.44F, 0.12F), this::isEnabled, () -> Cfg.get().save(),
         () -> Cfg.get().box, () -> Cfg.get().opacity, preview -> {
            if (!preview && this.since == 0L) return List.of();
            long now = preview ? 754_000L : System.currentTimeMillis() - this.since;
            long best = preview ? 5_025_000L : Cfg.get().best;
            List<String> l = new ArrayList<>(3);
            l.add("§dIn Limbo: §f" + time(now));
            if (Cfg.get().showBest) l.add(now > best ? "§6New personal best!" : "§7Best: §f" + time(best));
            if (Cfg.get().showTotal) l.add("§7Total: §f" + time(Cfg.get().total + now));
            return l;
         });
      ChatBus.listen((message, overlay) -> {
         if (overlay || this.since != 0L || !this.isEnabled()) return;
         if (!JOINED.contains(PlainText.trimmed(message))) return;
         this.since = System.currentTimeMillis();
         this.level = Minecraft.getInstance().level;
         this.record = Cfg.get().best;
         this.cheered = false;
      });
      Guard.endTick(mc -> {
         if (this.since == 0L) return;
         long now = System.currentTimeMillis();
         if (mc.level != this.level) {
            if (now - this.since < WORLD_GRACE_MS) {
               this.level = mc.level;
               return;
            }
            this.leave();
            return;
         }
         // A first visit has no record to beat.
         if (!this.cheered && this.record > 0L && now - this.since > this.record) {
            this.cheered = true;
            Chat.mod("§d§lLIMBO PERSONAL BEST! §fYou passed your old record of §e" + time(this.record) + "§f. Keep it up!");
            if (Cfg.get().sound) F7Util.sound("limbotimer", SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1F, 0.7F);
         }
      });
      // Closing the game while in Limbo still saves the visit.
      net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> this.leave());
   }

   private void leave() {
      if (this.since == 0L) return;
      long ms = System.currentTimeMillis() - this.since;
      this.since = 0L;
      this.level = null;
      // Shorter than this is only passing through.
      if (ms < WORLD_GRACE_MS) return;
      Cfg c = Cfg.get();
      long old = c.best;
      c.total += ms;
      boolean best = ms > old;
      if (best) c.best = ms;
      c.save();
      if (!c.message || Minecraft.getInstance().player == null) return;
      Chat.mod("§fYou were in Limbo for §e" + time(ms) + "§f." + (best && old > 0L ? " §d§lPERSONAL BEST! §fOld record: §e" + time(old) : ""));
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      Cfg c = Cfg.get();
      return new OptsScreen(parent, this, s -> s
         .toggle("Show your best", () -> c.showBest, v -> c.showBest = v)
         .toggle("Show your total", () -> c.showTotal, v -> c.showTotal = v)
         .toggle("Message when you leave", () -> c.message, v -> c.message = v)
         .toggle("Sound on a new record", () -> c.sound, v -> c.sound = v)
         .toggle("Background", () -> c.box, v -> c.box = v)
         .slider("Background opacity", 0, 100, 5, () -> c.opacity, v -> c.opacity = (int) Math.round(v), v -> String.format(Locale.ROOT, "%d%%", Math.round(v)))
         .onSave(c::save)
         .onReset(() -> {
            Cfg d = new Cfg();
            c.showBest = d.showBest;
            c.showTotal = d.showTotal;
            c.message = d.message;
            c.sound = d.sound;
            c.box = d.box;
            c.opacity = d.opacity;
         }));
   }

   public static final class Cfg {
      private static Cfg instance;
      public HudPos pos = new HudPos(0.44F, 0.12F);
      /** Set once the extras below were switched off for the cleaner HUD; whoever wants them back can turn them on again. */
      public boolean slim;
      public boolean showBest = false;
      public boolean showTotal = false;
      public boolean message = true;
      public boolean sound = true;
      public boolean box = true;
      public int opacity = 60;
      /** Milliseconds. */
      public long best;
      public long total;

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load("limbotimer", Cfg.class, Cfg::new);
            if (instance.pos == null) instance.pos = new Cfg().pos;
            if (!instance.slim) {
               instance.slim = true;
               instance.showBest = instance.showTotal = false;
            }
         }
         return instance;
      }

      void save() {
         JsonConfig.save("limbotimer", this);
      }
   }
}
