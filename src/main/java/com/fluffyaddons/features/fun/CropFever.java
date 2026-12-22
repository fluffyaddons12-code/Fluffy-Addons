package com.fluffyaddons.features.fun;

import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.SoundOptions;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.gambling.FxTextures;
import com.fluffyaddons.features.gambling.GamblingPreview;
import java.awt.Color;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** A party for as long as a Crop Fever lasts: jackpot sound, coins raining, music and a screen that cycles through colours. */
public final class CropFever extends Feature {
   public static final CropFever INSTANCE = new CropFever();
   private static final String ID = "cropfever";
   private static final long FEVER_MS = 60_000L;
   private static final Pattern START = Pattern.compile("^WOAH! You caught a case of the CROP FEVER\\b.*");
   private static final Pattern END = Pattern.compile("^GONE! Your CROP FEVER has been cured!$");
   private static final Pattern DROP = Pattern.compile("^[A-Z ]*(?:CROP|DROP)! .*");
   private final SpriteRain coins = new SpriteRain("coin", 16, 4, true);
   /** When the fever began and ends; end 0 = no fever. */
   private long start;
   private long end;
   private Song song;
   private ClientLevel level;

   private static final class Song extends AbstractSoundInstance implements ModSounds.Tuned {
      private final float gain;
      private final float rate;

      Song(float volume, float gain, float rate) {
         super(FluffyAddons.id("fun.fever"), SoundSource.MASTER, SoundInstance.createUnseededRandom());
         this.volume = volume;
         this.gain = gain;
         this.rate = rate;
         this.looping = true;
         this.relative = true;
         this.attenuation = SoundInstance.Attenuation.NONE;
      }

      @Override
      public float gain() {
         return this.gain;
      }

      @Override
      public float rate() {
         return this.rate;
      }
   }

   private CropFever() {
      super(ID, "Crop Fever Effects", "Jackpot sound, raining coins, music and a colour-cycling screen while you have a Crop Fever", Category.FUN, false);
   }

   @Override
   public String icon() {
      return "🌾";
   }

   @Override
   public int iconColor() {
      return 0xFFFFCE3C;
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.stop();
   }

   @Override
   public void init() {
      // Under the crosshair and hotbar, so the game's own HUD keeps its colours.
      Guard.hudBefore(VanillaHudElements.CROSSHAIR, FluffyAddons.id("crop_fever"), (g, delta) -> {
         if (this.isEnabled() && !(Minecraft.getInstance().gui.screen() instanceof GamblingPreview)) this.draw(g);
      });
      ChatBus.listen((message, overlay) -> {
         if (overlay || !this.isEnabled()) return;
         String s = PlainText.trimmed(message);
         if (START.matcher(s).matches()) {
            this.level = Minecraft.getInstance().level;
            this.begin(FEVER_MS);
         } else if (this.end != 0L) {
            if (END.matcher(s).matches()) this.stop();
            else if (Opts.b(ID, "drops", true) && DROP.matcher(s).matches()) this.play("win", 0.8F);
         }
      });
      Guard.endTick(mc -> {
         if (this.end == 0L) return;
         // A little slack: the server's "cured" message is what normally ends it.
         if (System.currentTimeMillis() > this.end + 2000L || mc.level != this.level) this.stop();
      });
      ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> mc.execute(this::stop));
   }

   private static float volume() {
      return (float) Opts.n(ID, "volume", 50) / 100F;
   }

   private void play(String sound, float volume) {
      ModSounds.play(SoundEvent.createVariableRangeEvent(FluffyAddons.id("fun." + sound)), 1F, volume, volume(), SoundOptions.pitch(ID));
   }

   private void begin(long length) {
      this.stop();
      this.start = System.currentTimeMillis();
      this.end = this.start + length;
      if (Opts.b(ID, "jackpot", true)) this.play("jackpot", 1F);
      if (Opts.b(ID, "coins", true)) this.coins.start(Math.min(length / 1000.0, Opts.n(ID, "coinSeconds", 6)), Opts.n(ID, "coinAmount", 25), 1);
      if (Opts.b(ID, "music", true) && volume() > 0F) {
         this.song = new Song(0.6F, volume(), SoundOptions.pitch(ID));
         ModSounds.play(this.song);
      }
   }

   private void stop() {
      this.end = 0L;
      this.coins.stop();
      if (this.song != null) Minecraft.getInstance().getSoundManager().stop(this.song);
      this.song = null;
   }

   private void draw(GuiGraphicsExtractor g) {
      if (this.end == 0L) return;
      if (Opts.b(ID, "colors", true)) {
         long now = System.currentTimeMillis();
         float in = Math.min(1F, (now - this.start) / 600F) * Math.min(1F, Math.max(0F, (this.end + 500L - now) / 600F));
         float k = in * (float) Opts.n(ID, "strength", 60) / 100F;
         long cycle = Math.max(1000L, Math.round(Opts.n(ID, "cycle", 5) * 1000));
         float hue = (now % cycle) / (float) cycle;
         g.fill(0, 0, g.guiWidth(), g.guiHeight(), color(hue, 0.28F * k));
         FxTextures.draw(g, FxTextures.VIGNETTE, FxTextures.VIG_SIZE, FxTextures.VIG_SIZE, 0, 0, g.guiWidth(), g.guiHeight(), color(hue + 0.33F, 0.9F * k));
      }
      this.coins.draw(g);
   }

   private static int color(float hue, float alpha) {
      return Math.round(255 * Math.max(0F, Math.min(1F, alpha))) << 24 | Color.HSBtoRGB(hue, 0.8F, 1F) & 0xFFFFFF;
   }

   private void test(Screen parent) {
      this.level = Minecraft.getInstance().level;
      this.begin(12_000L);
      Minecraft.getInstance().gui.setScreen(new GamblingPreview(parent, 12_500L, -1, (g, f, w, h, t) -> this.draw(g)) {
         @Override
         public void removed() {
            super.removed();
            CropFever.this.stop();
         }
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      OptsScreen[] self = new OptsScreen[1];
      self[0] = new OptsScreen(parent, this, s -> s
         .button("Test", "▶ Play", () -> this.test(self[0]))
         .header("Screen")
         .toggle("colors", "Colour-cycling screen", true)
         .slider("strength", "Colour strength", 10, 100, 5, 60, v -> Math.round(v) + "%")
         .slider("cycle", "Time for all colours", 2, 20, 1, 5, v -> Math.round(v) + "s")
         .toggle("coins", "Coins raining", true)
         .slider("coinSeconds", "Coins fall for", 2, 60, 1, 6, v -> Math.round(v) + "s")
         .slider("coinAmount", "Coins a second", 5, 60, 5, 25, v -> String.valueOf(Math.round(v)))
         .header("Sound")
         .volume("volume", "Volume", 50)
         .soundPitch()
         .toggle("jackpot", "Jackpot sound at the start", true)
         .toggle("music", "Music while it lasts", true)
         .toggle("drops", "Sound on rare drops", true));
      return self[0];
   }
}
