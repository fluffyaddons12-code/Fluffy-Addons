package com.fluffyaddons.features.breaksounds;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * Custom Block Break Sounds: swaps the sound blocks make when they break for one you pick (a preset or any sound id,
 * resource pack sounds included), or mutes it.
 */
public final class BreakSounds extends Feature {
   public static final BreakSounds INSTANCE = new BreakSounds();
   static final String[] NAMES = {
      "Mining Dopamine / Aimlabs (creamy)", "Clay mine sound (stone hit)",
      "Orb Pickup", "Pling", "Bell", "Chime", "Amethyst Chime", "Bit", "Cow Bell", "Xylophone", "Banjo", "Harp", "Glass Break",
      "Item Pickup", "Level Up", "Anvil Land", "Arrow Hit", "Copper Bulb", "Custom..."
   };
   /** Sound per entry of NAMES; "custom" = the Custom sound ID box. The creamy sound ships in the mod (assets/fluffyaddons). */
   static final String[] KEYS = {
      "fluffyaddons:break.creamy", "minecraft:block.stone.hit",
      "minecraft:entity.experience_orb.pickup", "minecraft:block.note_block.pling", "minecraft:block.note_block.bell",
      "minecraft:block.note_block.chime", "minecraft:block.amethyst_block.chime", "minecraft:block.note_block.bit",
      "minecraft:block.note_block.cow_bell", "minecraft:block.note_block.xylophone", "minecraft:block.note_block.banjo",
      "minecraft:block.note_block.harp", "minecraft:block.glass.break", "minecraft:entity.item.pickup", "minecraft:entity.player.levelup",
      "minecraft:block.anvil.land", "minecraft:entity.arrow.hit_player", "minecraft:block.copper_bulb.turn_on", "custom"
   };
   private static final Identifier XP_ORB = Identifier.withDefaultNamespace("entity.experience_orb.pickup");
   /** Old configs saved the preset as an index into this list. */
   private static final String[] LEGACY_IDS = {
      "entity.experience_orb.pickup", "block.note_block.pling", "block.note_block.bell", "block.note_block.chime",
      "block.amethyst_block.chime", "block.note_block.bit", "block.note_block.cow_bell", "block.note_block.xylophone",
      "block.note_block.banjo", "block.note_block.harp", "block.glass.break", "entity.item.pickup", "entity.player.levelup",
      "block.anvil.land", "entity.arrow.hit_player", "block.copper_bulb.turn_on", null
   };
   static final String[] MODES = {"Replace", "Mute", "Leave as is"};
   static final int MODE_REPLACE = 0;
   static final int MODE_MUTE = 1;
   static final int MODE_LEAVE = 2;
   private static final RandomSource RANDOM = RandomSource.create();

   private BreakSounds() {
      super("breaksounds", "Custom Break Sounds", "Change (or mute) block break and mining sounds", Category.MINING, false);
   }

   @Override
   public String icon() {
      return "♫";
   }

   @Override
   public int iconColor() {
      return 0xFF55FFFF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
   }

   /** 1 = a block breaking (or, with "only on break", Hypixel's XP-pickup mining feedback), 2 = the repeating "hit" sound while you dig, 0 = neither. */
   private static int kind(Identifier id) {
      String p = id.getPath();
      boolean vanilla = "minecraft".equals(id.getNamespace());
      Config c = c();
      if (c.breakOnly && c.xpPickup && id.equals(XP_ORB)) {
         return 1;
      }
      if (c.breakOnly && c.noteFeedback && vanilla && (p.equals("block.note_block.harp") || p.equals("block.note_block.guitar")
         || p.equals("block.note_block.snare"))) {
         return 1;
      }
      // Hypixel's resource pack may use its own namespace; then any break/dig/mining sound counts.
      if (vanilla && !p.startsWith("block.")) {
         return 0;
      }
      if (p.endsWith(".break") || !vanilla && p.contains("break")) {
         return 1;
      }
      if (p.endsWith(".hit") || !vanilla && (p.contains("dig") || p.contains("mining") || p.contains("hit"))) {
         return 2;
      }
      return 0;
   }

   private static long lastDebug;
   private static long lastBreakPlay;

