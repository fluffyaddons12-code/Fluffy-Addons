package com.fluffyaddons.features.dungeons;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.FeatureConfig;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.Bubble;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.F7;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.core.util.PlainText;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Livid Solver (F5 / M5): the wool in the boss room's ceiling has the real Livid's colour, and every colour belongs to
 * one of the nine names. Also counts down the 17 seconds in which Livid can't be hurt.
 */
public final class LividSolver extends Feature {
   public static final LividSolver INSTANCE = new LividSolver();
   public static final String ID = "lividsolver";
   private static final BlockPos WOOL = new BlockPos(5, 108, 40);
   private static final int SAFE_TICKS = 340;
   private static final int SCAN_TICKS = 4;
   private static final Pattern HP = Pattern.compile("([0-9.,]+[kKmMbB]?)❤");
   private static final Map<Block, String> NAMES = new HashMap<>();

   static {
      NAMES.put(Blocks.WOOL.green(), "Frog Livid");
      NAMES.put(Blocks.WOOL.purple(), "Purple Livid");
      NAMES.put(Blocks.WOOL.gray(), "Doctor Livid");
      NAMES.put(Blocks.WOOL.blue(), "Scream Livid");
      NAMES.put(Blocks.WOOL.lime(), "Smile Livid");
      NAMES.put(Blocks.WOOL.red(), "Hockey Livid");
      NAMES.put(Blocks.WOOL.magenta(), "Crossed Livid");
      NAMES.put(Blocks.WOOL.yellow(), "Arcade Livid");
      NAMES.put(Blocks.WOOL.white(), "Vendetta Livid");
   }

   private final Bubble bubble = new Bubble("❄", () -> Config.get().bubble, () -> Config.get().bubblePos);
   private ClientLevel level;
   private int tick;
   /** The real one, or null while it isn't known. */
   private AbstractClientPlayer livid;
   private String hp = "";
   /** Server ticks until Livid can be hurt. */
   private volatile int safe;

