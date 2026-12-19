package com.fluffyaddons.features.mininghelpers;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.TabLines;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/** Fossil Excavator solver, Ghost + Creeper highlight, Mining Event display. */
public final class MiningHelpers {
   private MiningHelpers() {
   }

   /** Saved HUD position. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos events = new HudPos(0.01F, 0.55F);

      static Cfg get() {
         if (instance == null) instance = JsonConfig.load("miningHelpers", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         JsonConfig.save("miningHelpers", this);
      }
   }

   /** Fossil Excavator: marks the best squares to dig next. */
   public static final class Fossil extends Feature {
      public static final Fossil INSTANCE = new Fossil();

      private Fossil() {
         super("fossilsolver", "Fossil Excavator Solver", "In the Fossil Excavator, marks the squares most likely to hold the rest of the fossil (green = dig here)", Category.MINING, false);
      }

      @Override
      public String icon() {
         return "☠";
      }

      static boolean isFossil(ItemStack s) {
         String n = Skyblock.strip(s.getHoverName().getString()).toLowerCase();
         return n.contains("fossil") && !n.contains("excavator") || s.is(net.minecraft.world.item.Items.BONE_BLOCK) || s.is(net.minecraft.world.item.Items.BONE);
      }

      static boolean isDirt(ItemStack s) {
         String n = Skyblock.strip(s.getHoverName().getString()).toLowerCase();
         return n.contains("dirt");
      }

