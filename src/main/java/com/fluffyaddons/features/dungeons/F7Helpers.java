package com.fluffyaddons.features.dungeons;

import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.HudMessage;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.F7;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** F7/M7 helpers: wither dragon timers + priority, relics, melody alert, blessing display. */
public final class F7Helpers {
   private F7Helpers() {
   }

   static void ping(String module) {
      ModSounds.play(module, SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 1.0F);
   }

   /** Saved HUD positions and options. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos dragons = new HudPos(0.45F, 0.20F);
      public HudPos blessings = new HudPos(0.01F, 0.30F);
      /** Dragon priority, first = highest. Letters: R O G B P. */
      public String priority = "ROBPG";
      public boolean dragonBoxes = true;
      public boolean dragonTracer = true;
      public boolean dragonTitle = true;
      public boolean melodyParty = true;
      public String melodyMessage = "Melody!";

      static Cfg get() {
         if (instance == null) instance = JsonConfig.load("f7helpers", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         JsonConfig.save("f7helpers", this);
      }
   }

   // ---------------------------------------------------------------- dragons
   /** Each dragon's spawn spot, and the box it has to die in for its statue to break (boxes as in NoammAddons, CC0). */
   enum Drag {
      RED('R', "Red", "§c", 0xFFFF5555, 27, 59, new AABB(14.5, 13, 45.5, 39.5, 28, 70.5)),
      ORANGE('O', "Orange", "§6", 0xFFFFAA00, 85, 56, new AABB(72, 8, 47, 102, 28, 77)),
      GREEN('G', "Green", "§a", 0xFF55FF55, 27, 94, new AABB(7, 8, 80, 37, 28, 110)),
      BLUE('B', "Blue", "§b", 0xFF55FFFF, 84, 94, new AABB(71.5, 16, 82.5, 96.5, 26, 107.5)),
      PURPLE('P', "Purple", "§5", 0xFFAA00AA, 56, 125, new AABB(45.5, 13, 113.5, 68.5, 23, 136.5));

      final char letter;
      final String name, color;
      final int argb, x, z;
      final AABB killBox;

      Drag(char letter, String name, String color, int argb, int x, int z, AABB killBox) {
         this.letter = letter;
         this.name = name;
         this.color = color;
         this.argb = argb;
         this.x = x;
         this.z = z;
         this.killBox = killBox;
      }
   }

   /** Wither Dragons: spawn timers for each dragon in P5 and which one to go for. */
   public static final class Dragons extends Feature {
      public static final Dragons INSTANCE = new Dragons();
      /** dragon -> time (ms) it spawns. */
      final Map<Drag, Long> spawning = new LinkedHashMap<>();
      /** dragon -> entity id, from its spawn until it dies. Guarded by {@link #spawning}. */
      final Map<Drag, Integer> alive = new LinkedHashMap<>();

      private Dragons() {
         super("witherdragons", "Wither Dragons", "M7 P5: boxes the kill area of every spawning and living dragon, with a tracer, big title and spawn timers", Category.DUNGEONS, false);
      }

      @Override
      public net.minecraft.client.gui.screens.Screen createSettingsScreen(net.minecraft.client.gui.screens.Screen parent) {
         return new OptsScreen(parent, this, s -> s
            .toggle("Kill area boxes", () -> Cfg.get().dragonBoxes, v -> Cfg.get().dragonBoxes = v)
            .toggle("Tracer to spawning dragons", () -> Cfg.get().dragonTracer, v -> Cfg.get().dragonTracer = v)
            .toggle("Big spawn title", () -> Cfg.get().dragonTitle, v -> Cfg.get().dragonTitle = v)
            .text("Priority (R O G B P)", "ROBPG", 5, () -> Cfg.get().priority, v -> Cfg.get().priority = v.toUpperCase(java.util.Locale.ROOT))
            .onSave(() -> Cfg.get().save())
            .onReset(() -> {Cfg d = new Cfg(); Cfg.get().priority = d.priority; Cfg.get().dragonBoxes = d.dragonBoxes; Cfg.get().dragonTracer = d.dragonTracer; Cfg.get().dragonTitle = d.dragonTitle;}));
      }

      @Override
      public String icon() {
         return "🐉";
      }

