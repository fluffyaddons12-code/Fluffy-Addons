package com.fluffyaddons.features.automessages;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.fluffyaddons.core.render.WorldBoxes;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

/** Auto Messages: sends a chat message or command when you reach a block you set up. */
public final class AutoMessages extends Feature {
   public static final AutoMessages INSTANCE = new AutoMessages();
   private static final String ID = "automessages";
   private static Object lastLevel;

   public static final class Spot {
      public int x, y, z;
      public String name;
      public String msg;
      public String island;

      boolean here() {
         return island == null || island.isEmpty() || island.equals(com.fluffyaddons.core.util.Skyblock.island());
      }
      transient boolean inside;
      transient boolean sent;
   }

   public static final class Cfg {
      public List<Spot> spots = new ArrayList<>();
      private static Cfg inst;

      static Cfg get() {
         if (inst == null) {
            inst = JsonConfig.load(ID, Cfg.class, Cfg::new);
            if (inst.spots == null) inst.spots = new ArrayList<>();
         }
         return inst;
      }

      void save() {
         JsonConfig.save(ID, this);
      }
   }

   private AutoMessages() {
      super(ID, "Auto Messages", "Sends a message or /command when you reach a block you set. Stand on it: /fluffy block add \"name\" <message>, /fluffy block remove \"name\", /fluffy block list", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "💬";
   }

   private static String fmt(Spot s) {
      return "§e" + s.name + " §7" + s.x + " " + s.y + " " + s.z + (s.island == null || s.island.isEmpty() ? "" : " §8(" + s.island + "§8)") + " §8» §f" + s.msg;
   }

   @Override
   public void init() {
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (!this.isEnabled() || !Opts.b(ID, "highlight", true) || Cfg.get().spots.isEmpty()) return;
         try {
            int r = (int) Opts.n(ID, "radius", 1.0) - 1;
            int col = Opts.color(ID, "color", 0xFF55FF55);
            for (Spot s : Cfg.get().spots) {
               if (!s.here()) continue;
               AABB box = new AABB(s.x - r, s.y - 1, s.z - r, s.x + r + 1, s.y, s.z + r + 1);
               WorldBoxes.filled(ctx, box, 0x40000000 | (col & 0xFFFFFF), false);
               WorldBoxes.outline(ctx, box, col, 2.0F, false);
               if (!s.sent && Opts.b(ID, "names", true) && s.name != null) WorldBoxes.text(ctx, new Vec3(s.x + 0.5, s.y + 0.6, s.z + 0.5), "§f" + s.name, 1.0F, false);
            }
         } catch (Throwable ignored) {
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (mc.player == null || !this.isEnabled()) return;
         if (mc.level != lastLevel) {
            lastLevel = mc.level;
            for (Spot s : Cfg.get().spots) s.sent = false;
         }
         BlockPos p = mc.player.blockPosition();
         double r = Opts.n(ID, "radius", 1.0);
         for (Spot s : Cfg.get().spots) {
            if (!s.here()) { s.inside = false; continue; }
            double dx = p.getX() - s.x, dy = p.getY() - s.y, dz = p.getZ() - s.z;
            boolean in = Math.abs(dx) < r && Math.abs(dy) < r + 1 && Math.abs(dz) < r;
            if (in && !s.inside && !s.sent) {
               s.sent = true;
               if (s.msg.startsWith("/")) Chat.command(s.msg); else Chat.say(s.msg);
               if (Opts.b(ID, "feedback", false)) Chat.mod("§aAuto Messages §7» §fSent: " + s.msg);
            }
            s.inside = in;
         }
      });
   }

   private static Spot find(String name) {
      for (Spot s : Cfg.get().spots) if (s.name != null && s.name.equalsIgnoreCase(name)) return s;
      return null;
   }

   /** /fluffy block add "name" <message>, /fluffy block remove "name", /fluffy block list */
   public static LiteralArgumentBuilder<FabricClientCommandSource> node() {
      return ClientCommands.literal("block")
         .executes(ctx -> { Chat.mod("§dAuto Messages: §f/fluffy block add \"name\" <message> §7(stand on the block), §f/fluffy block remove \"name\"§7, §f/fluffy block list"); return 1; })
         .then(ClientCommands.literal("add").then(ClientCommands.argument("name", StringArgumentType.string())
            .then(ClientCommands.argument("message", StringArgumentType.greedyString()).executes(ctx -> {
               var pl = Minecraft.getInstance().player;
               if (pl == null) return 0;
               String name = StringArgumentType.getString(ctx, "name");
               Spot s = find(name);
               if (s == null) { s = new Spot(); s.name = name; Cfg.get().spots.add(s); }
               BlockPos p = pl.blockPosition();
               s.x = p.getX(); s.y = p.getY(); s.z = p.getZ();
               s.msg = StringArgumentType.getString(ctx, "message");
               s.island = com.fluffyaddons.core.util.Skyblock.island();
               s.inside = true; // don't fire while still standing here
               Cfg.get().save();
               Chat.mod("§aSaved " + fmt(s));
               return 1;
            }))))
         .then(ClientCommands.literal("remove").then(ClientCommands.argument("name", StringArgumentType.string()).suggests((c, b) -> {
            String rem = b.getRemaining().toLowerCase(java.util.Locale.ROOT).replace("\"", "");
            for (Spot x : Cfg.get().spots) {
               if (x.name == null || !x.name.toLowerCase(java.util.Locale.ROOT).startsWith(rem)) continue;
               b.suggest(x.name.matches("[A-Za-z0-9_.+-]+") ? x.name : "\"" + x.name.replace("\"", "\\\"") + "\"");
            }
            return b.buildFuture();
         }).executes(ctx -> {
            Spot s = find(StringArgumentType.getString(ctx, "name"));
            if (s == null) { Chat.mod("§cNo block with that name."); return 0; }
            Cfg.get().spots.remove(s);
            Cfg.get().save();
            Chat.mod("§aRemoved " + fmt(s));
            return 1;
         })))
         .then(ClientCommands.literal("list").executes(ctx -> {
            List<Spot> l = Cfg.get().spots;
            if (l.isEmpty()) Chat.mod("§7No auto message blocks set.");
            for (Spot x : l) Chat.mod(fmt(x));
            return 1;
         }));
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .slider("radius", "Radius (blocks)", 1, 10, 1, 1, v -> String.valueOf((int) v))
         .toggle("highlight", "Highlight blocks", true)
         .toggle("names", "Show names above blocks", true)
         .color("color", "Highlight color", 0xFF55FF55)
         .toggle("feedback", "Chat note when a message is sent", false));
   }
}
