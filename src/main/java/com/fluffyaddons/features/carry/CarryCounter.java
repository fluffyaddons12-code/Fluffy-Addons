package com.fluffyaddons.features.carry;

import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PartyTracker;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.slayerbosses.BossFinder;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/**
 * Carry Counter: counts the slayer bosses you were paid to kill, per player, with a HUD, kill times, bosses per hour
 * and a history. Offers to add a carry when a trade matches one of your prices.
 * Based on Athen by Starred (BSD-3-Clause, see THIRD_PARTY_NOTICES.txt).
 */
public final class CarryCounter extends Feature {
   public static final CarryCounter INSTANCE = new CarryCounter();
   private static final String ID = "carrycounter";
   /** Highest tier per boss, in {@link BossFinder#SHORT} order. */
   private static final int[] MAX_TIER = {5, 5, 5, 4, 4, 5};
   private static final String[] TIERS = {"Any tier", "T1", "T2", "T3", "T4", "T5"};
   private static final Pattern TRADE = Pattern.compile("^Trade completed with (?:\\[.*?] )?(\\w{1,16})!$");
   private static final Pattern COINS = Pattern.compile("^\\+ ([\\d,]+(?:\\.\\d+)?)([kMB]?) coins$");
   private static final Pattern DEATH = Pattern.compile("^☠ (\\w{1,16}) was killed by .+\\.$");
   private static final int MAX_HISTORY = 200;

   /** One customer's order. */
   public static final class Carry {
      public String name;
      public int type;
      /** 0 = any tier. */
      public int tier;
      public int max;
      public int done;
      public long first;
      public long last;
      transient LivingEntity boss;
      transient long spawnedAt;
      transient int bossTier;
      transient boolean brood;
      /** A Broodfather that died and may still turn into the Conjoined Brood: when it died, 0 = none. */
      transient long pending;
      /** When that Broodfather spawned, so the kill time covers both phases. */
      transient long phaseStart;

      String what() {
         return label(this.type, this.tier);
      }
   }

   public static final class Done {
      public String name;
      public int type;
      public int tier;
      public int count;
      public long ms;
      public long at;
   }

   /** How long the Conjoined Brood may take to appear after the Broodfather dies. */
   private static final long BROOD_WAIT_MS = 10_000L;

   private ClientLevel level;
   private String trader;
   private long tradeAt;
   private List<String> hud = List.of();
   /** Bosses already counted, so a dying one isn't picked up again. */
   private final Set<Integer> counted = new HashSet<>();
   private final List<Entity> customers = new ArrayList<>();
   // The "add a carry" rows in the settings.
   private String newName = "";
   private int newCount = 5;
   private int newType = 3;
   private int newTier = 4;

   private CarryCounter() {
      super(ID, "Carry Counter", "Counts slayer carries per player with a HUD, kill times and history. /carry add <player> <amount> <boss> [tier]",
         Category.SLAYERS, false);
   }

   @Override
   public String icon() {
      return "☰";
   }

   @Override
   public int iconColor() {
      return 0xFF55FFFF;
   }

   private static List<Carry> carries() {
      return Cfg.get().carries;
   }

   private static String label(int type, int tier) {
      return BossFinder.SHORT[type] + (tier == 0 ? "" : " T" + tier);
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.dropBosses();
   }

