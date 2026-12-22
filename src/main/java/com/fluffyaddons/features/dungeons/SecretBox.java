package com.fluffyaddons.features.dungeons;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.Secrets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Clicked Secrets: a box on every dungeon secret you collect that fades out after a moment, in another colour (and with
 * a sound) when the chest is locked. The sound for a collected secret belongs to {@link SecretChime}.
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
   private static final double DEFAULT_SECONDS = 3.0;
   /** The box fades out over this last part of its time. */
   private static final float FADE = 0.3F;
   /** Keeps the box just outside the block, so the faces don't flicker into each other. */
   private static final double MARGIN = 0.004;

   private record Box(BlockPos pos, AABB box, long at, boolean locked) {
   }

   private final List<Box> boxes = new ArrayList<>();
   private Object level;

   private SecretBox() {
      super(ID, "Clicked Secrets", "Shows a box on the dungeon secrets you collect, and tells you when a chest is locked", Category.DUNGEONS, false);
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
         .header("Locked chests")
         .color("lockedColor", "Locked color", RED)
         .dropdown("lockedSound", "Locked sound", LOCKED_SOUNDS, BASS)
         .slider("volume", "Volume", 10, 100, 10, 100, v -> Math.round(v) + "%")
         .button("Test sound", "Play", SecretBox::playLocked)
         .header("Secrets")
         .toggle("CHEST", "Chests", true)
         .toggle("ITEM", "Items", true)
         .toggle("BAT", "Bats", true)
         .toggle("ESSENCE", "Wither essence", true)
         .toggle("KEY", "Redstone keys", true)
         .toggle("LEVER", "Levers", true));
   }

   @Override
   public void init() {
      Secrets.register(this::isEnabled, f -> {
         if (Opts.b(ID, f.type().name(), true)) {
            this.add(f.pos(), bounds(f), false);
         }
      });
      Secrets.onLocked(pos -> {
         if (this.isEnabled() && Opts.b(ID, Secrets.Type.CHEST.name(), true)) {
            this.add(pos, blockBounds(pos), true);
            playLocked();
         }
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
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

   private static void playLocked() {
      String id = LOCKED_IDS[Math.max(0, Math.min(LOCKED_IDS.length - 1, Opts.i(ID, "lockedSound", BASS)))];
      if (id != null) {
         float volume = (float)(Opts.n(ID, "volume", 100) / 100.0);
         Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(Identifier.parse(id)), 0.7F, volume));
      }
   }
}