      @Override
      public void init() {
         PacketHooks.register(p -> {
            if (!(p instanceof ClientboundLevelParticlesPacket pk) || !this.isEnabled()) return false;
            if (pk.particle().getType() != ParticleTypes.FLAME || !active()) return false;
            if (pk.y() < 13 || pk.y() > 23) return false;
            for (Drag d : Drag.values()) {
               if (Math.abs(pk.x() - d.x) < 6 && Math.abs(pk.z() - d.z) < 6) {
                  long now = System.currentTimeMillis();
                  synchronized (this.spawning) {
                     if (!this.spawning.containsKey(d) && !this.alive.containsKey(d)) {
                        this.spawning.put(d, now + 5000L);
                        Minecraft.getInstance().execute(this::announce);
                     }
                  }
               }
            }
            return false;
         });
         Guard.endTick(this::tick);
         Guard.collectSubmits(this::draw);
         TextHud.register("Wither Dragons", "witherdragons", () -> Cfg.get().dragons, new HudPos(0.45F, 0.20F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 90, preview -> {
            List<String> out = new ArrayList<>();
            if (preview) {
               out.add("§c Red§f: 3.2s");
               out.add("§5 Purple§f: 4.7s");
               return out;
            }
            long now = System.currentTimeMillis();
            synchronized (this.spawning) {
               for (Map.Entry<Drag, Long> e : this.spawning.entrySet()) {
                  if (e.getValue() < now - 500L) continue;
                  long left = Math.max(0, e.getValue() - now);
                  out.add(e.getKey().color + " " + e.getKey().name + "§f: " + String.format(java.util.Locale.ROOT, "%.1fs", left / 1000.0));
               }
            }
            return out;
         });
      }

      private static boolean active() {
         return Dungeon.master() && F7.phase() == 5;
      }

      private static int rank(Drag d) {
         int r = Cfg.get().priority.toUpperCase(java.util.Locale.ROOT).indexOf(d.letter);
         return r < 0 ? 50 : r;
      }

      /** The spawning dragons, the one to go for first. */
      private List<Drag> byPriority() {
         List<Drag> out;
         synchronized (this.spawning) {
            out = new ArrayList<>(this.spawning.keySet());
         }
         out.sort(java.util.Comparator.comparingInt(Dragons::rank));
         return out;
      }

      private void announce() {
         List<Drag> next = this.byPriority();
         if (next.isEmpty()) return;
         Drag best = next.get(0);
         if (!Cfg.get().dragonTitle) HudMessage.show(best.color + "§l" + best.name.toUpperCase(java.util.Locale.ROOT) + " DRAGON §fspawning!", 2500L);
         ping("witherdragons");
      }

      /** Moves dragons from spawning to alive to gone, and keeps the big title up while any is spawning. */
      private void tick(Minecraft mc) {
         synchronized (this.spawning) {
            if (!this.isEnabled() || mc.level == null || !active()) {
               this.spawning.clear();
               this.alive.clear();
               return;
            }
            long now = System.currentTimeMillis();
            this.alive.values().removeIf(id -> !(mc.level.getEntity(id) instanceof EnderDragon e) || e.isRemoved() || e.getHealth() <= 0.0F);
            if (this.spawning.isEmpty()) return;
            // only look for the new dragon around its spawn time
            if (this.spawning.values().stream().anyMatch(t -> now > t - 1000L)) {
               for (Entity e : mc.level.entitiesForRendering()) {
                  if (!(e instanceof EnderDragon dragon) || dragon.getHealth() <= 0.0F || this.alive.containsValue(e.getId())) continue;
                  for (Map.Entry<Drag, Long> s : this.spawning.entrySet()) {
                     Drag d = s.getKey();
                     if (now > s.getValue() - 1000L && Math.abs(e.getX() - d.x) < 12 && Math.abs(e.getZ() - d.z) < 12) {
                        this.alive.put(d, e.getId());
                        this.spawning.remove(d);
                        break;
                     }
                  }
               }
            }
            // never showed up
            this.spawning.values().removeIf(t -> t < now - 3000L);
         }
         if (Cfg.get().dragonTitle) this.title(mc);
      }

      private void title(Minecraft mc) {
         long now = System.currentTimeMillis();
         StringBuilder names = new StringBuilder(), times = new StringBuilder();
         for (Drag d : this.byPriority()) {
            long at;
            synchronized (this.spawning) {
               at = this.spawning.getOrDefault(d, 0L);
            }
            if (at < now) continue;
            if (!names.isEmpty()) {
               names.append(" §7+ ");
               times.append("   ");
            }
            names.append(d.color).append("§l").append(d.name.toUpperCase(java.util.Locale.ROOT));
            times.append(d.color).append(d.name).append(" §f").append(String.format(java.util.Locale.ROOT, "%.1fs", (at - now) / 1000.0));
         }
         if (names.isEmpty()) return;
         // renewed every tick, so it goes away on its own once the dragon is out
         mc.gui.hud.setTimes(0, 5, 0);
         mc.gui.hud.setSubtitle(Component.literal(times.toString()));
         mc.gui.hud.setTitle(Component.literal(names.toString()));
      }

      private void draw(LevelRenderContext ctx) {
         if (!this.isEnabled() || !active()) return;
         Minecraft mc = Minecraft.getInstance();
         Cfg c = Cfg.get();
         if (mc.player == null || !c.dragonBoxes && !c.dragonTracer) return;
         synchronized (this.spawning) {
            if (c.dragonBoxes) {
               for (Drag d : this.spawning.keySet()) WorldBoxes.outline(ctx, d.killBox, d.argb, 3.0F, true);
               for (Drag d : this.alive.keySet()) WorldBoxes.outline(ctx, d.killBox, d.argb, 3.0F, true);
            }
            if (c.dragonTracer && !this.spawning.isEmpty()) {
               float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
               // start just ahead of the eye, or the line is edge-on and can't be seen
               Vec3 from = mc.player.getEyePosition(pt).add(mc.player.getViewVector(pt));
               for (Drag d : this.spawning.keySet()) WorldBoxes.line(ctx, from, new Vec3(d.x, 19, d.z), d.argb, 2.5F, true);
            }
         }
      }
   }

