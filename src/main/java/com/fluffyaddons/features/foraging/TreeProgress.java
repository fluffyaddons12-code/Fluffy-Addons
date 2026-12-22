package com.fluffyaddons.features.foraging;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;

/** Tree Progress: how much of the tree you're cutting on Galatea or in Torrhus Canyon is gone. */
public final class TreeProgress extends Feature {
   public static final TreeProgress INSTANCE = new TreeProgress();
   private static final String ID = "treeprogress";
   private static final Pattern TREE = Pattern.compile("(\\w+) TREE (\\d+)%");
   private static final double RANGE_SQ = 48.0 * 48.0;
   private List<String> lines = List.of();
   private int tick;
   private ItemStack read = ItemStack.EMPTY;
   private boolean axe;

   private TreeProgress() {
      super(ID, "Tree Progress", "Shows how much of the tree you're cutting on Galatea or in Torrhus Canyon is done", Category.FORAGING, false);
   }

   @Override
   public String icon() {
      return "♣";
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (++this.tick % 5 != 0) return;
         this.lines = mc.level != null && mc.player != null && this.isEnabled() && Forest.trees()
            && (!Opts.b(ID, "axe", true) || this.holdingAxe(mc)) ? scan(mc) : List.of();
      });
      Forest.hud(this, "Tree Progress", 0.45F, 0.6F, preview -> preview ? List.of("§aFig Tree §e37%") : this.lines);
   }

   private boolean holdingAxe(Minecraft mc) {
      ItemStack s = mc.player.getMainHandItem();
      if (s != this.read) {
         this.read = s;
         this.axe = false;
         List<String> lore = ItemData.lore(s);
         // The rarity line ("EPIC AXE") is near the end.
         for (int i = lore.size() - 1; i >= 0 && !this.axe; i--) {
            String l = Skyblock.strip(lore.get(i)).trim();
            this.axe = l.endsWith(" AXE") || l.contains(" AXE ");
         }
      }
      return this.axe;
   }

   private static List<String> scan(Minecraft mc) {
      String me = mc.player.getGameProfile().name();
      boolean own = Opts.b(ID, "own", true);
      List<ArmorStand> cutters = new ArrayList<>();
      List<Object[]> trees = new ArrayList<>();
      for (Entity e : mc.level.entitiesForRendering()) {
         if (!(e instanceof ArmorStand a) || !a.hasCustomName() || a.distanceToSqr(mc.player) > RANGE_SQ) continue;
         String name = PlainText.of(a.getCustomName());
         Matcher m = TREE.matcher(name);
         if (m.find()) trees.add(new Object[]{a, m.group(1), m.group(2)});
         else if (own && (name.contains(me) || name.contains(" players"))) cutters.add(a);
      }
      Object[] best = null;
      double bestD = Double.MAX_VALUE;
      for (Object[] t : trees) {
         ArmorStand a = (ArmorStand)t[0];
         double d = a.distanceToSqr(mc.player);
         if (d < bestD && (!own || near(a, cutters))) {
            bestD = d;
            best = t;
         }
      }
      if (best == null) return List.of();
      String kind = (String)best[1];
      int pct = Integer.parseInt((String)best[2]);
      String color = pct >= 75 ? "§a" : pct >= 40 ? "§e" : "§c";
      return List.of("§a" + kind.charAt(0) + kind.substring(1).toLowerCase(java.util.Locale.ROOT) + " Tree " + color + pct + "%");
   }

   /** The names of the people cutting stand right on the tree's own label. */
   private static boolean near(ArmorStand tree, List<ArmorStand> cutters) {
      for (ArmorStand c : cutters) {
         if (Math.abs(c.getX() - tree.getX()) < 0.1 && Math.abs(c.getZ() - tree.getZ()) < 0.1 && Math.abs(c.getY() - tree.getY()) < 2.0) return true;
      }
      return false;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("axe", "Only while holding an axe", true)
         .toggle("own", "Only trees you're helping with", true));
   }
}
