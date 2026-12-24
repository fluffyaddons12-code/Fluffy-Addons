package com.fluffyaddons.features.automessages;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.Skyblock;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.fluffyaddons.core.render.WorldBoxes;

/** Auto Messages: sends a chat message or command when you reach a block you set up. */
public final class AutoMessages extends Feature {
   public static final AutoMessages INSTANCE = new AutoMessages();
   private static final String ID = "automessages";
   private static final String CATACOMBS = "Catacombs";
   private static Object lastLevel;

   public static final class Spot {
      public int x, y, z;
      public String name;
      public String msg;
      public String island;
      public double radius;
      /** Dungeon floor it was made on (M counts as F), -1 outside dungeons. Null on blocks saved before this was kept. */
      public Integer floor;

      /** Whether you are in the place this block was made. */
      boolean here() {
         int f = place();
         if (f >= 0) return Dungeon.inDungeon() && Dungeon.floor() == f;
         if (CATACOMBS.equals(island)) return Dungeon.inDungeon();
         return island == null || island.isEmpty() || island.equals(Skyblock.island());
      }

      /** The floor this block belongs to, or -1. Old blocks have none saved, so F7's boss room is told by position. */
      private int place() {
         if (floor != null) return floor;
         boolean unknown = island == null || island.isEmpty();
         if ((unknown || CATACOMBS.equals(island)) && Dungeon.inBossArea(7, x + 0.5, y, z + 0.5)) return 7;
         return -1;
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
      super(ID, "Auto Messages", "Sends a message or /command when you reach a block you set. Stand on it: /fluffy block add \"name\" <radius> <message>, /fluffy block edit \"name\" <radius>, /fluffy block remove \"name\", /fluffy block list", Category.CHAT, false);
   }

   @Override
   public String icon() {
      return "💬";
   }

   private static String fmt(Spot s) {
      return "§e" + s.name + " §7" + s.x + " " + s.y + " " + s.z + " §7r" + rad(s) + where(s) + " §8» §f" + s.msg;
   }

   private static String where(Spot s) {
      int f = s.place();
      String w = f >= 0 ? CATACOMBS + (f == 0 ? " Entrance" : " F" + f + "/M" + f) : s.island;
      return w == null || w.isEmpty() ? "" : " §8(" + w + "§8)";
   }

   @Override
   public void init() {
      Guard.collectSubmits(ctx -> {
         if (!this.isEnabled() || !Opts.b(ID, "highlight", true) || Cfg.get().spots.isEmpty()) return;
         try {
            int col = Palette.argb(Opts.color(ID, "color", 0xFF55FF55));
            boolean global = Opts.b(ID, "global", false);
            for (Spot s : Cfg.get().spots) {
               if (!global && !s.here()) continue;
               double r = rad(s), cx = s.x + 0.5, cz = s.z + 0.5, y = s.y + 0.02;
               int seg = Math.max(24, (int) (r * 16));
               double[] at = new double[seg * 6];
               for (int i = 0; i < seg; i++) {
                  double a = Math.PI * 2 * i / seg, b = Math.PI * 2 * (i + 1) / seg;
                  at[i * 6] = cx + Math.cos(a) * r;
                  at[i * 6 + 1] = y;
                  at[i * 6 + 2] = cz + Math.sin(a) * r;
                  at[i * 6 + 3] = cx + Math.cos(b) * r;
                  at[i * 6 + 4] = y;
                  at[i * 6 + 5] = cz + Math.sin(b) * r;
               }
               WorldBoxes.lines(ctx, at, col, 3.0F, false);
               if (!s.sent && Opts.b(ID, "names", true) && s.name != null) WorldBoxes.text(ctx, new Vec3(s.x + 0.5, s.y + 0.6, s.z + 0.5), "§f" + s.name, 1.0F, false);
            }
         } catch (Throwable ignored) {
         }
      });
      Guard.endTick(mc -> {
         if (mc.player == null || !this.isEnabled()) return;
         if (mc.level != lastLevel) {
            lastLevel = mc.level;
            for (Spot s : Cfg.get().spots) s.sent = false;
         }
         BlockPos p = mc.player.blockPosition();
         boolean global = Opts.b(ID, "global", false);
         for (Spot s : Cfg.get().spots) {
            if (!global && !s.here()) { s.inside = false; continue; }
            double dx = mc.player.getX() - (s.x + 0.5), dz = mc.player.getZ() - (s.z + 0.5), dy = mc.player.getY() - s.y;
            double r = rad(s);
            boolean in = dx * dx + dz * dz <= r * r && dy > -1.5 && dy < 3;
            if (in && !s.inside && !s.sent) {
               s.sent = true;
               if (s.msg.startsWith("/")) Chat.command(s.msg); else Chat.say(s.msg);
               if (Opts.b(ID, "feedback", false)) Chat.mod("§aAuto Messages §7» §fSent: " + s.msg);
            }
            s.inside = in;
         }
      });
   }

