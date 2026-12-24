package com.fluffyaddons.features.npcfinder;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudEditorScreen;
import com.fluffyaddons.core.hud.HudLayout;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.HudStyle;
import com.fluffyaddons.core.hud.PosElement;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.Ticks;
import com.fluffyaddons.features.itemlist.ItemRepo;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * NPC Finder: /findnpc &lt;name&gt; draws a route to a SkyBlock NPC, warping to its island first when needed. NPC
 * positions and wiki links come from the NEU item repository (MIT) the Item List already downloads; warps and their
 * arrival spots are the ones in its constants/islands.json.
 */
public final class NpcFinder extends Feature {
   public static final NpcFinder INSTANCE = new NpcFinder();
   static final String ID = "npcfinder";

   record Npc(String id, String name, String island, Vec3 pos, String wiki) {
   }

   private record Warp(String command, String island, int x, int y, int z, boolean free) {
   }

   /** The warps everyone has come first ({@code free}); the rest need a travel scroll. */
   private static final List<Warp> WARPS = List.of(
      free("hub", "hub", -3, 70, -70), free("barn", "farming_1", 113, 71, -207), free("desert", "farming_1", 160, 77, -370),
      free("golem", "mining_1", -7, 71, -239), free("deep", "mining_2", -28, 109, -382), free("mines", "mining_3", -49, 200, -121),
      free("forge", "mining_3", 0, 149, -68), free("park", "foraging_1", -266, 79, -18), free("spider", "combat_1", -203, 83, -233),
      free("end", "combat_3", -503, 101, -275), free("nether", "crimson_isle", -361, 80, -430), free("dungeon_hub", "dungeon_hub", -31, 121, 0),
      free("garden", "garden", -5, 71, 17), free("winter", "winter", -5, 76, 100), free("rift", "rift", -45, 122, 69),
      free("bayou", "fishing_1", -13, 74, 10), free("galatea", "foraging_2", -548, 109, -22), free("lotus", "lotus_atoll", -16, 71, 1),
      free("torrhus", "foraging_3", -720, 94, 141), free("crystals", "crystal_hollows", 513, 106, 526),
      scroll("elizabeth", "hub", -4, 79, 16), scroll("castle", "hub", -250, 130, 45), scroll("crypts", "hub", -161, 62, -106),
      scroll("museum", "hub", 29, 72, 1), scroll("da", "hub", 91, 75, 173), scroll("wizard", "hub", 44, 119, 93),
      scroll("stonks", "hub", -37, 70, -82), scroll("taylor", "hub", 29, 73, -42), scroll("trapper", "farming_1", 281, 104, -547),
      scroll("jungle", "foraging_1", -463, 133, -128), scroll("howl", "foraging_1", -333, 90, -55), scroll("nest", "combat_1", -189, 176, -310),
      scroll("arachne", "combat_1", -282, 47, -198), scroll("drag", "combat_3", -607, 22, -276), scroll("void", "combat_3", -570, 7, -318),
      scroll("kuudra", "crimson_isle", -373, 114, -1034), scroll("smold", "crimson_isle", -283, 108, -1031), scroll("forge", "mining_3", 0, 149, -68),
      scroll("basecamp", "mining_3", 0, 128, 200), scroll("murkwater", "foraging_2", -645, 90, 2), scroll("spring", "foraging_3", -635, 161, 162));

   /** Tab-list island name -> repository island key. */
   private static final Map<String, String> ISLANDS = Map.ofEntries(
      Map.entry("hub", "hub"), Map.entry("the farming islands", "farming_1"), Map.entry("gold mine", "mining_1"),
      Map.entry("golemforge", "mining_1"), Map.entry("deep caverns", "mining_2"), Map.entry("dwarven mines", "mining_3"),
      Map.entry("crystal hollows", "crystal_hollows"), Map.entry("the park", "foraging_1"), Map.entry("galatea", "foraging_2"),
      Map.entry("moonglade marsh", "foraging_2"), Map.entry("torrhus canyon", "foraging_3"), Map.entry("spider's den", "combat_1"),
      Map.entry("the end", "combat_3"), Map.entry("crimson isle", "crimson_isle"), Map.entry("dungeon hub", "dungeon_hub"),
      Map.entry("garden", "garden"), Map.entry("the garden", "garden"), Map.entry("jerry's workshop", "winter"),
      Map.entry("the rift", "rift"), Map.entry("backwater bayou", "fishing_1"), Map.entry("lotus atoll", "lotus_atoll"),
      Map.entry("safari", "safari"));

