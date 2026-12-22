package com.fluffyaddons.features.wormfarming;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.SoundOptions;
import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.diana.PanelHud;
import com.fluffyaddons.features.floor7.F7Util;
import com.fluffyaddons.features.tunnelmaps.Area;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;

/**
 * Worm Farming: Stoneworm and Scatha kills, the 30 second spawn cooldown, pet drops, and warnings for the bedrock wall
 * and high heat in the Crystal Hollows. Stoneworms were called Worms before August 2026, both names are read.
 */
public final class WormFarming extends Feature {
   public static final WormFarming INSTANCE = new WormFarming();
   private static final String ID = "wormfarming";
   private static final String[] VIEWS = {"Session", "Total"};
   private static final long COOLDOWN_MS = 30_000L;
   /** How long after the spawn message a new name tag still belongs to it. */
   private static final long CLAIM_MS = 10_000L;
   /** A worm that vanishes this soon after losing health was killed; otherwise it left or despawned. */
   private static final long KILL_MS = 2_000L;
   private static final long PET_MS = 3_000L;
   /** The Crystal Hollows run from 202 to 823 on x and z. */
   private static final double MIN = 202.0;
   private static final double MAX = 823.0;
   private static final double RANGE = 48.0;

   private static final Pattern TAG = Pattern.compile("(?:^|\\W)(Stoneworm|Scatha|Worm)\\W+(\\d[\\d,]*)");
   /** Fished up worms, which are something else. */
   private static final Pattern OTHER_WORM = Pattern.compile("(?:Water|Flaming|Pyroclastic|Lava) Worm");
   private static final Pattern HEAT = Pattern.compile("Heat:?\\s*(\\d+|IMMUNE)", Pattern.CASE_INSENSITIVE);
   private static final Pattern PET = Pattern.compile("^PET DROP! .*\\bScatha\\b");
   private static final Pattern PET_COLOUR = Pattern.compile("§([fa956d])(?:§[l-o])*(?:\\[Lvl \\d+] )?Scatha");

   /** Kill counts of one view. */
   public static final class Stats {
      public int worms;
      public int scathas;
      public Map<String, Integer> pets = new TreeMap<>();

      int all() {
         return this.worms + this.scathas;
      }

      int petCount() {
         int n = 0;
         for (int v : this.pets.values()) n += v;
         return n;
      }
   }

   /** Saved in worm_farming.json. */
   public static final class Data {
      public Stats total = new Stats();
      /** Scathas killed since the last pet. */
      public int sincePet;
      public int view;
   }

   private static final class Worm {
      final ArmorStand tag;
      final boolean scatha;
      Component read;
      int hp;
      /** You spawned it or hit it. */
      boolean mine;
      long damagedAt;

      Worm(ArmorStand tag, boolean scatha, int hp) {
         this.tag = tag;
         this.scatha = scatha;
         this.hp = hp;
         this.read = tag.getCustomName();
      }
   }

   private static Data data;
   private static Stats session = new Stats();
   private static final List<Worm> WORMS = new ArrayList<>();
   private static PanelHud hud;
   private static ClientLevel level;
   private static boolean here;
   private static int tick;
   /** The spawn message waits for its worm. */
   private static long heardAt;
   private static long cooldownEnd;
   private static boolean cooldownTold = true;
   private static long lastSpawnAt;
   private static long lastScathaAt;
   private static long petAt;
   private static boolean petWaits;
   /** Positive: Scathas in a row, negative: Stoneworms in a row. */
   private static int streak;
   /** -1 unknown, -2 immune. */
   private static int heat = -1;
   private static long heatToldAt;
   private static int wall = -1;
   private static boolean wallTold;
   private static long wallToldAt;

   private WormFarming() {
      super(ID, "Worm Farming", "Crystal Hollows: counts Stoneworm and Scatha kills, shows the spawn cooldown, and warns you about spawns, Scatha pets, the bedrock wall and high heat", Category.MINING, false);
   }

   @Override
   public String icon() {
      return "〰";
   }

   @Override
   public int iconColor() {
      return 0xFFE8B04B;
   }

   @Override
   public void init() {
      Guard.endTick(this::onTick);
      ChatBus.listen((message, overlay) -> {
         if (!overlay && here && this.isEnabled()) onChat(message);
      });
      AttackEntityCallback.EVENT.register((player, lvl, hand, entity, hit) -> {
         if (!WORMS.isEmpty() && player == Minecraft.getInstance().player) attacked(entity);
         return InteractionResult.PASS;
      });
      hud = PanelHud.register(this, "Worm Farming", ID, 4, 120, 0xFFE8B04B, () -> here && (lastSpawnAt > 0L || !Opts.b(ID, "wait", false)), WormFarming::panel)
         .onBadge(() -> {
            data().view = 1 - view();
            save();
         })
         .onReset(() -> {
            if (view() == 1) {
               data().total = new Stats();
               data().sincePet = 0;
               save();
            } else {
               session = new Stats();
            }
         });
   }

