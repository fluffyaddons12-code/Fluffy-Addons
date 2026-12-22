package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.TabLines;
import com.fluffyaddons.features.floor7.F7Util;
import com.fluffyaddons.features.tunnelmaps.Area;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * What the farming modules share: the held tool's crop, blocks and crops per second, crop totals, the Garden's tab widgets, plots
 * and sprays. Read once for all of them, and only while one of them is on and you are on the Garden.
 * Tab, menu and chat formats from SkyHanni (LGPL-2.1).
 */
public final class Garden {
   /** Garden plot ids, row by row from the north west corner; 0 is the barn. */
   static final int[][] PLOTS = {{21, 13, 9, 14, 22}, {15, 5, 1, 6, 16}, {10, 2, 0, 3, 11}, {17, 7, 4, 8, 18}, {23, 19, 12, 20, 24}};
   static final int GAINS = 10;
   private static final int[] LEVELS = {0, 70, 70, 140, 240, 600, 1500, 2000, 2500, 3000, 10000, 10000, 10000, 10000, 10000};

   private static final Pattern MILESTONE = Pattern.compile("^([A-Za-z ]+?) (\\d+): (?:([\\d.]+)%|MAX)");
   private static final Pattern FORTUNE = Pattern.compile("^([A-Za-z ]+?) Fortune:\\D*([\\d,]+)");
   private static final Pattern BONUS = Pattern.compile("^Bonus: \\+([\\d,]+)\\D*?((?:\\d+[hms]\\s*)+)");
   private static final Pattern NUMBER = Pattern.compile("\\d+");
   private static final Pattern TIME = Pattern.compile("(\\d+)([dhms])");
   private static final Pattern SPRAY = Pattern.compile("^Spray: (.+?) \\((.+)\\)");
   private static final Pattern TOTAL = Pattern.compile("^Total: ([\\d,]+)");
   private static final Pattern UPGRADE = Pattern.compile("^Current Tier: (\\d+)/\\d+");
   private static final Pattern PROGRESS = Pattern.compile("([\\d,.]+)([kM]?)/([\\d,.]+)([kM]?)");
   private static final Pattern NEXT_LEVEL = Pattern.compile("^Progress to Level (\\w+)");
   private static final Pattern GARDEN_XP = Pattern.compile("^\\s*\\+([\\d,]+) Garden Experience");
   private static final Pattern SPRAYED = Pattern.compile("^SPRAYONATOR! You sprayed Plot - (.+?) with \\d+x? ?(.+?)!");
   private static final Pattern LORE_FORTUNE = Pattern.compile("^(?:Farming|Crop|[A-Z][A-Za-z ]+?) Fortune: \\+([\\d,.]+)");

   /** Saved in garden.json. */
   static final class Data {
      /** Crops harvested so far, by crop. */
      Map<Crop, Long> crops = new EnumMap<>(Crop.class);
      /** Crops per second measured last, by crop. */
      Map<Crop, Double> speeds = new EnumMap<>(Crop.class);
      Map<Crop, Double> fortunes = new EnumMap<>(Crop.class);
      Map<Crop, Integer> upgrades = new EnumMap<>(Crop.class);
      Map<Crop, double[]> starts = new EnumMap<>(Crop.class);
      Map<Integer, String> plots = new HashMap<>();
      Map<Integer, Spray> sprays = new HashMap<>();
      long gardenXp = -1L;
      long growthAt;
   }

   static final class Spray {
      String type;
      long until;
   }

   private static final List<Feature> USERS = new ArrayList<>();
   private static final List<Runnable> READ = new ArrayList<>();
   private static Data data;
   private static boolean dirty;
   private static boolean ready;
   static boolean here;
   static int tick;
   static Crop crop;
   private static ItemStack held = ItemStack.EMPTY;
   private static String heldId = "";
   private static long counter = -1L;
   private static double wheatRest;
   private static final double[] gains = new double[GAINS];
   private static final int[] blocks = new int[GAINS];
   private static int seconds;
   private static int idle;
   private static int broken;
   static long lastBreak;
   private static BlockPos lastPos = BlockPos.ZERO;

