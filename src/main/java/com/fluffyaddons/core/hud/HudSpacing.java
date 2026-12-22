package com.fluffyaddons.core.hud;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.FeatureConfig;
import com.fluffyaddons.core.util.Guard;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;

/**
 * Gives every HUD that nobody has placed yet a free spot, so two modules never start on top of each other. Runs once
 * when a module is turned on or off, never per frame. HUDs you placed yourself are not touched.
 */
public final class HudSpacing {
   /** Modules of these categories show up in one kind of place only, so theirs may share a spot with another place's. */
   private static final Set<Category> PLACES = EnumSet.of(Category.FISHING, Category.DUNGEONS, Category.MINING, Category.FORAGING,
      Category.FARMING, Category.SLAYERS, Category.RIFT, Category.EVENTS);
   private static final int GAP = 2;
   private static int seen;
   /** Everything that keeps its place, for the boxes that make room for each other while they are drawn. */
   private static List<Box> fixed = List.of();

   private record Box(int x, int y, int w, int h, Category place) {
      boolean hits(int ox, int oy, int ow, int oh, Category p) {
         return (this.place == null || p == null || this.place == p)
            && Math.min(this.x + this.w, ox + ow) - Math.max(this.x, ox) > 1 && Math.min(this.y + this.h, oy + oh) - Math.max(this.y, oy) > 1;
      }
   }

   private HudSpacing() {
   }

   public static void register() {
      Guard.endTick(mc -> {
         // The sidebar and the lines a HUD measures itself with are there shortly after joining.
         if (mc.player == null || mc.player.tickCount < 40 || seen == FeatureConfig.version()) {
            return;
         }
         seen = FeatureConfig.version();
         settle(mc);
      });
   }

   /** Whether a box of this module would cover the hotbar, the sidebar or a HUD that keeps its place. */
   public static boolean covered(Feature feature, int x, int y, int w, int h) {
      Category place = PLACES.contains(feature.category) ? feature.category : null;
      for (Box b : fixed) {
         if (b.hits(x, y, w, h, place)) {
            return true;
         }
      }
      return false;
   }

   private static void settle(Minecraft mc) {
      int w = mc.getWindow().getGuiScaledWidth();
      int h = mc.getWindow().getGuiScaledHeight();
      List<Box> taken = new ArrayList<>();
      taken.add(new Box(w / 2 - 95, h - 50, 190, 50, null)); // hotbar, hearts
      List<PosElement> loose = new ArrayList<>();
      List<Box> panels = new ArrayList<>();
      boolean ownSidebar = false;
      for (Movable m : HudLayout.registered()) {
         try {
            if (!m.visible() || m.popup()) {
               continue;
            }
            if (m instanceof PosElement p && p.canSettle()) {
               loose.add(p);
            } else {
               Box b = box(m, w, h);
               taken.add(b);
               if (m instanceof PosElement p && p.panel()) {
                  panels.add(b);
               }
            }
            Feature owner = HudLayout.owner(m);
            ownSidebar |= owner != null && owner.id.equals("customscoreboard");
         } catch (RuntimeException ignored) {
            // A HUD that can't measure itself doesn't take part.
         }
      }
      if (!ownSidebar) {
         taken.add(new Box(w - 145, h / 2 - 90, 145, 140, null));
      }
      for (PosElement m : loose) {
         try {
            Box b = box(m, w, h);
            int[] spot = free(b, taken, w, h);
            if (spot != null && (spot[0] != b.x || spot[1] != b.y)) {
               m.set(spot[0], spot[1], m.scale(), w, h);
               m.save();
               b = new Box(spot[0], spot[1], b.w, b.h, b.place);
            }
            taken.add(b);
            if (m.panel()) {
               panels.add(b);
            }
         } catch (RuntimeException ignored) {
         }
      }
      taken.removeAll(panels);
      fixed = taken;
   }

   private static Box box(Movable m, int w, int h) {
      Feature owner = HudLayout.owner(m);
      Category c = owner != null && PLACES.contains(owner.category) ? owner.category : null;
      return new Box(m.x(w, h), m.y(w, h), Math.round(m.baseWidth() * m.scale()), Math.round(m.baseHeight() * m.scale()), c);
   }

   /** The nearest place where the box covers nothing, or null when the screen is full. */
   private static int[] free(Box b, List<Box> taken, int w, int h) {
      if (fits(b, b.x, b.y, taken)) {
         return new int[]{b.x, b.y};
      }
      List<Integer> xs = new ArrayList<>(List.of(b.x));
      List<Integer> ys = new ArrayList<>(List.of(b.y));
      for (Box t : taken) {
         xs.add(t.x + t.w + GAP);
         xs.add(t.x - b.w - GAP);
         ys.add(t.y + t.h + GAP);
         ys.add(t.y - b.h - GAP);
      }
      Box middle = new Box(w / 2 - 60, h / 2 - 45, 120, 90, null); // the crosshair stays free
      int[] best = null;
      int bestFar = Integer.MAX_VALUE;
      for (int x : xs) {
         if (x < 0 || x + b.w > w) {
            continue;
         }
         for (int y : ys) {
            // Sideways counts double: a HUD stays in its column when it can.
            int far = Math.abs(x - b.x) * 2 + Math.abs(y - b.y);
            if (y >= 0 && y + b.h <= h && far < bestFar && !middle.hits(x, y, b.w, b.h, null) && fits(b, x, y, taken)) {
               best = new int[]{x, y};
               bestFar = far;
            }
         }
      }
      return best;
   }

   private static boolean fits(Box b, int x, int y, List<Box> taken) {
      for (Box t : taken) {
         if (t.hits(x, y, b.w, b.h, b.place)) {
            return false;
         }
      }
      return true;
   }
}
