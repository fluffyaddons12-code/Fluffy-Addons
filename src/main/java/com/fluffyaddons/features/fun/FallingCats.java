package com.fluffyaddons.features.fun;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.gambling.GamblingPreview;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Little cats rain down the screen when a Hub cat (Sunny or Spot) talks to you, or when someone meows in chat. */
public final class FallingCats extends Feature {
   public static final FallingCats INSTANCE = new FallingCats();
   private static final String ID = "fallingcats";
   private static final Pattern NPC = Pattern.compile("^\\[NPC] (?:Sunny|Spot): ");
   private static final Pattern MEOW = Pattern.compile("\\b(?:me+o+w+|mr+o*w+|mrr+p+|ny+a+n?)\\b", Pattern.CASE_INSENSITIVE);
   private static final SoundEvent SOUND = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("entity.cat.ambient"));
   private final SpriteRain rain = new SpriteRain("cats", 20, 6, false);
   private long meowedAt;

   private FallingCats() {
      super(ID, "Falling Cats", "Little cats fall down your screen when a Hub cat talks to you or someone meows in chat", Category.FUN, false);
   }

   @Override
   public String icon() {
      return "🐱";
   }

   @Override
   public int iconColor() {
      return 0xFFF0963C;
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.rain.stop();
   }

   @Override
   public void init() {
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, FluffyAddons.id("falling_cats"), (g, delta) -> {
         if (this.isEnabled() && !(Minecraft.getInstance().gui.screen() instanceof GamblingPreview)) this.rain.draw(g);
      });
      ChatBus.listen((message, overlay) -> {
         if (overlay || !this.isEnabled()) return;
         String s = PlainText.trimmed(message);
         if (Opts.b(ID, "npc", true) && NPC.matcher(s).find()) this.pour();
         else if (Opts.b(ID, "chat", true)) {
            // Only what was said, so a player whose name is a meow doesn't set it off with every message.
            int colon = s.indexOf(": ");
            if (colon > 0 && MEOW.matcher(s).region(colon + 2, s.length()).find()) this.pour();
         }
      });
   }

   private void pour() {
      this.rain.start(Opts.n(ID, "seconds", 4), Opts.n(ID, "amount", 15), Opts.n(ID, "size", 1.2));
      long now = System.currentTimeMillis();
      if (now - this.meowedAt < 1500L || !Opts.b(ID, "sound", true)) return;
      this.meowedAt = now;
      Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SOUND, 0.95F + (float) Math.random() * 0.3F, 0.6F));
   }

   private void test(Screen parent) {
      this.rain.stop();
      this.pour();
      Minecraft.getInstance().gui.setScreen(new GamblingPreview(parent, Math.round(Opts.n(ID, "seconds", 4) * 1000) + 3000L, -1, (g, f, w, h, t) -> this.rain.draw(g)) {
         @Override
         public void removed() {
            super.removed();
            FallingCats.this.rain.stop();
         }
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      OptsScreen[] self = new OptsScreen[1];
      self[0] = new OptsScreen(parent, this, s -> s
         .button("Test", "▶ Play", () -> this.test(self[0]))
         .header("When")
         .toggle("npc", "Sunny or Spot talks to you", true)
         .toggle("chat", "Someone meows in chat", true)
         .header("Cats")
         .slider("seconds", "How long", 1, 20, 1, 4, v -> Math.round(v) + "s")
         .slider("amount", "Cats a second", 2, 40, 1, 15, v -> String.valueOf(Math.round(v)))
         .slider("size", "Size", 0.5, 4, 0.1, 1.2, v -> String.format(java.util.Locale.ROOT, "%.1fx", v))
         .toggle("sound", "Meow", true));
      return self[0];
   }
}