   private LividSolver() {
      super(ID, "Livid Solver", "F5 / M5: finds the real Livid, hides the wrong ones and shows when Livid can be hurt", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "☯";
   }

   @Override
   public int iconColor() {
      return 0xFFDA77F2;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      Config c = Config.get();
      return new OptsScreen(parent, this, s -> s
         .toggle("Box around the real Livid", () -> c.box, v -> c.box = v)
         .toggle("Line to the real Livid", () -> c.line, v -> c.line = v)
         .toggle("Show Livid's health", () -> c.hp, v -> c.hp = v)
         .toggle("Hide the wrong Livids", () -> c.hideWrong, v -> c.hideWrong = v)
         .color("Color", () -> c.color, v -> c.color = v)
         .header("When Livid can be hurt")
         .toggle("Countdown", () -> c.timer, v -> c.timer = v)
         .toggle("\"Ice Spray Livid!\" message", () -> c.iceSpray, v -> c.iceSpray = v)
         .toggle("Play a sound", () -> c.sound, v -> c.sound = v)
         .bubble(c.bubble))
         .onSave(c::save)
         .onReset(() -> JsonConfig.assign(c, new Config()));
   }

   @Override
   public void init() {
      this.takeOver();
      TextHud.register("Livid Timer", "lividsolver_timer", () -> Config.get().timerPos, new HudPos(0.45F, 0.42F), () -> this.isEnabled() && Config.get().timer,
         () -> Config.get().save(), () -> true, () -> 60,
         preview -> preview || this.safe > 0 ? List.of(String.format(Locale.ROOT, "§5Livid invulnerable: §e%.1fs", (preview ? 170 : this.safe) / 20.0)) : List.of());
      this.bubble.register("Livid Ice Spray", "lividsolver_bubble", () -> this.isEnabled() && Config.get().iceSpray, () -> Config.get().save(),
         "§b§lIce Spray Livid!", "", new HudPos(0.42F, 0.28F));
      F7.SERVER_TICK.add(() -> {
         if (this.safe > 0 && --this.safe == 0 && this.isEnabled()) Minecraft.getInstance().execute(this::hurtable);
      });
      ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled() && PlainText.trimmed(message).startsWith("[BOSS] Livid: Welcome, you've arrived right on time.")) {
            this.safe = SAFE_TICKS;
         }
      });
      Guard.endTick(this::tick);
      Guard.collectSubmits(this::render);
   }

   /** This used to be a part of Puzzle Solvers: whoever had it on there keeps it, with its colour. */
   private void takeOver() {
      FeatureConfig modules = FeatureConfig.get();
      if (modules.knows(ID)) return;
      PuzzleSolvers.Config old = PuzzleSolvers.c();
      Config.get().color = old.lividColor;
      Config.get().save();
      modules.setEnabled(ID, old.livid && modules.isEnabled(PuzzleSolvers.INSTANCE.id));
   }

   private void hurtable() {
      Config c = Config.get();
      if (!Dungeon.inDungeon()) return;
      if (c.iceSpray) this.bubble.show("§b§lIce Spray Livid!", "");
      if (c.sound) ModSounds.play(ID, SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 1.0F);
   }

   private void tick(Minecraft mc) {
      if (mc.level != this.level) {
         this.level = mc.level;
         this.livid = null;
         this.safe = 0;
      }
      if (++this.tick % SCAN_TICKS != 0) return;
      if (!this.isEnabled() || mc.level == null || mc.player == null || Dungeon.floor() != 5 || !Dungeon.inBoss()) {
         this.livid = null;
         return;
      }
      this.livid = this.find(mc.level);
      this.hp = this.livid != null && Config.get().hp ? health(mc.level, this.livid) : "";
   }

   private AbstractClientPlayer find(ClientLevel world) {
      String name = NAMES.get(world.getBlockState(WOOL).getBlock());
      if (name == null) return this.livid != null && this.livid.isAlive() && !this.livid.isRemoved() ? this.livid : null;
      for (AbstractClientPlayer p : world.players()) {
         if (p.isAlive() && p.getName().getString().equals(name)) return p;
      }
      return null;
   }

   /** The health on the name tag that floats over this Livid. */
   private static String health(ClientLevel world, Entity livid) {
      String best = "";
      double nearest = Double.MAX_VALUE;
      for (ArmorStand tag : world.getEntitiesOfClass(ArmorStand.class, livid.getBoundingBox().inflate(1.0, 2.0, 1.0), e -> e.hasCustomName())) {
         String text = PlainText.of(tag.getCustomName());
         double x = tag.getX() - livid.getX();
         double z = tag.getZ() - livid.getZ();
         if (!text.contains("Livid") || x * x + z * z >= nearest) continue;
         Matcher m = HP.matcher(text);
         if (m.find()) {
            nearest = x * x + z * z;
            best = m.group(1) + "❤";
         }
      }
      return best;
   }

   /** Whether this is one of the eight wrong Livids and should not be drawn. Asked for every entity in every frame. */
   public static boolean hides(Entity entity) {
      Entity real = INSTANCE.livid;
      return real != null && entity != real && entity instanceof AbstractClientPlayer && Config.get().hideWrong && INSTANCE.isEnabled()
         && NAMES.containsValue(entity.getName().getString());
   }

   private void render(LevelRenderContext ctx) {
      AbstractClientPlayer real = this.livid;
      Minecraft mc = Minecraft.getInstance();
      if (real == null || !this.isEnabled() || !real.isAlive() || mc.player == null) return;
      Config c = Config.get();
      int argb = 0xFF000000 | Palette.rgb(c.color, 0);
      float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      // Where it is drawn this frame, not where it was at the last tick.
      AABB box = real.getBoundingBox().move(real.getPosition(pt).subtract(real.position()));
      if (c.box) WorldBoxes.outline(ctx, box, argb, 2.5F, true);
      if (c.line) {
         Vec3 eye = mc.player.getEyePosition(pt).add(mc.player.getViewVector(pt).scale(0.6));
         WorldBoxes.line(ctx, eye, box.getCenter(), argb, 2.0F, true);
      }
      if (c.hp && !this.hp.isEmpty()) WorldBoxes.text(ctx, new Vec3(box.getCenter().x, box.maxY + 0.9, box.getCenter().z), this.hp, 0xFF5555, 1.5F, true);
   }

   public static final class Config {
      private static Config instance;
      public boolean box = true;
      public boolean line = true;
      public boolean hp = true;
      public boolean hideWrong = false;
      public int color = 6;
      public boolean timer = true;
      public boolean iceSpray = true;
      public boolean sound = true;
      public HudPos timerPos = new HudPos(0.45F, 0.42F);
      public Bubble.Style bubble = new Bubble.Style();
      public HudPos bubblePos = new HudPos(0.42F, 0.28F);

      static Config get() {
         if (instance == null) {
            instance = JsonConfig.load(ID, Config.class, Config::new);
            Config d = new Config();
            if (instance.timerPos == null) instance.timerPos = d.timerPos;
            if (instance.bubble == null) instance.bubble = d.bubble;
            if (instance.bubblePos == null) instance.bubblePos = d.bubblePos;
         }
         return instance;
      }

      void save() {
         JsonConfig.save(ID, this);
      }
   }
}
