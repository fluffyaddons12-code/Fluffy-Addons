package com.fluffyaddons.features.fun;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.FeatureConfig;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ModSounds;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Client-only surprise. Keep the standalone mod's opt-out across upgrades. */
public final class JumpScare extends Feature {
   private static final String ID = "jumpscare";
   public static final JumpScare INSTANCE = new JumpScare();

   private static boolean initialState() {
      return !java.nio.file.Files.exists(net.fabricmc.loader.api.FabricLoader.getInstance()
         .getConfigDir().resolve("fluffyscare.disabled"));
   }

   private final ScareClock clock = new ScareClock();
   private final Identifier atlas = FluffyAddons.id("textures/fun/jumpscare.png");
   private final SoundEvent scream = SoundEvent.createVariableRangeEvent(FluffyAddons.id("fun.jumpscare"));
   private boolean notified;
   private SimpleSoundInstance sound;

   private JumpScare() {
      super(ID, "jumpscare", "A random fullscreen scare with a scream. Use /disablescare to turn it off.", Category.FUN, initialState());
   }

   @Override
   public String icon() {
      return "☠";
   }

   @Override
   public int iconColor() {
      return Theme.accent();
   }

   @Override
   public boolean searchOnly() {
      return Opts.b(ID, "searchOnly", false);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .slider("odds", "Chance per second", 100, 10000, 1, 10000,
            v -> String.format(Locale.ROOT, "1/%,d", Math.round(v)))
         .header("Audio")
         .toggle("sound", "Play scream", true)
         .slider("volume", "Scream volume", 0, 100, 1, 32, v -> Math.round(v) + "%")
         .header("Menu")
         .toggle("searchOnly", "Hide unless searched", false));
   }

   @Override
   public void init() {
      FeatureConfig config = FeatureConfig.get();
      if (!config.knows(ID)) config.setEnabled(ID, initialState());
      ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) ->
         dispatcher.register(command(ctx -> this.disable(ctx.getSource()))));
      Guard.endTick(this::tick);
      Guard.hudLast(FluffyAddons.id(ID), (graphics, delta) -> this.render(graphics));
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (!enabled) this.stop(Minecraft.getInstance());
   }

   static LiteralArgumentBuilder<FabricClientCommandSource> command(Command<FabricClientCommandSource> action) {
      return ClientCommands.literal("disablescare").executes(action);
   }

   private static MutableComponent message(String body) {
      return Component.literal(FluffyAddons.NAME + "  ").withColor(Theme.accent() & 0xFFFFFF)
         .append(Component.literal(body).withColor(0xDFDBEA));
   }

   private int disable(FabricClientCommandSource source) {
      FeatureConfig.get().setEnabled(ID, false);
      this.stop(source.getClient());
      source.sendFeedback(message("Jumpscares disabled. Re-enable in Fun or search for jumpscare."));
      return 1;
   }

   private void stop(Minecraft mc) {
      clock.pause();
      if (sound != null) {
         mc.getSoundManager().stop(sound);
         sound = null;
      }
   }

   private void tick(Minecraft mc) {
      if (mc.level == null || mc.player == null || !this.isEnabled()) {
         stop(mc);
         clock.reset();
         return;
      }
      if (!mc.isWindowActive() || mc.isPaused() || mc.gui.screen() != null || mc.gui.overlay() != null
            || mc.gui.hud.isHidden() || !mc.player.isAlive()) {
         stop(mc);
         return;
      }
      if (!notified) {
         notified = true;
         mc.player.sendSystemMessage(message("Jumpscares enabled. Turn off with ")
            .append(Component.literal("/disablescare").withColor(Theme.accentLight() & 0xFFFFFF)));
      }
      long now = System.nanoTime();
      int odds = Math.clamp(Opts.i(ID, "odds", 10000), 100, 10000);
      if (clock.advance(now, odds, bound -> ThreadLocalRandom.current().nextInt(bound))) {
         float volume = Math.clamp(Opts.i(ID, "volume", 32), 0, 100) / 100.0F;
         if (volume > 0 && Opts.b(ID, "sound", true)) {
            sound = SimpleSoundInstance.forUI(scream, 1.0F, volume);
            ModSounds.play(sound);
         }
      } else if (sound != null && clock.frame(now) < 0) {
         sound = null;
      }
   }

   private void render(GuiGraphicsExtractor g) {
      int frame = clock.frame(System.nanoTime());
      if (frame < 0 || !this.isEnabled()) return;
      int w = g.guiWidth(), h = g.guiHeight();
      double scale = Math.min(w / 498.0, h / 374.0);
      int width = (int)Math.round(498 * scale), height = (int)Math.round(374 * scale);
      int x = (w - width) / 2, y = (h - height) / 2;
      // Theme the unused margins without tinting or stretching the animation.
      g.fill(0, 0, w, h, 0xFF08070D);
      g.fillGradient(0, 0, w, h, Theme.accent(0.17F), Theme.accent(0.025F));
      g.fill(x - 1, y - 1, x + width + 1, y + height + 1, Theme.accent(0.58F));
      g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, atlas, x, y,
         (frame % 4) * 498F, (frame / 4) * 374F, width, height, 498, 374, 1992, 1496);
   }
}
