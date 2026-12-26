package com.fluffyaddons.features.rift;

import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.ui.HudMessage;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.tunnelmaps.Area;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;

/** Rift modules: time left, motes tracker, effigy status, vampire slayer alerts and Rift mob highlight. */
public final class Rift {
   private static final Pattern TIME = Pattern.compile("(?:(\\d+)m\\s*)?(\\d+)s[^\\w]{0,6}Left");
   private static final Pattern MOTES = Pattern.compile("Motes:\\s*([0-9,]+)");
   static int secondsLeft = -1;
   static long timeSeenAt;
   static long motes = -1, motesStart = -1, motesStartAt, motesLastChange;
   static String effigies = "";

   private Rift() {
   }

   static boolean inRift() {
      if (Skyblock.inRift()) return true;
      for (String l : Area.sidebarLines()) {
         String p = Skyblock.strip(l);
         if (p.contains("ф") || p.startsWith("Motes:") || p.contains("Rift Time")) return true;
      }
      return false;
   }

   static String fmt(long n) {
      return String.format(Locale.ROOT, "%,d", n);
   }

   static void ping(String module) {
      ModSounds.play(module, SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 1.0F);
   }

   /** Saved HUD positions and options. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos time = new HudPos(0.45F, 0.08F);
      public HudPos motes = new HudPos(0.01F, 0.40F);
      public HudPos effigies = new HudPos(0.01F, 0.50F);
      public int warnSeconds = 60;
      /** Enigma Souls you collected, as "x:y:z", so they stay hidden after a restart. */
      public java.util.Set<String> souls = new java.util.HashSet<>();

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load("rift", Cfg.class, Cfg::new);
            if (instance.souls == null) instance.souls = new java.util.HashSet<>();
         }
         return instance;
      }

      void save() {
         JsonConfig.save("rift", this);
      }
   }

   private static boolean ticking;

   static void startReader() {
      if (ticking) return;
      ticking = true;
      ChatBus.listen((msg, overlay) -> {
         if (!overlay) return;
         Matcher m = TIME.matcher(PlainText.of(msg));
         if (m.find()) {
            secondsLeft = (m.group(1) == null ? 0 : Integer.parseInt(m.group(1))) * 60 + Integer.parseInt(m.group(2));
            timeSeenAt = System.currentTimeMillis();
         }
      });
      Guard.endTick(mc -> {
         if (mc.player == null || mc.player.tickCount % 20 != 0) return;
         String eff = "";
         for (String raw : Area.sidebarLines()) {
            String l = Skyblock.strip(raw);
            Matcher m = MOTES.matcher(l);
            if (m.find()) {
               long v = Long.parseLong(m.group(1).replace(",", ""));
               if (motesStart < 0) {
                  motesStart = v;
                  motesStartAt = System.currentTimeMillis();
               }
               if (v != motes) motesLastChange = System.currentTimeMillis();
               motes = v;
            }
            Matcher tm = TIME.matcher(l);
            if (tm.find()) {
               secondsLeft = (tm.group(1) == null ? 0 : Integer.parseInt(tm.group(1))) * 60 + Integer.parseInt(tm.group(2));
               timeSeenAt = System.currentTimeMillis();
            }
            if (l.startsWith("Effigies:")) eff = raw.substring(raw.indexOf(':') + 1).trim();
         }
         effigies = eff;
      });
   }

   /** Rift Time: shows the Rift time you have left and warns when it gets low. */
   public static final class Time extends Feature {
      public static final Time INSTANCE = new Time();
      private boolean warned;

      private Time() {
         super("rifttime", "Rift Time", "Shows your Rift time left on screen and warns you when it's running out", Category.RIFT, false);
      }

      @Override
      public net.minecraft.client.gui.screens.Screen createSettingsScreen(net.minecraft.client.gui.screens.Screen parent) {
         return new OptsScreen(parent, this, s -> s.slider("Warn at", 10, 300, 10, () -> Cfg.get().warnSeconds, v -> Cfg.get().warnSeconds = (int)Math.round(v), v -> Math.round(v) + "s left").onSave(() -> Cfg.get().save()).onReset(() -> {Cfg.get().warnSeconds = new Cfg().warnSeconds;}));
      }

      @Override
      public String icon() {
         return "⌛";
      }

      @Override
      public void init() {
         startReader();
         ChatBus.listen((msg, overlay) -> {
            if (!overlay || !this.isEnabled() || secondsLeft < 0) return;
            int warn = Cfg.get().warnSeconds;
            if (secondsLeft <= warn && !this.warned) {
               this.warned = true;
               HudMessage.show("§c§lRift time low! §f" + secondsLeft + "s left", 3000L);
               ping("rifttime");
            } else if (secondsLeft > warn + 5) this.warned = false;
         });
         TextHud.register("Rift Time", "rifttime", () -> Cfg.get().time, new HudPos(0.45F, 0.08F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 60, preview -> {
            int s = preview ? 754 : secondsLeft;
            if (s < 0 || (!preview && (System.currentTimeMillis() - timeSeenAt > 5000L || !inRift()))) return List.of();
            String c = s <= Cfg.get().warnSeconds ? "§c" : s <= 180 ? "§e" : "§a";
            return List.of("§5ф Rift Time: " + c + (s / 60) + "m " + (s % 60) + "s");
         });
      }
   }

   /** Motes Tracker: motes gained this session and per hour. */
   public static final class Motes extends Feature {
      public static final Motes INSTANCE = new Motes();

      private Motes() {
         super("motestracker", "Motes Tracker", "Tracks motes gained this session and per hour in the Rift", Category.RIFT, false);
      }

      @Override
      public String icon() {
         return "✧";
      }

      @Override
      protected void onToggle(boolean enabled) {
         motesStart = -1;
      }

      @Override
      public void init() {
         startReader();
         TextHud.register("Motes Tracker", "motestracker", () -> Cfg.get().motes, new HudPos(0.01F, 0.40F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 60, preview -> {
            if (!preview && (motes < 0 || !inRift())) return List.of();
            long now = preview ? 12345 : motes, gained = preview ? 2400 : motes - motesStart;
            double hours = Math.max(1.0 / 60, (System.currentTimeMillis() - motesStartAt) / 3_600_000.0);
            List<String> l = new ArrayList<>();
            l.add("§dMotes: §f" + fmt(now));
            l.add("§7Gained: §a+" + fmt(gained) + " §7(" + fmt(Math.round(preview ? 9600 : gained / hours)) + "/h)");
            return l;
         });
      }
   }

   /** Effigy Status: the Stillgore Château effigies from the sidebar, big and on screen. */
   public static final class Effigies extends Feature {
      public static final Effigies INSTANCE = new Effigies();

      private Effigies() {
         super("effigystatus", "Effigy Status", "Shows which Blood Effigies are up (red) or down (grey) on screen", Category.RIFT, false);
      }

      @Override
      public String icon() {
         return "⧯";
      }

      @Override
      public void init() {
         startReader();
         TextHud.register("Effigy Status", "effigystatus", () -> Cfg.get().effigies, new HudPos(0.01F, 0.50F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 60, preview -> {
            String e = preview ? "§c⧯§c⧯§7⧯§c⧯§7⧯§c⧯" : effigies;
            if (e.isEmpty() || (!preview && !inRift())) return List.of();
            int up = 0;
            for (int i = 0; i + 2 < e.length(); i++) if (e.startsWith("§c⧯", i)) up++;
            return List.of("§cEffigies: " + e + " §7(" + up + " up)");
         });
      }
   }

   /** Vampire Slayer: alerts for Twinclaws, Mania and when the boss can be staked. */
   public static final class Vampire extends Feature {
      public static final Vampire INSTANCE = new Vampire();
      private long lastStake, lastAlert;

      private Vampire() {
         super("vampirehelper", "Vampire Slayer Helper", "Alerts for Twinclaws and Mania, and when your Bloodfiend can be staked", Category.RIFT, false);
      }

      @Override
      public net.minecraft.client.gui.screens.Screen createSettingsScreen(net.minecraft.client.gui.screens.Screen parent) {
         return new com.fluffyaddons.core.opts.OptsScreen(parent, this, s -> {
         });
      }

      @Override
      public String icon() {
         return "☠";
      }

      /** The owner tag ("Name's SLAYER BOSS") is the armor stand two after the name tag. Unknown owners count as yours. */
      private boolean someoneElses(Minecraft mc, Entity nameTag) {
         Entity tag = mc.level.getEntity(nameTag.getId() + 2);
         String owner = tag == null ? null : com.fluffyaddons.features.slayerbosses.SlayerBosses.ownerOf(tag);
         return owner != null && !owner.equalsIgnoreCase(mc.player.getGameProfile().name());
      }

      private void title(String raw) {
         String t = Skyblock.strip(raw).toUpperCase(Locale.ROOT);
         long now = System.currentTimeMillis();
         if (now - this.lastAlert < 1500L) return;
         if (t.contains("TWINCLAWS")) {
            this.lastAlert = now;
            HudMessage.alert("§c§lTWINCLAWS §f- get away!", 1500L);
            ping("vampirehelper");
         } else if (t.contains("MANIA")) {
            this.lastAlert = now;
            HudMessage.alert("§d§lMANIA §f- look at the blocks!", 1500L);
            ping("vampirehelper");
         }
      }

      @Override
      public void init() {
         PacketHooks.register(packet -> {
            if (!this.isEnabled()) return false;
            if (packet instanceof ClientboundSetTitleTextPacket p) this.title(p.text().getString());
            else if (packet instanceof ClientboundSetSubtitleTextPacket p) this.title(p.text().getString());
            return false;
         });
         Guard.endTick(mc -> {
            if (!this.isEnabled() || mc.player == null || mc.level == null || !inRift() || System.currentTimeMillis() - this.lastStake <= 3000L) return;
            for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(20), x -> x.hasCustomName())) {
               String n = e.getCustomName().getString();
               if (n.contains("Bloodfiend") && n.contains("҉") && System.currentTimeMillis() - this.lastStake > 3000L && !this.someoneElses(mc, e)) {
                  this.lastStake = System.currentTimeMillis();
                  HudMessage.alert("§c§lSTAKE IT! §fUse your Steak Stake", 2000L);
                  ping("vampirehelper");
               }
            }
         });
      }
   }

   /** Rift Mob Highlight: boxes the Rift's hard-to-see targets (Larva, Living Metal, Ichor, Shy crux, Horsezooka...). */
   public static final class Highlight extends Feature {
      public static final Highlight INSTANCE = new Highlight();
      private static final String[] NAMES = {"Larva", "Living Metal", "Ichor", "Bloodfiend", "Shy", "Crux", "Barry", "Timite", "Wilted", "Agaricus", "Berberis", "Odonata", "Leech"};

      private Highlight() {
         super("riftmobhighlight", "Rift Highlight", "Boxes Rift targets through walls: Larva, Living Metal, Ichor, Shy/Crux, Agaricus and more", Category.RIFT, false);
      }

      @Override
      public net.minecraft.client.gui.screens.Screen createSettingsScreen(net.minecraft.client.gui.screens.Screen parent) {
         return new OptsScreen(parent, this, s -> s.color("color", "Box color", 0xFFFF55FF));
      }

      @Override
      public String icon() {
         return "◎";
      }

      @Override
      public void init() {
         Guard.collectSubmits(ctx -> {
            Minecraft mc = Minecraft.getInstance();
            if (!this.isEnabled() || mc.player == null || mc.level == null || !inRift()) return;
            try {
               for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(48), x -> x.hasCustomName())) {
                  String n = PlainText.of(e.getCustomName());
                  for (String k : NAMES) {
                     if (n.contains(k)) {
                        WorldBoxes.outline(ctx, e.getBoundingBox().inflate(0.3, 0, 0.3).expandTowards(0, -2, 0), Palette.argb(Opts.color("riftmobhighlight", "color", 0xFFFF55FF)), 2.0F, true);
                        break;
                     }
                  }
               }
            } catch (Throwable ignored) {
            }
         });
      }
   }
}