      @Override
      public void init() {
         ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?> cs)) return;
            ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> {
               if (!this.isEnabled() || !cs.getTitle().getString().contains("Fossil Excavator")) return;
               List<Slot> slots = cs.getMenu().slots;
               int n = Math.min(54, slots.size());
               int[] score = new int[n];
               boolean anyFossil = false;
               for (int i = 0; i < n; i++) if (isFossil(slots.get(i).getItem())) anyFossil = true;
               int best = 0;
               for (int i = 0; i < n; i++) {
                  if (!isDirt(slots.get(i).getItem())) continue;
                  int r = i / 9, c = i % 9, sc = 0;
                  if (anyFossil) {
                     for (int dr = -1; dr <= 1; dr++) for (int dc = -1; dc <= 1; dc++) {
                        int rr = r + dr, cc = c + dc;
                        if ((dr | dc) == 0 || rr < 0 || rr > 5 || cc < 0 || cc > 8) continue;
                        if (isFossil(slots.get(rr * 9 + cc).getItem())) sc += dr == 0 || dc == 0 ? 3 : 1;
                     }
                  } else {
                     // Nothing found yet: fossils are big, so a checkerboard near the middle finds one fastest.
                     sc = (r + c) % 2 == 0 ? 4 - Math.abs(r - 2) / 2 - Math.abs(c - 4) / 2 : 0;
                  }
                  score[i] = sc;
                  best = Math.max(best, sc);
               }
               if (best <= 0) return;
               for (int i = 0; i < n; i++) {
                  if (score[i] <= 0) continue;
                  Slot sl = slots.get(i);
                  int x = cs.leftPos + sl.x, y = cs.topPos + sl.y;
                  g.fill(x, y, x + 16, y + 16, score[i] == best ? 0x8855FF55 : 0x44FFFF55);
               }
            });
         });
      }
   }

   /** Ghost + Creeper Highlight in the Dwarven Mines. */
   public static final class Ghosts extends Feature {
      public static final Ghosts INSTANCE = new Ghosts();

      private Ghosts() {
         super("ghosthighlight", "Ghost & Creeper Highlight", "Dwarven Mines: outlines Ghosts (invisible, in the Mist) in blue and Creepers in green, through walls", Category.MINING, false);
      }

      @Override
      public String icon() {
         return "👻";
      }

      @Override
      public void init() {
         LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
            if (!this.isEnabled() || !Skyblock.inSkyblock()) return;
            String a = Skyblock.area();
            String tab = TabLines.find("Area:");
            if (!(tab != null && tab.contains("Dwarven Mines") || a.contains("Mist") || a.contains("Gunpowder"))) return;
            try {
               Minecraft mc = Minecraft.getInstance();
               if (mc.level == null || mc.player == null) return;
               float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
               for (Creeper c : mc.level.getEntitiesOfClass(Creeper.class, mc.player.getBoundingBox().inflate(48.0), Creeper::isAlive)) {
                  boolean ghost = c.isInvisible() || c.isPowered();
                  int col = ghost ? 0xFF55AAFF : 0xFF55FF55;
                  AABB box = c.getBoundingBox().move(c.getPosition(pt).subtract(c.position()));
                  WorldBoxes.outline(ctx, box, col, 2.0F, true);
                  if (ghost) WorldBoxes.text(ctx, c.getPosition(pt).add(0, c.getBbHeight() + 0.5, 0), "Ghost", col & 0xFFFFFF, 1.0F, true);
               }
            } catch (Throwable ignored) {
            }
         });
      }
   }

   /** Mining Event Display: the active and next mining events from the tab list. */
   public static final class Events extends Feature {
      public static final Events INSTANCE = new Events();

      private Events() {
         super("miningevents", "Mining Event Display", "Mining calendar: the running mining event and the next one (2x Powder, Gourmand, Raffle...) with how long until it starts. Shows in mining areas only", Category.MINING, false);
      }

      @Override
      public String icon() {
         return "★";
      }

      @Override
      public void init() {
         TextHud.register("Mining Events", "miningevents", () -> Cfg.get().events, new HudPos(0.01F, 0.55F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 140, preview -> {
            List<String> out = miningEventLines();
            if (preview) return List.of("§aNow: §bRaffle §7(ends in §e3m 10s§7)", "§6Next: §b2x Powder §7in §e12m 30s");
            return out;
         });
      }
   }

   private static final java.util.regex.Pattern MINING_EVENT = java.util.regex.Pattern.compile("(?i)(2x powder|double powder|gone with the wind|goblin raid|better together|raffle|mithril gourmand|gourmand)");
   private static final java.util.regex.Pattern TIME_IN = java.util.regex.Pattern.compile("(?i)(starts? in|ends? in|remaining)[:\\s]*([0-9hms ]+)");

   private static String nice(String name) {
      String n = name.toLowerCase(java.util.Locale.ROOT);
      if (n.contains("powder")) return "2x Powder";
      if (n.contains("gourmand")) return "Mithril Gourmand";
      if (n.contains("wind")) return "Gone with the Wind";
      if (n.contains("goblin")) return "Goblin Raid";
      if (n.contains("better")) return "Better Together";
      return "Raffle";
   }

   /**
    * Mining events only (2x Powder, Gourmand, Raffle, Goblin Raid, Wind, Better Together), from the tab list and the
    * sidebar: the running one with time left, and the next one with how long until it starts. Mining islands only.
    */
   static List<String> miningEventLines() {
      List<String> out = new ArrayList<>();
      if (!Skyblock.inMining()) return out;
      List<String> all = new ArrayList<>();
      for (String l : TabLines.lines()) all.add(Skyblock.strip(l).trim());
      for (String l : com.fluffyaddons.features.tunnelmaps.Area.sidebarLines()) all.add(Skyblock.strip(l).trim());
      String now = null, nowTime = null, next = null, nextTime = null;
      for (int i = 0; i < all.size(); i++) {
         java.util.regex.Matcher m = MINING_EVENT.matcher(all.get(i));
         if (!m.find()) continue;
         String name = nice(m.group(1));
         String when = null;
         boolean starts = false;
         for (int j = i; j < Math.min(all.size(), i + 3); j++) {
            java.util.regex.Matcher t = TIME_IN.matcher(all.get(j));
            if (t.find()) {
               when = t.group(2).trim();
               starts = t.group(1).toLowerCase(java.util.Locale.ROOT).startsWith("start");
               break;
            }
         }
         if (starts) {
            if (next == null) { next = name; nextTime = when; }
         } else if (now == null) { now = name; nowTime = when; }
      }
      if (now != null) out.add("§aNow: §b" + now + (nowTime != null ? " §7(ends in §e" + nowTime + "§7)" : ""));
      out.add(next != null ? "§6Next: §b" + next + (nextTime != null ? " §7in §e" + nextTime : "") : "§6Next: §7waiting for the tab list");
      return out;
   }
}
