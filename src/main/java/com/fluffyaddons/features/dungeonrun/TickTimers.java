package com.fluffyaddons.features.dungeonrun;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.F7;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PlainText;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Tick Timers: countdowns in server ticks for things that happen on a fixed beat: respawns while clearing (every 40
 * ticks), Storm's pads (20), Goldor's damage (60), and the one-off waits before Maxor and Goldor start and Storm can be
 * crushed.
 */
public final class TickTimers extends Feature {
   public static final TickTimers INSTANCE = new TickTimers();

   /** Counts down once per server tick. A looping one starts over after 0 (so it starts at its beat - 1), any other stops there. */
   private static final class Countdown {
      private static final int IDLE = -1;
      final int from;
      final boolean loops;
      volatile int left = IDLE;

      Countdown(int from, boolean loops) {
         this.from = from;
         this.loops = loops;
      }

      boolean running() {
         return this.left != IDLE;
      }

      void start() {
         this.left = this.from;
      }

      void stop() {
         this.left = IDLE;
      }

      /** True on the tick a countdown that doesn't loop runs out. */
      boolean tick() {
         int now = this.left;
         if (now == IDLE) return false;
         this.left = now > 0 ? now - 1 : this.loops ? this.from : IDLE;
         return now == 0 && !this.loops;
      }
   }

   private final Countdown respawn = new Countdown(39, true);
   private final Countdown maxor = new Countdown(83, false);
   private final Countdown pad = new Countdown(19, true);
   private final Countdown crush = new Countdown(55, false);
   private final Countdown goldorSoon = new Countdown(64, false);
   private final Countdown goldor = new Countdown(59, true);
   /** Storm says one of two lines before the first crush; only the first counts. */
   private boolean stormCalled;
   private ClientLevel level;

