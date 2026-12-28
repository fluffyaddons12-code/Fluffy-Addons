package com.fluffyaddons.features.itemvalue;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.profileviewer.SkyNetworth;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Item Value: adds the item's price to the bottom of its tooltip, using SkyCofl (sky.coflnet.com) data.
 * Auction House items show the lowest matching BIN, the item's worth with all its upgrades, Cofl's estimate from similar
 * sales (median), its sell volume and the
 * full craft cost (base craft plus every modifier). Bazaar items show instant buy / sell for the stack, weekly buy / sell
 * volume and craft cost. See {@link CoflPrices} for fetching, caching and rate limits.
 *
 * <p>{@link #unitPrice} (used by the Profit Tracker) still reads bulk price lists.
 */
public final class ItemValue extends Feature {
   /** Compiled once instead of on every call (same regex as before). */
   private static final java.util.regex.Pattern RX_TRAILING_ZEROS = java.util.regex.Pattern.compile("0+$");
   public static final ItemValue INSTANCE = new ItemValue();
   private static final String BAZAAR = "https://api.hypixel.net/v2/skyblock/bazaar";
   private static final String[] BIN_SOURCES = {"https://sky.coflnet.com/api/prices/neu", "https://lb.tricked.dev/lowestbins"};
   private static final String[] TIERS = {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC"};
   private static final HttpClient HTTP = com.fluffyaddons.core.util.Http.CLIENT;
   private static final Gson GSON = new Gson();

   /** id → {instant buy, instant sell}. */
   private static volatile Map<String, double[]> bazaar = Map.of();
   private static volatile Map<String, Double> bins = Map.of();
   /** SkyCofl's own list, without the fallback source; Bazaar items are in it too. */
   private static volatile Map<String, Double> cofl = Map.of();
   private static volatile int listVersion;
   private static long bazaarAt;
   private static long binsAt;
   private static boolean bazaarBusy;
   private static boolean binsBusy;
   private static final String ITEMS = "https://api.hypixel.net/v2/resources/skyblock/items";
   /** id → motes sell price (Rift and Rift-transferable items). */
   private static volatile Map<String, Double> motes = Map.of();
   private static long motesAt;
   private static boolean motesBusy;

   private ItemValue() {
      super("itemvalue", "Item Value", "Adds SkyCofl prices to item tooltips: lowest BIN, item value with upgrades, value of similar auctions, volume and full craft cost, or Bazaar buy / sell", Category.TRADING, false);
   }

   @Override
   public String icon() {
      return "$";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD700;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      CoflPrices.start();
      GrubberStacks.init();
      ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
         if (this.isEnabled() && Skyblock.inSkyblock()) {
            try {
               append(stack, lines);
            } catch (Throwable ignored) {
            }
         }
      });
   }

   /**
    * Price of one item by its price-list key (see {@link #key}): Bazaar instant-sell (or sell-offer) price, else lowest BIN,
    * else 0. Keeps the price lists loaded even when the tooltip module is off.
    */
   public static double unitPrice(String key, boolean sellOffer) {
      refresh(false);
      if (key == null) {
         return 0.0;
      }
      double[] bz = bazaar.get(key);
      if (bz == null && key.contains(";")) {
         String[] parts = key.split(";");
         bz = bazaar.get("ENCHANTMENT_" + parts[0] + "_" + parts[1]);
      }
      if (bz != null) {
         return sellOffer ? bz[0] : bz[1];
      }
      Double bin = bins.get(key);
      return bin == null ? 0.0 : bin;
   }

   /**
    * SkyCofl's price for a Hypixel item id (HYPERION, INK_SACK:4, ENCHANTMENT_SHARPNESS_6), else Hypixel's Bazaar sell
    * price, else 0. One download covers every id.
    */
   public static double coflPrice(String id) {
      refresh(false);
      if (id == null || id.isEmpty()) {
         return 0.0;
      }
      String k = id;
      if (id.startsWith("ENCHANTMENT_")) {
         int at = id.lastIndexOf('_');
         k = at > 12 ? id.substring(12, at) + ";" + id.substring(at + 1) : id;
      } else if (id.indexOf(':') > 0) {
         k = id.replace(':', '-');
      }
      Double v = cofl.get(k);
      if (v != null && v > 0.0) {
         return v;
      }
      double[] bz = bazaar.get(id);
      return bz == null ? 0.0 : bz[1];
   }

   /** Lowest BIN of a repo id (HYPERION, SHARPNESS;5), or null when unknown. */
   public static Double lowestBin(String id) {
      refresh(false);
      return bins.get(id);
   }

   public static boolean binsLoaded() {
      return !bins.isEmpty();
   }

   /** What one costs on the Bazaar right now {instant buy, instant sell}, or null when it isn't sold there. */
   public static double[] bazaarPrice(String id) {
      refresh(false);
      return id == null ? null : bazaar.get(id);
   }

   /** SkyCofl's estimate for one of this exact item with its upgrades, or -1 when unknown, still loading or a plain Bazaar item. */
   public static long worth(ItemStack stack) {
      String tag = coflTag(stack);
      return tag == null || !CoflPrices.tagsLoaded() || CoflPrices.onBazaar(tag) ? -1L : CoflPrices.worth(stack);
   }

   /** Changes whenever any price {@link #coflPrice} or {@link #worth} gives may have changed. */
   public static int priceVersion() {
      return listVersion + CoflPrices.worthVersion;
   }

   public static boolean pricesLoading() {
      return cofl.isEmpty() || CoflPrices.worthLoading();
   }

   /** Price-list key of a stack, or null. */
   public static String priceKey(ItemStack stack) {
      try {
         return key(stack);
      } catch (Exception e) {
         return null;
      }
   }

   /** Loads the lowest BINs again when they are over a minute old, for a price that is about to be used. */
   public static void freshBins() {
      if (System.currentTimeMillis() - binsAt > 60_000L) {
         binsAt = 0L;
      }
      refresh(false);
   }

   static void refresh(boolean force) {
      long now = System.currentTimeMillis();
      if (!bazaarBusy && (force || now - bazaarAt > 60_000L)) {
         bazaarBusy = true;
         bazaarAt = now;
         CompletableFuture.runAsync(ItemValue::loadBazaar).whenComplete((v, t) -> bazaarBusy = false);
      }
      if (!binsBusy && (force || now - binsAt > 300_000L)) {
         binsBusy = true;
         binsAt = now;
         CompletableFuture.runAsync(ItemValue::loadBins).whenComplete((v, t) -> binsBusy = false);
      }
   }

   private static void refreshMotes() {
      long now = System.currentTimeMillis();
      if (!motesBusy && now - motesAt > 3_600_000L) {
         motesBusy = true;
         motesAt = now;
         CompletableFuture.runAsync(ItemValue::loadMotes).whenComplete((v, t) -> motesBusy = false);
      }
   }

   private static void loadMotes() {
      try {
         String body = get(ITEMS);
         if (body == null) {
            motesAt = System.currentTimeMillis() - 3_540_000L;
            return;
         }
         Map<String, Double> out = new HashMap<>();
         for (JsonElement e : GSON.fromJson(body, JsonObject.class).getAsJsonArray("items")) {
            JsonObject o = e.getAsJsonObject();
            if (o.has("id") && o.has("motes_sell_price")) {
               out.put(o.get("id").getAsString(), o.get("motes_sell_price").getAsDouble());
            }
         }
         motes = out;
      } catch (Exception ignored) {
         motesAt = System.currentTimeMillis() - 3_540_000L; // retry in a minute
      }
   }

   /** "Motes: 1.2K" line for Rift and Rift-transferable items, McGrubber's Burger bonus included, or null. */
   private static Component moteLine(ItemStack stack, int n) {
      refreshMotes();
      Double m = motes.get(ItemData.id(stack));
      if (m == null || m <= 0) {
         return null;
      }
      int burgers = GrubberStacks.get();
      double each = m * (1.0 + 0.05 * burgers);
      return Component.literal("§dMotes: §5" + (n > 1 ? shortNum(each * n) + " §7(§5" + shortNum(each) + " each§7)" : shortNum(each))
         + (burgers > 0 ? " §8+" + burgers * 5 + "%" : ""));
   }

   private static String get(String url) throws Exception {
      HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
         .header("User-Agent", "FluffyAddons").GET().build(), HttpResponse.BodyHandlers.ofString());
      return r.statusCode() == 200 ? r.body() : null;
   }

   private static void loadBazaar() {
      try {
         String body = get(BAZAAR);
         if (body == null) {
            return;
         }
         JsonObject products = GSON.fromJson(body, JsonObject.class).getAsJsonObject("products");
         Map<String, double[]> out = new HashMap<>();
         for (Map.Entry<String, JsonElement> e : products.entrySet()) {
            JsonObject q = e.getValue().getAsJsonObject().getAsJsonObject("quick_status");
            if (q != null) {
               out.put(e.getKey(), new double[]{q.get("buyPrice").getAsDouble(), q.get("sellPrice").getAsDouble()});
            }
         }
         bazaar = out;
         listVersion++;
      } catch (Exception ignored) {
         bazaarAt = System.currentTimeMillis() - 45_000L; // retry soon
      }
   }

   private static void loadBins() {
      Map<String, Double> out = new HashMap<>();
      for (String src : BIN_SOURCES) {
         try {
            String body = get(src);
            if (body == null) {
               continue;
            }
            JsonObject o = GSON.fromJson(body, JsonObject.class);
            for (Map.Entry<String, JsonElement> e : o.entrySet()) {
               if (e.getValue().isJsonPrimitive()) {
                  out.putIfAbsent(e.getKey(), e.getValue().getAsDouble());
               }
            }
            if (src == BIN_SOURCES[0] && !out.isEmpty()) {
               cofl = Map.copyOf(out);
               listVersion++;
            }
         } catch (Exception ignored) {
         }
      }
      if (!out.isEmpty()) {
         bins = out;
      } else {
         binsAt = System.currentTimeMillis() - 240_000L;
      }
   }

   /** The price-list name of an item: its SkyBlock id, or NAME;tier for pets and NAME;level for single-enchant books. */
   static String key(ItemStack stack) {
      String id = ItemData.id(stack);
      if (id.isEmpty()) {
         return null;
      }
      CompoundTag tag = ItemData.tag(stack);
      if (id.equals("PET") && tag != null) {
         String info = tag.getStringOr("petInfo", "");
         if (!info.isEmpty()) {
            JsonObject p = GSON.fromJson(info, JsonObject.class);
            String type = p.has("type") ? p.get("type").getAsString() : "";
            String tier = p.has("tier") ? p.get("tier").getAsString() : "";
            for (int i = 0; i < TIERS.length; i++) {
               if (TIERS[i].equals(tier)) {
                  return type + ";" + i;
               }
            }
         }
      }
      if (id.equals("ENCHANTED_BOOK") && tag != null) {
         CompoundTag ench = tag.getCompoundOrEmpty("enchantments");
         if (ench.size() == 1) {
            String name = ench.keySet().iterator().next();
            return name.toUpperCase(Locale.ROOT) + ";" + ench.getIntOr(name, 1);
         }
      }
      return id;
   }

   /** SkyCofl item tag: PET_TYPE for pets, ENCHANTMENT_NAME_LEVEL for single-enchant books, RUNE_TYPE for runes. */
   static String coflTag(ItemStack stack) {
      String id = ItemData.id(stack);
      if (id.isEmpty()) {
         return null;
      }
      CompoundTag tag = ItemData.tag(stack);
      if (id.equals("PET")) {
         String info = tag.getStringOr("petInfo", "");
         if (!info.isEmpty()) {
            JsonObject p = GSON.fromJson(info, JsonObject.class);
            if (p.has("type")) {
               return "PET_" + p.get("type").getAsString();
            }
         }
      }
      if (id.equals("ENCHANTED_BOOK")) {
         CompoundTag ench = tag.getCompoundOrEmpty("enchantments");
         if (ench.size() == 1) {
            String name = ench.keySet().iterator().next();
            return "ENCHANTMENT_" + name.toUpperCase(Locale.ROOT) + "_" + ench.getIntOr(name, 1);
         }
      }
      if (id.equals("RUNE") || id.equals("UNIQUE_RUNE")) {
         CompoundTag runes = tag.getCompoundOrEmpty("runes");
         if (runes.size() == 1) {
            return "RUNE_" + runes.keySet().iterator().next().toUpperCase(Locale.ROOT);
         }
      }
      return id;
   }

   private static void append(ItemStack stack, List<Component> lines) {
      List<Component> before = new ArrayList<>(lines);
      appendPrices(stack, lines);
      Config c = c();
      if (!c.showMotes) {
         return;
      }
      Component mote = moteLine(stack, c.multiplyStack ? Math.max(1, stack.getCount()) : 1);
      if (mote != null) {
         if (c.blankLine && lines.size() == before.size()) {
            lines.add(Component.empty());
         }
         lines.add(mote);
      }
   }

   private static void appendPrices(ItemStack stack, List<Component> lines) {
      String tag = coflTag(stack);
      if (tag == null || !CoflPrices.tagsLoaded()) {
         CoflPrices.start();
         return;
      }
      Config c = c();
      int count = Math.max(1, stack.getCount());
      List<Component> out = new ArrayList<>();
      if (CoflPrices.onBazaar(tag)) {
         CoflPrices.Bz bz = CoflPrices.bz(stack, tag);
         if (bz == null) {
            return;
         }
         int n = c.multiplyStack ? count : 1;
         String buy = c.showBuy ? L + "Buy: " + V + priced(bz.buy(), n) : "";
         String sell = c.showSell ? L + "Sell: " + V + priced(bz.sell(), n) : "";
         if (!buy.isEmpty() || !sell.isEmpty()) {
            out.add(Component.literal(buy + (buy.isEmpty() || sell.isEmpty() ? "" : " ") + sell));
         }
         if (c.showVolume) {
            out.add(Component.literal(L + "Vol: " + V + shortNum(bz.buyWeek()) + "/" + shortNum(bz.sellWeek())));
         }
         if (c.showCraft && bz.craft() > 0) {
            out.add(Component.literal(L + "Full Craft Cost: " + V + priced(bz.craft(), n)));
         }
      } else {
         CoflPrices.Ah ah = CoflPrices.ah(stack, tag);
         int n = c.multiplyStack ? count : 1;
         String value = c.showValue ? worthLine(stack, count, n) : "";
         if (ah == null) {
            if (value.isEmpty()) {
               return;
            }
            ah = new CoflPrices.Ah(0L, 0L, 0.0, -1L);
         }
         boolean known = ah.lbin() > 0 || ah.median() > 0;
         // Raw lbin: lowest BIN of the item id, ignoring its modifiers (bulk SkyCofl lowest-BIN list).
         refresh(false);
         String rawKey = key(stack);
         Double raw = rawKey == null ? null : bins.get(rawKey);
         String lb = c.showLbin && ah.lbin() > 0 ? L + "lbin: " + V + big(ah.lbin() * (double) n) : "";
         String rl = c.showRawLbin && raw != null && raw > 0 ? L + "Raw lbin: " + V + big(raw * n) : "";
         if (!lb.isEmpty() || !rl.isEmpty()) {
            out.add(Component.literal(lb + (lb.isEmpty() || rl.isEmpty() ? "" : " ") + rl));
         }
         if (!value.isEmpty()) {
            out.add(Component.literal(value));
         }
         String med = c.showMedian && ah.median() > 0 ? L + "Med: " + V + big(ah.median() * (double) n) : "";
         String vol = c.showVolume && known ? L + "Vol: " + V + volume(ah.volume()) : "";
         if (!med.isEmpty() || !vol.isEmpty()) {
            out.add(Component.literal(med + (med.isEmpty() || vol.isEmpty() ? "" : " ") + vol));
         }
         if (c.showCraft && ah.craft() > 0) {
            out.add(Component.literal(L + "Full Craft Cost: " + V + shortNum(ah.craft() * (double) n)));
         }
      }
      if (out.isEmpty()) {
         return;
      }
      if (c.blankLine) {
         lines.add(Component.empty());
      }
      lines.addAll(out);
   }

   /** What the item is worth with all its upgrades, skin and dye (as in the profile viewer's networth), or "" while unknown. */
   private static String worthLine(ItemStack stack, int count, int n) {
      double v = SkyNetworth.ready() ? SkyNetworth.item(stack) / count * n : 0.0;
      return v > 0.0 ? L + "Item Value: " + V + big(v) : "";
   }

   private static final String L = "§e";
   private static final String V = "§6";

   /** Stack total, with the per-item price in brackets when there is more than one. */
   private static String priced(double each, int n) {
      return n > 1 ? shortNum(each * n) + " §7(" + V + shortNum(each) + " each§7)" : shortNum(each);
   }

   /** Full number with commas (7,587,900), or short when "Short numbers" is on. */
   private static String big(double v) {
      return c().shortNumbers ? shortNum(v) : String.format(Locale.ROOT, "%,.0f", v);
   }

   private static String volume(double v) {
      return v >= 10 || v == Math.rint(v) ? shortNum(Math.round(v)) : trim(String.format(Locale.ROOT, "%.1f", v));
   }

   /** 7.5M, 32.5K, 28.13K, 984.9. */
   public static String shortNum(double v) {
      double a = Math.abs(v);
      if (a >= 1e12) return trim(String.format(Locale.ROOT, "%.2f", v / 1e12)) + "T";
      if (a >= 1e9) return trim(String.format(Locale.ROOT, "%.2f", v / 1e9)) + "B";
      if (a >= 1e6) return trim(String.format(Locale.ROOT, "%.2f", v / 1e6)) + "M";
      if (a >= 1e3) return trim(String.format(Locale.ROOT, "%.2f", v / 1e3)) + "K";
      return trim(String.format(Locale.ROOT, "%.1f", v));
   }

   private static String trim(String s) {
      if (s.indexOf('.') < 0) {
         return s;
      }
      s = RX_TRAILING_ZEROS.matcher(s).replaceAll("");
      return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
   }

   public static final class Config {
      private static Config instance;
      public boolean showBuy = true;
      public boolean showSell = true;
      public boolean showLbin = true;
      public boolean showRawLbin = true;
      /** Worth of the item with its upgrades, skin and dye. */
      public boolean showValue = true;
      public boolean showMedian = true;
      public boolean showVolume = true;
      public boolean showCraft = true;
      public boolean multiplyStack = true;
      /** Short lbin / median (7.59M) instead of full numbers (7,587,900). */
      public boolean shortNumbers = false;
      public boolean blankLine = true;
      /** Motes sell price on Rift and Rift-transferable items. */
      public boolean showMotes = true;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("itemvalue", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("itemvalue", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Item Value", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Lowest BIN (lbin)", () -> c.showLbin, v -> c.showLbin = v));
         this.rows.add(new Toggle("Raw lbin (lowest BIN of the base item)", () -> c.showRawLbin, v -> c.showRawLbin = v));
         this.rows.add(new Toggle("Item Value (with upgrades, skin and dye)", () -> c.showValue, v -> c.showValue = v));
         this.rows.add(new Toggle("Value of similar auctions (Med)", () -> c.showMedian, v -> c.showMedian = v));
         this.rows.add(new Toggle("Volume", () -> c.showVolume, v -> c.showVolume = v));
         this.rows.add(new Toggle("Full craft cost", () -> c.showCraft, v -> c.showCraft = v));
         this.rows.add(new Toggle("Bazaar instant buy price", () -> c.showBuy, v -> c.showBuy = v));
         this.rows.add(new Toggle("Bazaar instant sell price", () -> c.showSell, v -> c.showSell = v));
         this.rows.add(new Toggle("Mote value (Rift items)", () -> c.showMotes, v -> c.showMotes = v));
         this.rows.add(new Toggle("Price for the whole stack", () -> c.multiplyStack, v -> c.multiplyStack = v));
         this.rows.add(new Toggle("Short lbin / Med (7.59M)", () -> c.shortNumbers, v -> c.shortNumbers = v));
         this.rows.add(new Toggle("Empty line above price", () -> c.blankLine, v -> c.blankLine = v));
         this.rows.add(new Link("Refresh prices now", () -> CoflPrices.cached() + " cached", () -> {
            CoflPrices.clear();
            refresh(true);
            return null;
         }));
         this.rows.add(new Link("Prices provided by SkyCofl", () -> "sky.coflnet.com", () -> null));
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
