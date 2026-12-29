package com.fluffyaddons.features.dungeons;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.F7;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.ServerStats;
import com.fluffyaddons.features.deployables.DeployableTimer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.VecDelta;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Blood Camp helper, for the time the Watcher is alive:
 * <ul>
 * <li>outlines the mobs around him, with a tracer to the nearest one;
 * <li>follows the heads he throws (armor stands flying in a straight line) and shows where and when each mob spawns;
 * <li>counts down to when the first mobs should be killed, with a title at the end.
 * </ul>
 *
 * Plenty of other things in a dungeon are flying armor stands with a head (wither essence, abilities, decoration), so
 * only heads wearing a blood mob's skin, close to the living Watcher, count. The skins, the 20 block range and the
 * flight distances come from Odin (BSD-3-Clause, see THIRD_PARTY_NOTICES). Flight times are counted in server ticks, so
 * lag doesn't put the countdowns off.
 */
public final class BloodCampHelper extends Feature {
   public static final BloodCampHelper INSTANCE = new BloodCampHelper();
   private static final String ID = "bloodcamp";
   /** The blood room is one 32 block room; the Watcher floats near its middle. */
   private static final double ROOM = 22;

   private static final double HEAD_RANGE = 20.0;
   /** The first wave flies further and takes this many ticks longer than the later ones. */
   private static final int FIRST_WAVE_EXTRA = 40;
   private static final double FIRST_WAVE_DISTANCE = 16.1;
   private static final double DISTANCE = 11.9;
   /** Ticks the swing has to be early on top of your ping. */
   private static final double SWING_MARGIN = 0.8;
   private static final String WATCHER_SAYS = "[BOSS] The Watcher: ";
   private static final String FIRST_WAVE_OVER = WATCHER_SAYS + "Let's see how you can handle this.";
   private static final String CLEARED = WATCHER_SAYS + "You have proven yourself. You may pass.";
   /** Server ticks from the Watcher's first words until the first mobs should be killed, by floor (0 = Entrance). */
   private static final int[] KILL_TICKS = {480, 580, 500, 500, 500, 470, 470, 420};

   /** Skin hashes of the Watcher himself. */
   private static final Set<String> WATCHER_SKINS = Set.of(
      "5662b6fb4b8b586dc4cdf803b0444d9b41d245cdf668dab38fa6c064afe8e461",
      "2739d7f4e66a7db2ea6cd414e4c4ba41df7a92455c9fc42caab014665c367ad5",
      "bf6e1e7ed36586c2d98057002bc1adc981e2889f7bd7b5b3852bc55cc7802204",
      "4cec40008e1c31c1984f4d650abb3410f2037119fd624afc953563b73515a077",
      "b37dd18b5983a767e556dc64424af4b9abdb75d4c9e8b097818afbc431bf0e09",
      "f5f0d78fe38d1d7f75f08cdcf2a1855d6da0337e114a3c63e3bf3c618bc732b0",
      "51967db5e3199916252021903cf4e9952ef7cec220faaca1ba79bafe5938bd80",
      "9fd61e8055f6ee97ab5b6196a8d7ec98078ac37e00376157b6b520eaaa2f93af",
      "e5c1dc47a04ce57001a8b726f018cdef40b7ea9d7bd6d835ca495a0ef169f893"
   );
   /** Skin hashes of the heads that turn into blood mobs. */
   private static final Set<String> MOB_SKINS = Set.of(
      "5a79860aca799407c0faa10b1bbcf42998fad4ebcf31d7a214180826b4ac94e1",
      "4774871190c878c9a2c4496c1e10257c6c4ea13807d72c15d7ac6ab3a7a9a8dc",
      "f4624a9a8c69ca204504abb043d47456cd9b09749a36357462303f276a229d4",
      "c919e5b8d56f062a21d224de14af771e2f55d09b59e7b099d09daa57540b79cf",
      "a89f6303af85877610912dc04b8b1e89724752f0a7eea05ab6547e228179c06f",
      "67237eddaebdbbdaacfa912885560ccdc65da93b4c3d513532868ec23bb5b448",
      "ff184c19e725623d32828a0a4e741e86f135ac63dbc828ff3c8468338f3683b",
      "5cccd53f5191c29a9dc8f0170fbdc4e59e66476aae33de27b468f1de1b7cf3b2",
      "b5ba76e02cab72fa7d8ac54ceec849976ab0b00a01068d68c266766bf70c3997",
      "aa23c8cde2943c84249de8351bc3540be5f8afaaba8b2cb032fc5acad78a269b",
      "9171f35b8f508142bd8c65417d0f324153ab9147739ee4d10dea733cc80eaa20",
      "7d12b2ade413a6cd7cca3c95e961ba9f0ae7165fa41fc7b5d5f094a01240c609",
      "96c3e31cfc66733275c42fcfb5d9a44342d643b55cd14c9c77d273a2352",
      "8421ba5b8e3573ef97beb5b40e15d15b20f30631c4c5330c3deda3047df0e92",
      "ad22772f769045fdc5be819ad68b01a97ac04c60886d2ca7afee39b282f7a383",
      "ad67f97d7f821729beb34a82c3f13592b40439fe5248e72576fde7aa180bf77",
      "fb3973a752b24a2f3abb003427f6dbe6ca3a61db0a1bcf351c6eab27ec27e50",
      "12716ecbf5b8da00b05f316ec6af61e8bd02805b21eb8e440151468dc656549c",
      "3260325171a7ba8460830c0eea515c757a665e5b16a14207ba1a3182752bee87",
      "62d8fd3aa5617b1dac0aae9c81f6dd70ad93a59942f460d27e4d55a5cb8918e8",
      "56fc854bb84cf4b7697297973e02b79bc10698460b51a639c60e5e417734e11",
      "7de7bbbdf22bfe17980d4e20687e386f11d59ee1db6f8b4762391b79a5ac532d",
      "c1007c5b7114abec734206d4fc613da4f3a0e99f71ff949cedadc99079135a0b"
   );

