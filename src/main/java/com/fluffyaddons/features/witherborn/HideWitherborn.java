package com.fluffyaddons.features.witherborn;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.wither.WitherBoss;

import java.util.ArrayList;
import java.util.Collection;

/**
 * Hides the Witherborn: the small wither a full Necron, Storm, Maxor or Goldor set spawns, with its particles and
 * boss bar. Hypixel holds it at exactly 800 invulnerable ticks, which no real wither boss stays at.
 */
public final class HideWitherborn extends Feature {
   public static final HideWitherborn INSTANCE = new HideWitherborn();
   private static final int MINION_TICKS = 800;

   private HideWitherborn() {
      super("hide_witherborn", "Hide Witherborn", "Hides the small wither your Necron, Storm, Maxor or Goldor armor spawns", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "☠";
   }

   @Override
   public int iconColor() {
      return 0xFF9A9AA8;
   }

   @Override
   public void init() {
   }

   /** Asked for every entity in every frame, so the cheap question comes first. */
   public static boolean hides(Entity entity) {
      return entity instanceof WitherBoss wither && wither.getInvulnerableTicks() == MINION_TICKS
         && INSTANCE.isEnabled() && Skyblock.inSkyblock();
   }

   /** The boss bars to draw: the same collection unless a Witherborn's is in it. */
   public static Collection<LerpingBossEvent> withoutMinions(Collection<LerpingBossEvent> bars) {
      if (!INSTANCE.isEnabled() || !Skyblock.inSkyblock()) return bars;
      for (LerpingBossEvent bar : bars) {
         if (isMinion(bar)) {
            Collection<LerpingBossEvent> kept = new ArrayList<>(bars);
            kept.removeIf(HideWitherborn::isMinion);
            return kept;
         }
      }
      return bars;
   }

   private static boolean isMinion(LerpingBossEvent bar) {
      return PlainText.of(bar.getName()).contains("Witherborn");
   }
}
