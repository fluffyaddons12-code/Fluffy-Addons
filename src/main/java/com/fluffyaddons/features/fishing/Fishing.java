package com.fluffyaddons.features.fishing;

import com.fluffyaddons.core.util.PlainText;
import org.slf4j.LoggerFactory;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.diana.DianaSounds;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * What the fishing modules share: where you are, your bobber, what you caught, and the name tags of sea creatures.
 * Everything is read once here and handed to the modules, and nothing runs while none of them is on.
 * Chat lines, name tag rules and the creature list follow Feesh by Sleepy-Panda (Apache-2.0), rewritten in Java.
 */
public final class Fishing {
   /** One sea creature from sea_creatures.json. */
   record Creature(String name, String color, String text, boolean rare, boolean immune, boolean dh, Set<String> types) {
      String shown() {
         return "§" + this.color + this.name;
      }
   }

   /** Your own catch; a Double Hook gives two. */
   record Catch(Creature creature, boolean dbl) {
      int count() {
         return this.dbl ? 2 : 1;
      }
   }

   /** The name tag of a sea creature in sight. */
   record Tag(ArmorStand stand, String name, boolean corrupted, double hp, double max, String hpText, boolean shuriken) {
   }

   /** A rare drop line in chat. {@code change} is 1 for a new one, and -1 or +1 when the Archfiend Helmet deleted or doubled it. */
   record Drop(String name, int amount, int change) {
   }

   private static final class Read {
      Component seen;
      Tag tag;
   }

   static final List<Consumer<Catch>> CATCHES = new ArrayList<>();
   static final List<Consumer<Creature>> COCOONS = new ArrayList<>();
   static final List<Consumer<Drop>> DROPS = new ArrayList<>();
   /** Anything reeled in, sea creature or item. */
   static final List<Runnable> REELS = new ArrayList<>();
   /** Every plain game message (no action bar) while in SkyBlock. */
   static final List<Consumer<String>> CHAT = new ArrayList<>();
   /** Once a second on an island with fishing. */
   static final List<Runnable> SECONDS = new ArrayList<>();
   static final List<Runnable> WORLD_CHANGES = new ArrayList<>();
   private static final List<Feature> USERS = new ArrayList<>();
   private static final List<Feature> TAG_USERS = new ArrayList<>();

   private static final Pattern TAG = Pattern.compile("^\\[Lv\\d+]\\s*[^A-Za-z\\[]*(?:(a?Corrupted) )?([A-Za-z][A-Za-z' -]*?)\\s*(?:([\\d.,]+[kKmMbB]?)/([\\d.,]+[kKmMbB]?)\\s*❤(.*))?$");
   private static final Pattern COCOON = Pattern.compile("^CAUGHT! You cocooned (?:an? )?(.+?)!.*$");
   private static final Pattern DROP = Pattern.compile("^(?:[A-Z]+ )*DROP! (?:(\\d[\\d,]*)x )?(.+?)(?: x(\\d[\\d,]*))?(?: \\(\\+\\d[^)]*Magic Find\\))?$");
   private static final String SHURIKEN = "\uE01A";
   private static final Set<String> NO_FISHING = Set.of("The Rift", "Rift Dimension", "Garden", "The Garden", "Kuudra", "Catacombs", "Dungeon Hub",
      "The End", "Mineshaft", "Glacite Mineshafts", "Safari", "Golemforge");
   /** Mobs worth a name tag that have no catch message of their own. */
   private static final String[] EXTRA = {"Jawbus Follower", "Wiki Tiki Laser Totem", "Flipflopper", "Seashine", "Mithril Grubber"};

   private static List<Creature> creatures = List.of();
   private static final Map<String, Creature> BY_TEXT = new HashMap<>();
   private static final Map<String, Creature> BY_NAME = new HashMap<>();
   private static final Set<String> NAMES = new HashSet<>();

   private static boolean ready;
   private static boolean used;
   private static boolean tagsUsed;
   private static int tick;
   private static ClientLevel level;
   private static volatile boolean here;
   private static volatile String area = "";
   private static boolean trophyArmor;
   private static boolean frozenBlaze;
   private static boolean rodHeld;
   private static boolean rodInHotbar;
   private static boolean submerged;
   private static long submergedAt;
   private static long hotspotAt;
   private static int pausedHook = -1;
   private static long doubleHookAt;
   private static long reelAt;
   private static long hookGoneAt;
   private static long orbAt;
   private static long lastReel;
   private static boolean hadHook;
   private static Drop lastDrop;
   private static final Map<Integer, Read> READ = new HashMap<>();
   private static List<Tag> tags = List.of();
   private static FishingData data;
   private static boolean dirty;

   private Fishing() {
   }

