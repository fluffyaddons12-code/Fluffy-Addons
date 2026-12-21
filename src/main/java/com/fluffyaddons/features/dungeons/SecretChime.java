package com.fluffyaddons.features.dungeons;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.util.Secrets;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Secret Chime: a sound the moment you collect a dungeon secret, the same for all of them or one per type. */
public final class SecretChime extends Feature {
   public static final SecretChime INSTANCE = new SecretChime();
   private static final String ID = "secretchime";
   /** Saved picks are positions in this list: only add at the end, and keep IDS and TYPE_CHOICES in step. */
   private static final String[] SOUNDS = {
      "Blaze hurt", "Pling", "Chime", "Bell", "Amethyst", "XP orb", "Level up", "Arrow hit", "Cat meow", "Item pickup", "Custom ID"
   };
   private static final String[] IDS = {
      "entity.blaze.hurt", "block.note_block.pling", "block.note_block.chime", "block.note_block.bell", "block.amethyst_block.chime",
      "entity.experience_orb.pickup", "entity.player.levelup", "entity.arrow.hit_player", "entity.cat.ambient", "entity.item.pickup", null
   };
   private static final int SAME = 0;
   private static final int OFF = 1;
   private static final String[] TYPE_CHOICES = new String[SOUNDS.length + 2];
   private static final int DEFAULT_SOUND = 2;
   private static final double DEFAULT_PITCH = 1.5;
   private long lastPlayed;

   static {
      TYPE_CHOICES[SAME] = "Same sound";
      TYPE_CHOICES[OFF] = "Off";
      System.arraycopy(SOUNDS, 0, TYPE_CHOICES, 2, SOUNDS.length);
   }

   private SecretChime() {
      super(ID, "Secret Chime", "Plays a sound when you collect a dungeon secret: chests, items, bats, essence, keys and levers", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "♪";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD43B;
   }

   @Override
   public void init() {
      Cfg.get();
      Secrets.register(this::isEnabled, f -> {
         long now = System.currentTimeMillis();
         if (now - this.lastPlayed >= 50L && play(Opts.i(ID, f.type().name(), SAME))) {
            this.lastPlayed = now;
         }
      });
   }

   /** Plays a type's choice (a position in TYPE_CHOICES); false when it is off or the custom ID isn't valid. */
   private static boolean play(int choice) {
      if (choice == OFF) {
         return false;
      }
      int i = choice == SAME ? Opts.i(ID, "sound", DEFAULT_SOUND) : choice - 2;
      String name = IDS[Math.max(0, Math.min(IDS.length - 1, i))];
      Identifier id = Identifier.tryParse(name == null ? Cfg.get().customId.trim().toLowerCase(Locale.ROOT) : name);
      if (id == null || id.getPath().isEmpty()) {
         return false;
      }
      float pitch = (float)Opts.n(ID, "pitch", DEFAULT_PITCH);
      float volume = (float)(Opts.n(ID, "volume", 100) / 100.0);
      Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(id), pitch, volume));
      return true;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .header("Sound")
         .dropdown("sound", "Sound", SOUNDS, DEFAULT_SOUND)
         .text("Custom sound ID", "block.note_block.pling", 120, () -> Cfg.get().customId, v -> Cfg.get().customId = v)
         .slider("pitch", "Pitch", 0.5, 2.0, 0.1, DEFAULT_PITCH, v -> String.format(Locale.ROOT, "%.1f", v))
         .slider("volume", "Volume", 10, 100, 10, 100, v -> Math.round(v) + "%")
         .button("Test sound", "Play", () -> play(SAME))
         .header("Secrets")
         .dropdown("CHEST", "Chests", TYPE_CHOICES, SAME)
         .dropdown("ITEM", "Items", TYPE_CHOICES, SAME)
         .dropdown("BAT", "Bats", TYPE_CHOICES, SAME)
         .dropdown("ESSENCE", "Wither essence", TYPE_CHOICES, SAME)
         .dropdown("KEY", "Redstone keys", TYPE_CHOICES, SAME)
         .dropdown("LEVER", "Levers", TYPE_CHOICES, SAME))
         .onSave(() -> Cfg.get().save())
         .onReset(() -> Cfg.get().customId = "");
   }

   public static final class Cfg {
      private static Cfg instance;
      public String customId = "";

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load(ID, Cfg.class, Cfg::new);
            if (instance.customId == null) instance.customId = "";
         }
         return instance;
      }

      void save() {
         JsonConfig.save(ID, this);
      }
   }
}
