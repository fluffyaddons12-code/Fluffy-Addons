package com.fluffyaddons.features.powder;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

/** Reads the three powders from the tab list. Shared by Powder Display and Powder Tracker. */
public final class Powder {
   static final String[] KINDS = {"Mithril", "Gemstone", "Glacite"};
   static final String[] COLORS = {"§2", "§d", "§b"};
   private static final Pattern LINE = Pattern.compile("(Mithril|Gemstone|Glacite)(?: Powder)?:\\s*([0-9,]+)");
   static final Map<String, Long> now = new LinkedHashMap<>();
   static final Map<String, Long> start = new LinkedHashMap<>();
   static long startAt;
   static long lastChange;
   static long activeMs;

   private Powder() {
   }

   /** Saved HUD positions. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos display = new HudPos(0.01F, 0.40F);
      public HudPos tracker = new HudPos(0.01F, 0.50F);
      /** Powder already spent in the HOTM tree, learned from the /hotm menu's Reset item. */
      public Map<String, Long> spent = new LinkedHashMap<>();

      static Cfg get() {
         if (instance == null) instance = com.fluffyaddons.core.JsonConfig.load("powder", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         com.fluffyaddons.core.JsonConfig.save("powder", this);
      }
   }

   /** Total powder to max every HOTM perk of that powder: sum over levels 2..max of (level+1)^exp per perk, same formulas as SkyHanni HotmData. */
   static final long[] MAX = {12_658_220L, 31_150_666L, 34_479_533L};
   private static final Pattern RESET = Pattern.compile("([0-9,]+)\\s*(Mithril|Gemstone|Glacite) Powder");

   static String compact(long n) {
      if (n >= 1_000_000_000L) return String.format(java.util.Locale.ROOT, "%.1fB", n / 1e9);
      if (n >= 1_000_000L) return String.format(java.util.Locale.ROOT, "%.1fM", n / 1e6);
      if (n >= 1_000L) return String.format(java.util.Locale.ROOT, "%.1fk", n / 1e3);
      return Long.toString(n);
   }

   /** Reads spent powder from the /hotm menu's "Reset Heart of the Mountain" item lore. */
   static void readHotm(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> cs) {
      if (!cs.getTitle().getString().contains("Heart of the Mountain")) return;
      for (var slot : cs.getMenu().slots) {
         var st = slot.getItem();
         if (st.isEmpty() || !Skyblock.strip(st.getHoverName().getString()).contains("Reset")) continue;
         Map<String, Long> found = new LinkedHashMap<>();
         for (String l : com.fluffyaddons.core.util.ItemData.lore(st)) {
            Matcher m = RESET.matcher(Skyblock.strip(l));
            if (m.find()) found.put(m.group(2), Long.parseLong(m.group(1).replace(",", "")));
         }
         if (!found.isEmpty() && !found.equals(Cfg.get().spent)) {
            Cfg.get().spent = found;
            Cfg.get().save();
         }
      }
   }

   static String fmt(long n) {
      return String.format(java.util.Locale.ROOT, "%,d", n);
   }

   static void read(Minecraft mc) {
      if (mc.getConnection() == null) return;
      for (String line : com.fluffyaddons.core.util.TabLines.lines()) {
         Matcher m = LINE.matcher(Skyblock.strip(line).trim());
         if (!m.find()) continue;
         long v = Long.parseLong(m.group(2).replace(",", ""));
         Long old = now.put(m.group(1), v);
         if (!start.containsKey(m.group(1))) {
            start.put(m.group(1), v);
            if (startAt == 0) startAt = System.currentTimeMillis();
         }
         // Spent some (or switched profile): move the start along, so only gains count.
         if (old != null && v < old) {
            start.merge(m.group(1), v - old, Long::sum);
         } else if (old != null && old.longValue() != v) {
            long t = System.currentTimeMillis();
            // Only time between gains less than a minute apart counts towards the hourly rate (AFK pauses it).
            if (lastChange > 0 && t - lastChange < 60_000L) activeMs += t - lastChange;
            lastChange = t;
         }
      }
   }

