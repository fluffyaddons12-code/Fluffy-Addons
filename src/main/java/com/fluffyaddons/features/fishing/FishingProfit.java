package com.fluffyaddons.features.fishing;

import org.slf4j.LoggerFactory;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PartyTracker;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.diana.PanelHud;
import com.fluffyaddons.features.itemvalue.ItemValue;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Fishing Profit: what you fished up and what it is worth, minus the bait, for this session and in total.
 * The drop list and which chat lines count follow Feesh by Sleepy-Panda (Apache-2.0).
 */
public final class FishingProfit extends Feature {
   public static final FishingProfit INSTANCE = new FishingProfit();
   private static final String ID = "fishingprofit";
   private static final String[] MODES = {"Sell offer", "Insta sell", "NPC"};
   private static final String GEAR = "Crimson Isle trash gear";
   private static final int RED = 0xFFFF7B7B;

   /** One thing worth counting, from profit_drops.json. */
   private static final class Item {
      String id, name, shown, compact;
      List<String> alt, cat;
      double npc;
      int magma, lotus, essence;
      boolean ignore, chat, announce;

      boolean is(String category) {
         return this.cat != null && this.cat.contains(category);
      }
   }

   /** One priced row, and everything added up. */
   record Row(String id, String shown, int amount, double value) {
   }

   private record Sum(List<Row> rows, List<Row> costs, double gained, double spent) {
      double net() {
         return this.gained - this.spent;
      }
   }

   private record Gain(String id, int amount, long at) {
   }

   private static final Map<String, Item> BY_ID = new HashMap<>();
   private static final Map<String, Item> BY_NAME = new HashMap<>();

