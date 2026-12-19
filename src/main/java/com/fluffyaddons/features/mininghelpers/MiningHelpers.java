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
         super("miningevents", "Mining Event Display", "Mining calendar: the running mining event and the next one (2x Powder, Gourmand, Raffle...) with how long until it starts, from the shared mining event schedule. Shows anywhere in SkyBlock", Category.MINING, false);
      }

      @Override
      public String icon() {
         return "★";
      }

      @Override
      public void init() {
         TextHud.register("Mining Events", "miningevents", () -> Cfg.get().events, new HudPos(0.01F, 0.55F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 140, preview -> {
            List<String> out = miningEventLines();
            if (preview) return List.of("§aNow §7(Mines): §bRaffle §7ends in §e3m 10s", "§6Next §7(Hollows): §b2x Powder §7in §e12m 30s");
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

   // ---- shared mining event schedule (crowd-sourced; same source SkyHanni uses) ----
   private static volatile com.google.gson.JsonObject schedule;
   private static volatile long fetchedAt, lastTry;

   private static void fetch() {
      long now = System.currentTimeMillis();
      if (now - lastTry < 60_000L) return;
      lastTry = now;
      var req = java.net.http.HttpRequest.newBuilder(java.net.URI.create("https://api.soopy.dev/skyblock/chevents/get"))
         .timeout(java.time.Duration.ofSeconds(10)).header("User-Agent", "Fluffy-Addons").GET().build();
      com.fluffyaddons.core.util.Http.CLIENT.sendAsync(req, java.net.http.HttpResponse.BodyHandlers.ofString()).thenAccept(r -> {
         try {
            var o = com.google.gson.JsonParser.parseString(r.body()).getAsJsonObject();
            if (o.get("success").getAsBoolean()) {
               schedule = o.getAsJsonObject("data");
               fetchedAt = System.currentTimeMillis();
            }
         } catch (Throwable ignored) {
         }
      });
   }

   private static String nice(String id) {
      return switch (id) {
         case "DOUBLE_POWDER" -> "2x Powder";
         case "MITHRIL_GOURMAND" -> "Mithril Gourmand";
         case "GONE_WITH_THE_WIND" -> "Gone with the Wind";
         case "GOBLIN_RAID" -> "Goblin Raid";
         case "BETTER_TOGETHER" -> "Better Together";
         case "RAFFLE" -> "Raffle";
         default -> id.replace('_', ' ');
      };
   }

   private static String island(String id) {
      return switch (id) {
         case "DWARVEN_MINES" -> "Mines";
         case "CRYSTAL_HOLLOWS" -> "Hollows";
         case "MINESHAFT" -> "Mineshaft";
         default -> id;
      };
   }

   private static String dur(long ms) {
      long s = Math.max(0, ms / 1000);
      return s >= 3600 ? s / 3600 + "h " + (s % 3600) / 60 + "m" : s / 60 + "m " + s % 60 + "s";
   }

   /** The running mining events and the next one on each island, from the shared schedule. Shown anywhere in SkyBlock. */
   static List<String> miningEventLines() {
      List<String> out = new ArrayList<>();
      if (!Skyblock.inSkyblock()) return out;
      fetch();
      var d = schedule;
      if (d == null) return List.of("§6Mining Events: §7loading...");
      long now = System.currentTimeMillis();
      // server time offset: data times are server ms; shift by how long ago we fetched
      double base = d.has("curr_time") ? d.get("curr_time").getAsDouble() + (now - fetchedAt) : now;
      var running = d.getAsJsonObject("running_events");
      for (String isl : running.keySet()) {
         for (var e : running.getAsJsonArray(isl)) {
            var o = e.getAsJsonObject();
            long left = (long)(o.get("ends_at").getAsDouble() - base);
            if (left > 0) out.add("§aNow §7(" + island(isl) + "): §b" + nice(o.get("event").getAsString()) + " §7ends in §e" + dur(left));
         }
      }
      String best = null;
      double bestAt = Double.MAX_VALUE;
      var datas = d.getAsJsonObject("event_datas");
      for (String isl : datas.keySet()) {
         var evs = datas.getAsJsonObject(isl);
         for (String ev : evs.keySet()) {
            double at = evs.getAsJsonObject(ev).get("starts_at_min").getAsDouble();
            if (at > base && at < bestAt) {
               bestAt = at;
               best = "§6Next §7(" + island(isl) + "): §b" + nice(ev) + " §7in §e" + dur((long)(at - base));
            }
         }
      }
      out.add(best != null ? best : "§6Next: §7no upcoming event reported yet");
      return out;
   }
}
