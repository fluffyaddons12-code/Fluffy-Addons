package com.fluffyaddons.features.slayerbosses;

import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.hud.HudEditorScreen;
import com.fluffyaddons.core.hud.HudLayout;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.HudStyle;
import com.fluffyaddons.core.hud.PosElement;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.HudMessage;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * One module per slayer boss (Revenant, Tarantula, Sven, Voidgloom, Riftstalker), with its boss-specific features.
 * Blaze lives in its own BlazeSlayer module.
 */
public final class SlayerBosses {
   private SlayerBosses() {
   }

   static String strip(String s) {
      return Skyblock.strip(s == null ? "" : s).trim();
   }

   public static String tag(Entity e) {
      try {
         if (e instanceof Display.TextDisplay t && t.textRenderState() != null) return PlainText.trimmed(t.textRenderState().text());
         if (e.hasCustomName()) return PlainText.trimmed(e.getCustomName());
      } catch (Throwable ignored) {
      }
      return null;
   }

   private static final Pattern OWNER = Pattern.compile("^(?:.*[^A-Za-z0-9_])?([A-Za-z0-9_]{1,16})['’]s\\s+slayer boss|^spawned by:?\\s+(?:.*[^A-Za-z0-9_])?([A-Za-z0-9_]{1,16})\\s*$", Pattern.CASE_INSENSITIVE);

   /** Whose boss an owner tag names ("Steve's SLAYER BOSS", or the older "Spawned by: Steve"), or null for any other tag. */
   public static String owner(String tag) {
      if (tag == null || tag.length() < 12) return null;
      // Most tags are health bars and names: neither form is possible without an apostrophe or that start.
      if (tag.indexOf('\'') < 0 && tag.indexOf('’') < 0 && !tag.regionMatches(true, 0, "spawned by", 0, 10)) return null;
      Matcher m = OWNER.matcher(tag);
      return !m.find() ? null : m.group(1) != null ? m.group(1) : m.group(2);
   }

   private record Owned(String tag, String owner) {
   }

   private static final int OWNED = 1024;
   private static final Owned[] OWNER_OF = new Owned[OWNED];
   private static List<Entity> owners = List.of();
   private static long ownersTick = -1L;
   private static Object ownersLevel;

   /** {@link #owner} of an entity's tag, matched once per tag text. */
   public static String ownerOf(Entity e) {
      String tag = tag(e);
      if (tag == null || tag.length() < 12) return null;
      int at = System.identityHashCode(tag) & OWNED - 1;
      Owned o = OWNER_OF[at];
      // tag() gives the same String until the server changes the tag.
      if (o == null || o.tag != tag) OWNER_OF[at] = o = new Owned(tag, owner(tag));
      return o.owner;
   }

   /** Beacons within 16 blocks (6 up and down). Whole chunk sections without one are skipped, so this is nearly free. */
   private static void findBeacons(Minecraft mc, BlockPos c, java.util.Set<BlockPos> out) {
      BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
      for (int cx = c.getX() - 16 >> 4; cx <= c.getX() + 16 >> 4; cx++) {
         for (int cz = c.getZ() - 16 >> 4; cz <= c.getZ() + 16 >> 4; cz++) {
            net.minecraft.world.level.chunk.LevelChunk chunk = mc.level.getChunkSource().getChunkNow(cx, cz);
            if (chunk == null) continue;
            for (int sy = c.getY() - 6 >> 4; sy <= c.getY() + 6 >> 4; sy++) {
               int i = chunk.getSectionIndexFromSectionY(sy);
               if (i < 0 || i >= chunk.getSectionsCount() || !chunk.getSection(i).maybeHas(s -> s.is(Blocks.BEACON))) continue;
               for (int y = Math.max(sy << 4, c.getY() - 6); y <= Math.min((sy << 4) + 15, c.getY() + 6); y++) {
                  for (int x = Math.max(cx << 4, c.getX() - 16); x <= Math.min((cx << 4) + 15, c.getX() + 16); x++) {
                     for (int z = Math.max(cz << 4, c.getZ() - 16); z <= Math.min((cz << 4) + 15, c.getZ() + 16); z++) {
                        if (chunk.getBlockState(p.set(x, y, z)).is(Blocks.BEACON)) out.add(p.immutable());
                     }
                  }
               }
            }
         }
      }
   }

