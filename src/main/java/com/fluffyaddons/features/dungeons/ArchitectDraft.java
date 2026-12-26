package com.fluffyaddons.features.dungeons;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.Bubble;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.PlainText;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.screens.Screen;

/** Architect Draft: tells your party which puzzle you reset with an Architect's First Draft. */
public final class ArchitectDraft extends Feature {
   public static final ArchitectDraft INSTANCE = new ArchitectDraft();
   private static final String START = "You used the Architect's First Draft";
   private static final Pattern USED = Pattern.compile("^You used the Architect's First Draft to reset (.+?)!$");
   private static final String MESSAGE = "Architect's First Draft used: {puzzle} was reset";

   private final Bubble bubble = new Bubble(() -> Config.get().bubble, () -> Config.get().bubblePos).withDetail("§fWater Board was reset");

   private ArchitectDraft() {
      super("architectdraft", "Architect Draft", "Tells your party which puzzle you reset when you use an Architect's First Draft", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "✎";
   }

   @Override
   public int iconColor() {
      return 0xFF74C0FC;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      Config c = Config.get();
      return new OptsScreen(parent, this, s -> s
         .toggle("Tell your party", () -> c.party, v -> c.party = v)
         .text("Message", MESSAGE, 200, () -> c.message, v -> c.message = v)
         .toggle("Show on screen", () -> c.screen, v -> c.screen = v)
         .toggle("Show which puzzle was reset", () -> c.bubble.details, v -> c.bubble.details = v)
         .bubble(c.bubble))
         .onSave(c::save)
         .onReset(() -> JsonConfig.assign(c, new Config()));
   }

   @Override
   public void init() {
      this.bubble.register("Architect Draft", "architectdraft_bubble", () -> this.isEnabled() && Config.get().screen, () -> Config.get().save(),
         "§b§lDraft Used!", "", new HudPos(0.40F, 0.28F));
      ChatBus.listen((message, overlay) -> {
         if (overlay || !this.isEnabled()) return;
         String line = PlainText.trimmed(message);
         if (!line.startsWith(START)) return;
         Matcher used = USED.matcher(line);
         if (used.matches() && Dungeon.inDungeon()) this.announce(used.group(1));
      });
   }

   private void announce(String puzzle) {
      Config c = Config.get();
      if (c.screen) this.bubble.detail("§b§lDraft Used!", "§f" + puzzle + " was reset");
      // Alone in a dungeon there is no party to tell, and Hypixel would answer with an error.
      if (c.party && Dungeon.teammates().size() > 1) {
         String text = c.message == null || c.message.isBlank() ? MESSAGE : c.message;
         Chat.command("pc " + text.replace("{puzzle}", puzzle));
      }
   }

   public static final class Config {
      private static Config instance;
      public boolean party = true;
      public String message = MESSAGE;
      public boolean screen = true;
      public Bubble.Style bubble = new Bubble.Style();
      public HudPos bubblePos = new HudPos(0.40F, 0.28F);

      static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("architectdraft", Config.class, Config::new);
            if (instance.bubble == null) instance.bubble = new Bubble.Style();
            if (instance.bubblePos == null) instance.bubblePos = new Config().bubblePos;
         }
         return instance;
      }

      void save() {
         JsonConfig.save("architectdraft", this);
      }
   }
}