   static int farmingFortune = -1;
   static int cropFortune = -1;
   static Crop fortuneCrop;
   static int pestBonus;
   static long pestBonusEnd;
   static boolean pestWidget;
   static List<Integer> pestPlots = List.of();
   static int pests;

   private Garden() {
   }

   /** Keeps the shared numbers up to date while this module is on. */
   static void use(Feature f) {
      USERS.add(f);
      if (ready) return;
      ready = true;
      Guard.endTick(Garden::onTick);
      com.fluffyaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (!overlay && here) onChat(PlainText.trimmed(message));
      });
      AttackBlockCallback.EVENT.register((player, level, hand, pos, dir) -> {
         if (here && crop != null && level.isClientSide()) clicked(level.getBlockState(pos).getBlock(), pos);
         return InteractionResult.PASS;
      });
   }

   /** Runs once a second on the Garden, after the tab list was read. */
   static void everySecond(Runnable r) {
      READ.add(r);
   }

   static Data data() {
      if (data == null) {
         data = JsonConfig.load("garden", Data.class, Data::new);
         if (data.crops == null) data.crops = new EnumMap<>(Crop.class);
         if (data.speeds == null) data.speeds = new EnumMap<>(Crop.class);
         if (data.fortunes == null) data.fortunes = new EnumMap<>(Crop.class);
         if (data.upgrades == null) data.upgrades = new EnumMap<>(Crop.class);
         if (data.starts == null) data.starts = new EnumMap<>(Crop.class);
         if (data.plots == null) data.plots = new HashMap<>();
         if (data.sprays == null) data.sprays = new HashMap<>();
      }
      return data;
   }

   /** Written to disk within a minute, or when you leave. */
   static void changed() {
      dirty = true;
   }

   private static void flush() {
      if (!dirty) return;
      dirty = false;
      JsonConfig.save("garden", data());
   }

   // ---------------------------------------------------------------- tick

   private static void onTick(Minecraft mc) {
      tick++;
      if (tick % 10 == 0) {
         boolean on = false;
         if (mc.player != null && mc.level != null) for (Feature f : USERS) if (f.isEnabled()) {
            on = true;
            break;
         }
         boolean now = on && Skyblock.inSkyblock() && Skyblock.area().contains("Garden");
         if (here && !now) leave();
         here = now;
      }
      if (!here) return;
      if (mc.player == null || mc.level == null) {
         leave();
         return;
      }
      ItemStack s = mc.player.getMainHandItem();
      if (s != held) hold(mc, s);
      if (tick % 10 == 0 && mc.gui.screen() instanceof AbstractContainerScreen<?> menu) readMenu(menu);
      if (tick % 20 == 0) {
         second(mc);
         readTab();
         for (Runnable r : READ) r.run();
      }
      if (tick % 1200 == 0) flush();
   }

   private static void leave() {
      here = false;
      crop = null;
      held = ItemStack.EMPTY;
      heldId = "";
      counter = -1L;
      farmingFortune = -1;
      cropFortune = -1;
      fortuneCrop = null;
      pestBonus = 0;
      pestWidget = false;
      pestPlots = List.of();
      pests = 0;
      clearSpeed();
      flush();
   }

   private static void clearSpeed() {
      seconds = 0;
      idle = 0;
      broken = 0;
      java.util.Arrays.fill(gains, 0.0);
      java.util.Arrays.fill(blocks, 0);
   }

   /** The server swaps the held stack for a new one whenever its counter changes. */
   private static void hold(Minecraft mc, ItemStack s) {
      held = s;
      heldId = ItemData.id(s);
      Crop now = Crop.byTool(heldId, night(mc));
      if (now != crop) {
         crop = now;
         counter = -1L;
         clearSpeed();
      }
   }

   private static boolean night(Minecraft mc) {
      return mc.level.getOverworldClockTime() % 24000L >= 12000L;
   }

   /** A farming tool's crop counter from its item data, or -1. */
   public static long counter(ItemStack s) {
      CompoundTag t = ItemData.tag(s);
      if (t == null) return -1L;
      for (String k : new String[]{"farmed_cultivating", "levelable_exp", "mined_crops"}) if (t.contains(k)) return (long)t.getDoubleOr(k, -1.0);
      return -1L;
   }

   private static void clicked(net.minecraft.world.level.block.Block b, BlockPos pos) {
      long now = System.currentTimeMillis();
      if (!Crop.isCrop(b) || pos.equals(lastPos) && now - lastBreak < 1000L) return;
      lastPos = pos.immutable();
      lastBreak = now;
      broken++;
   }

   private static void second(Minecraft mc) {
      if (crop == null) return;
      if (crop.tool == null || crop == Crop.SUNFLOWER) hold(mc, held);
      long c = counter(held);
      double gain = c >= 0L && counter >= 0L && c > counter ? c - counter : 0.0;
      counter = c;
      // The hoe also counts the seeds.
      if (crop == Crop.WHEAT) gain *= 0.4;
      if (broken == 0) {
         idle++;
         // The last numbers stay until you farm again.
         if (gain > 0.0) add(gain);
         return;
      }
      if (idle > 5) {
         int b = broken;
         clearSpeed();
         broken = b;
      }
      idle = 0;
      blocks[seconds % GAINS] = Math.min(broken, 20);
      gains[seconds % GAINS] = gain;
      seconds++;
      broken = 0;
      if (gain > 0.0) add(gain);
      if (seconds >= GAINS && seconds % GAINS == 0 && cropsPerSecond() > 0.0) {
         data().speeds.put(crop, cropsPerSecond());
         changed();
      }
   }

   private static void add(double gain) {
      Long n = data().crops.get(crop);
      if (n == null) return;
      wheatRest += gain;
      long whole = (long)wheatRest;
      wheatRest -= whole;
      data().crops.put(crop, n + whole);
      changed();
   }

   static boolean farming() {
      return here && crop != null && System.currentTimeMillis() - lastBreak < 5000L;
   }

   static double blocksPerSecond() {
      int n = Math.min(seconds, GAINS);
      if (n == 0) return 0.0;
      double sum = 0.0;
      for (int b : blocks) sum += b;
      return sum / n;
   }

   static double cropsPerSecond() {
      int n = Math.min(seconds, GAINS);
      if (n == 0) return 0.0;
      double sum = 0.0;
      for (double g : gains) sum += g;
      return sum / n;
   }

   /** Crops per second now, or the speed you had with this crop last time. */
   static double speed(Crop c) {
      if (c == crop && seconds >= 3 && cropsPerSecond() > 0.0) return cropsPerSecond();
      return data().speeds.getOrDefault(c, 0.0);
   }

   static ItemStack tool() {
      return held;
   }

   static boolean vacuum() {
      return heldId.contains("VACUUM");
   }

   // ---------------------------------------------------------------- tab list

   private static void readTab() {
      for (String raw : TabLines.widget("Crop Milestones")) {
         Matcher m = MILESTONE.matcher(plain(raw));
         if (!m.find()) continue;
         Crop c = Crop.byName(m.group(1));
         if (c == null || m.group(3) == null) continue;
         int tier = Integer.parseInt(m.group(2));
         double part = Double.parseDouble(m.group(3)) / 100.0;
         long need = c.need(tier + 1);
         Long have = data().crops.get(c);
         long at = c.total(tier) + (long)(need * part);
         // The tab rounds, so it only wins when your own count is clearly off.
         if (have == null || Math.abs(have - at) > need * 0.015 + 200) {
            data().crops.put(c, at);
            changed();
         }
      }
      for (String raw : TabLines.widget("Stats")) {
         Matcher m = FORTUNE.matcher(plain(raw));
         if (!m.find()) continue;
         int n = (int)number(m.group(2));
         if (m.group(1).equals("Farming")) {
            farmingFortune = n;
         } else {
            Crop c = Crop.byName(m.group(1));
            if (c == null) continue;
            fortuneCrop = c;
            cropFortune = n;
         }
      }
      if (farmingFortune >= 0 && cropFortune >= 0 && fortuneCrop != null) {
         double all = farmingFortune + cropFortune;
         Double old = data().fortunes.put(fortuneCrop, all);
         if (old == null || old != all) changed();
      }
      readPests();
   }

   private static void readPests() {
      List<String> widget = TabLines.widget("Pests");
      pestWidget = !widget.isEmpty();
      if (!pestWidget) return;
      List<Integer> plots = new ArrayList<>();
      int alive = 0;
      pestBonus = 0;
      for (String raw : widget) {
         String l = plain(raw);
         if (l.startsWith("Alive:")) {
            Matcher m = NUMBER.matcher(l);
            alive = m.find() ? Integer.parseInt(m.group()) : l.contains("MAX") ? 8 : 0;
         } else if (l.startsWith("Plots:")) {
            Matcher m = NUMBER.matcher(l);
            while (m.find()) plots.add(Integer.parseInt(m.group()));
         } else if (l.startsWith("Bonus:")) {
            Matcher m = BONUS.matcher(l);
            if (m.find()) {
               pestBonus = (int)number(m.group(1));
               pestBonusEnd = System.currentTimeMillis() + millis(m.group(2));
            }
         } else if (l.startsWith("Spray:")) {
            int plot = plotHere();
            if (plot <= 0) continue;
            Matcher m = SPRAY.matcher(l);
            if (m.find()) {
               long until = System.currentTimeMillis() + millis(m.group(2));
               Spray s = data().sprays.computeIfAbsent(plot, k -> new Spray());
               if (!m.group(1).equals(s.type) || Math.abs(s.until - until) > 60_000L) {
                  s.type = m.group(1);
                  s.until = until;
                  changed();
               }
            } else if (l.contains("None") && data().sprays.remove(plot) != null) {
               changed();
            }
         }
      }
      pestPlots = plots;
      pests = Math.max(alive, plots.size());
   }

   /** How much fortune pests take away, in percent. */
   static int pestPenalty() {
      return pests < 4 ? 0 : pests == 4 ? 5 : pests == 5 ? 15 : pests == 6 ? 30 : pests == 7 ? 50 : 75;
   }

   /** The highest garden level reached with this much experience, then what is left and what the next level needs. */
   static long[] level(long xp) {
      int lvl = 0;
      while (lvl < LEVELS.length && xp >= LEVELS[lvl]) xp -= LEVELS[lvl++];
      return new long[]{lvl, xp, lvl < LEVELS.length ? LEVELS[lvl] : 0L};
   }

   // ---------------------------------------------------------------- plots

   /** The plot id you stand in, 0 for the barn, -1 outside. */
   static int plotHere() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) return -1;
      return plotAt(mc.player.getX(), mc.player.getZ());
   }

   static int plotAt(double x, double z) {
      int col = (int)Math.floor((x + 240.0) / 96.0);
      int row = (int)Math.floor((z + 240.0) / 96.0);
      return col < 0 || row < 0 || col > 4 || row > 4 ? -1 : PLOTS[row][col];
   }

   /** The north west corner of a plot, or null. */
   static int[] corner(int plot) {
      for (int r = 0; r < 5; r++) for (int c = 0; c < 5; c++) if (PLOTS[r][c] == plot) return new int[]{-240 + c * 96, -240 + r * 96};
      return null;
   }

   static String plotName(int plot) {
      return plot == 0 ? "Barn" : data().plots.getOrDefault(plot, String.valueOf(plot));
   }

   static int plotByName(String name) {
      for (Map.Entry<Integer, String> e : data().plots.entrySet()) if (e.getValue().equals(name)) return e.getKey();
      try {
         return Integer.parseInt(name.trim());
      } catch (NumberFormatException e) {
         return -1;
      }
   }

   // ---------------------------------------------------------------- menus and chat

   private static void readMenu(AbstractContainerScreen<?> menu) {
      String title = Skyblock.strip(menu.getTitle().getString()).trim();
      switch (title) {
         case "Crop Milestones", "Crop Upgrades" -> {
            boolean upgrades = title.endsWith("Upgrades");
            for (Slot s : menu.getMenu().slots) {
               if (s.index >= menu.getMenu().slots.size() - 36 || s.getItem().isEmpty()) continue;
               Crop c = Crop.byName(strippedCrop(s.getItem()));
               if (c == null) continue;
               for (String l : ItemData.lore(s.getItem())) {
                  Matcher m = (upgrades ? UPGRADE : TOTAL).matcher(Skyblock.strip(l).trim());
                  if (!m.find()) continue;
                  if (upgrades) data().upgrades.put(c, Integer.parseInt(m.group(1)));
                  else data().crops.put(c, (long)number(m.group(1)));
                  changed();
                  break;
               }
            }
         }
         case "Configure Plots" -> {
            for (int r = 0; r < 5; r++) {
               for (int c = 0; c < 5; c++) {
                  String name = Skyblock.strip(menu.getMenu().getSlot(2 + r * 9 + c).getItem().getHoverName().getString()).trim();
                  if (PLOTS[r][c] == 0 || !name.startsWith("Plot - ")) continue;
                  String n = name.substring(7).trim();
                  if (!n.equals(data().plots.put(PLOTS[r][c], n))) changed();
               }
            }
         }
         case "Desk" -> readLevel(menu.getMenu().getSlot(4).getItem());
         default -> {
         }
      }
   }

   /** "Wheat XII" and "Wheat Upgrade" both name the crop first. */
   private static String strippedCrop(ItemStack s) {
      String n = Skyblock.strip(s.getHoverName().getString()).trim();
      if (Crop.byName(n) != null) return n;
      int cut = n.lastIndexOf(' ');
      return cut < 0 ? n : n.substring(0, cut);
   }

   private static void readLevel(ItemStack s) {
      String name = Skyblock.strip(s.getHoverName().getString());
      if (!name.contains("Garden Level")) return;
      List<String> lore = ItemData.lore(s);
      int next = 0;
      for (int i = 0; i < lore.size(); i++) {
         String l = Skyblock.strip(lore.get(i)).trim();
         Matcher m = NEXT_LEVEL.matcher(l);
         if (m.find()) {
            next = m.group(1).matches("\\d+") ? Integer.parseInt(m.group(1)) : roman(m.group(1));
            continue;
         }
         m = PROGRESS.matcher(l);
         if (next < 2 || !m.find()) continue;
         long xp = (long)(number(m.group(1)) * unit(m.group(2)));
         for (int k = 0; k < next - 1 && k < LEVELS.length; k++) xp += LEVELS[k];
         // "7.8k" is rounded, so a close count of your own stays.
         if (Math.abs(data().gardenXp - xp) > (m.group(2).isEmpty() ? 0 : 100)) {
            data().gardenXp = xp;
            changed();
         }
         return;
      }
   }

   private static void onChat(String text) {
      Matcher m = GARDEN_XP.matcher(text);
      if (m.find()) {
         if (data().gardenXp >= 0L) {
            data().gardenXp += (long)number(m.group(1));
            changed();
         }
         return;
      }
      if (text.startsWith("SPLASH! Your Garden was cleared")) {
         data().sprays.clear();
         changed();
         return;
      }
      m = SPRAYED.matcher(text);
      if (m.find()) {
         int plot = plotByName(m.group(1));
         if (plot < 0) return;
         Spray s = new Spray();
         s.type = m.group(2);
         s.until = System.currentTimeMillis() + 30L * 60_000L;
         data().sprays.put(plot, s);
         changed();
      }
   }

   // ---------------------------------------------------------------- worn items

   /** Farming fortune written on an item. */
   static double loreFortune(ItemStack s) {
      double sum = 0.0;
      if (s == null || s.isEmpty()) return 0.0;
      for (String l : ItemData.lore(s)) {
         Matcher m = LORE_FORTUNE.matcher(Skyblock.strip(l).trim());
         if (m.find() && !l.contains("Mining") && !l.contains("Foraging")) sum += number(m.group(1));
      }
      return sum;
   }

   static ItemStack[] armor() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) return new ItemStack[0];
      return new ItemStack[]{mc.player.getItemBySlot(EquipmentSlot.HEAD), mc.player.getItemBySlot(EquipmentSlot.CHEST),
         mc.player.getItemBySlot(EquipmentSlot.LEGS), mc.player.getItemBySlot(EquipmentSlot.FEET)};
   }

   // ---------------------------------------------------------------- small helpers

   /** A tab, chat or menu line without colours and outer spaces. */
   static String plain(String s) {
      return Skyblock.strip(s).trim();
   }

   static double number(String s) {
      try {
         return Double.parseDouble(s.replace(",", ""));
      } catch (NumberFormatException e) {
         return 0.0;
      }
   }

   private static double unit(String s) {
      return s.equals("k") ? 1000.0 : s.equals("M") ? 1e6 : 1.0;
   }

   static int roman(String s) {
      int sum = 0;
      int last = 0;
      for (int i = s.length() - 1; i >= 0; i--) {
         int v = switch (s.charAt(i)) {
            case 'I' -> 1;
            case 'V' -> 5;
            case 'X' -> 10;
            case 'L' -> 50;
            case 'C' -> 100;
            default -> 0;
         };
         sum += v < last ? -v : v;
         last = Math.max(last, v);
      }
      return sum;
   }

   /** "1h 40m 20s" in milliseconds. */
   static long millis(String s) {
      long sum = 0L;
      Matcher m = TIME.matcher(s);
      while (m.find()) {
         long n = Long.parseLong(m.group(1));
         sum += switch (m.group(2)) {
            case "d" -> n * 86_400_000L;
            case "h" -> n * 3_600_000L;
            case "m" -> n * 60_000L;
            default -> n * 1000L;
         };
      }
      return sum;
   }

   static String time(double seconds) {
      if (!(seconds < 86400.0 * 999.0)) return "?";
      long s = Math.max(0L, (long)seconds);
      if (s >= 86400L) return s / 86400L + "d " + s / 3600L % 24L + "h";
      if (s >= 3600L) return s / 3600L + "h " + s / 60L % 60L + "m";
      if (s >= 60L) return s / 60L + "m " + s % 60L + "s";
      return s + "s";
   }

   static String count(double n) {
      return String.format(Locale.ROOT, "%,d", Math.round(n));
   }

   static void alert(String module, String title, String subtitle, float pitch) {
      Minecraft mc = Minecraft.getInstance();
      mc.gui.hud.setTimes(0, 40, 10);
      mc.gui.hud.setSubtitle(Component.literal(subtitle));
      mc.gui.hud.setTitle(Component.literal(title));
      F7Util.sound(module, SoundEvents.NOTE_BLOCK_PLING.value(), pitch, 1.0F);
   }

   /** Whether the sidebar has a line with this text. */
   static boolean sidebar(String text) {
      for (String l : Area.sidebarLines()) if (Skyblock.strip(l).contains(text)) return true;
      return false;
   }

   static Set<Integer> plotSet() {
      return new HashSet<>(pestPlots);
   }
}