   /** Saved HUD position. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos timer = new HudPos(0.45F, 0.35F);

      static Cfg get() {
         if (instance == null) instance = JsonConfig.load("bloodcamp", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         JsonConfig.save("bloodcamp", this);
      }
   }

   private static final class Head {
      Vec3 start;
      /** Predicted landing spot, from the way it has flown so far. */
      Vec3 land;
      long thrown;
      boolean firstWave;
   }

   private final List<Integer> mobs = new ArrayList<>();
   private final Map<Integer, Head> heads = new HashMap<>();
   private Object level;
   private Entity watcher;
   /** The module is on and you're in the clear part of a dungeon. */
   private boolean camping;
   private int tick;
   private boolean firstWave = true;
   private boolean spoke;
   /** Server tick at which the first mobs should be killed; 0 = no countdown running. */
   private long killAt;

   private BloodCampHelper() {
      super(ID, "Blood Camp Helper", "Shows where and when blood mobs spawn, when to kill them, and highlights them while you camp the blood room", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "♨";
   }

   @Override
   public int iconColor() {
      return 0xFFFF5555;
   }

   private static boolean wears(LivingEntity e, Set<String> skins) {
      ItemStack head = e.getItemBySlot(EquipmentSlot.HEAD);
      if (!head.is(Items.PLAYER_HEAD)) return false;
      String skin = DeployableTimer.textureHash(head);
      return skin != null && skins.contains(skin);
   }

   /** Keeps hold of the Watcher once seen; until then looks for him twice a second. */
   private boolean findWatcher(Minecraft mc) {
      if (this.watcher != null && this.watcher.isAlive() && !this.watcher.isRemoved()) return true;
      this.watcher = null;
      if (this.tick % 10 != 0) return false;
      for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(64), x -> x instanceof Zombie z && z.isAlive() && wears(z, WATCHER_SKINS))) {
         this.watcher = e;
         return true;
      }
      return false;
   }

   private boolean alerts() {
      if (!Opts.b(ID, "mageOnly", false)) return true;
      Minecraft mc = Minecraft.getInstance();
      Dungeon.Teammate me = mc.player == null ? null : Dungeon.teammate(mc.player.getGameProfile().name());
      return me != null && me.clazz().equals("Mage");
   }

   private void onChat(Component msg, boolean overlay) {
      if (overlay || !Dungeon.inDungeon()) return;
      String s = PlainText.trimmed(msg);
      if (!s.startsWith(WATCHER_SAYS)) return;
      if (!this.spoke) {
         this.spoke = true;
         int floor = Dungeon.floor();
         if (floor >= 0 && floor < KILL_TICKS.length) this.killAt = F7.serverTicks() + KILL_TICKS[floor];
      }
      if (s.equals(FIRST_WAVE_OVER)) this.firstWave = false;
      if (s.equals(CLEARED)) this.killAt = 0L;
   }

   private void trackKillTimer(Minecraft mc) {
      if (this.killAt == 0L || F7.serverTicks() < this.killAt) return;
      this.killAt = 0L;
      if (!Opts.b(ID, "killTitle", true) || !this.alerts()) return;
      mc.gui.hud.setTimes(0, 40, 0);
      mc.gui.hud.setSubtitle(Component.empty());
      mc.gui.hud.setTitle(Component.literal("§c§lKill Mobs"));
   }

   /**
    * Follows the heads by the server's own steps. The client glides entities a few ticks behind those, which would put
    * the start, and with it the landing spot, a little off.
    */
   private void onMove(ClientboundMoveEntityPacket packet) {
      if (!this.camping || this.watcher == null || !packet.hasPosition()) return;
      // a head that only bobs up and down hasn't been thrown
      VecDelta step = packet.getPositionDelta();
      if (!step.hasDeltaX() && !step.hasDeltaZ()) return;
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null || !(packet.getEntity(mc.level) instanceof ArmorStand stand)) return;
      Head h = this.heads.get(stand.getId());
      if (h == null) {
         if (!Opts.b(ID, "predict", true) || stand.distanceToSqr(this.watcher) > HEAD_RANGE * HEAD_RANGE || !wears(stand, MOB_SKINS)) return;
         h = new Head();
         // the codec still holds where the head was before this step, which is where its flight starts
         h.start = stand.getPositionCodec().decode(0L, 0L, 0L);
         h.thrown = F7.serverTicks();
         h.firstWave = this.firstWave;
         this.heads.put(stand.getId(), h);
      }
      Vec3 way = step.decode(stand.getPositionCodec()).endPosition().subtract(h.start);
      if (way.lengthSqr() > 1.0E-6) h.land = h.start.add(way.normalize().scale(h.firstWave ? FIRST_WAVE_DISTANCE : DISTANCE));
   }

   private void trackMobs(Minecraft mc) {
      // Between scans the last list stays up: clearing it here made the boxes and tracer blink.
      if (this.tick % 3 != 0) return;
      this.mobs.clear();
      if (!Opts.b(ID, "highlight", true)) return;
      // Zombies in other rooms aren't blood mobs: only the ones around the Watcher count.
      for (Entity e : mc.level.getEntities(this.watcher, this.watcher.getBoundingBox().inflate(ROOM), x -> x instanceof Zombie && x.isAlive())) {
         this.mobs.add(e.getId());
      }
   }

   private void drawMobs(LevelRenderContext ctx, Minecraft mc, float pt) {
      if (this.mobs.isEmpty()) return;
      int color = Palette.argb(Opts.color(ID, "color", 0xFFFF5555));
      Entity nearest = null;
      double best = Double.MAX_VALUE;
      for (int id : this.mobs) {
         Entity e = mc.level.getEntity(id);
         if (e == null || !e.isAlive()) continue;
         WorldBoxes.outline(ctx, e.getBoundingBox().move(e.getPosition(pt).subtract(e.position())), color, 2.0F, true);
         double d = e.distanceToSqr(mc.player);
         if (d < best) {
            best = d;
            nearest = e;
         }
      }
      if (nearest != null && Opts.b(ID, "tracer", true)) {
         WorldBoxes.line(ctx, mc.player.getEyePosition(pt), nearest.getPosition(pt).add(0, nearest.getBbHeight() / 2, 0), color, 1.5F, true);
      }
   }

   /** Whole seconds round up, so 0 means now. */
   private static String countdown(long ticks, int decimals) {
      return decimals == 0 ? String.valueOf((ticks + 19) / 20) : String.format(Locale.ROOT, "%." + decimals + "f", ticks / 20.0);
   }

   private void drawHeads(LevelRenderContext ctx, Minecraft mc, float pt) {
      if (this.heads.isEmpty()) return;
      long now = F7.serverTicks();
      int box = Palette.argb(Opts.color(ID, "boxColor", 0xFFFF55FF));
      int hit = Palette.argb(Opts.color(ID, "hitColor", 0xFF55FF55));
      int line = Palette.argb(Opts.color(ID, "lineColor", 0xFF55FFFF));
      int text = Palette.argb(Opts.color(ID, "timerColor", 0xFFFFFFFF));
      int travel = Opts.i(ID, "ticks", 38);
      int decimals = Opts.i(ID, "decimals", 1);
      double ping = ServerStats.ping() / 50.0;
      for (Map.Entry<Integer, Head> en : this.heads.entrySet()) {
         Head h = en.getValue();
         if (h.land == null) continue;
         // the box stays until the head is gone, which is when its mob is there
         long left = Math.max(0L, h.thrown + travel + (h.firstWave ? FIRST_WAVE_EXTRA : 0) - now);
         Vec3 land = h.land;
         Vec3 middle = land.add(0, 2, 0);
         // a hit needs your ping to reach the server: once that's all the time left, it's time to swing
         boolean swing = Opts.b(ID, "hitCue", true) && left + SWING_MARGIN < ping;
         WorldBoxes.outline(ctx, new AABB(land.x - 0.5, land.y + 1.5, land.z - 0.5, land.x + 0.5, land.y + 2.5, land.z + 0.5), swing ? hit : box, 2.0F, true);
         Entity e = mc.level.getEntity(en.getKey());
         if (e != null && Opts.b(ID, "line", true)) WorldBoxes.line(ctx, e.getPosition(pt).add(0, 2, 0), middle, line, 1.5F, true);
         if (Opts.b(ID, "timer", true)) WorldBoxes.text(ctx, middle, countdown(left, decimals), text, 2.0F, true);
      }
   }

   private List<String> timerLines(boolean preview) {
      if (preview) return List.of("§cKill mobs: §f21.00s");
      long left = this.killAt == 0L ? 0L : this.killAt - F7.serverTicks();
      if (left <= 0L || !Opts.b(ID, "killTimer", true) || !Dungeon.inClear() || !this.alerts()) return List.of();
      return List.of(String.format(Locale.ROOT, "§cKill mobs: §f%.2fs", left / 20.0));
   }

   @Override
   public void init() {
      ChatBus.listen(this::onChat);
      PacketHooks.register(packet -> {
         if (packet instanceof ClientboundMoveEntityPacket p) this.onMove(p);
         return false;
      });
      Guard.endTick(mc -> {
         this.tick++;
         if (mc.level != this.level) {
            this.level = mc.level;
            this.watcher = null;
            this.heads.clear();
            this.firstWave = true;
            this.spoke = false;
            this.killAt = 0L;
         }
         this.camping = this.isEnabled() && mc.level != null && mc.player != null && Dungeon.inClear();
         if (!this.camping) {
            this.watcher = null;
            this.mobs.clear();
            this.heads.clear();
            return;
         }
         this.trackKillTimer(mc);
         if (!this.heads.isEmpty()) {
            if (Opts.b(ID, "predict", true)) this.heads.keySet().removeIf(id -> mc.level.getEntity(id) == null);
            else this.heads.clear();
         }
         if (this.findWatcher(mc)) this.trackMobs(mc);
         else this.mobs.clear();
      });
      Guard.collectSubmits(ctx -> {
         if (!this.isEnabled() || this.mobs.isEmpty() && this.heads.isEmpty()) return;
         Minecraft mc = Minecraft.getInstance();
         if (mc.level == null || mc.player == null) return;
         float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         this.drawMobs(ctx, mc, pt);
         this.drawHeads(ctx, mc, pt);
      });
      TextHud.register("Blood Kill Timer", "bloodcamp", () -> Cfg.get().timer, new HudPos(0.45F, 0.35F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 90, this::timerLines);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .header("Spawn prediction")
         .toggle("predict", "Show where mobs spawn", true)
         .toggle("line", "Line from skull", true)
         .toggle("timer", "Spawn countdown", true)
         .slider("decimals", "Countdown decimals", 0, 2, 1, 1, v -> String.valueOf(Math.round(v)))
         .toggle("hitCue", "Change box color when to hit (uses your ping)", true)
         .slider("ticks", "Skull travel time", 20, 80, 1, 38, v -> Math.round(v) + " ticks")
         .color("boxColor", "Box color", 0xFFFF55FF)
         .color("hitColor", "Hit now color", 0xFF55FF55)
         .color("lineColor", "Line color", 0xFF55FFFF)
         .color("timerColor", "Countdown color", 0xFFFFFFFF)
         .header("Kill alerts")
         .toggle("killTimer", "Kill timer HUD", true)
         .toggle("killTitle", "Kill Mobs title", true)
         .toggle("mageOnly", "Only when playing Mage", false)
         .header("Blood mobs")
         .toggle("highlight", "Highlight blood mobs", true)
         .toggle("tracer", "Tracer to nearest", true)
         .color("color", "Color", 0xFFFF5555));
   }
}
