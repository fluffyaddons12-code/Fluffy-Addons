package com.fluffyaddons.features.foraging;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.itemvalue.ItemValue;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Shard Tracker: shards you got this session, and goals ("48 Birries") that count up as you hunt, fuse or buy. Goals can
 * be imported from the SkyShards calculator, whose format is read the way NoFrills (GPL-3.0) does it.
 */
public final class ShardTracker extends Feature {
   public static final ShardTracker INSTANCE = new ShardTracker();
   private static final String ID = "shardtracker";

   static final class Goal {
      String name = "";
      long needed;
      long have;
      /** Direct, Fuse, Cycle or Bazaar. */
      String source = "Direct";
   }

   static final class Data {
      List<Goal> goals = new ArrayList<>();
   }

   private static Data data;
   private final Map<String, Integer> session = new LinkedHashMap<>();
   private boolean dirty;
   private int tick;
   private List<String> cache = List.of();
   private long cachedAt;

   private ShardTracker() {
      super(ID, "Shard Tracker", "Counts the shards you get and your shard goals: /shardtracker add <amount> <shard>, or import a list from SkyShards", Category.FORAGING, false);
   }

   @Override
   public String icon() {
      return "◆";
   }

   @Override
   public int iconColor() {
      return 0xFFC9BCFB;
   }

   private static Data data() {
      if (data == null) {
         data = JsonConfig.load(ID, Data.class, Data::new);
         if (data.goals == null) data.goals = new ArrayList<>();
      }
      return data;
   }

   private void save() {
      this.dirty = false;
      this.cachedAt = 0L;
      JsonConfig.save(ID, data());
   }