   /** Every boss owner tag in sight, looked up at most once per tick for all slayer modules. */
   public static List<Entity> owners(Minecraft mc) {
      long tick = com.fluffyaddons.core.util.Ticks.now();
      if (tick != ownersTick || mc.level != ownersLevel) {
         ownersTick = tick;
         ownersLevel = mc.level;
         List<Entity> out = null;
         for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof ArmorStand || e instanceof Display.TextDisplay) || ownerOf(e) == null) continue;
            if (out == null) out = new ArrayList<>();
            out.add(e);
         }
         owners = out == null ? List.of() : out;
      }
      return owners;
   }

   /** Inside a box reaching this far from the player on every side. */
   public static boolean within(Minecraft mc, Entity e, double range) {
      return mc.player.getBoundingBox().inflate(range).intersects(e.getBoundingBox());
   }

   static void ping(String module) {
      ModSounds.play(module, SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 1.0F);
   }

   /** Name tags near the "Spawned by: you" tag. */
   static List<Entity> bossTags(Minecraft mc, Entity spawnedBy) {
      return mc.level.getEntities(spawnedBy, spawnedBy.getBoundingBox().inflate(1.5, 4.0, 1.5).expandTowards(0, 1.0, 0), x -> tag(x) != null);
   }

   /** The living mob just under a name tag. */
   public static LivingEntity below(Minecraft mc, Entity tag, double depth) {
      AABB area = new AABB(tag.getX() - 1.0, tag.getY() - depth, tag.getZ() - 1.0, tag.getX() + 1.0, tag.getY() + 0.5, tag.getZ() + 1.0);
      LivingEntity best = null;
      double bestD = Double.MAX_VALUE;
      for (Entity e : mc.level.getEntities(tag, area, x -> x instanceof LivingEntity l && !(x instanceof ArmorStand) && (!(x instanceof Player p) || isBloodfiend(p)) && l.isAlive())) {
         double d = e.distanceToSqr(tag);
         if (d < bestD) {
            bestD = d;
            best = (LivingEntity) e;
         }
      }
      return best;
   }

   /** The Riftstalker is a player-shaped NPC named "Bloodfiend "; no real name has a space. */
   private static boolean isBloodfiend(Player p) {
      return p.getGameProfile().name().startsWith("Bloodfiend ");
   }

   /** Saved options for all slayer modules. */
   public static final class Cfg {
      private static Cfg instance;
      public boolean revHighlight = true, revLine = false, revBoom = true;
      public int revColor = 10;
      public boolean taraHighlight = true, taraInvincible = true, taraLine = false, taraEggSacs = true, taraPhase = true;
      public int taraColor = 16, taraInvColor = 7, taraEggColor = 12;
      public boolean svenHighlight = true, svenLine = false, svenFrenzyHud = true, svenFrenzyAlert = true, svenMuteRepellent = false;
      public boolean svenWolves = true, svenPossessed = true;
      public int svenColor = 15, svenFrenzyStacks = 5, svenWolfColor = 12;
      public HudPos svenFrenzyPos = new HudPos(0.45F, 0.30F);
      public boolean voidHighlight = true, voidLine = false, voidBeacon = true, voidBeaconWarn = true, voidBeaconLine = true, voidSkulls = true, voidSkullLine = false, voidPhase = true;
      public int voidColor = 17, voidBeaconColor = 12, voidSkullColor = 16;
      public HudPos voidPhasePos = new HudPos(0.45F, 0.34F);
      public boolean vampHighlight = true, vampLine = false, vampSteakAlert = true, vampTwinclaws = true, vampIchor = true, vampSpring = true;
      public int vampColor = 4, vampSteakColor = 14, vampIchorColor = 12, vampSpringColor = 16, vampTwinDelay = 0;
      public float lineWidth = 2.0F;
      public HudPos healthPos = new HudPos(0.40F, 0.12F);

      public static Cfg get() {
         if (instance == null) instance = JsonConfig.load("slayerbosses", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         JsonConfig.save("slayerbosses", this);
      }
   }

   /** Shared base: finds your own boss of this slayer and draws its box and line. */
   abstract static class Boss extends Feature {
      final String[] names;
      LivingEntity boss;
      Entity bossName;
      /** Your boss's owner tag, kept while its name tag is in sight. */
      Entity bossOwner;
      final List<Entity> nearbyTags = new ArrayList<>();

      Boss(String id, String name, String desc, String... bossNames) {
         super(id, name, desc, Category.SLAYERS, false);
         this.names = bossNames;
      }

      abstract boolean highlight();

      abstract boolean line();

      abstract int color();

      abstract void rows(FluffyScreen s, List<FluffyScreen.Row> rows, Cfg c);

      void tick(Minecraft mc) {
      }

      /** The mob that gets the highlight and the line. */
      LivingEntity target() {
         return this.boss;
      }

      void render(LevelRenderContext ctx, Minecraft mc, float pt) {
      }

      @Override
      protected void onToggle(boolean enabled) {
         this.boss = null;
         this.bossName = null;
         this.bossOwner = null;
      }

      @Override
      public void init() {
         Cfg.get();
         Guard.endTick(mc -> {
            if (!this.isEnabled() || mc.player == null || mc.level == null) {
               this.boss = null;
               return;
            }
            if (mc.player.tickCount % 4 == 0) this.scan(mc);
            try {
               this.tick(mc);
            } catch (Throwable ignored) {
            }
         });
         Guard.collectSubmits(ctx -> {
            Minecraft mc = Minecraft.getInstance();
            if (!this.isEnabled() || mc.player == null || mc.level == null) return;
            try {
               float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
               LivingEntity target = this.target();
               if (target != null && target.isAlive()) {
                  AABB box = box(target, pt);
                  if (this.highlight()) WorldBoxes.outline(ctx, box, Palette.argb(this.color()), Cfg.get().lineWidth, true);
                  if (this.line()) drawLine(ctx, mc, pt, box.getCenter(), Palette.argb(this.color()));
               }
               this.render(ctx, mc, pt);
            } catch (Throwable ignored) {
            }
         });
      }

      private void scan(Minecraft mc) {
         String me = mc.player.getGameProfile().name();
         this.nearbyTags.clear();
         LivingEntity found = null;
         Entity foundName = null;
         Entity foundOwner = null;
         for (Entity e : owners(mc)) {
            if (!me.equalsIgnoreCase(ownerOf(e)) || !within(mc, e, 40)) continue;
            for (Entity n : bossTags(mc, e)) {
               String nt = tag(n);
               for (String b : this.names) {
                  if (nt.contains(b)) {
                     foundName = n;
                     foundOwner = e;
                     found = below(mc, n, 3.5);
                  }
               }
            }
            if (found != null) {
               this.nearbyTags.addAll(bossTags(mc, e));
               break;
            }
         }
         this.boss = found;
         this.bossName = foundName;
         this.bossOwner = foundOwner;
      }

      String bossTag() {
         return this.bossName == null ? "" : tag(this.bossName);
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         Boss self = this;
         return new FluffyScreen(this.name, parent) {
            @Override
            protected void buildRows() {
               this.rows.add(new Toggle("Enabled", self::isEnabled, self::setEnabled));
               self.rows(this, this.rows, Cfg.get());
               this.rows.add(new Slider("Line width", 1.0, 6.0, 0.5, () -> Cfg.get().lineWidth, v -> Cfg.get().lineWidth = (float) v, v -> String.format(Locale.ROOT, "%.1f", v)));
            }

            @Override
            protected void save() {
               Cfg.get().save();
            }
         };
      }
   }

   static AABB box(Entity e, float pt) {
      Vec3 p = e.getPosition(pt);
      return e.getBoundingBox().move(p.subtract(e.position()));
   }

   static void drawLine(LevelRenderContext ctx, Minecraft mc, float pt, Vec3 to, int argb) {
      Vec3 eye = mc.player.getEyePosition(pt).add(mc.player.getViewVector(pt).scale(0.5));
      WorldBoxes.line(ctx, eye, to, argb, Cfg.get().lineWidth, true);
   }

   static boolean carries(ArmorStand s, net.minecraft.world.item.Item item) {
      for (EquipmentSlot slot : EquipmentSlot.values()) {
         try {
            if (s.getItemBySlot(slot).is(item)) return true;
         } catch (Throwable ignored) {
         }
      }
      return false;
   }

   static boolean headIs(ArmorStand s, net.minecraft.world.item.Item item) {
      return s.getItemBySlot(EquipmentSlot.HEAD).is(item);
   }

   // ---------------------------------------------------------------- Revenant

   /** Revenant Horror: boss highlight, line, and the T5 "BOOM" (TNT explosion) warning. */
   public static final class Revenant extends Boss {
      public static final Revenant INSTANCE = new Revenant();
      private long lastBoom;

      private Revenant() {
         super("revenantslayer", "Revenant Slayer", "Revenant Horror: highlight and line to your boss, BOOM warning before the T5 explosion", "Revenant Horror", "Atoned Horror");
      }

      @Override
      public String icon() {
         return "☠";
      }

      boolean highlight() {
         return Cfg.get().revHighlight;
      }

      boolean line() {
         return Cfg.get().revLine;
      }

      int color() {
         return Cfg.get().revColor;
      }

      @Override
      void tick(Minecraft mc) {
         if (this.boss == null || !Cfg.get().revBoom) return;
         for (Entity t : this.nearbyTags) {
            if (tag(t).contains("Boom!") && System.currentTimeMillis() - this.lastBoom > 4000L) {
               this.lastBoom = System.currentTimeMillis();
               HudMessage.show("§f§lBOOM! §cGet away from the boss", 2000L);
               ping("revenantslayer");
            }
         }
      }

      @Override
      void render(LevelRenderContext ctx, Minecraft mc, float pt) {
         if (this.boss != null && Cfg.get().revBoom && System.currentTimeMillis() - this.lastBoom < 3000L) {
            WorldBoxes.text(ctx, box(this.boss, pt).getCenter().add(0, 2.2, 0), "§f§lBOOM!", 1.5F, true);
         }
      }

      @Override
      void rows(FluffyScreen s, List<FluffyScreen.Row> r, Cfg c) {
         r.add(s.new Toggle("Highlight boss", () -> c.revHighlight, v -> c.revHighlight = v));
         r.add(s.new ColorPicker("Highlight color", () -> c.revColor, v -> c.revColor = v));
         r.add(s.new Toggle("Line to boss", () -> c.revLine, v -> c.revLine = v));
         r.add(s.new Toggle("Boom display", () -> c.revBoom, v -> c.revBoom = v));
      }
   }

   // ---------------------------------------------------------------- Tarantula

   /** Tarantula Broodfather: highlight (other color while invincible), line, egg sac highlight and phase display. */
   public static final class Tarantula extends Boss {
      public static final Tarantula INSTANCE = new Tarantula();
      private static final Pattern EGG_TIMER = Pattern.compile("\\d+s \\d+/\\d+");
      private long invincibleUntil;
      private final List<Entity> eggSacs = new ArrayList<>();

      private Tarantula() {
         super("tarantulaslayer", "Tarantula Slayer", "Tarantula Broodfather: highlight (changes when invincible), line, egg sac highlight and T5 phase", "Tarantula Broodfather", "Conjoined Brood");
      }

      @Override
      public String icon() {
         return "✺";
      }

      boolean highlight() {
         return Cfg.get().taraHighlight;
      }

      boolean line() {
         return Cfg.get().taraLine;
      }

      int color() {
         Cfg c = Cfg.get();
         return c.taraInvincible && this.invincible() ? c.taraInvColor : c.taraColor;
      }

      boolean invincible() {
         return System.currentTimeMillis() < this.invincibleUntil;
      }

      @Override
      public void init() {
         super.init();
         ChatBus.listen((msg, overlay) -> {
            if (overlay || !this.isEnabled()) return;
            if (strip(msg.getString()).startsWith("You need to kill the Broodfather's hatchlings")) this.invincibleUntil = System.currentTimeMillis() + 6000L;
         });
      }

      @Override
      void tick(Minecraft mc) {
         if (!Cfg.get().taraEggSacs || this.boss == null) {
            this.eggSacs.clear();
            return;
         }
         // Between scans the last list stays up: clearing it every tick made the boxes blink.
         if (mc.player.tickCount % 4 != 0) return;
         this.eggSacs.clear();
         for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(30), x -> x instanceof ArmorStand || x instanceof Display.TextDisplay)) {
            String t = tag(e);
            if (t != null && (t.equalsIgnoreCase("SHOOT ME!") || EGG_TIMER.matcher(t).matches())) this.eggSacs.add(e);
         }
      }

      @Override
      void render(LevelRenderContext ctx, Minecraft mc, float pt) {
         Cfg c = Cfg.get();
         for (Entity e : this.eggSacs) {
            if (e.isRemoved()) continue;
            Vec3 p = e.getPosition(pt);
            AABB box = new AABB(p.x - 0.5, p.y - 1.5, p.z - 0.5, p.x + 0.5, p.y - 0.5, p.z + 0.5);
            WorldBoxes.filled(ctx, box, 0x50000000 | Palette.rgb(c.taraEggColor), true);
            WorldBoxes.outline(ctx, box, Palette.argb(c.taraEggColor), c.lineWidth, true);
         }
         if (this.boss != null && c.taraPhase) {
            String text = this.invincible() ? "§e§lKill hatchlings!" : this.bossTag().contains("V") && this.bossTag().contains("Conjoined") ? "§cPhase 2" : "§aDamage phase";
            WorldBoxes.text(ctx, box(this.boss, pt).getCenter().add(0, 2.0, 0), text, 1.2F, true);
         }
      }

      @Override
      void rows(FluffyScreen s, List<FluffyScreen.Row> r, Cfg c) {
         r.add(s.new Toggle("Highlight boss", () -> c.taraHighlight, v -> c.taraHighlight = v));
         r.add(s.new ColorPicker("Highlight color", () -> c.taraColor, v -> c.taraColor = v));
         r.add(s.new Toggle("Mark when invincible", () -> c.taraInvincible, v -> c.taraInvincible = v));
         r.add(s.new ColorPicker("Invincible color", () -> c.taraInvColor, v -> c.taraInvColor = v));
         r.add(s.new Toggle("Phase display", () -> c.taraPhase, v -> c.taraPhase = v));
         r.add(s.new Toggle("Line to boss", () -> c.taraLine, v -> c.taraLine = v));
         r.add(s.new Toggle("Highlight egg sacs", () -> c.taraEggSacs, v -> c.taraEggSacs = v));
         r.add(s.new ColorPicker("Egg sac color", () -> c.taraEggColor, v -> c.taraEggColor = v));
      }
   }

   // ---------------------------------------------------------------- Sven

   /**
    * Sven Packmaster: highlight, line, Bloodfrenzy stacks display + alert, mute Wolf Repellent, the pups and Alpha Chiefs,
    * and which Chief the Tier 5 boss has possessed.
    */
   public static final class Sven extends Boss {
      public static final Sven INSTANCE = new Sven();
      private static final Pattern TIMER = Pattern.compile(".*?(?:(\\d+) )?\\d+:\\d+");
      /** Names of the pups a boss calls, and of the Tier 5 Alpha Chiefs. */
      private static final String[] WOLVES = {"Warrior Wolf", "Ranger Wolf", "Howling Wolf", "Explosive Wolf"};
      private static final int RANGER = 1, HOWLING = 2, EXPLOSIVE = 3;
      private int frenzy = -1;
      private boolean alerted;
      /** The Tier 5 boss, held on to while it possesses a Chief: it turns invisible and its tags cannot be relied on. */
      private LivingEntity soul;
      private int hidden;
      private final java.util.Map<LivingEntity, Wolf> wolves = new java.util.LinkedHashMap<>();
      private LivingEntity possessed;

      private static final class Wolf {
         final int kind;
         Vec3 last;
         /** How strongly this Chief has looked possessed lately. */
         double score;

         Wolf(int kind) {
            this.kind = kind;
         }
      }

      private Sven() {
         super("svenslayer", "Sven Slayer", "Sven Packmaster: highlight, line, Bloodfrenzy display and alert, pups and Alpha Chiefs, possessed Chief finder, mute Wolf Repellent", "Sven Packmaster", "Packmaster Soul");
      }

      @Override
      public String icon() {
         return "♞";
      }

      boolean highlight() {
         return Cfg.get().svenHighlight;
      }

      boolean line() {
         return Cfg.get().svenLine;
      }

      int color() {
         return Cfg.get().svenColor;
      }

      @Override
      public void init() {
         super.init();
         TextHud.register("Bloodfrenzy", "svenfrenzy", () -> Cfg.get().svenFrenzyPos, new HudPos(0.45F, 0.30F), () -> this.isEnabled() && Cfg.get().svenFrenzyHud,
            () -> Cfg.get().save(), () -> true, () -> 60, preview -> {
               int s = preview ? 3 : this.frenzy;
               return s < 0 || (!preview && this.boss == null) ? List.of() : List.of("§cBloodfrenzy: §4" + s);
            });
         PacketHooks.register(packet -> {
            if (!this.isEnabled()) return false;
            if (this.hidden > 7) this.clue(packet);
            if (!Cfg.get().svenMuteRepellent || !(packet instanceof ClientboundSoundPacket p)) return false;
            String id = p.getSound().value().location().getPath();
            float pitch = p.getPitch();
            return id.equals("item.trident.riptide_1") && Math.abs(pitch - 1.7936507F) < 0.01F
               || id.equals("entity.generic.extinguish_fire") && Math.abs(pitch - 1.5873016F) < 0.01F;
         });
      }

      @Override
      protected void onToggle(boolean enabled) {
         super.onToggle(enabled);
         this.forget();
      }

      private void forget() {
         this.soul = null;
         this.hidden = 0;
         this.wolves.clear();
         this.possessed = null;
      }

      @Override
      void tick(Minecraft mc) {
         this.holdSoul(mc);
         if (this.boss == null) {
            this.frenzy = -1;
            this.alerted = false;
            this.forget();
            return;
         }
         Cfg c = Cfg.get();
         if (mc.player.tickCount % 4 == 0 && (c.svenWolves || this.soul != null && c.svenPossessed)) this.findWolves(mc);
         this.findPossessed(c);
         // While the boss hides in a Chief its tags may be out of sight: the last count stays up.
         if (this.nearbyTags.isEmpty()) return;
         int stacks = -1;
         for (Entity t : this.nearbyTags) {
            Matcher m = TIMER.matcher(tag(t));
            if (m.matches()) stacks = m.group(1) == null ? 0 : Integer.parseInt(m.group(1));
         }
         this.frenzy = stacks;
         if (c.svenFrenzyAlert && stacks >= c.svenFrenzyStacks && !this.alerted) {
            this.alerted = true;
            HudMessage.alert("§c§lRIGHT CLICK! §7(" + stacks + " Bloodfrenzy)", 2000L);
            ping("svenslayer");
         } else if (stacks < c.svenFrenzyStacks) this.alerted = false;
      }

      /** Keeps {@link #boss} on the Tier 5 wolf once seen, for as long as that mob lives in this world. */
      private void holdSoul(Minecraft mc) {
         if (this.soul != null && (this.soul.isRemoved() || !this.soul.isAlive() || this.soul.level() != mc.level)) this.forget();
         if (this.soul == null) {
            if (this.boss == null || !this.bossTag().contains(BossFinder.PACKMASTER_SOUL)) return;
            LivingEntity own = mobOf(mc, this.bossName);
            this.soul = own != null ? own : this.boss;
         }
         this.boss = this.soul;
      }

      /** Hypixel spawns a name tag right after its mob, which beats "nearest below" in a pack of wolves. */
      private static LivingEntity mobOf(Minecraft mc, Entity tag) {
         Entity prev = mc.level.getEntity(tag.getId() - 1);
         return prev instanceof LivingEntity l && !(l instanceof ArmorStand) && !(l instanceof Player) && l.distanceToSqr(tag) < 25.0 ? l : below(mc, tag, 3.5);
      }

      private void findWolves(Minecraft mc) {
         this.wolves.keySet().removeIf(w -> w.isRemoved() || !w.isAlive() || w.level() != mc.level);
         for (Entity e : mc.level.getEntities(this.boss, this.boss.getBoundingBox().inflate(24), x -> x instanceof ArmorStand || x instanceof Display.TextDisplay)) {
            String t = tag(e);
            if (t == null || !t.contains(" Wolf")) continue;
            for (int kind = 0; kind < WOLVES.length; kind++) {
               if (!t.contains(WOLVES[kind])) continue;
               LivingEntity mob = mobOf(mc, e);
               if (mob != null && mob != this.boss && !this.wolves.containsKey(mob)) this.wolves.put(mob, new Wolf(kind));
            }
         }
      }

      /** While the boss is invisible it is inside one of the Chiefs: the one that moves or attacks like no normal Chief. */
      private void findPossessed(Cfg c) {
         this.hidden = c.svenPossessed && this.soul != null && this.soul.isInvisible() ? this.hidden + 1 : 0;
         LivingEntity best = null;
         double bestScore = 3.0;
         for (java.util.Map.Entry<LivingEntity, Wolf> en : this.wolves.entrySet()) {
            LivingEntity mob = en.getKey();
            Wolf w = en.getValue();
            Vec3 at = mob.position();
            if (this.hidden <= 7 || mob.getHealth() <= 1.0F) {
               w.score = 0;
            } else {
               w.score *= 0.97;
               // Faster than a wolf runs, and not because it was just knocked back.
               if (w.last != null && mob.hurtTime == 0 && at.subtract(w.last).horizontalDistanceSqr() > 0.16) w.score += 2.0;
               if (w.score > bestScore) {
                  bestScore = w.score;
                  best = mob;
               }
            }
            w.last = at;
         }
         // A new Chief has to beat the marked one clearly, so the mark does not flicker between two.
         Wolf now = this.possessed == null ? null : this.wolves.get(this.possessed);
         if (now == null || this.hidden <= 7 || this.possessed.getHealth() <= 1.0F) this.possessed = best;
         else if (best != null && bestScore > now.score + 2.0) this.possessed = best;
      }

      /** Sounds and particles that only the possessed Chiefs make. */
      private void clue(net.minecraft.network.protocol.Packet<?> packet) {
         if (packet instanceof ClientboundSoundPacket p) {
            int kind = switch (p.getSound().value().location().getPath()) {
               case "entity.llama.spit" -> RANGER;
               case "entity.evoker_fangs.attack" -> HOWLING;
               case "entity.enderman.teleport" -> EXPLOSIVE;
               default -> -1;
            };
            if (kind < 0) return;
            for (Wolf w : this.wolves.values()) {
               if (w.kind == kind) w.score += 2.0;
            }
         } else if (packet instanceof ClientboundLevelParticlesPacket p && p.particle().getType() == ParticleTypes.SOUL && p.count() == 2) {
            for (java.util.Map.Entry<LivingEntity, Wolf> en : this.wolves.entrySet()) {
               double dx = en.getKey().getX() - p.x(), dz = en.getKey().getZ() - p.z();
               if (dx * dx + dz * dz < 1.0) en.getValue().score += 1.0;
            }
         }
      }

      @Override
      LivingEntity target() {
         if (this.possessed != null) return this.possessed;
         // Hidden and not yet found: no box round an invisible wolf.
         return this.hidden > 7 ? null : this.boss;
      }

      @Override
      void render(LevelRenderContext ctx, Minecraft mc, float pt) {
         Cfg c = Cfg.get();
         if (c.svenWolves) {
            int argb = Palette.argb(c.svenWolfColor);
            for (LivingEntity w : this.wolves.keySet()) {
               if (w != this.possessed && w.isAlive() && !w.isRemoved()) WorldBoxes.outline(ctx, box(w, pt), argb, c.lineWidth, true);
            }
         }
         if (this.possessed != null && this.possessed.isAlive()) {
            // The boss highlight being off must not hide the one thing to hit.
            if (!c.svenHighlight) WorldBoxes.outline(ctx, box(this.possessed, pt), Palette.argb(c.svenColor), c.lineWidth, true);
            WorldBoxes.text(ctx, box(this.possessed, pt).getCenter().add(0, 1.6, 0), "§c§lPOSSESSED", 1.2F, true);
         }
      }

      @Override
      void rows(FluffyScreen s, List<FluffyScreen.Row> r, Cfg c) {
         r.add(s.new Toggle("Highlight boss", () -> c.svenHighlight, v -> c.svenHighlight = v));
         r.add(s.new ColorPicker("Highlight color", () -> c.svenColor, v -> c.svenColor = v));
         r.add(s.new Toggle("Line to boss", () -> c.svenLine, v -> c.svenLine = v));
         r.add(s.new Toggle("Highlight pups and Alpha Chiefs", () -> c.svenWolves, v -> c.svenWolves = v));
         r.add(s.new ColorPicker("Pup and Chief color", () -> c.svenWolfColor, v -> c.svenWolfColor = v));
         r.add(s.new Toggle("Mark the possessed Chief (T5)", () -> c.svenPossessed, v -> c.svenPossessed = v));
         r.add(s.new Toggle("Bloodfrenzy display", () -> c.svenFrenzyHud, v -> c.svenFrenzyHud = v));
         r.add(s.new Toggle("Bloodfrenzy alert", () -> c.svenFrenzyAlert, v -> c.svenFrenzyAlert = v));
         r.add(s.new Slider("Alert stacks", 1.0, 20.0, 1.0, () -> c.svenFrenzyStacks, v -> c.svenFrenzyStacks = (int) Math.round(v), v -> String.valueOf(Math.round(v))));
         r.add(s.new Toggle("Mute Wolf Repellent", () -> c.svenMuteRepellent, v -> c.svenMuteRepellent = v));
      }
   }

   // ---------------------------------------------------------------- Voidgloom

   /** Voidgloom Seraph: highlight, line, Yang Glyph (beacon) highlight/warning/line, Nukekubi skulls, phase display. */
   public static final class Voidgloom extends Boss {
      public static final Voidgloom INSTANCE = new Voidgloom();
      private static final Pattern HITS = Pattern.compile("(\\d+) Hits?");
      private final List<Entity> flying = new ArrayList<>();
      private final List<Entity> skulls = new ArrayList<>();
      private final List<BlockPos> beacons = new ArrayList<>();
      private final java.util.Map<BlockPos, Long> beaconSince = new java.util.HashMap<>();
      private String phase = "";
      private boolean warned;
      private long lastBossSeen;

      private Voidgloom() {
         super("voidgloomslayer", "Voidgloom Slayer", "Voidgloom Seraph: highlight, line, beacon highlight/warning/line, Nukekubi skulls and phase (hits / laser / damage)", "Voidgloom Seraph");
      }

      @Override
      public String icon() {
         return "◈";
      }

      boolean highlight() {
         return Cfg.get().voidHighlight;
      }

      boolean line() {
         return Cfg.get().voidLine;
      }

      int color() {
         return Cfg.get().voidColor;
      }

      @Override
      public void init() {
         super.init();
         TextHud.register("Voidgloom Phase", "voidphase", () -> Cfg.get().voidPhasePos, new HudPos(0.45F, 0.34F), () -> this.isEnabled() && Cfg.get().voidPhase,
            () -> Cfg.get().save(), () -> true, () -> 60, preview -> {
               String p = preview ? "§d42 Hits" : this.phase;
               return p.isEmpty() || (!preview && this.boss == null) ? List.of() : List.of("§5Voidgloom: " + p);
            });
      }

      @Override
      void tick(Minecraft mc) {
         this.flying.clear();
         this.skulls.clear();
         long nowMs = System.currentTimeMillis();
         if (this.boss != null) this.lastBossSeen = nowMs;
         boolean fight = nowMs - this.lastBossSeen < 20000L;
         if (!fight) {
            this.beacons.clear();
            this.beaconSince.clear();
            this.phase = "";
            this.warned = false;
            return;
         }
         if (this.boss != null) {
            String ph = "\u00a7aDamage";
            for (Entity t : this.nearbyTags) {
               Matcher m = HITS.matcher(tag(t));
               if (m.find()) ph = "\u00a7d" + m.group(1) + " Hits";
            }
            if (this.boss.getVehicle() != null) ph = "\u00a7cLaser";
            this.phase = ph;
         }
         Entity centre = this.boss != null ? this.boss : mc.player;
         for (Entity e : mc.level.getEntities(mc.player, centre.getBoundingBox().inflate(24), x -> x instanceof ArmorStand)) {
            ArmorStand s = (ArmorStand) e;
            if (carries(s, Items.BEACON)) this.flying.add(s);
            else if (this.boss != null && headIs(s, Items.PLAYER_HEAD) && s.isInvisible() && !s.hasCustomName() && e.distanceTo(this.boss) < 12) this.skulls.add(s);
         }
         if (mc.player.tickCount % 4 == 0) {
            java.util.Set<BlockPos> now = new java.util.LinkedHashSet<>();
            for (Entity c0 : this.boss != null ? List.of(this.boss, (Entity) mc.player) : List.of((Entity) mc.player)) {
               findBeacons(mc, c0.blockPosition(), now);
            }
            this.beaconSince.keySet().retainAll(now);
            for (BlockPos p : now) this.beaconSince.putIfAbsent(p, nowMs);
            this.beacons.clear();
            this.beacons.addAll(now);
         }
         boolean any = !this.flying.isEmpty() || !this.beacons.isEmpty();
         if (any && Cfg.get().voidBeaconWarn && !this.warned) {
            this.warned = true;
            HudMessage.show("§4§lBEACON! §fBreak it", 2000L);
            ping("voidgloomslayer");
         } else if (!any) this.warned = false;
      }

      @Override
      void render(LevelRenderContext ctx, Minecraft mc, float pt) {
         Cfg c = Cfg.get();
         int bc = Palette.argb(c.voidBeaconColor);
         if (c.voidBeacon) {
            for (Entity e : this.flying) {
               AABB b = box(e, pt);
               AABB head = new AABB(b.getCenter().x - 0.3, b.maxY - 0.3, b.getCenter().z - 0.3, b.getCenter().x + 0.3, b.maxY + 0.3, b.getCenter().z + 0.3);
               WorldBoxes.outline(ctx, head, bc, c.lineWidth, true);
               if (c.voidBeaconLine) drawLine(ctx, mc, pt, head.getCenter(), bc);
            }
            for (BlockPos p : this.beacons) {
               AABB b = new AABB(p);
               WorldBoxes.filled(ctx, b, 0x60000000 | Palette.rgb(c.voidBeaconColor), true);
               WorldBoxes.outline(ctx, b, bc, c.lineWidth, true);
               long since = this.beaconSince.getOrDefault(p, System.currentTimeMillis());
               double left = Math.max(0, 5.0 - (System.currentTimeMillis() - since) / 1000.0);
               WorldBoxes.text(ctx, b.getCenter().add(0, 1, 0), "§4Beacon §b" + String.format(Locale.ROOT, "%.1fs", left), 1.5F, true);
               if (c.voidBeaconLine) drawLine(ctx, mc, pt, b.getCenter(), bc);
            }
         }
         if (c.voidSkulls) {
            int sc = Palette.argb(c.voidSkullColor);
            for (Entity e : this.skulls) {
               AABB b = box(e, pt);
               AABB head = new AABB(b.getCenter().x - 0.35, b.maxY - 0.5, b.getCenter().z - 0.35, b.getCenter().x + 0.35, b.maxY + 0.2, b.getCenter().z + 0.35);
               WorldBoxes.outline(ctx, head, sc, c.lineWidth, true);
               if (c.voidSkullLine) drawLine(ctx, mc, pt, head.getCenter(), sc);
            }
         }
      }

      @Override
      void rows(FluffyScreen s, List<FluffyScreen.Row> r, Cfg c) {
         r.add(s.new Toggle("Highlight boss", () -> c.voidHighlight, v -> c.voidHighlight = v));
         r.add(s.new ColorPicker("Highlight color", () -> c.voidColor, v -> c.voidColor = v));
         r.add(s.new Toggle("Line to boss", () -> c.voidLine, v -> c.voidLine = v));
         r.add(s.new Toggle("Phase display", () -> c.voidPhase, v -> c.voidPhase = v));
         r.add(s.new Header("Yang Glyph (Beacon)"));
         r.add(s.new Toggle("Highlight beacon", () -> c.voidBeacon, v -> c.voidBeacon = v));
         r.add(s.new ColorPicker("Beacon color", () -> c.voidBeaconColor, v -> c.voidBeaconColor = v));
         r.add(s.new Toggle("Beacon warning", () -> c.voidBeaconWarn, v -> c.voidBeaconWarn = v));
         r.add(s.new Toggle("Line to beacon", () -> c.voidBeaconLine, v -> c.voidBeaconLine = v));
         r.add(s.new Header("Nukekubi Skulls"));
         r.add(s.new Toggle("Highlight skulls", () -> c.voidSkulls, v -> c.voidSkulls = v));
         r.add(s.new ColorPicker("Skull color", () -> c.voidSkullColor, v -> c.voidSkullColor = v));
         r.add(s.new Toggle("Line to skulls", () -> c.voidSkullLine, v -> c.voidSkullLine = v));
      }
   }

   // ---------------------------------------------------------------- Vampire

   /** Riftstalker Bloodfiend: highlight (steak color), line, steak alert, Twinclaws title, Blood Ichor and Killer Spring. */
   public static final class Vampire extends Boss {
      public static final Vampire INSTANCE = new Vampire();
      private boolean steakSent;
      private long twinAt;
      private final List<Entity> heads = new ArrayList<>();

      private Vampire() {
         super("vampireslayer", "Vampire Slayer", "Riftstalker Bloodfiend: highlight (turns color when steakable), line, steak alert, Twinclaws title, Ichor and Spring highlight", "Bloodfiend");
      }

      @Override
      public String icon() {
         return "♰";
      }

      boolean highlight() {
         return Cfg.get().vampHighlight;
      }

      boolean line() {
         return Cfg.get().vampLine;
      }

      boolean steakable() {
         return this.bossTag().contains("҉");
      }

      int color() {
         return this.steakable() ? Cfg.get().vampSteakColor : Cfg.get().vampColor;
      }

      @Override
      void tick(Minecraft mc) {
         Cfg c = Cfg.get();
         this.heads.clear();
         // The warnings only need the name tags, so they don't wait for the boss's body to be found.
         if (this.bossName == null || this.bossName.isRemoved()) {
            this.steakSent = false;
            this.twinAt = 0L;
            return;
         }
         if (this.steakable()) {
            if (!this.steakSent && c.vampSteakAlert) {
               this.steakSent = true;
               HudMessage.alert("§c§lSTEAK! §fUse your Steak Stake", 2000L);
               ping("vampireslayer");
            }
         } else this.steakSent = false;
         boolean twin = false;
         // Read fresh every tick: the shared scan is up to 4 ticks old, too slow for a 1 second warning.
         if (this.bossOwner != null && !this.bossOwner.isRemoved()) {
            for (Entity t : bossTags(mc, this.bossOwner)) if (tag(t).contains("TWINCLAWS")) twin = true;
         }
         if (twin && c.vampTwinclaws && this.twinAt == 0L) {
            this.twinAt = System.currentTimeMillis() + c.vampTwinDelay;
         } else if (!twin) this.twinAt = 0L;
         if (this.twinAt > 0L && System.currentTimeMillis() >= this.twinAt) {
            this.twinAt = -1L;
            HudMessage.alert("§6§lTWINCLAWS", 1500L);
            ping("vampireslayer");
         }
         if (this.boss != null && (c.vampIchor || c.vampSpring)) {
            for (Entity e : mc.level.getEntities(this.boss, this.boss.getBoundingBox().inflate(20), x -> x instanceof ArmorStand s && headIs(s, Items.PLAYER_HEAD) && !s.hasCustomName())) this.heads.add(e);
         }
      }

      @Override
      void render(LevelRenderContext ctx, Minecraft mc, float pt) {
         Cfg c = Cfg.get();
         for (Entity e : this.heads) {
            AABB b = box(e, pt);
            boolean spring = e.getBbHeight() < 1.0F; // Killer Springs are small stands, Ichors full size
            if (spring ? !c.vampSpring : !c.vampIchor) continue;
            int col = Palette.argb(spring ? c.vampSpringColor : c.vampIchorColor);
            WorldBoxes.outline(ctx, b.inflate(0.2), col, c.lineWidth, true);
            WorldBoxes.text(ctx, b.getCenter().add(0, 1.2, 0), spring ? "§4Spring" : "§4Ichor", 1.0F, true);
         }
      }

      @Override
      void rows(FluffyScreen s, List<FluffyScreen.Row> r, Cfg c) {
         r.add(s.new Toggle("Highlight boss", () -> c.vampHighlight, v -> c.vampHighlight = v));
         r.add(s.new ColorPicker("Highlight color", () -> c.vampColor, v -> c.vampColor = v));
         r.add(s.new ColorPicker("Can use steak color", () -> c.vampSteakColor, v -> c.vampSteakColor = v));
         r.add(s.new Toggle("Steak alert", () -> c.vampSteakAlert, v -> c.vampSteakAlert = v));
         r.add(s.new Toggle("Twinclaws title", () -> c.vampTwinclaws, v -> c.vampTwinclaws = v));
         r.add(s.new Slider("Twinclaws delay", 0.0, 1000.0, 50.0, () -> c.vampTwinDelay, v -> c.vampTwinDelay = (int) Math.round(v), v -> Math.round(v) + " ms"));
         r.add(s.new Toggle("Line to boss", () -> c.vampLine, v -> c.vampLine = v));
         r.add(s.new Toggle("Highlight Blood Ichor", () -> c.vampIchor, v -> c.vampIchor = v));
         r.add(s.new ColorPicker("Ichor color", () -> c.vampIchorColor, v -> c.vampIchorColor = v));
         r.add(s.new Toggle("Highlight Killer Spring", () -> c.vampSpring, v -> c.vampSpring = v));
         r.add(s.new ColorPicker("Spring color", () -> c.vampSpringColor, v -> c.vampSpringColor = v));
      }
   }

   // ---------------------------------------------------------------- Boss health HUD

   /** Boss Health HUD: your slayer boss's health as a bar, or the hits left while its hit shield is up. */
   public static final class HealthHud extends Feature {
      public static final HealthHud INSTANCE = new HealthHud();
      private static final int W = 112, BAR_H = 5, HEALTH = 0xFFFF5555, HITS = 0xFFFF55FF;
      private static final Pattern HITS_LEFT = Pattern.compile("([\\d,]+) Hits?\\b", Pattern.CASE_INSENSITIVE);
      private static final Pattern HP = Pattern.compile("([\\d,]+(?:\\.\\d+)?)([kMB]?)(?:/([\\d,]+(?:\\.\\d+)?)([kMB]?))?\\s*❤", Pattern.CASE_INSENSITIVE);
      private static final Pattern NAME = Pattern.compile("Revenant Horror|Atoned Horror|Tarantula Broodfather|Conjoined Brood|Sven Packmaster|Packmaster Soul|Voidgloom Seraph|Inferno Demonlord|Bloodfiend");
      private String text = "";
      private boolean hits;
      private float fill;
      private long seen;
      /** The boss the bar belongs to, and the most health and hits seen on it: the tag has no maximum. */
      private int bossId = -1;
      private double maxHealth, maxHits;

      private HealthHud() {
         super("slayerhealthhud", "Boss Health HUD", "Shows your slayer boss's health as a bar, or the hits left in a hits phase, as a movable HUD element", Category.SLAYERS, false);
      }

      @Override
      public String icon() {
         return "❤";
      }

      @Override
      public void init() {
         Cfg.get();
         Guard.endTick(mc -> {
            if (!this.isEnabled() || mc.player == null || mc.level == null || mc.player.tickCount % 2 != 0) return;
            try {
               this.scan(mc);
            } catch (Throwable ignored) {
            }
         });
         // No quest check: a party boss needs no quest of your own, and Edit GUI should always show the sample.
         HudLayout.register(new PosElement("Boss Health", () -> Cfg.get().healthPos, new HudPos(0.40F, 0.12F), () -> W, HealthHud::height,
            g -> draw(g, "15.2M❤", 0.65F, HEALTH), () -> Cfg.get().save(), this::isEnabled));
         Guard.hudAfter(VanillaHudElements.OVERLAY_MESSAGE, FluffyAddons.id("slayerhealthhud"), (g, delta) -> {
            if (!this.isEnabled() || System.currentTimeMillis() - this.seen > 1500L) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.gui.screen() instanceof HudEditorScreen) return;
            HudPos p = Cfg.get().healthPos;
            g.pose().pushMatrix();
            g.pose().translate(p.x(mc.getWindow().getGuiScaledWidth()), p.y(mc.getWindow().getGuiScaledHeight()));
            g.pose().scale(p.scale, p.scale);
            draw(g, this.text, this.fill, this.hits ? HITS : HEALTH);
            g.pose().popMatrix();
         });
      }

      private static int height() {
         return HudStyle.padY() * 2 + 8 + 3 + BAR_H;
      }

      private static void draw(GuiGraphicsExtractor g, String text, float fill, int color) {
         Font f = Minecraft.getInstance().font;
         int px = HudStyle.padX(), y = HudStyle.padY();
         HudStyle.box(g, W, height(), 60, true);
         g.text(f, text, (W - f.width(text)) / 2, y, color, HudStyle.shadow(true));
         y += 11;
         g.fill(px, y, W - px, y + BAR_H, 0xFF2A2233);
         int w = Math.round((W - px * 2) * Math.max(0.0F, Math.min(1.0F, fill)));
         if (w > 0) g.fill(px, y, px + w, y + BAR_H, color);
      }

      private void scan(Minecraft mc) {
         String me = mc.player.getGameProfile().name();
         for (Entity e : owners(mc)) {
            String who = ownerOf(e);
            if (who == null || !within(mc, e, 48)) continue;
            boolean ours = who.equalsIgnoreCase(me);
            for (String m : com.fluffyaddons.core.util.PartyTracker.MEMBERS) {
               if (who.equalsIgnoreCase(m)) ours = true;
            }
            if (ours && this.read(mc, e)) return;
         }
      }

      /** The name tag comes two ids before the owner tag; otherwise take the nearest tag with a boss's name. */
      private boolean read(Minecraft mc, Entity owner) {
         Entity best = null;
         double bestD = Double.MAX_VALUE;
         for (Entity n : bossTags(mc, owner)) {
            if (!NAME.matcher(tag(n)).find()) continue;
            double d = n.getId() == owner.getId() - 2 ? -1.0 : n.distanceToSqr(owner);
            if (d < bestD) {
               bestD = d;
               best = n;
            }
         }
         if (best == null) return false;
         String t = tag(best);
         Matcher h = HITS_LEFT.matcher(t);
         boolean shield = h.find();
         Matcher hp = HP.matcher(t);
         if (!shield && !hp.find()) return false;
         if (owner.getId() != this.bossId) {
            this.bossId = owner.getId();
            this.maxHealth = this.maxHits = 0.0;
         }
         if (shield) {
            double left = number(h.group(1), "");
            this.maxHits = Math.max(this.maxHits, left);
            this.fill = (float) (left / Math.max(1.0, this.maxHits));
            this.text = h.group(1) + (left == 1.0 ? " Hit" : " Hits");
         } else {
            double left = number(hp.group(1), hp.group(2));
            this.maxHits = 0.0;
            this.maxHealth = Math.max(this.maxHealth, hp.group(3) == null ? left : number(hp.group(3), hp.group(4)));
            this.fill = (float) (left / Math.max(1.0, this.maxHealth));
            this.text = hp.group(1) + hp.group(2) + "❤";
         }
         this.hits = shield;
         this.seen = System.currentTimeMillis();
         return true;
      }

      private static double number(String n, String unit) {
         return Double.parseDouble(n.replace(",", "")) * switch (unit.toLowerCase(Locale.ROOT)) {
            case "k" -> 1e3;
            case "m" -> 1e6;
            case "b" -> 1e9;
            default -> 1.0;
         };
      }
   }
}
