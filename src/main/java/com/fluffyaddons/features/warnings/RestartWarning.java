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
import com.fluffyaddons.core.util.Ticks;
import com.fluffyaddons.features.tunnelmaps.Area;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.sounds.SoundEvents;

/** Server Restart Warning: Hypixel shows "Server closing: 03:11" on the sidebar of a server that is about to restart. */
public final class RestartWarning extends Feature {
   static final RestartWarning INSTANCE = new RestartWarning();
   private static final Pattern CLOSING = Pattern.compile("Server closing:? *(\\d+):(\\d+)");

   private final Bubble bubble = new Bubble("⚠", () -> Warnings.Cfg.get().restartBubble, () -> Warnings.Cfg.get().restart);
   private Object level;
   private boolean warned, lastCall;

   private RestartWarning() {
      super("serverrestart", "Server Restart Warning", "Warns when the server you are on is about to restart, and again shortly before it closes", Category.ALERTS, false);
   }

   @Override
   public String icon() {
      return "⚠";
   }

   /** Seconds until this server closes, -1 when it stays open. */
   private static int closing() {
      for (String raw : Area.sidebarLines()) {
         if (!raw.contains("closing")) continue;
         Matcher m = CLOSING.matcher(Skyblock.strip(raw));
         if (m.find()) return Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2));
      }
      return -1;
   }

   @Override
   public void init() {
      this.bubble.register("Server restart warning", "server_restart_warning", this::isEnabled, () -> Warnings.Cfg.get().save(), "Server restarting", "Closes in 1:00", Warnings.restartPos());
      Guard.endTick(mc -> {
         if (!this.isEnabled() || mc.level == null || Ticks.now() % 10 != 0) return;
         if (mc.level != this.level) {
            this.level = mc.level;
            this.warned = false;
            this.lastCall = false;
         }
         if (this.lastCall) return;
         int secs = closing();
         if (secs < 0) return;
         boolean last = secs <= Opts.i("serverrestart", "last", 30);
         if (this.warned && !last) return;
         this.warned = true;
         this.lastCall = last;
         String time = String.format(java.util.Locale.ROOT, "%d:%02d", secs / 60, secs % 60);
         this.bubble.show("Server restarting", "Closes in " + time);
         if (Opts.b("serverrestart", "chat", true)) Chat.mod("§cThis server restarts in §e" + time + "§c.");
         ModSounds.play("serverrestart", SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F, 0.8F);
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
            .slider("last", "Warn again at", 5, 60, 5, 30, v -> (int) v + "s left")
            .toggle("chat", "Also write it in chat", true)
            .button("Test", "Show", () -> this.bubble.show("Server restarting", "Closes in 1:00"))
            .bubble(Warnings.Cfg.get().restartBubble))
         .onSave(() -> Warnings.Cfg.get().save()).onReset(() -> Warnings.Cfg.get().restartBubble = Warnings.Cfg.style());
   }
}