   private static Data data() {
      if (data == null) {
         data = JsonConfig.load("worm_farming", Data.class, Data::new);
         if (data.total == null) data.total = new Stats();
         if (data.total.pets == null) data.total.pets = new TreeMap<>();
      }
      return data;
   }

   private static void save() {
      JsonConfig.save("worm_farming", data());
   }

   private static int view() {
      return data().view == 1 ? 1 : 0;
   }

   // ---------------------------------------------------------------- game events

   private void onTick(Minecraft mc) {
      if (mc.level != level) {
         level = mc.level;
         leave();
      }
      if (mc.player == null || level == null) return;
      tick++;
      if (tick % 20 == 0) {
         boolean now = this.isEnabled() && Skyblock.inSkyblock() && Skyblock.area().contains("Crystal Hollows");
         if (here && !now) leave();
         here = now;
      }
      if (!here) return;
      long now = System.currentTimeMillis();
      if (!WORMS.isEmpty()) watch(mc, now);
      // Look closely right after the spawn message, now and then otherwise.
      if (tick % (now - heardAt < CLAIM_MS ? 4 : 20) == 0) scan(mc, now);
      if (tick % 10 == 0) checkHeat(now);
      if (tick % 5 == 0) checkWall(mc, now);
      if (!cooldownTold && now >= cooldownEnd) {
         cooldownTold = true;
         alert("cooldown", true, "§aWorms can spawn", "", SoundEvents.NOTE_BLOCK_PLING.value(), 1.4F);
      }
   }

   private static void leave() {
      here = false;
      WORMS.clear();
      heardAt = 0L;
      cooldownEnd = 0L;
      cooldownTold = true;
      lastSpawnAt = 0L;
      heat = -1;
      heatToldAt = 0L;
      wall = -1;
      wallTold = false;
      wallToldAt = 0L;
   }

   private static void onChat(Component message) {
      String text = PlainText.trimmed(message);
      if (text.startsWith("You hear the sound of something approaching")) {
         long now = System.currentTimeMillis();
         heardAt = now;
         spawned(now);
         alert("prespawn", true, "§eWorm coming!", "", SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F);
      } else if (text.startsWith("PET DROP!") && PET.matcher(text).find()) {
         Matcher m = PET_COLOUR.matcher(ItemData.formatted(message));
         pet(m.find() ? m.group(1) : "f");
      }
   }

   private static void spawned(long now) {
      lastSpawnAt = now;
      cooldownEnd = now + COOLDOWN_MS;
      cooldownTold = false;
   }

