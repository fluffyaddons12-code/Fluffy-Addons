package com.fluffyaddons.features.fishing;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.MaterialBaker;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.block.state.BlockState;

/** What you see and hear while fishing: Fishing Declutter (players and sounds in the way) and Lava to Water. */
public final class FishingView {
   private FishingView() {
   }

   // ---------------------------------------------------------------- declutter

   /** Fishing Declutter: hides players around your bobber and Tadgang tags, and mutes a few loud sounds. */
   public static final class Declutter extends Feature {
      public static final Declutter INSTANCE = new Declutter();
      private static final String ID = "fishingdeclutter";
      private static final Map<UUID, Long> HIDDEN = new HashMap<>();
      /** Read by the packet thread. */
      private static volatile boolean jade;
      private static volatile boolean gifts;
      private static volatile boolean dolphin;
      private static boolean tadgang;

      private Declutter() {
         super(ID, "Fishing Declutter", "Hides players standing around your bobber and Tadgang name tags, and mutes Jade Dragon, Reindrake gift and dolphin sounds", Category.FISHING, false);
      }

      @Override
      public String icon() {
         return "◌";
      }

      @Override
      public void init() {
         Fishing.use(this, false);
         ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!this.isEnabled() || !Fishing.here() || mc.player == null || mc.level == null) {
               if (jade || gifts || dolphin || tadgang || !HIDDEN.isEmpty()) {
                  jade = gifts = dolphin = tadgang = false;
                  HIDDEN.clear();
               }
               return;
            }
            if (mc.player.tickCount % 20 == 0) {
               jade = Opts.b(ID, "jade", true) && (Fishing.area().contains("Dragon's Lair") || Fishing.area().contains("Murkwater Depths"));
               gifts = Opts.b(ID, "gifts", true) && Fishing.on("Jerry's Workshop");
               dolphin = Opts.b(ID, "dolphin", false);
               tadgang = Opts.b(ID, "tadgang", true) && Fishing.moonglade();
            }
            hidePlayers(mc);
         });
         PacketHooks.register(p -> {
            if (!(p instanceof ClientboundSoundPacket s) || !jade && !gifts && !dolphin) return false;
            String id = s.getSound().value().location().getPath();
            return jade && id.startsWith("entity.ender_dragon.")
               || gifts && s.getVolume() == 0.5F && id.equals("item.totem.use")
               || dolphin && s.getPitch() >= 1.5F && s.getPitch() <= 2.0F && id.equals("entity.parrot.ambient");
         });
      }

      private static void hidePlayers(Minecraft mc) {
         long now = Fishing.now();
         if (!HIDDEN.isEmpty()) HIDDEN.values().removeIf(t -> now >= t);
         FishingHook h = mc.player.fishing;
         if (h == null || !Opts.b(ID, "players", true)) return;
         double range = Opts.n(ID, "range", 5);
         // Kept hidden a moment longer, so they don't flash while you cast again.
         long until = now + Math.max(100L, (long)(Opts.n(ID, "delay", 2) * 1000));
         for (Player p : mc.level.players()) {
            if (p != mc.player && p.distanceToSqr(h) <= range * range && SeaCreatureView.real(p)) HIDDEN.put(p.getUUID(), until);
         }
      }

      /** Called for every entity before it is drawn. */
      public static boolean hides(Entity e) {
         if (!HIDDEN.isEmpty() && e instanceof Player) return HIDDEN.containsKey(e.getUUID());
         if (!tadgang || !(e instanceof ArmorStand) || !e.hasCustomName()) return false;
         String n = PlainText.of(e.getCustomName());
         return n.startsWith("[Lv1]") && n.contains("Tadgang");
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, s -> s
            .toggle("players", "Hide players near your bobber", true)
            .slider("range", "Hide within", 1, 20, 1, 5, v -> Math.round(v) + " blocks")
            .slider("delay", "Show again after", 0, 10, 0.5, 2, v -> v + "s")
            .toggle("tadgang", "Hide Tadgang name tags", true)
            .header("Mute")
            .toggle("jade", "Jade Dragon", true)
            .toggle("gifts", "Reindrake gifts", true)
            .toggle("dolphin", "Dolphin pet stun", false));
      }
   }

   // ---------------------------------------------------------------- lava

   /** Lava to Water: draws lava as water in the Crimson Isle and Crystal Hollows. Only the look changes. */
   public static final class Lava extends Feature {
      public static final Lava INSTANCE = new Lava();
      private static final String ID = "lavatowater";
      private static volatile boolean active;
      private static volatile boolean tint;
      private static volatile int tintColor = 0x3F76E4;
      private static volatile FluidModel model;
      private int seen;

      private Lava() {
         super(ID, "Lava to Water", "Makes lava look like see-through water in the Crimson Isle and Crystal Hollows, with a colour of your choice", Category.FISHING, false);
      }

      @Override
      public String icon() {
         return "≈";
      }

      @Override
      public void init() {
         ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level == null || mc.player == null || mc.player.tickCount % 20 != 0) return;
            String area = this.isEnabled() && Skyblock.inSkyblock() ? Skyblock.area() : "";
            boolean now = area.contains("Crimson Isle") && Opts.b(ID, "crimson", true) || area.contains("Crystal Hollows") && Opts.b(ID, "hollows", true);
            tint = Opts.b(ID, "tint", false);
            tintColor = com.fluffyaddons.core.ui.Palette.argb(Opts.color(ID, "color", 0xFF3F76E4)) & 0xFFFFFF;
            int state = !now ? 0 : tint ? 31 * tintColor + 2 : 1;
            active = now;
            // Chunks are only built again when the look really changes.
            if (state != this.seen) {
               this.seen = state;
               mc.levelExtractor.allChanged();
            }
         });
      }

      public static boolean active() {
         return active;
      }

      public static FluidModel model() {
         return model;
      }

      /** Called whenever the game bakes its own water and lava. */
      public static void bake(MaterialBaker materials) {
         model = new FluidModel.Unbaked(water("water_still"), water("water_flow"), water("water_overlay"), new Tint()).bake(materials, () -> "Fluffy-Addons lava");
      }

      private static Material water(String name) {
         return new Material(Identifier.withDefaultNamespace("block/" + name)).withForceTranslucent(true);
      }

      private static final class Tint implements BlockTintSource {
         @Override
         public int color(BlockState state) {
            return tint ? 0x80000000 | tintColor : 0xFF3F76E4;
         }

         @Override
         public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
            return tint ? 0x80000000 | tintColor : BiomeColors.getAverageWaterColor(level, pos);
         }
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, s -> s
            .toggle("crimson", "In the Crimson Isle", true)
            .toggle("hollows", "In the Crystal Hollows", true)
            .toggle("tint", "Own colour", false)
            .color("color", "Colour", 0xFF3F76E4));
      }
   }
}