   private static Warp free(String c, String island, int x, int y, int z) {
      return new Warp(c, island, x, y, z, true);
   }

   private static Warp scroll(String c, String island, int x, int y, int z) {
      return new Warp(c, island, x, y, z, false);
   }

   private volatile List<Npc> npcs = List.of();
   private volatile boolean loading;
   /** A search typed before the NPC list was ready. */
   private String pending;
   private int waited;
   private Npc target;
   private PathFinder search;
   private List<Vec3> route = List.of();
   private boolean partial;
   private Object level;
   private int age;
   private long warpedAt;
   /** Blocks still to walk and the most it was, for the bar. */
   private double left;
   private double most;

   private NpcFinder() {
      super(ID, "NPC Finder", "/findnpc <name> draws a route to any SkyBlock NPC, warping to its island first", Category.HELPERS, false);
   }

   @Override
   public String icon() {
      return "➤";
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .button("Find an NPC", "Open", () -> Minecraft.getInstance().gui.setScreen(new NpcScreen(parent)))
         .button("Current route", () -> this.target == null ? "None" : "Stop", this::stop)
         .toggle("autowarp", "Warp automatically (off: click in chat)", true)
         .toggle("scrolls", "Use travel scroll warps", false)
         .dropdown("style", "Route style", new String[]{"Follow the ground", "Straight line"}, 0)
         .color("color", "Line color", 0xFF55FFFF)
         .slider("width", "Line width", 1, 8, 0.5, 3, v -> String.valueOf(v))
         .toggle("walls", "Show through walls", true)
         .toggle("label", "Name and distance over the NPC", true)
         .toggle("bar", "\"Going to\" bar on the screen", true)
         .slider("arrive", "Stop within (blocks)", 2, 10, 1, 4, v -> String.valueOf((int) v)));
   }

   void load() {
      if (this.loading || !this.npcs.isEmpty()) return;
      this.loading = true;
      Thread t = new Thread(() -> {
         try {
            List<String> files = ItemRepo.npcFiles();
            if (files == null) return;
            List<Npc> list = new ArrayList<>();
            for (String file : files) {
               try {
                  JsonObject o = JsonParser.parseString(file).getAsJsonObject();
                  if (!o.has("x") || !o.has("island")) continue;
                  String name = Skyblock.strip(o.get("displayname").getAsString()).replaceAll("\\s*\\((Rift )?NPC\\)", "").trim();
                  String wiki = "";
                  if (o.has("info")) for (var e : o.getAsJsonArray("info")) if (e.getAsString().contains("wiki")) wiki = e.getAsString();
                  list.add(new Npc(o.has("internalname") ? o.get("internalname").getAsString() : "", name, o.get("island").getAsString(),
                     new Vec3(o.get("x").getAsDouble() + 0.5, o.get("y").getAsDouble(), o.get("z").getAsDouble() + 0.5), wiki));
               } catch (Exception ignored) {
               }
            }
            list.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
            this.npcs = list;
         } finally {
            this.loading = false;
         }
      }, "Fluffy-Addons NPC Finder");
      t.setDaemon(true);
      t.start();
   }

   List<Npc> npcs() {
      return this.npcs;
   }

   boolean loading() {
      return this.loading;
   }

   Npc target() {
      return this.target;
   }

   static String here() {
      return ISLANDS.getOrDefault(Skyblock.island().toLowerCase(Locale.ROOT).trim(), "");
   }

   static String islandName(String key) {
      for (String w : key.equals("mining_1") ? new String[]{"gold mine"} : key.equals("foraging_2") ? new String[]{"galatea"}
         : key.equals("garden") ? new String[]{"the garden"} : new String[0]) return title(w);
      for (Map.Entry<String, String> e : ISLANDS.entrySet()) if (e.getValue().equals(key)) return title(e.getKey());
      return key;
   }

   private static String title(String s) {
      StringBuilder b = new StringBuilder();
      for (String w : s.split(" ")) b.append(b.isEmpty() ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
      return b.toString();
   }

   /** Exact name first, then names starting with it, then names containing it; this island and the Hub win ties. */
   List<Npc> matches(String query) {
      String q = query.toLowerCase(Locale.ROOT).trim();
      String island = here();
      List<Npc> out = new ArrayList<>();
      int bestRank = Integer.MAX_VALUE;
      for (Npc n : this.npcs) {
         String name = n.name.toLowerCase(Locale.ROOT);
         int rank = name.equals(q) ? 0 : name.startsWith(q) ? 1 : name.contains(q) ? 2 : -1;
         if (rank < 0) continue;
         bestRank = Math.min(bestRank, rank);
         out.add(n);
      }
      int top = bestRank;
      out.sort((a, b) -> {
         int ra = a.name.equalsIgnoreCase(q) ? 0 : a.name.toLowerCase(Locale.ROOT).startsWith(q) ? 1 : 2;
         int rb = b.name.equalsIgnoreCase(q) ? 0 : b.name.toLowerCase(Locale.ROOT).startsWith(q) ? 1 : 2;
         if (ra != rb) return Integer.compare(ra, rb);
         int ia = a.island.equals(island) ? 0 : a.island.equals("hub") ? 1 : 2;
         int ib = b.island.equals(island) ? 0 : b.island.equals("hub") ? 1 : 2;
         return Integer.compare(ia, ib);
      });
      return out;
   }

   /** Starts a search. Typing the command turns the module on. */
   public void request(String query) {
      if (query.isBlank()) return;
      this.setEnabled(true);
      // Still off without a licence key.
      if (!this.isEnabled()) return;
      if (this.npcs.isEmpty()) {
         this.pending = query;
         this.waited = 0;
         this.load();
         Chat.mod("§7Loading the NPC list...");
         return;
      }
      List<Npc> found = this.matches(query);
      if (found.isEmpty()) {
         Chat.mod("§cNo NPC called \"" + query.trim() + "\" with a known position.");
         return;
      }
      this.go(found.get(0));
      if (found.size() > 1) {
         MutableComponent more = Component.literal("§7Also:");
         Set<String> seen = new LinkedHashSet<>();
         for (Npc n : found.subList(1, found.size())) {
            String label = n.name + " (" + islandName(n.island) + ")";
            if (!seen.add(label) || seen.size() > 6) continue;
            more.append(Component.literal(" §b[" + label + "]").withStyle(st -> st.withClickEvent(
               new ClickEvent.RunCommand("/findnpc @" + n.island + " " + n.name))));
         }
         Chat.mod(more);
      }
   }

   /** The form the chat buttons use: "@island name". */
   private void command(String query) {
      if (query.startsWith("@") && query.indexOf(' ') > 0) {
         String island = query.substring(1, query.indexOf(' ')), name = query.substring(query.indexOf(' ') + 1);
         for (Npc n : this.npcs) {
            if (n.island.equals(island) && n.name.equals(name)) {
               this.setEnabled(true);
               this.go(n);
               return;
            }
         }
      }
      this.request(query);
   }

   void go(Npc n) {
      this.stop();
      this.target = n;
      MutableComponent line = Component.literal("§aRoute to §f" + n.name + " §7on " + islandName(n.island));
      if (!n.wiki.isEmpty()) {
         try {
            URI uri = URI.create(n.wiki);
            line.append(Component.literal(" §9[Wiki]").withStyle(st -> st.withClickEvent(new ClickEvent.OpenUrl(uri))));
         } catch (IllegalArgumentException ignored) {
         }
      }
      line.append(Component.literal(" §c[Stop]").withStyle(st -> st.withClickEvent(new ClickEvent.RunCommand("/findnpc stop"))));
      Chat.mod(line);
      if (!n.island.equals(here())) this.warp(n);
   }

   private void warp(Npc n) {
      if (!Skyblock.inSkyblock()) {
         Chat.mod("§eJoin SkyBlock and the route shows on that island.");
         return;
      }
      Warp best = closest(n);
      if (best == null) {
         Chat.mod("§eThere is no warp to " + islandName(n.island) + ". Travel there and the route shows.");
         return;
      }
      String command = "warp " + best.command;
      if (Opts.b(ID, "autowarp", true)) {
         this.warpedAt = System.currentTimeMillis();
         Chat.command(command);
      } else {
         Chat.mod(Component.literal("§e[Click to /" + command + "]").withStyle(st -> st.withClickEvent(new ClickEvent.RunCommand("/" + command))));
      }
   }

   private static Warp closest(Npc n) {
      boolean scrolls = Opts.b(ID, "scrolls", false);
      Warp best = null;
      double bestD = 0;
      for (Warp w : WARPS) {
         if (!w.island.equals(n.island) || !(w.free || scrolls)) continue;
         double d = n.pos.distanceToSqr(w.x, w.y, w.z);
         if (best == null || d < bestD) {
            best = w;
            bestD = d;
         }
      }
      return best;
   }

   static boolean hasWarp(Npc n) {
      return closest(n) != null;
   }

   void stop() {
      this.target = null;
      this.pending = null;
      this.clearRoute();
      this.warpedAt = 0;
   }

   private void clearRoute() {
      this.search = null;
      this.route = List.of();
      this.partial = false;
      this.age = 0;
      this.left = 0;
      this.most = 0;
   }

   private static double offRoute(List<Vec3> r, Vec3 me) {
      double best = Double.MAX_VALUE;
      for (int i = 0; i + 1 < r.size(); i++) {
         Vec3 a = r.get(i), ab = r.get(i + 1).subtract(a);
         double t = Math.max(0, Math.min(1, me.subtract(a).dot(ab) / Math.max(1e-6, ab.lengthSqr())));
         best = Math.min(best, a.add(ab.scale(t)).distanceToSqr(me));
      }
      return best;
   }

   /** The point after the piece of the route closest to a place. */
   private static int next(List<Vec3> r, Vec3 me) {
      int next = 0;
      double best = Double.MAX_VALUE;
      for (int i = 0; i + 1 < r.size(); i++) {
         double d = offRoute(r.subList(i, i + 2), me);
         if (d < best) {
            best = d;
            next = i + 1;
         }
      }
      return next;
   }

   /** Blocks to walk along the route. */
   private double left(Npc n, Vec3 me) {
      double sum = 0;
      Vec3 at = me;
      for (int i = next(this.route, me); i < this.route.size(); i++) {
         sum += at.distanceTo(this.route.get(i));
         at = this.route.get(i);
      }
      return sum + at.distanceTo(n.pos);
   }

   private void tick(Minecraft mc) {
      if (this.pending != null) {
         if (!this.npcs.isEmpty()) {
            String q = this.pending;
            this.pending = null;
            this.command(q);
         } else if (++this.waited % 100 == 0) {
            // The repository may still be downloading.
            if (this.waited > 2400) {
               this.pending = null;
               Chat.mod("§cCouldn't load the NPC list: " + ItemRepo.status());
            } else this.load();
         }
      }
      Npc n = this.target;
      if (n == null || mc.player == null || mc.level == null) return;
      if (this.level != mc.level) {
         this.level = mc.level;
         this.clearRoute();
      }
      if (!n.island.equals(here())) {
         this.clearRoute();
         if (this.warpedAt != 0 && System.currentTimeMillis() - this.warpedAt > 12_000L) {
            this.warpedAt = 0;
            Chat.mod("§eThe warp didn't get you to " + islandName(n.island) + ". Travel there and the route shows, or /findnpc stop.");
         }
         return;
      }
      this.warpedAt = 0;
      Vec3 me = mc.player.position();
      double arrive = Opts.n(ID, "arrive", 4);
      if (me.distanceToSqr(n.pos) <= arrive * arrive) {
         Chat.mod("§aYou've reached " + n.name + ".");
         this.stop();
         return;
      }
      boolean straight = Opts.i(ID, "style", 0) != 0;
      this.left = straight || this.route.isEmpty() ? me.distanceTo(n.pos) : this.left(n, me);
      this.most = Math.max(this.most, this.left);
      if (straight) {
         this.search = null;
         this.route = List.of();
         return;
      }
      this.age++;
      if (this.search == null) {
         boolean stale = this.route.isEmpty() ? this.age > 60 || this.age == 1
            : this.age > 20 && (offRoute(this.route, me) > 16 || this.partial && this.age > 80);
         // Only from solid ground (or water): a start in mid-air finds nothing.
         if (stale && (mc.player.onGround() || mc.player.isInWater())) {
            this.age = 1;
            this.search = new PathFinder(mc.level, BlockPos.containing(me.x, me.y + 0.2, me.z), BlockPos.containing(n.pos));
         }
      }
      // About 1.5 ms of each tick at most.
      if (this.search != null && this.search.step(1_500_000L)) {
         this.route = this.search.route();
         this.partial = !this.search.reached();
         // Walking there is longer than flying: the bar starts again with the real length.
         this.most = Math.max(this.most, this.left(n, me));
         this.search = null;
         this.age = 2;
      }
   }

   private void draw(net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      Npc n = this.target;
      if (n == null || mc.player == null || !n.island.equals(here())) return;
      int color = Palette.argb(Opts.color(ID, "color", 0xFF55FFFF));
      float width = (float) Opts.n(ID, "width", 3);
      boolean walls = Opts.b(ID, "walls", true);
      float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      Vec3 me = mc.player.getPosition(partialTick).add(0, 0.3, 0);
      List<Vec3> r = this.route;
      // Start from the piece of the route you're beside, so the part already walked disappears.
      int next = next(r, me);
      List<Vec3> points = new ArrayList<>();
      points.add(me);
      for (int i = next; i < r.size() && points.size() < 250; i++) points.add(r.get(i));
      // Past the blocks that are loaded (or with no way found) the line goes straight to the NPC.
      if (next + points.size() < 250) points.add(n.pos.add(0, 0.5, 0));
      double[] at = new double[(points.size() - 1) * 6];
      for (int i = 0; i + 1 < points.size(); i++) {
         Vec3 a = points.get(i), b = points.get(i + 1);
         at[i * 6] = a.x;
         at[i * 6 + 1] = a.y;
         at[i * 6 + 2] = a.z;
         at[i * 6 + 3] = b.x;
         at[i * 6 + 4] = b.y;
         at[i * 6 + 5] = b.z;
      }
      WorldBoxes.lines(ctx, at, color, width, walls);
      WorldBoxes.outline(ctx, new AABB(n.pos.x - 0.4, n.pos.y, n.pos.z - 0.4, n.pos.x + 0.4, n.pos.y + 2, n.pos.z + 0.4), color, 2.0F, true);
      if (Opts.b(ID, "label", true))
         WorldBoxes.text(ctx, n.pos.add(0, 2.6, 0), "§b" + n.name + " §7" + (int) Math.sqrt(mc.player.position().distanceToSqr(n.pos)) + "m", 1.0F, true);
   }

   private LiteralArgumentBuilder<FabricClientCommandSource> node(String name) {
      return ClientCommands.literal(name)
         .executes(ctx -> {
            // After the chat box has closed.
            Ticks.later(1, () -> Minecraft.getInstance().gui.setScreen(new NpcScreen(null)));
            return 1;
         })
         .then(ClientCommands.literal("stop").executes(ctx -> {
            this.stop();
            Chat.mod("§7Route stopped.");
            return 1;
         }))
         .then(ClientCommands.argument("npc", StringArgumentType.greedyString())
            .suggests((ctx, builder) -> {
               this.load();
               String typed = builder.getRemainingLowerCase();
               for (Npc n : this.npcs) if (n.name.toLowerCase(Locale.ROOT).startsWith(typed)) builder.suggest(n.name);
               return builder.buildFuture();
            })
            .executes(ctx -> {
               this.command(StringArgumentType.getString(ctx, "npc"));
               return 1;
            }));
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (!enabled) this.stop();
   }

   /** Where the "Going to" bar is. */
   public static final class Config {
      private static Config instance;
      public HudPos bar = place();

      private static HudPos place() {
         HudPos p = new HudPos(0.5F, 0.06F);
         p.ax = 1;
         p.ay = 0;
         p.ox = -BAR_W / 2.0F;
         p.oy = 26;
         return p;
      }

      static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("npcfinder", Config.class, Config::new);
            if (instance.bar == null) instance.bar = place();
         }
         return instance;
      }
   }

   private static final int BAR_W = 190;

   private void bar(GuiGraphicsExtractor g, String name, String far, double part) {
      Font font = Minecraft.getInstance().font;
      HudStyle.box(g, BAR_W, 20, 90, false);
      PixelIcons.PIN.draw(g, 8, 6, FluffyScreen.ACCENT);
      int fw = Fonts.width(font, far);
      HudStyle.text(g, font, far, BAR_W - 8 - fw, 6, FluffyScreen.TEXT_DIM);
      int room = BAR_W - 21 - 8 - fw - (part < 0 ? 6 : 46);
      String s = "Going to " + name;
      if (Fonts.width(font, s) > room) {
         s = name;
         while (s.length() > 1 && Fonts.width(font, s + "...") > room) s = s.substring(0, s.length() - 1);
         if (s.length() < name.length()) s += "...";
      }
      HudStyle.text(g, font, s, 21, 6, FluffyScreen.TEXT);
      if (part >= 0) {
         int x = 21 + Fonts.width(font, s) + 7;
         int w = BAR_W - 8 - fw - 7 - x;
         Draw.roundFill(g, x, 9, w, 3, 1, Theme.fade(0xFFFFFFFF, 0.16F));
         int done = (int) Math.round(w * Math.min(1, part));
         if (done > 0) Draw.roundFill(g, x, 9, done, 3, 1, Theme.accent());
      }
   }

   private void hud(GuiGraphicsExtractor g) {
      Minecraft mc = Minecraft.getInstance();
      Npc n = this.target;
      if (n == null || !this.isEnabled() || mc.player == null || !Opts.b(ID, "bar", true) || mc.gui.screen() instanceof HudEditorScreen) return;
      HudPos p = Config.get().bar;
      g.pose().pushMatrix();
      g.pose().translate(p.x(g.guiWidth()), p.y(g.guiHeight()));
      g.pose().scale(p.scale, p.scale);
      if (this.most > 0) {
         this.bar(g, n.name, blocks(this.left), 1 - this.left / this.most);
      } else {
         this.bar(g, n.name, islandName(n.island), -1);
      }
      g.pose().popMatrix();
   }

   static String blocks(double d) {
      int n = (int) Math.round(d);
      return n + (n == 1 ? " block" : " blocks");
   }

   /** Blocks still to go, or -1 when you're on another island. */
   double left() {
      return this.most > 0 ? this.left : -1;
   }

   @Override
   public void init() {
      HudLayout.register(new PosElement("NPC Finder", () -> Config.get().bar, Config.place(), () -> BAR_W, () -> 20,
         g -> this.bar(g, "Blacksmith", "62 blocks", 0.58), () -> JsonConfig.save("npcfinder", Config.get()),
         () -> this.isEnabled() && Opts.b(ID, "bar", true)));
      Guard.hudAfter(VanillaHudElements.OVERLAY_MESSAGE, FluffyAddons.id("npc_finder"), (g, delta) -> this.hud(g));
      ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(this.node("findnpc")));
      Guard.endTick(mc -> {
         if (this.isEnabled()) this.tick(mc);
      });
      Guard.collectSubmits(ctx -> {
         if (this.isEnabled()) this.draw(ctx);
      });
   }
}