   /** Called for every sound about to play; true = the original is dropped. */
   public static boolean intercept(SoundInstance sound) {
      // Relative = a menu-style sound from the game or another mod, never a block.
      if (!INSTANCE.isEnabled() || sound == null || sound.isRelative()) {
         return false;
      }
      Identifier id = sound.getIdentifier();
      if (id == null) {
         return false;
      }
      Config c = c();
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer p = mc.player;
      boolean near = true;
      if (p != null) {
         double dx = sound.getX() - p.getX();
         double dy = sound.getY() - p.getEyeY();
         double dz = sound.getZ() - p.getZ();
         near = dx * dx + dy * dy + dz * dz <= c.radius * c.radius;
      }
      if (c.debug && near && p != null) {
         String path = id.getPath();
         long now = System.currentTimeMillis();
         if ((path.startsWith("block.") || !"minecraft".equals(id.getNamespace())) && now - lastDebug > 150L) {
            lastDebug = now;
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal("§d[Break Sounds] §7" + id));
         }
      }
      int kind = kind(id);
      if (kind == 0) {
         return false;
      }
      if (id.getPath().contains("glass") && c.skipGlass) {
         return false;
      }
      if (c.nearbyOnly && !near) {
         return false;
      }
      // "Only on break": the custom sound never plays while digging; the digging sound stays as it is.
      int mode = kind == 1 ? c.mode : c.breakOnly ? MODE_LEAVE : c.hitMode;
      if (mode == MODE_LEAVE) {
         return false;
      }
      if (mode == MODE_MUTE) {
         return true;
      }
      String own = customFile();
      Identifier target = own == null ? target() : null;
      if (own == null && target == null) {
         return false;
      }
      // A break and its XP-pickup ding arrive together: play the custom sound once for both.
      long nowNs = System.nanoTime();
      if (kind == 1 && nowNs - lastBreakPlay < 70_000_000L) {
         return true;
      }
      if (kind == 1) {
         lastBreakPlay = nowNs;
      }
      float pitch = c.pitch;
      if (c.randomPitch) {
         pitch *= 0.9F + RANDOM.nextFloat() * 0.2F;
      }
      float volume = kind == 1 ? c.volume : c.volume * c.hitVolume;
      if (own != null) {
         // A missing file leaves the normal sound.
         return ModSounds.playCustom(own, pitch, volume);
      }
      SoundEvent ev = SoundEvent.createVariableRangeEvent(target);
      SimpleSoundInstance inst = new SimpleSoundInstance(ev, SoundSource.BLOCKS, volume, pitch, RANDOM, sound.getX(), sound.getY(), sound.getZ());
      ModSounds.play(inst);
      return true;
   }

   private static int presetIndex() {
      String k = c().soundKey;
      for (int i = 0; i < KEYS.length; i++) {
         if (KEYS[i].equals(k)) {
            return i;
         }
      }
      return 0;
   }

   private static boolean custom() {
      return KEYS[presetIndex()].equals("custom");
   }

   /** The player's own sound file, or null when the pick is a sound ID. */
   private static String customFile() {
      return custom() && ModSounds.isFile(c().customId) ? c().customId : null;
   }

   private static Identifier target() {
      return ModSounds.id(custom() ? c().customId : KEYS[presetIndex()]);
   }

   static void preview() {
      ModSounds.playCustom(custom() ? c().customId : KEYS[presetIndex()], c().pitch, c().volume);
   }

   public static final class Config {
      private static Config instance;
      public int mode = 0;
      /** The repeating sound while digging (vanilla "hit" sounds). */
      public int hitMode = 0;
      public float hitVolume = 0.6F;
      public boolean debug = false;
      /** Old preset index, read once to fill soundKey. */
      public int sound = 0;
      public String soundKey;
      /** Play the custom sound only when a block breaks / on Hypixel's XP-pickup ding, never while digging. */
      public boolean breakOnly = true;
      public boolean xpPickup = true;
      public boolean noteFeedback = false;
      public String customId = "";
      public float volume = 1.0F;
      public float pitch = 1.0F;
      public boolean randomPitch = true;
      public boolean nearbyOnly = true;
      public int radius = 6;
      /** Gemstones are stained glass, so glass is on by default. */
      public boolean skipGlass = false;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("breaksounds", Config.class, Config::new);
            if (instance.customId == null) instance.customId = "";
            if (instance.soundKey == null) {
               int i = Math.max(0, Math.min(LEGACY_IDS.length - 1, instance.sound));
               instance.soundKey = LEGACY_IDS[i] == null ? "custom" : "minecraft:" + LEGACY_IDS[i];
            }
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("breaksounds", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Custom Break Sounds", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Dropdown("Block break sound", MODES, () -> c.mode, v -> c.mode = v));
         this.rows.add(new Toggle("Only on block break / XP pickup", () -> c.breakOnly, v -> c.breakOnly = v));
         this.rows.add(new Toggle("  Also on Hypixel XP-pickup ding", () -> c.xpPickup, v -> c.xpPickup = v));
         this.rows.add(new Toggle("  Also on note harp/guitar/snare", () -> c.noteFeedback, v -> c.noteFeedback = v));
         this.rows.add(new Dropdown("Mining sound (while digging)", MODES, () -> c.breakOnly ? MODE_LEAVE : c.hitMode, v -> c.hitMode = v));
         this.rows.add(new Slider("Mining sound volume", 0.05, 1.0, 0.05, () -> c.hitVolume, v -> c.hitVolume = (float)v, v -> Math.round(v * 100) + "% of volume"));
         this.rows.add(new Header("Sound"));
         this.rows.add(new Dropdown("Sound", NAMES, BreakSounds::presetIndex, v -> c.soundKey = KEYS[v]));
         this.rows.add(new TextInput("Custom sound", ModSounds.CUSTOM_HINT, 120, () -> c.customId, v -> c.customId = v.trim()));
         this.rows.add(new Link("Your sound files (.ogg, .wav)", () -> "Open folder", () -> {
            ModSounds.openFolder();
            return null;
         }));
         this.rows.add(new Slider("Volume", 0.05, 1.0, 0.05, () -> c.volume, v -> c.volume = (float)v, v -> Math.round(v * 100) + "%"));
         this.rows.add(new Slider("Pitch", 0.5, 2.0, 0.05, () -> c.pitch, v -> c.pitch = (float)v, v -> String.format("%.2f", v)));
         this.rows.add(new Toggle("Slight random pitch", () -> c.randomPitch, v -> c.randomPitch = v));
         this.rows.add(new Link("Test sound", () -> custom() ? ModSounds.testLabel(c.customId) : "Play", () -> {
            BreakSounds.preview();
            return null;
         }));
         this.rows.add(new Header("Which breaks"));
         this.rows.add(new Toggle("Only nearby (your own breaks)", () -> c.nearbyOnly, v -> c.nearbyOnly = v));
         this.rows.add(new Slider("Nearby radius", 2.0, 16.0, 1.0, () -> c.radius, v -> c.radius = (int)Math.round(v), v -> Math.round(v) + " blocks"));
         this.rows.add(new Toggle("Skip glass (gemstones)", () -> c.skipGlass, v -> c.skipGlass = v));
         this.rows.add(new Header("Troubleshooting"));
         this.rows.add(new Toggle("Show nearby block sound names in chat", () -> c.debug, v -> c.debug = v));
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