   private static void scan(Minecraft mc, long now) {
      for (ArmorStand a : mc.level.getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(RANGE), ArmorStand::hasCustomName)) {
         if (known(a)) continue;
         String text = PlainText.of(a.getCustomName());
         if (!text.contains("orm") && !text.contains("Scatha")) continue;
         Matcher m = TAG.matcher(text);
         if (!m.find() || OTHER_WORM.matcher(text).find()) continue;
         int hp = number(m.group(2));
         if (hp <= 0) continue;
         Worm w = new Worm(a, m.group(1).equals("Scatha"), hp);
         WORMS.add(w);
         if (now - heardAt < CLAIM_MS) {
            heardAt = 0L;
            w.mine = true;
            spawned(now);
            streak = w.scatha ? Math.max(1, streak + 1) : Math.min(-1, streak - 1);
            if (w.scatha) alert("scatha", true, "§c§lSCATHA!", "", SoundEvents.PLAYER_LEVELUP, 0.8F);
            else alert("worm", false, "§eStoneworm", "", SoundEvents.NOTE_BLOCK_PLING.value(), 0.7F);
         }
      }
   }

   private static boolean known(ArmorStand a) {
      for (Worm w : WORMS) if (w.tag == a) return true;
      return false;
   }

   private static int number(String s) {
      try {
         return Integer.parseInt(s.replace(",", ""));
      } catch (NumberFormatException e) {
         return -1;
      }
   }

   /** Reads the health of the worms in sight and notices kills. */
   private static void watch(Minecraft mc, long now) {
      for (int i = WORMS.size() - 1; i >= 0; i--) {
         Worm w = WORMS.get(i);
         Component name = w.tag.getCustomName();
         if (name != null && name != w.read) {
            w.read = name;
            Matcher m = TAG.matcher(Skyblock.strip(name.getString()));
            int hp = m.find() ? number(m.group(2)) : -1;
            if (hp >= 0) {
               if (hp < w.hp) w.damagedAt = now;
               w.hp = hp;
            }
         }
         if (w.hp > 0 && !w.tag.isRemoved()) continue;
         // A dead worm's tag can stay a moment, so it is only dropped from the list once it is gone.
         if (w.mine && (w.hp == 0 || (now - w.damagedAt < KILL_MS && w.tag.distanceToSqr(mc.player) < RANGE * RANGE))) killed(w.scatha, now);
         w.mine = false;
         if (w.tag.isRemoved()) WORMS.remove(i);
      }
   }

   /** The body parts are entities of their own, so the closest worm to the one you hit is it. */
   private static void attacked(Entity e) {
      Worm best = null;
      for (Worm w : WORMS) if (w.hp > 0 && (best == null || w.tag.distanceToSqr(e) < best.tag.distanceToSqr(e))) best = w;
      if (best == null || best.tag.distanceToSqr(e) > 64.0) return;
      best.mine = true;
      best.damagedAt = System.currentTimeMillis();
   }

   private static void killed(boolean scatha, long now) {
      Data d = data();
      if (scatha) {
         session.scathas++;
         d.total.scathas++;
         lastScathaAt = now;
         // The pet's message can come before its Scatha is gone: that one doesn't count for the next pet.
         if (petWaits && now - petAt < PET_MS) petWaits = false;
         else d.sincePet++;
      } else {
         session.worms++;
         d.total.worms++;
      }
      save();
      hud.refresh();
   }

   private static void pet(String colour) {
      long now = System.currentTimeMillis();
      Data d = data();
      String rarity = rarity(colour);
      petAt = now;
      petWaits = now - lastScathaAt > PET_MS;
      int took = d.sincePet + (petWaits ? 1 : 0);
      d.sincePet = 0;
      d.total.pets.merge(rarity, 1, Integer::sum);
      session.pets.merge(rarity, 1, Integer::sum);
      save();
      hud.refresh();
      alert("pet", true, "§6§lSCATHA PET!", "§" + colour + rarity, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F);
      if (Opts.b(ID, "pet", true)) Chat.mod("§" + colour + rarity + " Scatha pet §7after §e" + took + " §7" + (took == 1 ? "Scatha" : "Scathas"));
   }

   private static String rarity(String colour) {
      return switch (colour) {
         case "a" -> "Uncommon";
         case "9" -> "Rare";
         case "5" -> "Epic";
         case "6" -> "Legendary";
         case "d" -> "Mythic";
         default -> "Common";
      };
   }

   private static void checkHeat(long now) {
      int found = -1;
      for (String line : Area.sidebarLines()) {
         if (!line.contains("eat")) continue;
         Matcher m = HEAT.matcher(Skyblock.strip(line));
         if (m.find()) {
            found = Character.isDigit(m.group(1).charAt(0)) ? number(m.group(1)) : -2;
            break;
         }
      }
      heat = found;
      if (heat < Opts.i(ID, "heatAt", 98)) {
         heatToldAt = 0L;
      } else if (now - heatToldAt > 5000L) {
         heatToldAt = now;
         alert("heat", true, "§c§lHIGH HEAT", "§6" + heat, SoundEvents.NOTE_BLOCK_BELL.value(), 0.6F);
      }
   }

   private static void checkWall(Minecraft mc, long now) {
      Direction dir = mc.player.getDirection();
      double at = dir.getAxis() == Direction.Axis.X ? mc.player.getX() : mc.player.getZ();
      int left = (int)Math.max(0.0, dir.getAxisDirection() == Direction.AxisDirection.POSITIVE ? MAX - at : at - MIN);
      int warn = Opts.i(ID, "wallAt", 15);
      if (left <= warn + 10) {
         // Close by: count to the bedrock itself.
         BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
         BlockPos eye = BlockPos.containing(mc.player.getEyePosition());
         for (int i = 1; i <= left + 5; i++) {
            if (mc.level.getBlockState(p.setWithOffset(eye, dir.getStepX() * i, 0, dir.getStepZ() * i)).is(Blocks.BEDROCK)) {
               left = i - 1;
               break;
            }
         }
      }
      wall = left;
      if (left > warn + 5) {
         wallTold = false;
      } else if (left <= warn && !wallTold && now - wallToldAt > 20_000L) {
         wallTold = true;
         wallToldAt = now;
         alert("wall", true, "§c§lBEDROCK WALL", "§7" + left + " blocks ahead", SoundEvents.NOTE_BLOCK_BASS.value(), 1.0F);
      }
   }

   private static void alert(String key, boolean def, String title, String subtitle, SoundEvent sound, float pitch) {
      if (!Opts.b(ID, key, def)) return;
      Minecraft mc = Minecraft.getInstance();
      mc.gui.hud.setTimes(0, 30, 10);
      mc.gui.hud.setSubtitle(Component.literal(subtitle));
      mc.gui.hud.setTitle(Component.literal(title));
      ModSounds.play(sound, pitch, 1.0F, Opts.i(ID, "volume", 100) / 100.0F, SoundOptions.pitch(ID));
   }

   // ---------------------------------------------------------------- HUD

   private static PanelHud.Panel panel(boolean preview) {
      Data d = data();
      Stats s = view() == 1 ? d.total : session;
      long now = System.currentTimeMillis();
      long left = preview ? 18_000L : Math.max(0L, cooldownEnd - now);
      PanelHud.Panel p = new PanelHud.Panel("Worm Farming");
      p.badge = VIEWS[view()];
      if (Opts.b(ID, "bar", true)) {
         p.bar = left / (double)COOLDOWN_MS;
         p.barText = left > 0L ? (left + 999L) / 1000L + "s" : "Ready";
      }
      p.row("Stoneworms", String.valueOf(s.worms));
      p.row("Scathas", String.valueOf(s.scathas), s.all() == 0 ? null : Math.round(s.scathas * 100.0 / s.all()) + "%");
      if (Opts.b(ID, "pets", true)) {
         p.row("Scatha pets", String.valueOf(s.petCount()));
         p.row("Scathas since pet", String.valueOf(d.sincePet));
      }
      if (Opts.b(ID, "streak", true) && streak != 0) {
         int n = Math.abs(streak);
         p.row("Streak", n + (streak > 0 ? n == 1 ? " Scatha" : " Scathas" : n == 1 ? " worm" : " worms"));
      }
      if (Opts.b(ID, "last", false) && lastSpawnAt > 0L) {
         long sec = (now - lastSpawnAt) / 1000L;
         p.row("Last spawn", sec / 60 + "m " + sec % 60 + "s ago");
      }
      if (Opts.b(ID, "showWall", true) && (preview || wall >= 0)) {
         int w = preview ? 120 : wall;
         p.row("Wall ahead", w + " blocks", null, w <= Opts.i(ID, "wallAt", 15) ? PanelHud.WARN : PanelHud.VALUE);
      }
      if (Opts.b(ID, "showHeat", true) && (preview || heat != -1)) {
         int h = preview ? 42 : heat;
         p.row("Heat", h == -2 ? "Immune" : String.valueOf(h), null, h >= Opts.i(ID, "heatAt", 98) ? 0xFFFF7B7B : PanelHud.VALUE);
      }
      return p;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.header("Alerts")
            .toggle("prespawn", "A worm is coming", true)
            .toggle("scatha", "It's a Scatha", true)
            .toggle("worm", "It's a Stoneworm", false)
            .toggle("cooldown", "Spawn cooldown is over", true)
            .toggle("pet", "Scatha pet drop", true)
            .toggle("wall", "Bedrock wall ahead", true)
            .slider("wallAt", "Warn at this many blocks", 3, 50, 1, 15, v -> Math.round(v) + " blocks")
            .toggle("heat", "High heat", true)
            .slider("heatAt", "Warn at this heat", 50, 100, 1, 98, v -> String.valueOf(Math.round(v)))
            .volume("volume", "Alert volume", 100)
            .soundPitch()
            .button("Test sound", "Play", () -> ModSounds.play(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 1.0F, Opts.i(ID, "volume", 100) / 100.0F, SoundOptions.pitch(ID)))
            .header("HUD")
            .toggle("wait", "Hide until the first worm of the lobby", false)
            .toggle("bar", "Spawn cooldown bar", true)
            .toggle("pets", "Scatha pets", true)
            .toggle("streak", "Streak", true)
            .toggle("last", "Time since the last spawn", false)
            .toggle("showWall", "Distance to the wall", true)
            .toggle("showHeat", "Heat", true);
         PanelHud.options(s, ID, 0xFFE8B04B);
         PanelHud.clickRow(s, "Session or Total");
      });
   }
}