   private TickTimers() {
      super("ticktimers", "Tick Timers", "Server tick timers: death tick, Maxor start, Storm pad, Storm PY, Goldor start and Goldor death tick", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "⏱";
   }

   @Override
   public int iconColor() {
      return 0xFF63E6BE;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   /** Green in the first third, gold in the second, red in the last. */
   private static List<String> line(String label, int left, int of) {
      String colour = left >= of * 0.66 ? "§a" : left >= of * 0.33 ? "§6" : "§c";
      return List.of(label + ": " + colour + (Config.get().ticks ? Integer.toString(left) : String.format(Locale.ROOT, "%.2f", left / 20.0)));
   }

   private void hud(String name, String id, Supplier<HudPos> pos, float y, BooleanSupplier shown, Supplier<List<String>> sample, Supplier<List<String>> now) {
      TextHud.register(name, id, pos, new HudPos(0.47F, y), () -> this.isEnabled() && shown.getAsBoolean(), () -> Config.get().save(),
         () -> Config.get().box, () -> Config.get().opacity, preview -> (preview ? sample : now).get());
   }

   private void huds() {
      this.hud("Pad Tick", "ticktimers_pad", () -> Config.get().padPos, 0.58F, () -> Config.get().padTimer, () -> line("§bPad", 15, 20),
         () -> this.pad.running() ? line("§bPad", this.pad.left, 20) : List.of());
      this.hud("Death Tick", "ticktimers_death", () -> Config.get().deathPos, 0.54F, () -> Config.get().deathTimer, () -> line("§cDeath", 15, 40),
         () -> this.respawn.running() && Dungeon.inClear() ? line("§cDeath", this.respawn.left, 40) : List.of());
      this.hud("Maxor Start Tick", "ticktimers_maxor", () -> Config.get().maxorPos, 0.70F, () -> Config.get().maxorTimer, () -> line("§dMaxor starts", 60, 83),
         () -> this.maxor.running() ? line("§dMaxor starts", this.maxor.left, 83) : List.of());
      this.hud("Goldor Tick", "ticktimers_goldor", () -> Config.get().goldorPos, 0.62F, () -> Config.get().goldorTimer, () -> line("§6Goldor", 40, 60), () -> {
         if (this.goldorSoon.running() && Config.get().goldorStartTimer) return line("§6Goldor starts", this.goldorSoon.left, 64);
         return this.goldor.running() ? line("§6Goldor", this.goldor.left, 60) : List.of();
      });
      this.hud("Storm PY Tick", "ticktimers_py", () -> Config.get().pyPos, 0.66F, () -> Config.get().pyTimer, () -> line("§5PY", 40, 55),
         () -> this.crush.running() ? line("§5PY", this.crush.left, 55) : List.of());
   }

   @Override
   public void init() {
      Config.get();
      this.huds();
      F7.SERVER_TICK.add(() -> {
         if (!this.isEnabled()) return;
         this.respawn.tick();
         this.pad.tick();
         this.maxor.tick();
         this.crush.tick();
         if (!this.goldorSoon.running()) this.goldor.tick();
         else if (this.goldorSoon.tick()) this.goldor.start();
      });
      Guard.endTick(mc -> {
         if (mc.level == this.level) return;
         this.level = mc.level;
         for (Countdown c : List.of(this.respawn, this.maxor, this.pad, this.crush, this.goldorSoon, this.goldor)) c.stop();
         this.stormCalled = false;
      });
      ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled()) this.onChat(PlainText.trimmed(message));
      });
   }

   private void onChat(String line) {
      if (line.startsWith("[NPC] Mort: Here, I found this map")) {
         if (!this.respawn.running()) this.respawn.start();
         return;
      }
      if (!F7.inBoss()) return;
      switch (line) {
         case "[BOSS] Maxor: WELL! WELL! WELL! LOOK WHO'S HERE!" -> this.maxor.start();
         case "[BOSS] Storm: Pathetic Maxor, just like expected." -> this.pad.start();
         case "[BOSS] Storm: ENERGY HEED MY CALL!", "[BOSS] Storm: THUNDER LET ME BE YOUR CATALYST!" -> {
            if (!this.stormCalled) this.crush.start();
            this.stormCalled = true;
         }
         case "[BOSS] Storm: I should have known that I stood no chance." -> {
            this.pad.stop();
            this.crush.stop();
            this.stormCalled = false;
            this.goldorSoon.start();
         }
         case "[BOSS] Goldor: Who dares trespass into my domain?" -> {
            if (!this.goldorSoon.running() && !this.goldor.running()) this.goldor.start();
         }
         case "The Core entrance is opening!" -> {
            this.goldorSoon.stop();
            this.goldor.stop();
         }
         default -> {
         }
      }
   }

   public static final class Config {
      private static Config instance;
      public boolean ticks = false;
      public boolean padTimer = true;
      public boolean goldorTimer = true;
      public boolean goldorStartTimer = true;
      public boolean deathTimer = true;
      public HudPos deathPos = new HudPos(0.47F, 0.54F);
      public boolean box = true;
      public int opacity = 60;
      public HudPos padPos = new HudPos(0.47F, 0.58F);
      public HudPos goldorPos = new HudPos(0.47F, 0.62F);
      public boolean maxorTimer = true;
      public HudPos maxorPos = new HudPos(0.47F, 0.70F);
      public boolean pyTimer = true;
      public HudPos pyPos = new HudPos(0.47F, 0.66F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("ticktimers", Config.class, Config::new);
            Config d = new Config();
            if (instance.padPos == null) instance.padPos = d.padPos;
            if (instance.goldorPos == null) instance.goldorPos = d.goldorPos;
            if (instance.deathPos == null) instance.deathPos = d.deathPos;
            if (instance.maxorPos == null) instance.maxorPos = d.maxorPos;
            if (instance.pyPos == null) instance.pyPos = d.pyPos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("ticktimers", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Tick Timers", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Show in ticks (not seconds)", () -> c.ticks, v -> c.ticks = v));
         this.rows.add(new Toggle("Death tick (clear)", () -> c.deathTimer, v -> c.deathTimer = v));
         this.rows.add(new Toggle("Maxor start timer", () -> c.maxorTimer, v -> c.maxorTimer = v));
         this.rows.add(new Toggle("Storm pad timer", () -> c.padTimer, v -> c.padTimer = v));
         this.rows.add(new Toggle("Storm PY timer", () -> c.pyTimer, v -> c.pyTimer = v));
         this.rows.add(new Toggle("Goldor death tick", () -> c.goldorTimer, v -> c.goldorTimer = v));
         this.rows.add(new Toggle("Goldor start timer", () -> c.goldorStartTimer, v -> c.goldorStartTimer = v));
         this.rows.add(new Toggle("Background box", () -> c.box, v -> c.box = v));
         this.rows.add(new Slider("Box opacity", 0, 100, 1, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
