package com.fluffyaddons.features.dungeons;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.features.deployables.DeployableTimer;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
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
 * Watcher head prediction: in the Blood Room the Watcher throws skulls (armor stands with a player head) that fly in a
 * straight line to where the blood mob spawns. Draws a box at the predicted landing spot, a line from the skull to it,
 * and a countdown until the mob spawns.
 *
 * Plenty of other things in a dungeon are flying armor stands with a head (wither essence, abilities, decoration), so
 * only heads wearing a blood mob's skin, close to the living Watcher, count. The skins, the 20 block range and the
 * flight distances come from Odin (BSD-3-Clause, see THIRD_PARTY_NOTICES).
 */
public final class WatcherHeads extends Feature {
   public static final WatcherHeads INSTANCE = new WatcherHeads();

   private static final double WATCHER_RANGE = 20.0;
   /** The first wave flies further and takes this many ticks longer than the later ones. */
   private static final int FIRST_WAVE_EXTRA = 40;
   private static final double FIRST_WAVE_DISTANCE = 16.1;
   private static final double DISTANCE = 11.9;
   private static final String FIRST_WAVE_OVER = "[BOSS] The Watcher: Let's see how you can handle this.";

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

   private static final class Head {
      Vec3 start;
      Vec3 last;
      /** Predicted landing spot; null until the head has started to fly. */
      Vec3 land;
      int firstTick;
      int lastTick;
      boolean firstWave;
   }

   private final Map<Integer, Head> heads = new HashMap<>();
   private int tick;
   private Entity watcher;
   private boolean firstWave = true;
   private Object level;

   private WatcherHeads() {
      super("watcherheads", "Watcher Head Prediction", "Predicts where the Watcher's skulls land in the Blood Room and when the mob spawns", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "☠";
   }

   @Override
   public int iconColor() {
      return 0xFFFF55FF;
   }

   private int travel() {
      return (int) Opts.n("watcherheads", "ticks", 40);
   }

   /** The Watcher himself, by his skins. */
   static boolean isWatcher(Entity e) {
      return e instanceof Zombie z && wears(z, WATCHER_SKINS);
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
      AABB area = mc.player.getBoundingBox().inflate(64);
      for (Entity e : mc.level.getEntities(mc.player, area, x -> x instanceof Zombie && x.isAlive())) {
         if (isWatcher(e)) {
            this.watcher = e;
            return true;
         }
      }
      return false;
   }

   @Override
   public void init() {
      ClientReceiveMessageEvents.GAME.register((msg, overlay) -> {
         if (!overlay && this.firstWave && Dungeon.inDungeon() && PlainText.trimmed(msg).equals(FIRST_WAVE_OVER)) this.firstWave = false;
      });
      Guard.endTick(mc -> {
         this.tick++;
         if (mc.level != this.level) {
            this.level = mc.level;
            this.watcher = null;
            this.firstWave = true;
         }
         if (!this.isEnabled() || mc.level == null || mc.player == null || !Dungeon.inClear() || !this.findWatcher(mc)) {
            synchronized (this.heads) {
               this.heads.clear();
            }
            return;
         }
         AABB area = this.watcher.getBoundingBox().inflate(WATCHER_RANGE);
         synchronized (this.heads) {
            Map<Integer, Head> seen = new HashMap<>();
            for (Entity e : mc.level.getEntities(mc.player, area, x -> x instanceof ArmorStand && x.isAlive())) {
               Head h = this.heads.get(e.getId());
               Vec3 p = e.position();
               if (h == null) {
                  if (!wears((ArmorStand) e, MOB_SKINS)) continue;
                  h = new Head();
                  h.start = p;
                  h.last = p;
               } else if (!p.equals(h.last)) {
                  if (h.land == null) {
                     h.firstTick = this.tick;
                     h.firstWave = this.firstWave;
                  }
                  Vec3 way = p.subtract(h.start);
                  if (way.lengthSqr() > 1.0E-4) h.land = h.start.add(way.normalize().scale(h.firstWave ? FIRST_WAVE_DISTANCE : DISTANCE));
                  h.last = p;
                  h.lastTick = this.tick;
               }
               seen.put(e.getId(), h);
            }
            this.heads.clear();
            this.heads.putAll(seen);
         }
      });
      Guard.collectSubmits(ctx -> {
         if (!this.isEnabled()) return;
         try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            int color = Palette.argb(Opts.color("watcherheads", "color", 0xFFFF55FF));
            synchronized (this.heads) {
               for (Map.Entry<Integer, Head> en : this.heads.entrySet()) {
                  Head h = en.getValue();
                  // heads that have not been thrown yet, or have stopped, are skipped
                  if (h.land == null || this.tick - h.lastTick > 30) continue;
                  int left = h.firstTick + this.travel() + (h.firstWave ? FIRST_WAVE_EXTRA : 0) - this.tick;
                  if (left < 0) continue;
                  Vec3 land = h.land;
                  AABB box = new AABB(land.x - 0.5, land.y + 1.4, land.z - 0.5, land.x + 0.5, land.y + 2.4, land.z + 0.5);
                  WorldBoxes.outline(ctx, box, color, 2.0F, true);
                  Entity e = mc.level.getEntity(en.getKey());
                  if (e != null && Opts.b("watcherheads", "line", true)) {
                     WorldBoxes.line(ctx, e.getPosition(pt).add(0, 1.9, 0), land.add(0, 1.9, 0), 0xFF55FFFF, 1.5F, true);
                  }
                  if (Opts.b("watcherheads", "timer", true)) {
                     WorldBoxes.text(ctx, land.add(0, 1.9, 0), String.format("§f%.1f", (left - pt) / 20.0), 1.2F, true);
                  }
               }
            }
         } catch (Throwable ignored) {
         }
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("line", "Line from skull", true).toggle("timer", "Spawn countdown", true)
            .slider("ticks", "Skull travel time", 20, 80, 1, 40, v -> Math.round(v) + " ticks").color("color", "Box color", 0xFFFF55FF));
   }
}
