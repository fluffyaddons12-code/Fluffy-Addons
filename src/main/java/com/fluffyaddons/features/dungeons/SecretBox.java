package com.fluffyaddons.features.dungeons;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.core.util.Secrets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Clicked Secrets: a sound and a box that fades out after a moment on every dungeon secret you collect, in another colour
 * and with another sound when the chest is locked. While {@link SecretChime} is on it plays the collect sound instead.
 */
public final class SecretBox extends Feature {
   public static final SecretBox INSTANCE = new SecretBox();
   private static final String ID = "secretbox";
   private static final int LIME = 18;
   private static final int RED = 12;
   private static final String[] STYLES = {"Outline", "Fill", "Fill + outline"};
   private static final int OUTLINE = 0;
   private static final int FILL = 1;
   private static final int BOTH = 2;
   /** Saved picks are positions in this list: only add at the end, and keep LOCKED_IDS in step. */
   private static final String[] LOCKED_SOUNDS = {"Off", "Bass", "Villager no", "Anvil", "Chest locked"};
   private static final String[] LOCKED_IDS = {null, "block.note_block.bass", "entity.villager.no", "block.anvil.land", "block.chest.locked"};
   private static final int BASS = 1;
   private static final double LOCKED_PITCH = 0.7;
   private static final double DEFAULT_SECONDS = 3.0;
   /** The box fades out over this last part of its time. */
   private static final float FADE = 0.3F;
   /** Keeps the box just outside the block, so the faces don't flicker into each other. */
   private static final double MARGIN = 0.004;

   private static final int NO_SOUND = 0;
   private static final String[] COLLECT_SOUNDS = new String[SecretChime.SOUNDS.length + 1];
   private static final int DEFAULT_COLLECT = SecretChime.DEFAULT_SOUND + 1;
   private static final long SOUND_GAP_MS = 50L;

   static {
      COLLECT_SOUNDS[NO_SOUND] = "Off";
      System.arraycopy(SecretChime.SOUNDS, 0, COLLECT_SOUNDS, 1, SecretChime.SOUNDS.length);
   }

   private record Box(BlockPos pos, AABB box, long at, boolean locked) {
   }

   private final List<Box> boxes = new ArrayList<>();
   private Object level;
   private long lastSound;

   private SecretBox() {
      super(ID, "Clicked Secrets", "Shows a box and plays a sound on the dungeon secrets you collect, and tells you when a chest is locked", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "▣";
   }

   @Override
   public int iconColor() {
      return 0xFF94D82D;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .header("Box")
         .dropdown("style", "Style", STYLES, BOTH)
         .color("color", "Color", LIME)
         .slider("opacity", "Fill opacity", 5, 100, 5, 35, v -> Math.round(v) + "%")
         .slider("width", "Line width", 1, 10, 0.5, 2.5, v -> String.format(Locale.ROOT, "%.1f", v))
         .slider("seconds", "Show for", 0.5, 15, 0.5, DEFAULT_SECONDS, v -> String.format(Locale.ROOT, "%.1fs", v))
         .toggle("walls", "Show through walls", true)
         .header(SecretChime.INSTANCE.isEnabled() ? "Collect sound (off while Secret Chime is on)" : "Collect sound")
         .dropdown("collectSound", "Sound", COLLECT_SOUNDS, DEFAULT_COLLECT)
         .customSound(() -> Cfg.get().customSound, v -> Cfg.get().customSound = v)
         .slider("collectPitch", "Pitch", 0.5, 2.0, 0.1, SecretChime.DEFAULT_PITCH, v -> String.format(Locale.ROOT, "%.1f", v))
         .volume("collectVolume", "Volume", 100)
         .button("Test sound", () -> collectSound() == NO_SOUND ? "Off" : collectSound() - 1 == SecretChime.CUSTOM
            ? ModSounds.testLabel(Cfg.get().customSound) : "Play", SecretBox::playCollected)
         .header("Locked chests")
         .color("lockedColor", "Locked color", RED)
         .dropdown("lockedSound", "Locked sound", LOCKED_SOUNDS, BASS)
         .slider("lockedPitch", "Locked pitch", 0.5, 2.0, 0.1, LOCKED_PITCH, v -> String.format(Locale.ROOT, "%.1f", v))
         .volume("volume", "Locked volume", 100)
         .button("Test locked sound", () -> lockedSound() == null ? "Off" : "Play", SecretBox::playLocked)
         .header("Secrets")
         .toggle("CHEST", "Chests", true)
         .toggle("ITEM", "Items", true)
         .toggle("BAT", "Bats", true)
         .toggle("ESSENCE", "Wither essence", true)
         .toggle("KEY", "Redstone keys", true)
         .toggle("LEVER", "Levers", true))
         .onSave(() -> Cfg.get().save())
         .onReset(() -> Cfg.get().customSound = "");
   }

