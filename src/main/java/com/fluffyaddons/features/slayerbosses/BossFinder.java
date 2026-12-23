package com.fluffyaddons.features.slayerbosses;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;

/** Finds loaded slayer bosses by their owner tag, with boss type and tier. For modules that need other players' bosses too. */
public final class BossFinder {
   /** The Tier 5 Sven Packmaster's own name. */
   public static final String PACKMASTER_SOUL = "Packmaster Soul";
   /** Same order as {@link #SHORT}. */
   private static final String[][] NAMES = {
      {"Revenant Horror", "Atoned Horror"}, {"Tarantula Broodfather", "Conjoined Brood"}, {"Sven Packmaster", PACKMASTER_SOUL},
      {"Voidgloom Seraph"}, {"Inferno Demonlord"}, {"Bloodfiend"}
   };
   public static final String[] SHORT = {"Rev", "Tara", "Sven", "Void", "Blaze", "Vamp"};
   public static final int TARANTULA = 1;
   public static final int BLAZE = 4;
   private static final Pattern TIER = Pattern.compile("\\s(IV|V|I{1,3})(?:\\s|$)");
   private static final String[] ROMAN = {"I", "II", "III", "IV", "V"};

   private BossFinder() {
   }

   /** tier 0 = not shown on the tag. */
   public record Found(LivingEntity mob, Entity ownerTag, String owner, int type, int tier, boolean brood) {
   }

   /** Bosses within range blocks whose owner passes the filter. */
   public static List<Found> scan(Minecraft mc, double range, Predicate<String> owners) {
      List<Found> out = new ArrayList<>();
      for (Entity e : SlayerBosses.owners(mc)) {
         String owner = SlayerBosses.ownerOf(e);
         if (!(e instanceof ArmorStand) || owner == null || !owners.test(owner) || !SlayerBosses.within(mc, e, range)) continue;
         Found f = null;
         for (Entity n : SlayerBosses.bossTags(mc, e)) {
            String t = SlayerBosses.tag(n);
            int type = type(t);
            if (type < 0) continue;
            // Hypixel spawns the name tag right after the mob, so its id is one higher; otherwise take the mob below the tag.
            Entity prev = mc.level.getEntity(n.getId() - 1);
            LivingEntity mob = prev instanceof LivingEntity l && !(l instanceof ArmorStand) && !(l instanceof Player) && l.distanceToSqr(n) < 25.0
               ? l : SlayerBosses.below(mc, n, 3.5);
            if (mob == null || mob.isDeadOrDying()) continue;
            boolean brood = t.contains("Conjoined Brood");
            f = new Found(mob, e, owner, type, brood || t.contains("Atoned Horror") || t.contains(PACKMASTER_SOUL) ? 5 : tier(t), brood);
            // The owner tag comes two ids after the name tag: that pair is certain, so stop looking (bosses can overlap).
            if (e.getId() - n.getId() == 2) break;
         }
         if (f != null) out.add(f);
      }
      return out;
   }

   /** A sidebar quest line with the Tier 5 wolf under its slayer's usual name, so it counts as "Sven Packmaster V". */
   public static String questLine(String line) {
      return line.startsWith(PACKMASTER_SOUL) ? "Sven Packmaster V" : line;
   }

   private static int type(String tag) {
      for (int i = 0; i < NAMES.length; i++) {
         for (String n : NAMES[i]) {
            if (tag.contains(n)) return i;
         }
      }
      return -1;
   }

   private static int tier(String tag) {
      Matcher m = TIER.matcher(tag);
      if (!m.find()) return 0;
      for (int i = 0; i < ROMAN.length; i++) {
         if (ROMAN[i].equals(m.group(1))) return i + 1;
      }
      return 0;
   }
}