   private static final Pattern SACK_LINE = Pattern.compile("^\\s*([+-])([\\d,]+) (.+?) \\(.+\\)\\s*$");
   private static final Pattern COINS = Pattern.compile("You caught (?:an? )?([\\d,]+) Coins!");
   private static final Pattern ICE = Pattern.compile("You caught (?:an? )?Ice Essence x([\\d,]+)!");
   private static final Pattern ICE_BAR = Pattern.compile("\\+([\\d,]+)\\s+Ice Essence\\b");
   private static final Pattern SHARD = Pattern.compile("^\\W*[A-Z]+ CATCH! You caught (?:an? )?(.+ Shard)(?: x(\\d+))?!");
   private static final Pattern HOLE = Pattern.compile("^You caught (an?|x\\d+) (.+ Shard)s?!");
   private static final Pattern CHARM = Pattern.compile("^CHARM! You charmed (?:an?|the) .+ and received (\\d+) (.+ Shard)s?!");
   private static final Pattern SHARE = Pattern.compile("^LOOT SHARE!? You received (an?|\\d+) (.+? Shard)s?\\b.*");
   private static final Pattern BRACKET = Pattern.compile("^\\[NPC] (Agatha|Miria): You reached the ([A-Z]+) Bracket in my contest!$");
   private static final Pattern PET = Pattern.compile("Your .*?(§.)([^§]+?)(?:§.)* (?:§.)*leveled up to level (?:§.)*(100|200)(?:§.)*!");
   /** Things put in the inventory that were not fished. */
   private static final Pattern MOVED = Pattern.compile("^(?:Moved ([\\d,]+) (.+?) from your Sacks to your inventory\\.|\\[Bazaar] (?:Cancelled!|Bought|Claimed) .+|You bought (?:back )?.+|You Supercrafted .+|You canceled your auction for .+)$");
   private static final List<String> TIERS = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "DIVINE", "SPECIAL");

   private static FishingData.Profit session = new FishingData.Profit();
   private static Sum sum;
   private static long sumAt;
   private static boolean sumTotal;

   private static final Map<ItemStack, String> KEYS = new java.util.WeakHashMap<>();
   private Map<String, Integer> before;
   /** Items that left the inventory by hand: picking them up again is no gain. */
   private final Map<String, Gain> owed = new HashMap<>();
   private final List<Gain> recent = new ArrayList<>();
   /** Bazaar and craft lines since the last sack message. */
   private final List<String> sackSkip = new ArrayList<>();
   private long quietUntil;
   private long petsUntil;
   private long sacksUntil;
   private long shurikenAt;
   private int shurikens = -1;
   private String closing = "";
   private int tick;

   private FishingProfit() {
      super(ID, "Fishing Profit", "Counts what you fish up and what it is worth, minus bait, for this session and in total", Category.FISHING, false);
   }

   @Override
   public String icon() {
      return "$";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD166;
   }

   private static FishingData.Profit data() {
      return Fishing.data().profit;
   }

   private static boolean active() {
      return INSTANCE.isEnabled() && Fishing.counting(Opts.i(ID, "idle", 180));
   }

   @Override
   public void init() {
      Fishing.use(this, false);
      try (InputStream in = FishingProfit.class.getResourceAsStream("/assets/fluffyaddons/fishing/profit_drops.json")) {
         List<Item> all = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), new TypeToken<List<Item>>() {}.getType());
         for (Item i : all) {
            BY_ID.put(i.id, i);
            BY_NAME.put(i.name.toLowerCase(Locale.ROOT), i);
            if (i.alt != null) for (String a : i.alt) BY_NAME.putIfAbsent(a.toLowerCase(Locale.ROOT), i);
         }
      } catch (Exception e) {
         LoggerFactory.getLogger("fluffyaddons").error("Could not read the fishing drop list", e);
      }
      ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
      Fishing.WORLD_CHANGES.add(() -> {
         this.quiet(3500);
         this.owed.clear();
         this.shurikens = -1;
      });
      Fishing.SECONDS.add(() -> {
         if (!active()) return;
         session.seconds++;
         data().seconds++;
         Fishing.changed();
      });
      Fishing.REELS.add(() -> {
         if (!active()) return;
         session.catches++;
         data().catches++;
         Fishing.changed();
      });
      Fishing.DROPS.add(d -> {
         if (!this.isEnabled()) return;
         Item i = BY_NAME.get(d.name().toLowerCase(Locale.ROOT));
         if (i != null && i.chat) add(i.id, d.amount() * d.change());
      });
      FishingBait.USED.add(FishingProfit::cost);
      Fishing.CHAT.add(this::onChat);
      ChatBus.listen((message, overlay) -> {
         if (!this.isEnabled() || !Fishing.here()) return;
         String s = message.getString();
         if (overlay) {
            if (s.contains("Ice Essence") && active() && Fishing.on("Jerry")) {
               Matcher m = ICE_BAR.matcher(Skyblock.strip(s));
               if (m.find()) add("ESSENCE_ICE", Fishing.amount(m.group(1)));
            }
         } else if (s.contains("[Sacks]") && Skyblock.strip(s).startsWith("[Sacks]")) {
            if (active() && Fishing.now() > this.sacksUntil) this.sacks(message);
         } else if (s.contains("leveled up to level ")) {
            this.petDone(ItemData.formatted(message));
         }
      });
      PanelHud.register(this, "Fishing Profit", ID, 170, 60, 0xFFFFD166, () -> Fishing.fished(300), FishingProfit::panel)
         .onBadge(() -> {
            Fishing.data().flip(ID);
            sum = null;
            Fishing.changed();
         }).onReset(() -> reset(Fishing.data().total(ID)));
   }

   static void reset(boolean total) {
      if (total) Fishing.data().profit = new FishingData.Profit();
      else session = new FishingData.Profit();
      sum = null;
      Fishing.changed();
   }

   // ---------------------------------------------------------------- counting

   private static void add(String id, int amount) {
      if (amount == 0) return;
      bump(session.items, id, amount);
      bump(data().items, id, amount);
      sum = null;
      Fishing.changed();
   }

   private static void bump(Map<String, Integer> to, String id, int amount) {
      int n = to.getOrDefault(id, 0) + amount;
      if (n > 0) to.put(id, n);
      else to.remove(id);
   }

   private static void cost(String id) {
      if (!active()) return;
      bump(session.costs, id, 1);
      bump(data().costs, id, 1);
      sum = null;
      Fishing.changed();
   }

   private void quiet(long ms) {
      this.quietUntil = Math.max(this.quietUntil, Fishing.now() + ms);
   }

   private void onTick(Minecraft mc) {
      if (++this.tick % 5 != 0) return;
      if (mc.player == null || !Fishing.here() || !this.isEnabled()) {
         this.before = null;
         return;
      }
      long now = Fishing.now();
      Screen screen = mc.gui.screen();
      if (screen instanceof AbstractContainerScreen<?> c && !(screen instanceof InventoryScreen)) {
         // Nothing is counted in a menu: whatever moves there came from the menu.
         this.closing = c.getTitle().getString();
         this.before = null;
         if (this.closing.contains("Sack") || this.closing.contains("Compactor")) this.sacksUntil = now + 35_000L;
         return;
      }
      if (!this.closing.isEmpty()) {
         // Bought and claimed items can arrive a little after the menu is gone.
         boolean auction = this.closing.contains("Auction") || this.closing.contains("Confirm Purchase") || this.closing.contains("Your Bids");
         boolean slow = this.closing.contains("Bazaar") || this.closing.contains("Order options") || this.closing.contains("Instant Buy") || this.closing.contains("➜") || this.closing.contains("Offer Pets");
         this.closing = "";
         this.quiet(auction ? 5000 : slow ? 2000 : 750);
      }
      if (now < this.quietUntil) {
         this.before = null;
         return;
      }
      Map<String, Integer> have = this.count(mc, screen);
      Map<String, Integer> old = this.before;
      this.before = have;
      this.shurikens(mc, now);
      if (old == null || have.equals(old)) return;
      this.recent.removeIf(g -> now - g.at > 2000L);
      this.owed.values().removeIf(g -> now - g.at > 10_000L);
      for (Map.Entry<String, Integer> e : old.entrySet()) {
         int lost = e.getValue() - have.getOrDefault(e.getKey(), 0);
         if (lost <= 0) continue;
         Item i = BY_ID.get(e.getKey());
         Item big = i.compact == null ? null : BY_NAME.get(i.compact.toLowerCase(Locale.ROOT));
         if (big != null && have.getOrDefault(big.id, 0) > old.getOrDefault(big.id, 0)) {
            // A Personal Compactor turned it into the bigger item, which is counted below.
            if (active()) add(i.id, -lost);
         } else {
            Gain was = this.owed.get(i.id);
            this.owed.put(i.id, new Gain(i.id, lost + (was == null ? 0 : was.amount), now));
         }
      }
      for (Map.Entry<String, Integer> e : have.entrySet()) {
         int got = e.getValue() - old.getOrDefault(e.getKey(), 0);
         if (got <= 0) continue;
         Item i = BY_ID.get(e.getKey());
         Gain back = this.owed.remove(i.id);
         if (back != null) {
            if (back.amount > got) this.owed.put(i.id, new Gain(i.id, back.amount - got, back.at));
            got -= Math.min(got, back.amount);
         }
         if (got == 0 || !active() || i.id.contains(";") && now < this.petsUntil) continue;
         this.recent.add(new Gain(i.id, got, now));
         add(i.id, got);
         if (i.announce) this.announce(i);
      }
   }

   /** Everything you carry, so moving, wearing or holding an item changes nothing. */
   private Map<String, Integer> count(Minecraft mc, Screen screen) {
      Map<String, Integer> out = new HashMap<>();
      if (screen instanceof InventoryScreen inv) {
         for (Slot s : inv.getMenu().slots) if (s.container != mc.player.getInventory() || s.getContainerSlot() != 8) put(out, s.getItem());
         put(out, inv.getMenu().getCarried());
         return out;
      }
      Inventory v = mc.player.getInventory();
      for (int i = 0; i < v.getContainerSize(); i++) if (i != 8) put(out, v.getItem(i));
      return out;
   }

   private static void put(Map<String, Integer> to, ItemStack s) {
      if (s.isEmpty()) return;
      String id = KEYS.get(s);
      if (id == null) KEYS.put(s, id = read(s));
      if (!id.isEmpty()) to.merge(id, s.getCount(), Integer::sum);
   }

   /** The id in the drop list, or "" for anything else. */
   private static String read(ItemStack s) {
      String key = ItemValue.priceKey(s);
      if (key == null) return "";
      if (key.contains(";")) {
         if (ItemData.id(s).equals("PET")) {
            if (!Skyblock.strip(s.getHoverName().getString()).startsWith("[Lvl 1]")) return "";
         } else {
            key = "ENCHANTMENT_" + key.replace(';', '_');
         }
      }
      Item i = BY_ID.get(key);
      return i == null || i.ignore ? "" : i.id;
   }

   private void shurikens(Minecraft mc, long now) {
      int n = 0;
      for (int i = 0; i < 8; i++) {
         ItemStack s = mc.player.getInventory().getItem(i);
         if (!s.isEmpty() && ItemData.id(s).equals("FAKE_SHURIKEN")) n += s.getCount();
      }
      if (n > 0 && mc.options.keyUse.isDown()) this.shurikenAt = now;
      if (n == this.shurikens - 1 && now - this.shurikenAt < 1000L) cost("FAKE_SHURIKEN");
      this.shurikens = n;
   }

   /** These items came from you, not from the water: whatever was counted for them just now is taken back. */
   private void notFished(String line, int amount) {
      Item best = null;
      String low = line.toLowerCase(Locale.ROOT);
      int length = 0;
      for (Map.Entry<String, Item> e : BY_NAME.entrySet()) {
         if (e.getKey().length() > length && low.contains(e.getKey())) {
            best = e.getValue();
            length = e.getKey().length();
         }
      }
      if (best == null) return;
      long now = Fishing.now();
      int left = amount;
      for (int i = this.recent.size() - 1; i >= 0 && left > 0; i--) {
         Gain g = this.recent.get(i);
         if (!g.id.equals(best.id) || now - g.at > 2000L) continue;
         int n = Math.min(left, g.amount);
         add(g.id, -n);
         left -= n;
         this.recent.remove(i);
      }
      // Not in the inventory yet: ignored when it arrives in the next seconds.
      if (left > 0) this.owed.put(best.id, new Gain(best.id, left, now - 7000L));
   }

   private void onChat(String s) {
      if (!this.isEnabled()) return;
      Matcher m;
      if (s.startsWith("You consumed a Moby-Duck")) {
         cost("MOBY_DUCK_COLLECTOR_EDITION");
      } else if (s.startsWith("[NPC] Kat: I was able to upgrade your pet")) {
         this.petsUntil = Fishing.now() + 7000L;
      } else if (s.startsWith("Trade completed with") || s.startsWith("You cancelled the trade") || s.endsWith("cancelled the trade!")) {
         this.quiet(2000);
      } else if (s.startsWith("You have successfully transferred your items from this stash to your sacks")) {
         this.sacksUntil = Fishing.now() + 35_000L;
      } else if (s.startsWith("> Your ") && s.endsWith("has fully charged!")) {
         add(s.contains("thunder") ? "THUNDER_IN_A_BOTTLE" : s.contains("Storm") ? "STORM_IN_A_BOTTLE" : "HURRICANE_IN_A_BOTTLE", 1);
      } else if (s.startsWith("[NPC] ")) {
         if (!(m = BRACKET.matcher(s)).matches()) return;
         int t = TIERS.indexOf(m.group(2));
         if (t < 0) return;
         boolean agatha = m.group(1).equals("Agatha");
         add(agatha ? "AGATHA_COUPON" : "MIRIA_COUPON", 10 + t * 5);
         add("ESSENCE_FOREST", (agatha ? 10 : 20) + t * 10);
      } else if ((s.startsWith("Moved ") || s.startsWith("[Bazaar] ") || s.startsWith("You bought ") || s.startsWith("You Supercrafted ") || s.startsWith("You canceled "))
         && (m = MOVED.matcher(s)).matches()) {
         if (m.group(2) == null) this.notFished(s, Integer.MAX_VALUE);
         else this.notFished(m.group(2), Fishing.amount(m.group(1)));
         // The sacks report the same items up to 30 seconds later.
         if (!s.startsWith("Moved ")) this.sackSkip.add(s.toLowerCase(Locale.ROOT));
         if (this.sackSkip.size() > 20) this.sackSkip.remove(0);
      } else if (active() && (s.contains("You caught ") || s.startsWith("CHARM! ") || s.startsWith("LOOT SHARE"))) {
         this.caught(s);
      }
   }

   private void caught(String s) {
      Matcher m;
      if ((m = COINS.matcher(s)).find()) {
         long n = Long.parseLong(m.group(1).replace(",", ""));
         session.coins += n;
         data().coins += n;
         sum = null;
         Fishing.changed();
      } else if ((m = ICE.matcher(s)).find()) {
         add("ESSENCE_ICE", Fishing.amount(m.group(1)));
      } else if ((m = SHARD.matcher(s)).find()) {
         shard(m.group(1), Fishing.amount(m.group(2)));
      } else if ((m = CHARM.matcher(s)).find()) {
         shard(m.group(2), Fishing.amount(m.group(1)));
      } else if ((m = HOLE.matcher(s)).find() || (m = SHARE.matcher(s)).find()) {
         String n = m.group(1);
         shard(m.group(2), n.startsWith("a") ? 1 : Fishing.amount(n.replace("x", "")));
      }
   }

   private static void shard(String name, int n) {
      Item i = BY_NAME.get(name.toLowerCase(Locale.ROOT));
      if (i != null) add(i.id, n);
   }

   private void sacks(Component message) {
      Map<Item, int[]> moved = new HashMap<>();
      List<Component> hovers = new ArrayList<>();
      hovers(message, hovers);
      for (Component h : hovers) {
         for (String line : Skyblock.strip(h.getString()).split("\n")) {
            Matcher m = SACK_LINE.matcher(line);
            Item i = m.matches() ? BY_NAME.get(m.group(3).trim().toLowerCase(Locale.ROOT)) : null;
            if (i != null && !i.ignore) moved.computeIfAbsent(i, k -> new int[2])[m.group(1).equals("+") ? 0 : 1] += Fishing.amount(m.group(2));
         }
      }
      for (Map.Entry<Item, int[]> e : moved.entrySet()) {
         Item i = e.getKey();
         int[] n = e.getValue();
         String low = i.name.toLowerCase(Locale.ROOT);
         if (n[0] == 0 || this.sackSkip.stream().anyMatch(s -> s.contains(low))) continue;
         Item big = i.compact == null ? null : BY_NAME.get(i.compact.toLowerCase(Locale.ROOT));
         boolean compacted = n[1] > 0 && big != null && moved.containsKey(big) && moved.get(big)[0] > 0;
         add(i.id, compacted ? n[0] - n[1] : n[0]);
         if (i.announce) this.announce(i);
      }
      this.sackSkip.clear();
   }

   private static void hovers(Component c, List<Component> out) {
      if (c.getStyle().getHoverEvent() instanceof HoverEvent.ShowText t && !out.contains(t.value())) out.add(t.value());
      for (Component s : c.getSiblings()) hovers(s, out);
   }

   /** A pet you leveled while fishing is worth its price at the top level minus the fresh one. */
   private void petDone(String line) {
      Matcher m = PET.matcher(line);
      if (!m.find() || !active()) return;
      String name = m.group(2).trim();
      if (FishingAlerts.longPet(name) != m.group(3).equals("200")) return;
      int tier = "fa956d".indexOf(m.group(1).charAt(1));
      if (tier >= 0) add(name.toUpperCase(Locale.ROOT).replace(' ', '_') + ";" + tier + "+" + m.group(3), 1);
   }

   private void announce(Item i) {
      if (!Opts.b(ID, "announce", false) || !PartyTracker.inParty) return;
      Chat.command("pc Dropped " + Fishing.an(i.name.replace("[Lvl 1] ", "")) + "!");
   }

   // ---------------------------------------------------------------- prices

   private static double price(String id, int mode) {
      int plus = id.indexOf('+');
      if (plus > 0) return Math.max(0, ItemValue.unitPrice(id, false) - ItemValue.unitPrice(id.substring(0, plus), false));
      Item i = BY_ID.get(id);
      double npc = i == null ? 0 : i.npc;
      if (i != null) {
         if (i.magma > 0) return i.magma * price("MAGMA_FISH", mode);
         if (i.lotus > 0) return i.lotus * price("LOTUS", mode);
         if (i.is(GEAR)) {
            int gear = Opts.i(ID, "gear", 0);
            if (gear == 1 && i.essence > 0) return i.essence * ItemValue.unitPrice("ESSENCE_CRIMSON", mode == 0);
            if (gear == 2) return npc;
         }
      }
      if (mode == 2) return npc;
      double p = ItemValue.unitPrice(id, mode == 0);
      return p > 0 ? p : npc;
   }

   private static Sum priced(FishingData.Profit p) {
      int mode = Opts.i(ID, "price", 0);
      List<Row> rows = new ArrayList<>();
      double gained = p.coins;
      if (p.coins > 0) rows.add(new Row("coins", "§6Fished Coins", 0, p.coins));
      for (Map.Entry<String, Integer> e : p.items.entrySet()) {
         double v = price(e.getKey(), mode) * e.getValue();
         gained += v;
         rows.add(new Row(e.getKey(), shown(e.getKey()), e.getValue(), v));
      }
      List<Row> costs = new ArrayList<>();
      double spent = 0;
      for (Map.Entry<String, Integer> e : p.costs.entrySet()) {
         double v = price(e.getKey(), mode) * e.getValue();
         spent += v;
         costs.add(new Row(e.getKey(), shown(e.getKey()), e.getValue(), v));
      }
      // At NPC prices a dye is worth little, but still the drop to look at.
      rows.sort((a, b) -> {
         boolean x = dye(a.id, mode), y = dye(b.id, mode);
         return x != y ? x ? -1 : 1 : Double.compare(b.value, a.value);
      });
      costs.sort((a, b) -> Double.compare(b.value, a.value));
      return new Sum(rows, costs, gained, spent);
   }

   private static boolean dye(String id, int mode) {
      return mode == 2 && id.startsWith("DYE_");
   }

   private static String shown(String id) {
      Item i = BY_ID.get(id);
      if (i != null) return i.shown.replace("§k", "");
      int plus = id.indexOf('+');
      String base = plus > 0 ? id.substring(0, id.indexOf(';')) : id;
      StringBuilder b = new StringBuilder(plus > 0 ? "§7[Lvl " + id.substring(plus + 1) + "] §" + "fa956d".charAt(id.charAt(plus - 1) - '0') : "§f");
      for (String w : base.split("_")) b.append(w.charAt(0)).append(w.substring(1).toLowerCase(Locale.ROOT)).append(' ');
      return b.toString().trim();
   }

   private static Sum sum(boolean total) {
      long now = Fishing.now();
      // Prices change slowly; a new drop clears this right away.
      if (sum == null || sumTotal != total || now - sumAt > 5000L) {
         sum = priced(total ? data() : session);
         sumTotal = total;
         sumAt = now;
      }
      return sum;
   }

   // ---------------------------------------------------------------- shown

   static String coins(double v) {
      double a = Math.abs(v);
      String s = a >= 1e9 ? String.format(Locale.ROOT, "%.2fB", a / 1e9) : a >= 1e6 ? String.format(Locale.ROOT, "%.1fM", a / 1e6)
         : a >= 1e4 ? String.format(Locale.ROOT, "%.0fk", a / 1e3) : a >= 1e3 ? String.format(Locale.ROOT, "%.1fk", a / 1e3) : String.valueOf(Math.round(a));
      return v < 0 ? "-" + s : s;
   }

   private static PanelHud.Panel panel(boolean preview) {
      PanelHud.Panel p = new PanelHud.Panel("Fishing Profit");
      if (preview) {
         p.badge = "Session";
         return p.row("§9Emperor's Skull", "1.2M", "x3").row("§aMagmafish", "840k", "x210").row("Net profit", "2.0M", null, PanelHud.GOOD).row("Per hour", "4.1M").row("Time", "29m 10s");
      }
      boolean total = Fishing.data().total(ID);
      FishingData.Profit d = total ? data() : session;
      if (d.empty()) return null;
      p.badge = total ? "Total" : "Session";
      Sum s = sum(total);
      int max = Opts.i(ID, "lines", 6);
      double min = Opts.n(ID, total ? "hideTotal" : "hide", total ? 100 : 0) * 1000.0;
      boolean each = Opts.b(ID, "each", false);
      int mode = Opts.i(ID, "price", 0);
      int shown = 0, types = 0;
      double other = 0;
      for (Row r : s.rows) {
         if (shown < max && (r.value >= min || dye(r.id, mode))) {
            shown++;
            p.row(r.shown, coins(r.value), r.amount == 0 ? null : "x" + Fishing.num(r.amount) + (each ? " @ " + coins(r.value / r.amount) : ""));
         } else {
            types++;
            other += r.value;
         }
      }
      if (types > 0) p.row(types + " more", coins(other));
      if (Opts.b(ID, "costs", true) && s.spent > 0) {
         if (Opts.b(ID, "costList", false)) for (Row r : s.costs) p.row(r.shown, "-" + coins(r.value), "x" + Fishing.num(r.amount), RED);
         else p.row("Bait and more", "-" + coins(s.spent), null, RED);
      }
      double net = Opts.b(ID, "costs", true) ? s.net() : s.gained;
      p.row("Net profit", coins(net), null, net < 0 ? RED : PanelHud.GOOD);
      if (Opts.b(ID, "hour", true) && d.seconds > 0) p.row("Per hour", coins(net * 3600 / d.seconds));
      if (Opts.b(ID, "catches", true) && d.catches > 0) p.row("Catches", Fishing.num(d.catches), coins(net / d.catches) + " each");
      if (Opts.b(ID, "time", true)) p.row("Time", Fishing.time(d.seconds), active() ? null : "paused");
      return p;
   }

   // ---------------------------------------------------------------- for commands

   private static String tail(boolean total) {
      return " [" + (total ? "Total" : "Session") + ", " + MODES[Math.max(0, Math.min(2, Opts.i(ID, "price", 0)))].toLowerCase(Locale.ROOT) + "]";
   }

   /** "Net profit is 2.0M (4.1M/h) in 29m 10s [Session, sell offer]", or null with nothing counted. */
   static String net(boolean total) {
      FishingData.Profit d = total ? data() : session;
      if (!INSTANCE.isEnabled() || d.empty()) return null;
      double net = priced(d).net();
      return "Net profit is " + coins(net) + (d.seconds > 0 ? " (" + coins(net * 3600 / d.seconds) + "/h)" : "") + " in " + Fishing.time(d.seconds) + tail(total);
   }

   /** The most valuable item at this place, counted from 1. */
   static String top(boolean total, int place) {
      FishingData.Profit d = total ? data() : session;
      if (!INSTANCE.isEnabled() || d.empty() || place < 1) return null;
      List<Row> rows = priced(d).rows;
      return place > rows.size() ? null : "Top " + place + " is " + line(rows.get(place - 1)) + tail(total);
   }

   static String item(boolean total, String search) {
      FishingData.Profit d = total ? data() : session;
      if (!INSTANCE.isEnabled() || d.empty()) return null;
      String low = search.toLowerCase(Locale.ROOT);
      Row part = null;
      for (Row r : priced(d).rows) {
         String name = Skyblock.strip(r.shown).toLowerCase(Locale.ROOT);
         if (name.equals(low)) return line(r) + tail(total);
         if (part == null && name.contains(low)) part = r;
      }
      return part == null ? null : line(part) + tail(total);
   }

   private static String line(Row r) {
      return (r.amount == 0 ? "" : Fishing.num(r.amount) + "x ") + Skyblock.strip(r.shown) + ": " + coins(r.value);
   }

   /** Sets how many of an item were fished. False for a name that is not in the list. */
   static boolean set(boolean total, String name, int amount) {
      Item i = BY_NAME.get(name.toLowerCase(Locale.ROOT));
      if (i == null) i = BY_ID.get(name.toUpperCase(Locale.ROOT).replace(' ', '_'));
      if (i == null) return false;
      Map<String, Integer> items = (total ? data() : session).items;
      if (amount > 0) items.put(i.id, amount);
      else items.remove(i.id);
      sum = null;
      Fishing.changed();
      return true;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         PanelHud.options(s, ID, 0xFFFFD166);
         s.header("Prices")
            .dropdown("price", "Bazaar price", MODES, 0)
            .dropdown("gear", "Crimson Isle trash gear", new String[]{"Lowest BIN", "Salvaged to essence", "NPC"}, 0)
            .header("Lines")
            .slider("lines", "Items shown", 1, 30, 1, 6, v -> String.valueOf(Math.round(v)))
            .slider("hide", "Session: hide below", 0, 1000, 10, 0, v -> coins(v * 1000))
            .slider("hideTotal", "Total: hide below", 0, 5000, 50, 100, v -> coins(v * 1000))
            .toggle("each", "Price of one", false)
            .toggle("costs", "Subtract bait, shurikens and Moby-Ducks", true)
            .toggle("costList", "List each cost", false)
            .toggle("hour", "Per hour", true)
            .toggle("catches", "Catches", true)
            .toggle("time", "Time", true)
            .header("More")
            .toggle("announce", "Tell the party about rare items", false);
         FishingTrackers.idleRow(s);
         PanelHud.clickRow(s, "Switch view or reset");
         s.onSave(() -> sum = null);
      });
   }
}