   @Override
   public void init() {
      Cfg.get();
      TextHud.register("Carry Counter", "carrycounter_hud", () -> Cfg.get().pos, new HudPos(0.02F, 0.55F),
         this::isEnabled, () -> Cfg.get().save(), () -> Opts.b(ID, "box", true), () -> Opts.i(ID, "opacity", 60),
         preview -> preview && this.hud.isEmpty() ? List.of("§fSteve §8[§7Void T4§8] §b3§7/§b10 §8(12s, 28/h)", "§fAlex §8[§7Blaze T3§8] §b0§7/§b5") : this.hud);
      Guard.endTick(this::tick);
      ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled()) this.onChat(PlainText.trimmed(message));
      });
      Guard.collectSubmits(ctx -> {
         if (!this.isEnabled() || carries().isEmpty()) return;
         Minecraft mc = Minecraft.getInstance();
         if (mc.level == null) return;
         try {
            float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            if (Opts.b(ID, "boss", true)) {
               for (Carry c : carries()) {
                  if (c.boss != null && c.boss.isAlive()) WorldBoxes.outline(ctx, box(c.boss, pt), Palette.argb(Opts.color(ID, "bossColor", 12)), 2.0F, true);
               }
            }
            if (Opts.b(ID, "player", false)) {
               for (Entity p : this.customers) {
                  if (!p.isRemoved()) WorldBoxes.outline(ctx, box(p, pt), Palette.argb(Opts.color(ID, "playerColor", 11)), 2.0F, true);
               }
            }
         } catch (Throwable ignored) {
         }
      });
      this.commands();
   }

   private static AABB box(Entity e, float pt) {
      return e.getBoundingBox().move(e.getPosition(pt).subtract(e.position()));
   }

   // ---------------------------------------------------------------- tracking

   private void tick(Minecraft mc) {
      if (!this.isEnabled() || mc.player == null || mc.level == null || carries().isEmpty()) {
         if (!this.hud.isEmpty()) this.hud = List.of();
         return;
      }
      if (mc.level != this.level) {
         this.level = mc.level;
         this.dropBosses();
      }
      for (Carry c : new ArrayList<>(carries())) {
         if (c.boss == null) continue;
         if (c.boss.isDeadOrDying()) {
            this.killed(c);
         } else if (c.boss.isRemoved()) {
            if (c.type == BossFinder.TARANTULA && !c.brood) c.phaseStart = c.spawnedAt;
            c.boss = null; // out of range or despawned: not a kill
         }
      }
      // No Conjoined Brood followed: it really was a kill.
      for (Carry c : new ArrayList<>(carries())) {
         if (c.pending != 0L && System.currentTimeMillis() - c.pending >= BROOD_WAIT_MS) this.count(c, c.pending);
      }
      if (mc.player.tickCount % 5 != 0) return;
      boolean sb = Skyblock.inSkyblock();
      if (sb) this.scan(mc);
      this.hud = sb ? this.lines() : List.of();
   }

   private void scan(Minecraft mc) {
      this.customers.clear();
      if (Opts.b(ID, "player", false)) {
         for (Player p : mc.level.players()) {
            if (p != mc.player && wanted(p.getGameProfile().name())) this.customers.add(p);
         }
      }
      for (BossFinder.Found f : BossFinder.scan(mc, 48.0, CarryCounter::wanted)) {
         if (this.counted.contains(f.mob().getId())) continue;
         Carry c = find(f.owner(), f.type(), f.tier());
         if (c == null) continue;
         long now = System.currentTimeMillis();
         if (f.brood()) {
            // The Brood is the same boss's second phase: the Broodfather before it was not a kill of its own.
            for (Carry o : carries()) {
               if (o.type == BossFinder.TARANTULA && o.name.equalsIgnoreCase(c.name)) o.pending = 0L;
            }
            if (c.boss != null) {
               if (c.boss != f.mob()) {
                  this.counted.add(c.boss.getId());
                  c.boss = f.mob();
               }
               c.bossTier = f.tier();
               c.brood = true;
               continue;
            }
         }
         if (c.boss != null) continue;
         // A new Broodfather while the last one is still waiting: the last one was a kill.
         if (c.pending != 0L) {
            this.count(c, c.pending);
            if (!carries().contains(c)) continue;
         }
         c.boss = f.mob();
         c.bossTier = f.tier();
         c.brood = f.brood();
         boolean secondPhase = f.brood() && c.phaseStart != 0L && now - c.phaseStart < 300_000L;
         c.spawnedAt = secondPhase ? c.phaseStart : now - Math.min(f.mob().tickCount, 100) * 50L;
         c.phaseStart = 0L;
         if (secondPhase) continue;
         if (Opts.b(ID, "spawn", true)) Chat.mod("§b" + c.name + "§7's §f" + label(f.type(), f.tier()) + " §7spawned");
         if (Opts.b(ID, "spawnSound", true)) sound(1.4F);
      }
   }

   private static boolean wanted(String name) {
      for (Carry c : carries()) {
         if (c.name.equalsIgnoreCase(name)) return true;
      }
      return false;
   }

   /** The player's order for this boss: exact tier first, then "any". */
   private static Carry find(String name, int type, int tier) {
      Carry any = null;
      for (Carry c : carries()) {
         if (!c.name.equalsIgnoreCase(name) || c.type != type) continue;
         if (c.tier == tier) return c;
         if (c.tier == 0) any = c;
      }
      return any;
   }

   private void killed(Carry c) {
      if (this.counted.size() > 256) this.counted.clear();
      this.counted.add(c.boss.getId());
      c.boss = null;
      // The T5 Tarantula has a second phase, the Conjoined Brood; only that death ends the fight.
      // Hypixel's tag may not show the tier, so an unknown tier waits a moment for the Brood.
      if (c.type == BossFinder.TARANTULA && !c.brood && (c.bossTier == 5 || c.bossTier == 0)) {
         c.phaseStart = c.spawnedAt;
         if (c.bossTier == 0) c.pending = System.currentTimeMillis();
         return;
      }
      this.count(c, System.currentTimeMillis());
   }

   private void count(Carry c, long now) {
      c.pending = 0L;
      if (c.first == 0L) c.first = now;
      c.last = now;
      c.done++;
      if (Opts.b(ID, "kill", true)) {
         Chat.mod("§7Killed §b" + c.name + "§7's boss in §e" + String.format(Locale.ROOT, "%.1fs", (now - c.spawnedAt) / 1000.0)
            + " §8(§b" + c.done + "§7/§b" + c.max + "§8)");
      }
      if (Opts.b(ID, "party", false) && PartyTracker.inParty) Chat.command("pc " + c.name + ": " + c.done + "/" + c.max);
      if (c.done >= c.max) this.finish(c);
      Cfg.get().save();
   }

   private void finish(Carry c) {
      carries().remove(c);
      if (c.done > 0) {
         Done d = new Done();
         d.name = c.name;
         d.type = c.type;
         d.tier = c.tier;
         d.count = c.done;
         d.ms = c.last - c.first;
         d.at = System.currentTimeMillis();
         List<Done> h = Cfg.get().history;
         h.add(d);
         while (h.size() > MAX_HISTORY) h.removeFirst();
      }
      Chat.mod("§aFinished §b" + c.name + "§a's carries: §f" + c.done + "x " + c.what() + (c.done > 1 ? " §7in §e" + time(c.last - c.first) : ""));
      sound(2.0F);
      Cfg.get().save();
   }

   private void dropBosses() {
      for (Carry c : carries()) c.boss = null;
      this.counted.clear();
      this.customers.clear();
   }

   // ---------------------------------------------------------------- chat

   private void onChat(String plain) {
      Matcher m;
      if (plain.startsWith("Trade completed") && (m = TRADE.matcher(plain)).find()) {
         this.trader = m.group(1);
         this.tradeAt = System.currentTimeMillis();
      } else if (plain.startsWith("+ ") && this.trader != null && (m = COINS.matcher(plain)).find()) {
         String who = this.trader;
         this.trader = null;
         if (System.currentTimeMillis() - this.tradeAt > 3000L || !Opts.b(ID, "trade", true)) return;
         double n = Double.parseDouble(m.group(1).replace(",", ""));
         this.offer(who, n * switch (m.group(2)) {
            case "k" -> 1e3;
            case "M" -> 1e6;
            case "B" -> 1e9;
            default -> 1.0;
         } / 1e6);
      } else if (plain.startsWith("☠ ") && (m = DEATH.matcher(plain)).find()) {
         // The customer died: the quest failed, so their boss despawning isn't a kill.
         for (Carry c : carries()) {
            if (!c.name.equals(m.group(1))) continue;
            c.pending = 0L;
            c.phaseStart = 0L;
            if (c.boss != null) {
               this.counted.add(c.boss.getId());
               c.boss = null;
            }
         }
      }
   }

   /** Offers every boss, tier and amount whose price fits the coins received (in millions). */
   private void offer(String who, double millions) {
      MutableComponent out = Component.literal("§b" + who + " §7paid §6" + trim(millions) + "M§7. Add carries:");
      int n = 0;
      Set<String> done = new HashSet<>();
      for (Price p : Price.values()) {
         for (String s : Cfg.get().prices.getOrDefault(p.name(), p.def).split(",")) {
            double price;
            try {
               price = Double.parseDouble(s.trim());
            } catch (NumberFormatException e) {
               continue;
            }
            if (price <= 0.0) continue;
            int count = (int)Math.round(millions / price);
            if (count < 1 || Math.abs(millions - count * price) >= 0.01) continue;
            String args = who + " " + count + " " + BossFinder.SHORT[p.type].toLowerCase(Locale.ROOT) + " " + p.tier;
            if (!done.add(args)) continue;
            n++;
            out.append(Component.literal(" §a[" + count + "x " + label(p.type, p.tier) + "]")
               .withStyle(st -> st.withClickEvent(new ClickEvent.RunCommand("/carry add " + args))));
         }
      }
      if (n > 0) Chat.mod(out);
   }

   /** Prices in millions; several per tier (bulk discounts) are split by commas. Defaults from Athen. */
   enum Price {
      VOID3(3, 3, "0.8, 0.65"), VOID4(3, 4, "1.3, 2.3, 2, 1.5"),
      BLAZE2(4, 2, "2, 1.7, 1.2"), BLAZE3(4, 3, "3.5, 3, 2.5"), BLAZE4(4, 4, "7, 6, 5");

      final int type;
      final int tier;
      final String def;

      Price(int type, int tier, String def) {
         this.type = type;
         this.tier = tier;
         this.def = def;
      }
   }

   // ---------------------------------------------------------------- list

   private boolean add(String name, int count, int type, int tier) {
      if (!name.matches("\\w{1,16}")) {
         Chat.mod("§cThat isn't a player name.");
         return false;
      }
      if (tier > MAX_TIER[type]) {
         Chat.mod("§c" + BossFinder.SHORT[type] + " only goes up to T" + MAX_TIER[type] + ".");
         return false;
      }
      Carry c = null;
      for (Carry x : carries()) {
         if (x.name.equalsIgnoreCase(name) && x.type == type && x.tier == tier) c = x;
      }
      if (c == null) {
         c = new Carry();
         c.name = name;
         c.type = type;
         c.tier = tier;
         carries().add(c);
      }
      c.max += count;
      Cfg.get().save();
      Chat.mod("§aTracking §b" + c.name + " §8[§7" + c.what() + "§8] §b" + c.done + "§7/§b" + c.max + (this.isEnabled() ? "" : " §c(turn on Carry Counter to count)"));
      return true;
   }

   private List<String> lines() {
      List<Carry> l = carries();
      List<String> out = new ArrayList<>(l.size() + 1);
      long now = System.currentTimeMillis();
      for (Carry c : l) {
         StringBuilder sb = new StringBuilder("§f").append(c.name).append(" §8[§7").append(c.what()).append("§8] §b").append(c.done).append("§7/§b").append(c.max);
         if (c.boss != null) {
            sb.append(" §c☠ ").append((now - c.spawnedAt) / 1000L).append('s');
         } else if (c.last != 0L) {
            sb.append(" §8(").append(time(now - c.last));
            if (c.done > 2 && now > c.first) sb.append(", ").append((c.done - 1) * 3_600_000L / (now - c.first)).append("/h");
            sb.append(')');
         }
         out.add(sb.toString());
      }
      return out;
   }

   private static String time(long ms) {
      long s = Math.max(0L, ms) / 1000L;
      return s >= 3600L ? s / 3600L + "h " + s / 60L % 60L + "m" : s >= 60L ? s / 60L + "m " + s % 60L + "s" : s + "s";
   }

   private static String trim(double v) {
      return new java.math.BigDecimal(v).setScale(3, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
   }

   private static void sound(float pitch) {
      ModSounds.play(ID, SoundEvents.NOTE_BLOCK_PLING.value(), pitch, 0.8F);
   }

   // ---------------------------------------------------------------- commands

   private void commands() {
      ClientCommandRegistrationCallback.EVENT.register((d, ctx) -> d.register(ClientCommands.literal("carry")
         .executes(c -> {
            Minecraft mc = Minecraft.getInstance();
            mc.schedule(() -> mc.gui.setScreen(this.createSettingsScreen(null)));
            return 1;
         })
         .then(ClientCommands.literal("add").then(ClientCommands.argument("player", StringArgumentType.word())
            .suggests((c, b) -> {
               String typed = b.getRemainingLowerCase();
               var con = Minecraft.getInstance().getConnection();
               if (con != null) {
                  for (PlayerInfo p : con.getOnlinePlayers()) {
                     String n = p.getProfile().name();
                     if (n.matches("\\w{2,16}") && n.toLowerCase(Locale.ROOT).startsWith(typed)) b.suggest(n);
                  }
               }
               return b.buildFuture();
            })
            .then(ClientCommands.argument("amount", IntegerArgumentType.integer(1, 10_000))
               .then(ClientCommands.argument("boss", StringArgumentType.word())
                  .suggests((c, b) -> {
                     for (String s : BossFinder.SHORT) b.suggest(s.toLowerCase(Locale.ROOT));
                     return b.buildFuture();
                  })
                  .executes(c -> this.addCommand(StringArgumentType.getString(c, "player"), IntegerArgumentType.getInteger(c, "amount"), StringArgumentType.getString(c, "boss"), 0))
                  .then(ClientCommands.argument("tier", IntegerArgumentType.integer(1, 5))
                     .executes(c -> this.addCommand(StringArgumentType.getString(c, "player"), IntegerArgumentType.getInteger(c, "amount"),
                        StringArgumentType.getString(c, "boss"), IntegerArgumentType.getInteger(c, "tier"))))))))
         .then(ClientCommands.literal("remove").then(ClientCommands.argument("player", StringArgumentType.word())
            .suggests((c, b) -> {
               for (Carry x : carries()) b.suggest(x.name);
               return b.buildFuture();
            })
            .executes(c -> {
               String n = StringArgumentType.getString(c, "player");
               boolean gone = carries().removeIf(x -> x.name.equalsIgnoreCase(n));
               if (gone) Cfg.get().save();
               Chat.mod(gone ? "§aRemoved §b" + n : "§c" + n + " has no carries.");
               return 1;
            })))
         .then(ClientCommands.literal("list").executes(c -> {
            if (carries().isEmpty()) Chat.mod("§7No carries. Add one with §f/carry add <player> <amount> <boss> [tier]");
            else for (String s : this.lines()) Chat.mod(s);
            return 1;
         }))
         .then(ClientCommands.literal("clear").executes(c -> {
            carries().clear();
            Cfg.get().save();
            Chat.mod("§aCleared all carries.");
            return 1;
         }))
         .then(ClientCommands.literal("history").executes(c -> {
            List<Done> h = Cfg.get().history;
            int sum = 0;
            for (Done x : h) sum += x.count;
            Chat.mod(h.isEmpty() ? "§7No finished carries yet." : "§bCarry history §7(" + sum + " bosses, " + h.size() + " orders, newest first)");
            for (int i = h.size() - 1; i >= Math.max(0, h.size() - 10); i--) {
               Done x = h.get(i);
               Chat.mod("§f" + x.name + " §7" + x.count + "x " + label(x.type, x.tier) + " §8(" + time(x.ms) + ", " + time(System.currentTimeMillis() - x.at) + " ago)");
            }
            return 1;
         }))));
   }

   private int addCommand(String name, int count, String boss, int tier) {
      for (int i = 0; i < BossFinder.SHORT.length; i++) {
         if (BossFinder.SHORT[i].equalsIgnoreCase(boss)) return this.add(name, count, i, tier) ? 1 : 0;
      }
      Chat.mod("§cUnknown boss. Use rev, tara, sven, void, blaze or vamp.");
      return 0;
   }

   // ---------------------------------------------------------------- settings

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new Settings(parent);
   }

   private static final class Settings extends OptsScreen {
      Settings(Screen parent) {
         super(parent, INSTANCE, s -> ((Settings)s).fill());
      }

      private void fill() {
         CarryCounter m = INSTANCE;
         this.header("Carries");
         for (Carry c : carries()) {
            this.rows.add(new Link(c.name + " (" + c.what() + ")", () -> c.done + "/" + c.max, () -> new CarryScreen(this, c)));
         }
         this.header("Add a carry");
         this.text("Player", "name", 16, () -> m.newName, v -> m.newName = v);
         this.rows.add(new Slider("Amount", 1, 50, 1, () -> m.newCount, v -> m.newCount = (int)Math.round(v), v -> Long.toString(Math.round(v))));
         this.rows.add(new Dropdown("Boss", BossFinder.SHORT, () -> m.newType, v -> m.newType = v));
         this.rows.add(new Dropdown("Tier", TIERS, () -> m.newTier, v -> m.newTier = v));
         this.button("Add this carry", "Add", () -> {
            if (m.add(m.newName.trim(), m.newCount, m.newType, m.newTier)) {
               m.newName = "";
               this.rebuild();
            }
         });
         this.header("Trades (prices in millions)");
         this.toggle("trade", "Offer to add after a trade", true);
         for (Price p : Price.values()) {
            this.text(label(p.type, p.tier) + " price", "none", 40, () -> Cfg.get().prices.getOrDefault(p.name(), p.def), v -> Cfg.get().prices.put(p.name(), v));
         }
         this.header("Alerts");
         this.toggle("spawn", "Boss spawn message", true);
         this.toggle("spawnSound", "Boss spawn sound", true);
         this.toggle("kill", "Kill message with time", true);
         this.toggle("party", "Send count in party chat", false);
         this.header("Highlight");
         this.toggle("boss", "Box around carried bosses", true);
         this.color("bossColor", "Boss color", 12);
         this.toggle("player", "Box around customers", false);
         this.color("playerColor", "Customer color", 11);
         this.header("HUD");
         this.toggle("box", "Background", true);
         this.slider("opacity", "Background opacity", 0, 100, 5, 60, v -> Math.round(v) + "%");
         this.onSave(() -> Cfg.get().save());
         this.onReset(() -> Cfg.get().prices.clear());
      }
   }

   /** Fix one order by hand. */
   private static final class CarryScreen extends FluffyScreen {
      private final Screen back;
      private final Carry carry;

      CarryScreen(Screen parent, Carry carry) {
         super(carry.name, parent);
         this.back = parent;
         this.carry = carry;
      }

      @Override
      protected void buildRows() {
         Carry c = this.carry;
         this.rows.add(new Header(c.what()));
         this.rows.add(new Slider("Done", 0, Math.max(50, c.max), 1, () -> c.done, v -> c.done = (int)Math.round(v), v -> Long.toString(Math.round(v))));
         this.rows.add(new Slider("Ordered", 1, Math.max(50, c.max), 1, () -> c.max, v -> c.max = (int)Math.round(v), v -> Long.toString(Math.round(v))));
         this.rows.add(new Link("Finish now", () -> "Save to history", () -> {
            INSTANCE.finish(c);
            return this.back;
         }));
         this.rows.add(new Link("Remove", () -> "Delete", () -> {
            carries().remove(c);
            return this.back;
         }));
      }

      @Override
      protected void save() {
         Cfg.get().save();
      }
   }

   public static final class Cfg {
      private static Cfg instance;
      public HudPos pos = new HudPos(0.02F, 0.55F);
      public List<Carry> carries = new ArrayList<>();
      public List<Done> history = new ArrayList<>();
      public java.util.Map<String, String> prices = new java.util.HashMap<>();

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load(ID, Cfg.class, Cfg::new);
            Cfg def = new Cfg();
            if (instance.pos == null) instance.pos = def.pos;
            if (instance.carries == null) instance.carries = def.carries;
            if (instance.history == null) instance.history = def.history;
            if (instance.prices == null) instance.prices = def.prices;
            instance.carries.removeIf(c -> c == null || c.name == null || c.type < 0 || c.type >= BossFinder.SHORT.length);
            instance.history.removeIf(c -> c == null || c.name == null || c.type < 0 || c.type >= BossFinder.SHORT.length);
         }
         return instance;
      }

      void save() {
         JsonConfig.save(ID, this);
      }
   }
}