   /** Powder Display: your current Mithril, Gemstone and Glacite powder. */
   public static final class Display extends Feature {
      public static final Display INSTANCE = new Display();

      private Display() {
         super("powderdisplay", "Powder Display", "Shows your Mithril, Gemstone and Glacite powder on screen", Category.MINING, false);
      }

      @Override
      public String icon() {
         return "⛏";
      }

      @Override
      public net.minecraft.client.gui.screens.Screen createSettingsScreen(net.minecraft.client.gui.screens.Screen parent) {
         return new com.fluffyaddons.core.opts.OptsScreen(parent, this, s -> s.toggle("tomax", "Show To Max (open /hotm once)", false));
      }

      @Override
      public void init() {
         Guard.endTick(mc -> {
            if ((this.isEnabled() || Tracker.INSTANCE.isEnabled()) && mc.player != null && mc.player.tickCount % 20 == 0) read(mc);
         });
         net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> cs)
               net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterTick(screen).register(sc -> {
                  if (this.isEnabled()) readHotm(cs);
               });
         });
         TextHud.register("Powder Display", "powderdisplay", () -> Cfg.get().display, new HudPos(0.01F, 0.40F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 60, preview -> {
            List<String> l = new ArrayList<>();
            if (!preview && !Skyblock.inMining()) return l;
            if (!preview && now.isEmpty()) return List.of("§7Powder: §eturn on the Powders tab widget");
            for (int i = 0; i < KINDS.length; i++) {
               Long v = preview ? Long.valueOf(123456L * (i + 1)) : now.get(KINDS[i]);
               if (v != null) l.add(COLORS[i] + KINDS[i] + ": §f" + fmt(v));
               if (v != null && com.fluffyaddons.core.opts.Opts.b("powderdisplay", "tomax", false)) {
                  Long sp = preview ? Long.valueOf(1_000_000L) : Cfg.get().spent.get(KINDS[i]);
                  if (sp == null) l.add("§7  To Max: §eopen /hotm");
                  else l.add("§7  To Max: §e" + compact(Math.max(0, MAX[i] - sp - v)));
               }
            }
            return l;
         });
      }
   }

   /** Powder Tracker: powder gained this session and per hour (pauses after 2 idle minutes). */
   public static final class Tracker extends Feature {
      public static final Tracker INSTANCE = new Tracker();

      private Tracker() {
         super("powdertracker", "Powder Tracker", "Powder gained this session and per hour. Shows only while you gain powder, hides after 1 minute AFK (keeps the data) and pauses the hourly rate until you gain again", Category.MINING, false);
      }

      @Override
      public String icon() {
         return "⌚";
      }

      @Override
      protected void onToggle(boolean enabled) {
         start.clear();
         startAt = 0;
         activeMs = 0;
         lastChange = 0;
      }

      @Override
      public void init() {
         TextHud.register("Powder Tracker", "powdertracker", () -> Cfg.get().tracker, new HudPos(0.01F, 0.50F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 60, preview -> {
            List<String> l = new ArrayList<>();
            if (!preview && (!Skyblock.inMining() || start.isEmpty() || lastChange == 0 || System.currentTimeMillis() - lastChange > 60_000L)) return l;
            l.add("§6Powder gained");
            double hours = Math.max(1.0 / 60, activeMs / 3_600_000.0);
            for (int i = 0; i < KINDS.length; i++) {
               long gained;
               if (preview) gained = 5000L * (i + 1);
               else {
                  Long a = start.get(KINDS[i]), b = now.get(KINDS[i]);
                  if (a == null || b == null) continue;
                  gained = b - a;
               }
               l.add(COLORS[i] + KINDS[i] + ": §f+" + fmt(gained) + " §7(" + fmt(Math.round(preview ? gained * 3 : gained / hours)) + "/h)");
            }
            return l;
         });
      }
   }
}