   /** Called by every fishing module's init. {@code readsTags} keeps the name tag scan on while that module is enabled. */
   static void use(Feature f, boolean readsTags) {
      USERS.add(f);
      if (readsTags) TAG_USERS.add(f);
      if (ready) return;
      ready = true;
      load();
      ClientTickEvents.END_CLIENT_TICK.register(Fishing::onTick);
      ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> save());
      ChatBus.listen((message, overlay) -> {
         if (overlay || !used || !Skyblock.inSkyblock()) return;
         onChat(PlainText.trimmed(message));
      });
      UseItemCallback.EVENT.register((player, lvl, hand) -> {
         Minecraft mc = Minecraft.getInstance();
         if (used && player == mc.player && player.fishing != null && player.getItemInHand(hand).getItem() instanceof FishingRodItem) reelAt = now();
         return InteractionResult.PASS;
      });
      PacketHooks.register(p -> {
         // The quiet experience sound Hypixel plays when you reel something in.
         if (here && p instanceof ClientboundSoundPacket s && (s.getVolume() == 0.1F || s.getVolume() == 0.5F) && s.getSound().value() == SoundEvents.EXPERIENCE_ORB_PICKUP) {
            Minecraft mc = Minecraft.getInstance();
            double x = s.getX(), y = s.getY(), z = s.getZ();
            mc.execute(() -> {
               if (mc.player != null && mc.player.distanceToSqr(x, y, z) < 4.0) orbAt = now();
            });
         }
         return false;
      });
   }

   private static void load() {
      try (InputStream in = Fishing.class.getResourceAsStream("/assets/fluffyaddons/fishing/sea_creatures.json")) {
         creatures = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), new TypeToken<List<Creature>>() {}.getType());
      } catch (Exception e) {
         LoggerFactory.getLogger("fluffyaddons").error("Could not read the sea creature list", e);
      }
      for (Creature c : creatures) {
         BY_TEXT.put(c.text, c);
         BY_NAME.put(c.name, c);
         NAMES.add(c.name);
      }
      NAMES.addAll(List.of(EXTRA));
   }

   // ---------------------------------------------------------------- what the modules ask

   static long now() {
      return System.currentTimeMillis();
   }

   static List<Creature> creatures() {
      return creatures;
   }

   static Creature creature(String name) {
      return BY_NAME.get(name);
   }

   /** The creature this catch message belongs to, or null. */
   static Creature byText(String text) {
      return BY_TEXT.get(text);
   }

   /** On an island where you can fish. */
   static boolean here() {
      return here;
   }

   static boolean on(String place) {
      return here && area.contains(place);
   }

   /** Moonglade Marsh, whichever of its names the tab list uses. */
   static boolean moonglade() {
      return on("Moonglade") || on("Galatea");
   }

   static String area() {
      return area;
   }

   static boolean submerged() {
      return submerged;
   }

   static long submergedAt() {
      return submergedAt;
   }

   /** Your bobber was in water or lava in the last this many seconds. */
   static boolean fished(int seconds) {
      return here && now() - submergedAt < seconds * 1000L;
   }

   /** Whether timers count: fished lately and not paused by hand. */
   static boolean counting(int seconds) {
      return pausedHook == -1 && fished(seconds);
   }

   static boolean inHotspot() {
      return now() - hotspotAt < 15_000L;
   }

   static boolean trophyArmor() {
      return trophyArmor;
   }

   static boolean frozenBlaze() {
      return frozenBlaze;
   }

   static boolean rodHeld() {
      return rodHeld;
   }

   static boolean rodInHotbar() {
      return rodInHotbar;
   }

   static List<Tag> tags() {
      return tags;
   }

   /** Stops every timer until the next cast. */
   static void pause() {
      FishingHook h = hook();
      pausedHook = h == null ? 0 : h.getId();
   }

   static FishingHook hook() {
      Minecraft mc = Minecraft.getInstance();
      return mc.player == null ? null : mc.player.fishing;
   }

   static String self() {
      return Minecraft.getInstance().getUser().getName();
   }

   static FishingData data() {
      if (data == null) {
         data = JsonConfig.load("fishing_trackers", FishingData.class, FishingData::new);
         data.fix();
      }
      return data;
   }

   /** The numbers are written every 30 seconds and when you leave, not on every catch. */
   static void changed() {
      dirty = true;
   }

   static void save() {
      if (!dirty) return;
      dirty = false;
      JsonConfig.save("fishing_trackers", data());
   }

   static void alert(String module, String title, String sub) {
      alert(module, title, sub, DianaSounds.PLING, 1.0);
   }

   /** A title plus the module's own sound. */
   static void alert(String module, String title, String sub, int sound, double pitch) {
      Minecraft.getInstance().execute(() -> HotspotFinder.title(title, sub, 40));
      DianaSounds.play(module, "sound", sound, pitch);
   }

   static String an(String name) {
      return ("AEIOU".indexOf(Character.toUpperCase(name.charAt(0))) >= 0 ? "an " : "a ") + name;
   }

   static String num(long v) {
      return String.format(Locale.ROOT, "%,d", v);
   }

   /** 1h 02m 03s, 2m 03s or 3s. */
   static String time(long seconds) {
      long s = Math.max(0, seconds);
      if (s >= 86_400) return s / 86_400 + "d " + s / 3600 % 24 + "h";
      if (s >= 3600) return s / 3600 + "h " + String.format(Locale.ROOT, "%02dm", s / 60 % 60);
      if (s >= 60) return s / 60 + "m " + String.format(Locale.ROOT, "%02ds", s % 60);
      return s + "s";
   }

   static long perHour(double amount, long seconds) {
      return seconds <= 0 ? 0 : Math.round(amount * 3600.0 / seconds);
   }

   // ---------------------------------------------------------------- game events

   private static boolean any(List<Feature> list) {
      for (Feature f : list) if (f.isEnabled()) return true;
      return false;
   }

   private static void onTick(Minecraft mc) {
      if (++tick % 20 == 0) {
         used = any(USERS);
         tagsUsed = used && any(TAG_USERS);
         if (dirty && tick % 600 == 0) save();
      }
      if (mc.level != level) {
         level = mc.level;
         here = false;
         submerged = false;
         hadHook = false;
         pausedHook = -1;
         READ.clear();
         tags = List.of();
         save();
         for (Runnable r : WORLD_CHANGES) r.run();
      }
      if (!used || mc.player == null || level == null) {
         if (here) here = false;
         return;
      }
      if (tick % 20 == 0) look(mc);
      if (!here) return;
      watchHook(mc);
      if (tick % 5 == 0) {
         if (tagsUsed) readTags(mc);
         else if (!tags.isEmpty()) tags = List.of();
      }
      if (tick % 20 == 0) for (Runnable r : SECONDS) r.run();
   }

   private static void look(Minecraft mc) {
      String island = Skyblock.island();
      area = Skyblock.area();
      boolean now = Skyblock.inSkyblock() && !area.isEmpty() && !NO_FISHING.contains(island) && !area.contains("Catacombs");
      if (!now) {
         here = false;
         tags = List.of();
         return;
      }
      here = true;
      int hunter = 0;
      int blaze = 0;
      for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
         String id = ItemData.id(mc.player.getItemBySlot(s));
         if (id.contains("_HUNTER_")) hunter++;
         else if (id.startsWith("FROZEN_BLAZE_")) blaze++;
      }
      trophyArmor = hunter >= 3;
      frozenBlaze = blaze >= 3;
      rodInHotbar = false;
      for (int i = 0; i < 8; i++) rodInHotbar |= mc.player.getInventory().getItem(i).getItem() instanceof FishingRodItem;
      rodHeld = mc.player.getMainHandItem().getItem() instanceof FishingRodItem;
      if (submerged && inHotspotNear(mc)) hotspotAt = now();
   }

   private static boolean inHotspotNear(Minecraft mc) {
      FishingHook h = mc.player.fishing;
      if (h == null) return false;
      for (ArmorStand a : level.getEntitiesOfClass(ArmorStand.class, new AABB(h.blockPosition()).inflate(5.0), Entity::hasCustomName)) {
         if (PlainText.trimmed(a.getCustomName()).equals("HOTSPOT")) return true;
      }
      return false;
   }

   /** A rod that fishes, not a grappling hook or whip that also throws a bobber. */
   static boolean isRod(ItemStack s) {
      if (!(s.getItem() instanceof FishingRodItem)) return false;
      String id = ItemData.id(s);
      return !id.equals("GRAPPLING_HOOK") && !id.contains("WHIP") && !id.startsWith("CARNIVAL");
   }

   private static void watchHook(Minecraft mc) {
      FishingHook h = mc.player.fishing;
      long now = now();
      if (h == null || h.isRemoved()) {
         if (hadHook) hookGoneAt = now;
         hadHook = false;
         submerged = false;
      } else {
         hadHook = true;
         submerged = isRod(mc.player.getMainHandItem()) && inFluid(mc, h);
         if (submerged) {
            submergedAt = now;
            if (pausedHook != -1 && pausedHook != h.getId()) pausedHook = -1;
         }
      }
      // Reeled in by hand, out of the water, with the catch sound right around it.
      if (now - hookGoneAt < 400L && hookGoneAt - reelAt < 700L && hookGoneAt - reelAt >= -100L && Math.abs(orbAt - hookGoneAt) < 400L
         && hookGoneAt - submergedAt < 600L && now - lastReel > 750L) {
         lastReel = now;
         for (Runnable r : REELS) r.run();
      }
   }

   private static boolean inFluid(Minecraft mc, FishingHook h) {
      if (h.isInWater() || h.isInLava()) return true;
      BlockPos p = h.blockPosition();
      if (!level.getFluidState(p).isEmpty()) return true;
      if (!mc.player.getMainHandItem().getHoverName().getString().contains("Dirt Rod")) return false;
      return dirt(level.getBlockState(p)) || dirt(level.getBlockState(p.below()));
   }

   private static boolean dirt(BlockState s) {
      return s.is(Blocks.DIRT) || s.is(Blocks.COARSE_DIRT) || s.is(Blocks.GRASS_BLOCK);
   }

   private static void onChat(String s) {
      if (s.startsWith("It's a Double Hook!")) {
         doubleHookAt = now();
      } else {
         Creature c = BY_TEXT.get(s);
         if (c != null) {
            boolean dbl = c.dh && now() - doubleHookAt < 1000L;
            doubleHookAt = 0L;
            Catch got = new Catch(c, dbl);
            for (Consumer<Catch> l : CATCHES) l.accept(got);
         } else if (s.startsWith("You consumed a Moby-Duck")) {
            data().mobyDucks++;
            changed();
         } else if (s.startsWith("CAUGHT! ")) {
            Matcher m = COCOON.matcher(s);
            Creature k = m.matches() ? BY_NAME.get(m.group(1).replace("Corrupted ", "")) : null;
            if (k != null) for (Consumer<Creature> l : COCOONS) l.accept(k);
         } else if (s.contains("DROP! ") && Character.isUpperCase(s.charAt(0))) {
            Matcher m = DROP.matcher(s);
            if (m.matches()) drop(new Drop(m.group(2), amount(m.group(1)) * amount(m.group(3)), 1));
         } else if (lastDrop != null && (s.startsWith("WOMP WOMP! You just DELETED") || s.startsWith("JACKPOT! You just DOUBLED"))) {
            Drop d = lastDrop;
            lastDrop = null;
            for (Consumer<Drop> l : DROPS) l.accept(new Drop(d.name, d.amount, s.startsWith("JACKPOT") ? 1 : -1));
         }
      }
      for (Consumer<String> l : CHAT) l.accept(s);
   }

   private static void drop(Drop d) {
      lastDrop = d;
      for (Consumer<Drop> l : DROPS) l.accept(d);
   }

   static int amount(String s) {
      if (s == null) return 1;
      try {
         return Integer.parseInt(s.replace(",", ""));
      } catch (NumberFormatException e) {
         return 1;
      }
   }

   // ---------------------------------------------------------------- name tags

   private static void readTags(Minecraft mc) {
      List<Tag> out = new ArrayList<>();
      for (Entity e : level.entitiesForRendering()) {
         if (!(e instanceof ArmorStand a) || !a.hasCustomName()) continue;
         Component name = a.getCustomName();
         Read r = READ.computeIfAbsent(a.getId(), k -> new Read());
         // Parsed again only when the server sends a new name.
         if (r.seen != name || r.tag != null && r.tag.stand != a) {
            r.seen = name;
            r.tag = parse(a, Skyblock.strip(name.getString()));
         }
         if (r.tag != null) out.add(r.tag);
      }
      tags = out;
      if (READ.size() > 2000) READ.clear();
   }

   static Tag parse(ArmorStand a, String text) {
      if (!text.startsWith("[Lv")) return null;
      Matcher m = TAG.matcher(text.trim());
      if (!m.matches()) return null;
      String name = m.group(2).trim();
      boolean corrupted = m.group(1) != null;
      // The scrambled letters around a corrupted name are plain a's.
      if (corrupted && !NAMES.contains(name) && name.endsWith("a")) name = name.substring(0, name.length() - 1).trim();
      if (!NAMES.contains(name)) return null;
      if (m.group(3) == null) return name.equals("Puddle Jumper") ? new Tag(a, name, corrupted, 1, 1, "", false) : null;
      double hp = shortNumber(m.group(3));
      double max = shortNumber(m.group(4));
      String c = hp >= max * 0.5 ? "§a" : hp >= max * 0.2 ? "§e" : "§c";
      return new Tag(a, name, corrupted, hp, max, c + m.group(3) + "§f/§a" + m.group(4) + "§c❤", m.group(5) != null && m.group(5).contains(SHURIKEN));
   }

   static double shortNumber(String s) {
      s = s.replace(",", "");
      char k = Character.toLowerCase(s.charAt(s.length() - 1));
      double mult = k == 'k' ? 1e3 : k == 'm' ? 1e6 : k == 'b' ? 1e9 : 1;
      try {
         return Double.parseDouble(mult == 1 ? s : s.substring(0, s.length() - 1)) * mult;
      } catch (NumberFormatException e) {
         return 0;
      }
   }
}