   // ---------------------------------------------------------------- relics
   enum Relic {
      GREEN("Green", 0xFF55FF55, new Vec3(20.5, 6.5, 94.5), new Vec3(49, 7, 44)),
      RED("Red", 0xFFFF5555, new Vec3(22.5, 6.5, 59.5), new Vec3(51, 7, 42)),
      PURPLE("Purple", 0xFFAA00AA, new Vec3(56.5, 8.5, 132.5), new Vec3(54, 7, 41)),
      ORANGE("Orange", 0xFFFFAA00, new Vec3(90.5, 6.5, 56.5), new Vec3(57, 7, 42)),
      BLUE("Blue", 0xFF55FFFF, new Vec3(91.5, 6.5, 94.5), new Vec3(59, 7, 44));

      final String name;
      final int color;
      final Vec3 spawn, cauldron;

      Relic(String name, int color, Vec3 spawn, Vec3 cauldron) {
         this.name = name;
         this.color = color;
         this.spawn = spawn;
         this.cauldron = cauldron;
      }
   }

   /** Relics: shows relic spots in M7 P5 and points to the right cauldron while you hold one, with a place timer. */
   public static final class Relics extends Feature {
      public static final Relics INSTANCE = new Relics();
      private Relic held;
      private long pickedAt;

      private Relics() {
         super("relics", "Relics Helper", "M7 P5: marks relic spots, draws a line to the right cauldron while you hold a relic and times your place", Category.DUNGEONS, false);
      }

      @Override
      public String icon() {
         return "✦";
      }

      private static boolean active() {
         return Dungeon.master() && F7.phase() == 5;
      }

      @Override
      public void init() {
         Guard.endTick(mc -> {
            if (!this.isEnabled() || mc.player == null || !active()) {
               this.held = null;
               return;
            }
            Relic now = null;
            ItemStack st = mc.player.getMainHandItem();
            String name = st.isEmpty() ? "" : Skyblock.strip(st.getHoverName().getString());
            for (int i = 0; i < 9 && now == null; i++) {
               String n = Skyblock.strip(mc.player.getInventory().getItem(i).getHoverName().getString());
               if (n.contains("Corrupted") && n.contains("Relic")) name = n;
               for (Relic r : Relic.values()) if (name.contains("Corrupted " + r.name + " Relic")) now = r;
            }
            if (now != null && this.held == null) this.pickedAt = System.currentTimeMillis();
            if (now == null && this.held != null) {
               Chat.mod("§f" + this.held.name + " relic placed in §a" + String.format(java.util.Locale.ROOT, "%.2fs", (System.currentTimeMillis() - this.pickedAt) / 1000.0));
            }
            this.held = now;
         });
         Guard.collectSubmits(ctx -> {
            if (!this.isEnabled() || !active()) return;
            try {
               Minecraft mc = Minecraft.getInstance();
               if (mc.player == null) return;
               if (this.held == null) {
                  for (Relic r : Relic.values()) {
                     WorldBoxes.outline(ctx, new AABB(r.spawn.subtract(0.5, 0.5, 0.5), r.spawn.add(0.5, 1.5, 0.5)), r.color, 2.0F, true);
                  }
               } else {
                  Vec3 c = this.held.cauldron;
                  AABB box = new AABB(c.x, c.y, c.z, c.x + 1, c.y + 1, c.z + 1);
                  WorldBoxes.outline(ctx, box, this.held.color, 3.0F, true);
                  float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
                  WorldBoxes.line(ctx, mc.player.getEyePosition(pt), box.getCenter(), this.held.color, 2.0F, true);
               }
            } catch (Throwable ignored) {
            }
         });
      }
   }