   @Override
   public void init() {
      Cfg.get();
      Secrets.register(this::isEnabled, f -> {
         if (Opts.b(ID, f.type().name(), true)) {
            this.add(f.pos(), bounds(f), false);
            long now = System.currentTimeMillis();
            if (this.playsCollectSound() && now - this.lastSound >= SOUND_GAP_MS && playCollected()) {
               this.lastSound = now;
            }
         }
      });
      Secrets.onLocked(pos -> {
         if (this.isEnabled() && Opts.b(ID, Secrets.Type.CHEST.name(), true)) {
            this.add(pos, blockBounds(pos), true);
            playLocked();
         }
      });
      Guard.collectSubmits(ctx -> {
         if (this.boxes.isEmpty()) {
            return;
         }
         try {
            this.render(ctx);
         } catch (Throwable ignored) {
         }
      });
   }

   /** One box per spot: a locked chest replaces the box its click just made. */
   private void add(BlockPos pos, AABB box, boolean locked) {
      this.level = Minecraft.getInstance().level;
      this.boxes.removeIf(b -> b.pos.equals(pos));
      this.boxes.add(new Box(pos, box.inflate(MARGIN), System.currentTimeMillis(), locked));
   }

   private static AABB bounds(Secrets.Found f) {
      return switch (f.type()) {
         case ITEM -> {
            AABB b = f.entity() == null ? new AABB(f.pos()).deflate(0.25) : f.entity().getBoundingBox();
            // The dropped item floats above its own small hitbox.
            yield new AABB(b.minX - 0.1, b.minY, b.minZ - 0.1, b.maxX + 0.1, b.maxY + 0.3, b.maxZ + 0.1);
         }
         case BAT -> new AABB(f.pos()).deflate(0.15);
         default -> blockBounds(f.pos());
      };
   }

   private static AABB blockBounds(BlockPos pos) {
      var world = Minecraft.getInstance().level;
      if (world != null) {
         VoxelShape shape = world.getBlockState(pos).getShape(world, pos);
         if (!shape.isEmpty()) {
            return shape.bounds().move(pos);
         }
      }
      return new AABB(pos);
   }

   private void render(LevelRenderContext ctx) {
      if (!this.isEnabled() || Minecraft.getInstance().level != this.level) {
         this.boxes.clear();
         return;
      }
      long now = System.currentTimeMillis();
      float life = (float)Opts.n(ID, "seconds", DEFAULT_SECONDS) * 1000.0F;
      this.boxes.removeIf(b -> now - b.at >= life);
      if (this.boxes.isEmpty()) {
         return;
      }
      int style = Opts.i(ID, "style", BOTH);
      float fill = (float)Opts.n(ID, "opacity", 35) / 100.0F;
      float width = (float)Opts.n(ID, "width", 2.5);
      boolean walls = Opts.b(ID, "walls", true);
      int color = Opts.color(ID, "color", LIME);
      int lockedColor = Opts.color(ID, "lockedColor", RED);
      for (Box b : this.boxes) {
         float alpha = Math.min(1.0F, (1.0F - (now - b.at) / life) / FADE);
         int c = b.locked ? lockedColor : color;
         if (style != OUTLINE) {
            WorldBoxes.filled(ctx, b.box, Palette.argb(c, 0.0F, alpha * fill), walls);
         }
         if (style != FILL) {
            WorldBoxes.outline(ctx, b.box, Palette.argb(c, 0.0F, alpha), width, walls);
         }
      }
   }

   private static int collectSound() {
      return Opts.i(ID, "collectSound", DEFAULT_COLLECT);
   }

   /** True while this module is the one that plays the sound for a collected secret. */
   public boolean playsCollectSound() {
      return this.isEnabled() && collectSound() != NO_SOUND && !SecretChime.INSTANCE.isEnabled();
   }

   private static boolean playCollected() {
      int i = collectSound();
      return i != NO_SOUND && SecretChime.play(i - 1, Cfg.get().customSound, (float)Opts.n(ID, "collectPitch", SecretChime.DEFAULT_PITCH),
         (float)(Opts.n(ID, "collectVolume", 100) / 100.0));
   }

   /** Null when it is off. */
   private static String lockedSound() {
      return LOCKED_IDS[Math.max(0, Math.min(LOCKED_IDS.length - 1, Opts.i(ID, "lockedSound", BASS)))];
   }

   private static void playLocked() {
      String id = lockedSound();
      if (id != null) {
         ModSounds.playCustom(id, (float)Opts.n(ID, "lockedPitch", LOCKED_PITCH), (float)(Opts.n(ID, "volume", 100) / 100.0));
      }
   }

   public static final class Cfg {
      private static Cfg instance;
      public String customSound = "";

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load(ID, Cfg.class, Cfg::new);
            if (instance.customSound == null) instance.customSound = "";
         }
         return instance;
      }

      void save() {
         JsonConfig.save(ID, this);
      }
   }
}
