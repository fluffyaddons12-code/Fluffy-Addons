package com.fluffyaddons.features.fishing;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.features.diana.DianaSounds;
import com.fluffyaddons.features.diana.PanelHud;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.sniffer.Sniffer;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.entity.player.Player;

/** Sea Creature Health and Sea Creature Glow. Both work from the name tags {@link Fishing} reads. */
public final class SeaCreatureView {
   private static final Set<String> EXTRA = Set.of("Jawbus Follower", "Wiki Tiki Laser Totem", "Flipflopper", "Seashine");

   private SeaCreatureView() {
   }

   private static boolean wanted(String id, String name) {
      Fishing.Creature c = Fishing.creature(name);
      return c == null ? EXTRA.contains(name) && Opts.b(id, "extra", true) : c.rare() ? Opts.b(id, "rare", true) : Opts.b(id, "common", false);
   }

   private static String color(String name) {
      Fishing.Creature c = Fishing.creature(name);
      return c != null ? "§" + c.color() : name.equals("Jawbus Follower") || name.equals("Wiki Tiki Laser Totem") ? "§c" : "§b";
   }

   private static void kinds(OptsScreen s) {
      s.toggle("rare", "Rare sea creatures", true)
         .toggle("extra", "Their helpers (Jawbus Follower, Laser Totem...)", true)
         .toggle("common", "All other sea creatures", false);
   }

   // ---------------------------------------------------------------- health

   /** Sea Creature Health: the health of the ones close enough for loot share, lowest first. */
   public static final class Health extends Feature {
      public static final Health INSTANCE = new Health();
      private static final String ID = "seacreaturehealth";
      /** Loot share reaches this far. */
      private static final double RANGE = 30.0;
      private static final int IMMUNE_TICKS = 100;
      /** When each mob was first seen, by entity id: one that only came into view isn't fresh. */
      private final Map<Integer, Long> seen = new HashMap<>();
      private Set<Integer> shownIds = new HashSet<>();

      private Health() {
         super(ID, "Sea Creature Health", "Shows the health of rare sea creatures within loot share range, and how long a new one can't be damaged", Category.FISHING, false);
      }

      @Override
      public String icon() {
         return "❤";
      }

      @Override
      public int iconColor() {
         return 0xFFFF5B6B;
      }

      @Override
      public void init() {
         Fishing.use(this, true);
         Fishing.WORLD_CHANGES.add(() -> {
            this.seen.clear();
            this.shownIds.clear();
         });
         PanelHud.register(this, "Sea Creature Health", ID, -4, 110, 0xFFFF5B6B, Fishing::here, this::panel);
      }