   @Override
   public void init() {
      Shards.listen(this::isEnabled, new Shards.Listener() {
         @Override
         public void gained(String name, int amount, Shards.Source source) {
            if (!ShardTracker.this.isEnabled()) return;
            ShardTracker.this.session.merge(name, amount, Integer::sum);
            ShardTracker.this.progress(name, amount);
         }

         @Override
         public void owned(String name, int amount) {
            if (!ShardTracker.this.isEnabled() || !Opts.b(ID, "box", true)) return;
            Goal g = goal(name);
            if (g != null && g.have != amount) {
               g.have = amount;
               ShardTracker.this.dirty = true;
            }
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (++this.tick % 200 == 0 && this.dirty) this.save();
      });
      ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
         if (this.dirty) this.save();
      });
      this.commands();
      Forest.hud(this, "Shard Tracker", 0.01F, 0.7F, preview -> {
         if (preview) return List.of("§dShard Tracker", "§fBirries§7: §e12§7/48", "§fChill§7: §a24§7/24");
         if (!Skyblock.inSkyblock()) return List.of();
         long now = System.currentTimeMillis();
         if (now - this.cachedAt > 300L) {
            this.cachedAt = now;
            this.cache = this.build();
         }
         return this.cache;
      });
   }

   /** The first unfinished goal for a shard, else a finished one. */
   private static Goal goal(String name) {
      String key = Shards.key(name);
      Goal done = null;
      for (Goal g : data().goals) {
         if (!Shards.key(g.name).equals(key)) continue;
         if (g.needed == 0L || g.have < g.needed) return g;
         done = g;
      }
      return done;
   }

   private void progress(String name, int amount) {
      Goal g = goal(name);
      if (g == null) return;
      boolean was = g.needed != 0L && g.have >= g.needed;
      g.have += amount;
      this.dirty = true;
      if (!was && g.needed != 0L && g.have >= g.needed && Opts.b(ID, "done", true)) {
         Chat.mod("§aShard goal done: §d" + g.name + " §7(" + g.have + "/" + g.needed + ")");
         Forest.ding(1.4F);
      }
   }

   private List<String> build() {
      List<String> out = new ArrayList<>();
      int max = Opts.i(ID, "max", 10);
      String title = fusing() ? "fusion" : "";
      int hidden = 0;
      for (Goal g : data().goals) {
         boolean fuse = g.source.equals("Fuse") || g.source.equals("Cycle");
         boolean done = g.needed != 0L && g.have >= g.needed;
         if (done && Opts.b(ID, "hideDone", false) || Opts.b(ID, "context", false) && fuse == title.isEmpty()) continue;
         if (out.size() >= max) {
            hidden++;
            continue;
         }
         out.add("§f" + g.name + "§7: " + (done ? "§a" : "§e") + g.have + (g.needed == 0L ? "" : "§7/" + g.needed) + (fuse ? " §d" + g.source : ""));
      }
      if (out.isEmpty() && Opts.b(ID, "session", true)) {
         double value = 0.0;
         for (Map.Entry<String, Integer> e : this.session.entrySet()) {
            double v = ItemValue.unitPrice(Shards.product(e.getKey()), false) * e.getValue();
            value += v;
            if (out.size() >= max) hidden++;
            else out.add("§f" + e.getKey() + "§7: §b" + e.getValue() + (v > 0.0 ? " §8(" + ItemValue.shortNum(v) + ")" : ""));
         }
         if (value > 0.0) out.add("§7Worth: §6" + ItemValue.shortNum(value));
      }
      if (hidden > 0) out.add("§8+" + hidden + " more");
      if (!out.isEmpty()) out.add(0, "§dShard Tracker");
      return out;
   }

   private static boolean fusing() {
      Screen s = Minecraft.getInstance().gui.screen();
      return s != null && FusionHelper.isFusion(s.getTitle().getString());
   }

   private void add(String name, long needed, String source) {
      Goal g = null;
      for (Goal o : data().goals) if (Shards.key(o.name).equals(Shards.key(name)) && o.source.equals(source)) g = o;
      if (g == null) {
         g = new Goal();
         g.name = pretty(name);
         g.source = source;
         g.have = Math.max(0, Shards.owned(name));
         data().goals.add(g);
      }
      g.needed += needed;
   }

   private static String pretty(String s) {
      StringBuilder out = new StringBuilder();
      for (String w : s.trim().split("\\s+")) {
         if (w.isEmpty()) continue;
         if (!out.isEmpty()) out.append(' ');
         out.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
      }
      return out.toString();
   }

   /** The list copied from SkyShards: a name, a colon, then gzipped JSON in base64. */
   private void importList() {
      try {
         String clip = Minecraft.getInstance().keyboardHandler.getClipboard().trim();
         byte[] zip = Base64.getDecoder().decode(clip.substring(clip.indexOf(':') + 1).trim());
         List<Object[]> read = new ArrayList<>();
         try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(zip))) {
            for (JsonElement e : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray()) {
               JsonObject o = e.getAsJsonObject();
               read.add(new Object[]{o.get("name").getAsString(), o.get("needed").getAsLong(), o.has("source") ? o.get("source").getAsString() : "Direct"});
            }
         }
         for (Object[] r : read) this.add((String)r[0], (long)r[1], (String)r[2]);
         this.save();
         Chat.mod("§aImported §d" + read.size() + " §ashard goals");
      } catch (Exception e) {
         Chat.mod("§cThere's no SkyShards list on your clipboard");
      }
   }

   private void clear() {
      data().goals.clear();
      this.save();
      Chat.mod("§aCleared your shard goals");
   }

   private void commands() {
      ClientCommandRegistrationCallback.EVENT.register((d, c) -> d.register(ClientCommands.literal("shardtracker")
         .then(ClientCommands.literal("add").then(ClientCommands.argument("amount", IntegerArgumentType.integer(1))
            .then(ClientCommands.argument("shard", StringArgumentType.greedyString()).executes(ctx -> {
               String n = StringArgumentType.getString(ctx, "shard").replaceAll("(?i) shards?$", "");
               this.add(n, IntegerArgumentType.getInteger(ctx, "amount"), "Direct");
               this.save();
               Chat.mod("§aTracking §d" + pretty(n));
               return 1;
            }))))
         .then(ClientCommands.literal("remove").then(ClientCommands.argument("shard", StringArgumentType.greedyString()).executes(ctx -> {
            String n = Shards.key(StringArgumentType.getString(ctx, "shard").replaceAll("(?i) shards?$", ""));
            boolean ok = data().goals.removeIf(g -> Shards.key(g.name).equals(n));
            this.save();
            Chat.mod(ok ? "§aRemoved §d" + pretty(n) : "§cYou aren't tracking " + n);
            return 1;
         })))
         .then(ClientCommands.literal("import").executes(ctx -> {
            this.importList();
            return 1;
         }))
         .then(ClientCommands.literal("clear").executes(ctx -> {
            this.clear();
            return 1;
         }))));
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.header("Goals")
         .button("Import from SkyShards", "Paste", this::importList)
         .button("Clear all goals", "Clear", this::clear)
         .toggle("box", "Read amounts from the Hunting Box", true)
         .toggle("done", "Message when a goal is done", true)
         .toggle("hideDone", "Hide finished goals", false)
         .toggle("context", "Fusion goals only in the Fusion Machine", false)
         .header("HUD")
         .toggle("session", "Session shards when you have no goals", true)
         .slider("max", "Shards shown", 3, 25, 1, 10, v -> Long.toString(Math.round(v)))
         .button("Reset session", "Reset", this.session::clear));
   }
}