   private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> names(com.mojang.brigadier.context.CommandContext<FabricClientCommandSource> c, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
            String rem = b.getRemaining().toLowerCase(java.util.Locale.ROOT).replace("\"", "");
            for (Spot x : Cfg.get().spots) {
               if (x.name == null || !x.name.toLowerCase(java.util.Locale.ROOT).startsWith(rem)) continue;
               b.suggest(x.name.matches("[A-Za-z0-9_.+-]+") ? x.name : "\"" + x.name.replace("\"", "\\\"") + "\"");
            }
            return b.buildFuture();
   }

   private static double rad(Spot s) {
      return s.radius > 0 ? s.radius : 1.0;
   }

   private static Spot find(String name) {
      for (Spot s : Cfg.get().spots) if (s.name != null && s.name.equalsIgnoreCase(name)) return s;
      return null;
   }

   /** /fluffy block add "name" <message>, /fluffy block remove "name", /fluffy block list */
   public static LiteralArgumentBuilder<FabricClientCommandSource> node() {
      return ClientCommands.literal("block")
         .executes(ctx -> { Chat.mod("§dAuto Messages: §f/fluffy block add \"name\" <radius> <message> §7(stand on the block), §f/fluffy block edit \"name\" <radius>, §f/fluffy block remove \"name\"§7, §f/fluffy block list"); return 1; })
         .then(ClientCommands.literal("add").then(ClientCommands.argument("name", StringArgumentType.string())
            .then(ClientCommands.argument("radius", DoubleArgumentType.doubleArg(0.5, 50)).then(ClientCommands.argument("message", StringArgumentType.greedyString()).executes(ctx -> {
               var pl = Minecraft.getInstance().player;
               if (pl == null) return 0;
               String name = StringArgumentType.getString(ctx, "name");
               Spot s = find(name);
               if (s == null) { s = new Spot(); s.name = name; Cfg.get().spots.add(s); }
               BlockPos p = pl.blockPosition();
               s.x = p.getX(); s.y = p.getY(); s.z = p.getZ();
               s.msg = StringArgumentType.getString(ctx, "message");
               // The sidebar names the dungeon and floor even when the tab list can't be read.
               boolean dungeon = Dungeon.inDungeon();
               s.island = dungeon ? CATACOMBS : Skyblock.island();
               s.floor = dungeon ? (Dungeon.floor() >= 0 ? Dungeon.floor() : null) : Integer.valueOf(-1);
               s.radius = DoubleArgumentType.getDouble(ctx, "radius");
               s.inside = true; // don't fire while still standing here
               Cfg.get().save();
               Chat.mod("§aSaved " + fmt(s));
               return 1;
            })))))
         .then(ClientCommands.literal("edit").then(ClientCommands.argument("name", StringArgumentType.string()).suggests(AutoMessages::names)
            .then(ClientCommands.argument("radius", DoubleArgumentType.doubleArg(0.5, 50)).executes(ctx -> {
               Spot s = find(StringArgumentType.getString(ctx, "name"));
               if (s == null) { Chat.mod("§cNo block with that name."); return 0; }
               s.radius = DoubleArgumentType.getDouble(ctx, "radius");
               Cfg.get().save();
               Chat.mod("§aUpdated " + fmt(s));
               return 1;
            }))))
         .then(ClientCommands.literal("remove").then(ClientCommands.argument("name", StringArgumentType.string()).suggests(AutoMessages::names).executes(ctx -> {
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
         .toggle("global", "Blocks work everywhere, not only where made", false)
         .toggle("highlight", "Highlight blocks", true)
         .toggle("names", "Show names above blocks", true)
         .color("color", "Highlight color", 0xFF55FF55)
         .toggle("feedback", "Chat note when a message is sent", false));
   }
}