   // ---------------------------------------------------------------- melody
   /** Melody Alert: tells your party when you open Melody, and shows a big alert when a teammate has it. */
   public static final class Melody extends Feature {
      public static final Melody INSTANCE = new Melody();
      private boolean open;

      private Melody() {
         super("melodyalert", "Melody Alert", "Sends a party message when you get the Melody terminal and alerts you when a teammate does", Category.DUNGEONS, false);
      }

      @Override
      public net.minecraft.client.gui.screens.Screen createSettingsScreen(net.minecraft.client.gui.screens.Screen parent) {
         return new OptsScreen(parent, this, s -> s.toggle("Tell your party", () -> Cfg.get().melodyParty, v -> Cfg.get().melodyParty = v).text("Party message", "Melody!", 64, () -> Cfg.get().melodyMessage, v -> Cfg.get().melodyMessage = v).onSave(() -> Cfg.get().save()).onReset(() -> {Cfg d = new Cfg(); Cfg.get().melodyParty = d.melodyParty; Cfg.get().melodyMessage = d.melodyMessage;}));
      }

      @Override
      public String icon() {
         return "♪";
      }

      @Override
      public void init() {
         Guard.endTick(mc -> {
            boolean now = this.isEnabled() && mc.gui.screen() != null && mc.gui.screen().getTitle().getString().contains("Click the button on time!");
            if (now && !this.open && Cfg.get().melodyParty && Dungeon.inDungeon()) Chat.command("pc " + Cfg.get().melodyMessage);
            this.open = now;
         });
         ChatBus.listen((msg, overlay) -> {
            if (overlay || !this.isEnabled() || !Dungeon.inDungeon()) return;
            String s = PlainText.of(msg);
            if (!s.startsWith("Party >")) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && s.contains(mc.player.getGameProfile().name() + ":")) return;
            if (s.toLowerCase(java.util.Locale.ROOT).contains("melody")) {
               HudMessage.show("§d§lMELODY! §f" + s.substring(7).split(":")[0].trim(), 2500L);
               ping("melodyalert");
            }
         });
      }
   }

   // ---------------------------------------------------------------- blessings
   /** Blessing Display: totals the dungeon blessings your team has found. */
   public static final class Blessings extends Feature {
      public static final Blessings INSTANCE = new Blessings();
      private static final Pattern P = Pattern.compile("Blessing of (Power|Life|Wisdom|Stone|Time) ([IVX]+)");
      private final Map<String, Integer> totals = new LinkedHashMap<>();
      private Object level;

      private Blessings() {
         super("blessings", "Blessing Display", "Shows the total Power, Life, Wisdom, Stone and Time blessings found this run", Category.DUNGEONS, false);
      }

      @Override
      public String icon() {
         return "✚";
      }

      static int roman(String r) {
         int n = 0, prev = 0;
         for (int i = r.length() - 1; i >= 0; i--) {
            int v = switch (r.charAt(i)) {
               case 'I' -> 1;
               case 'V' -> 5;
               case 'X' -> 10;
               default -> 0;
            };
            n += v < prev ? -v : v;
            prev = Math.max(prev, v);
         }
         return n;
      }

      @Override
      public void init() {
         ChatBus.listen((msg, overlay) -> {
            if (overlay || !this.isEnabled()) return;
            String s = PlainText.of(msg);
            if (!s.contains("DUNGEON BUFF!")) return;
            Matcher m = P.matcher(s);
            if (m.find()) this.totals.merge(m.group(1), roman(m.group(2)), Integer::sum);
         });
         Guard.endTick(mc -> {
            if (mc.level == null || mc.level != this.level) this.totals.clear();
            this.level = mc.level;
         });
         TextHud.register("Blessings", "blessings", () -> Cfg.get().blessings, new HudPos(0.01F, 0.30F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 90, preview -> {
            List<String> out = new ArrayList<>();
            if (preview) return List.of("§6Blessings", "§cPower §f5", "§aLife §f3", "§bWisdom §f2");
            if (!Dungeon.inDungeon() || this.totals.isEmpty()) return out;
            out.add("§6Blessings");
            String[][] cols = {{"Power", "§c"}, {"Life", "§a"}, {"Wisdom", "§b"}, {"Stone", "§7"}, {"Time", "§e"}};
            for (String[] c : cols) {
               Integer v = this.totals.get(c[0]);
               if (v != null) out.add(c[1] + c[0] + " §f" + v);
            }
            return out;
         });
      }
   }
}