      private PanelHud.Panel panel(boolean preview) {
         PanelHud.Panel p = new PanelHud.Panel("Sea Creatures");
         if (preview) return p.row("§dLord Jawbus", "§a71M§f/§a100M§c❤").row("§6Thunder", "§e9.2M§f/§a35M§c❤", "§c3s immune");
         Minecraft mc = Minecraft.getInstance();
         if (mc.player == null || mc.level == null) return null;
         List<Fishing.Tag> near = new ArrayList<>();
         for (Fishing.Tag t : Fishing.tags()) {
            // The Reindrake flies far around its spot.
            if (!t.hpText().isEmpty() && wanted(ID, t.name()) && (t.name().equals("Reindrake") || t.stand().distanceToSqr(mc.player) <= RANGE * RANGE)) near.add(t);
         }
         if (near.isEmpty()) {
            this.shownIds.clear();
            return null;
         }
         near.sort(Comparator.comparingDouble(Fishing.Tag::hp));
         long now = Fishing.now();
         Set<Integer> ids = new HashSet<>();
         boolean fresh = false;
         int max = Opts.i(ID, "lines", 6);
         for (Fishing.Tag t : near) {
            int id = t.stand().getId() - 1;
            ids.add(id);
            fresh |= !this.shownIds.contains(id) && !this.seen.containsKey(id);
            long first = this.seen.computeIfAbsent(id, k -> now);
            if (max-- <= 0) continue;
            String extra = null;
            Entity mob = mc.level.getEntity(id);
            Fishing.Creature c = Fishing.creature(t.name());
            if (c != null && c.immune() && mob != null && mob.tickCount < IMMUNE_TICKS && now - first < IMMUNE_TICKS * 50L) {
               extra = "§c" + (int)Math.ceil((IMMUNE_TICKS - mob.tickCount) / 20.0) + "s immune";
            } else if (t.name().equals("Nessie") && mob instanceof Sniffer n && n.getScale() != 2.0F && t.hp() == t.max() * 0.5) {
               extra = "§cimmune";
            } else if (t.shuriken()) {
               extra = "§bShuriken";
            }
            p.row((t.corrupted() ? "§5Corrupted " : "") + color(t.name()) + t.name(), t.hpText(), extra);
         }
         this.shownIds = ids;
         if (this.seen.size() > 500) this.seen.keySet().retainAll(ids);
         if (fresh && Opts.b(ID, "new", false)) DianaSounds.play(ID, "sound", DianaSounds.PLING, 1.4);
         return p;
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, s -> {
            PanelHud.options(s, ID, 0xFFFF5B6B);
            kinds(s);
            s.slider("lines", "Lines", 1, 20, 1, 6, v -> String.valueOf(Math.round(v)))
               .toggle("new", "Sound for a new one", false);
            DianaSounds.options(s, ID, "sound", "Sound", DianaSounds.PLING, 1.4);
         });
      }
   }

   // ---------------------------------------------------------------- glow

   /** Sea Creature Glow: an outline in the rarity colour. */
   public static final class Glow extends Feature {
      public static final Glow INSTANCE = new Glow();
      private static final String ID = "seacreatureglow";
      private static final Map<String, Integer> RGB = Map.of("f", 0xFFFFFF, "a", 0x55FF55, "9", 0x5555FF, "5", 0xAA00AA, "6", 0xFFAA00, "d", 0xFF55FF, "b", 0x55FFFF, "c", 0xFF5555);
      private static volatile Map<Integer, Integer> glowing = Map.of();
      private List<Fishing.Tag> last = List.of();

      private Glow() {
         super(ID, "Sea Creature Glow", "Gives rare sea creatures an outline in their rarity colour so you find them in a crowd", Category.FISHING, false);
      }

      @Override
      public String icon() {
         return "✦";
      }

      @Override
      public void init() {
         Fishing.use(this, true);
         net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            List<Fishing.Tag> tags = this.isEnabled() && mc.level != null ? Fishing.tags() : List.of();
            // A new list only comes with each scan, four times a second.
            if (tags == this.last) return;
            this.last = tags;
            if (tags.isEmpty()) {
               glowing = Map.of();
               return;
            }
            Map<Integer, Integer> out = new HashMap<>();
            for (Fishing.Tag t : tags) if (wanted(ID, t.name())) this.mark(mc, t, out);
            glowing = out;
         });
      }

      /** RGB, or -1. Called for every entity. */
      public static int glowColor(Entity e) {
         Map<Integer, Integer> m = glowing;
         if (m.isEmpty()) return -1;
         Integer c = m.get(e.getId());
         return c == null ? -1 : c;
      }

      /** The mob's entity id is a fixed step below its name tag's. */
      private static int step(String name) {
         return switch (name) {
            case "Werewolf", "Puddle Jumper" -> 2;
            case "Fire Eel" -> 11;
            case "Drowned Captain" -> 6;
            case "Reindrake" -> 8;
            case "Titanoboa" -> 43;
            default -> 1;
         };
      }

      private void mark(Minecraft mc, Fishing.Tag t, Map<Integer, Integer> out) {
         int tag = t.stand().getId();
         Entity mob = mc.level.getEntity(tag - step(t.name()));
         // A Fire Eel made into a Jawbus Follower: its tail carries the tag, the head is further down.
         if (t.name().equals("Jawbus Follower") && mob instanceof Slime s && s.getType() == net.minecraft.world.entity.EntityTypes.SLIME) mob = mc.level.getEntity(tag - 11);
         if (!(mob instanceof LivingEntity) && !(mob instanceof Display.ItemDisplay)) return;
         if (mob instanceof LivingEntity l && !l.isAlive() || mob instanceof Player && real(mob)) return;
         int rgb = RGB.getOrDefault(color(t.name()).substring(1), 0x55FFFF);
         out.put(mob.getId(), rgb);
         if (mob.getVehicle() instanceof LivingEntity v) out.put(v.getId(), rgb);
         if (mob.getFirstPassenger() instanceof LivingEntity r && !real(r)) out.put(r.getId(), rgb);
         if (t.name().equals("Wiki Tiki")) for (int i = 3; i <= 7; i += 2) more(mc, tag - i, rgb, out);
         else if (t.name().equals("Magma Pillar")) for (int i = 2; i <= 9; i++) more(mc, tag - i, rgb, out);
      }

      private static void more(Minecraft mc, int id, int rgb, Map<Integer, Integer> out) {
         if (mc.level.getEntity(id) instanceof LivingEntity e && !real(e)) out.put(id, rgb);
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, SeaCreatureView::kinds);
      }
   }

   /** A real player's id is a version 4 one (1 for some); Hypixel's fake players use version 2. */
   static boolean real(Entity e) {
      return e instanceof Player && (e.getUUID().version() == 4 || e.getUUID().version() == 1);
   }
}
