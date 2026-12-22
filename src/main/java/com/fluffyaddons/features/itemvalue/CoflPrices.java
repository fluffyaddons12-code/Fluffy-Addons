package com.fluffyaddons.features.itemvalue;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.fluffyaddons.core.util.ItemData;
import java.lang.ref.WeakReference;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.regex.Pattern;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/**
 * Prices from SkyCofl (sky.coflnet.com). All requests run on one background thread, are batched (the price estimate and
 * craft breakdown endpoints take many items per request) and stay under Cofl's public limits (30 per 10s, 100 per
 * minute per IP) with a local limit of 15 per 10s / 60 per minute, plus a pause on HTTP 429.
 */
final class CoflPrices {
   private static final String API = "https://sky.coflnet.com/api";
   private static final HttpClient HTTP = com.fluffyaddons.core.util.Http.CLIENT;
   private static final Gson GSON = new Gson();
   private static final long AH_TTL = 300_000L;
   private static final long BZ_TTL = 60_000L;
   private static final long FAIL_TTL = 60_000L;
   private static final int BATCH = 16;
   private static final int MAX_PENDING = 64;
   private static final Set<String> SKIP_KEYS = Set.of("uuid", "uid", "timestamp", "originTag", "bossId", "spawnedFor", "goal_name", "names_found");
   /** Gifts, cakes, trophies and the like carry other players' names and ids; those never leave the game. */
   private static final Pattern PERSONAL = Pattern.compile("(?i)player|recipient|sender|owner|initiator|uuid");
   private static final Pattern RARITY = Pattern.compile("COMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|SPECIAL|ULTIMATE|SUPREME|ADMIN");

   /** Auction House estimate: lowest matching BIN, median of similar sales, 24h volume, full craft cost (-1 = unknown). */
   record Ah(long lbin, long median, double volume, long craft) {
   }

   /** Bazaar prices per item: instant buy, instant sell, weekly buy / sell volume, craft cost per item (-1 = unknown). */
   record Bz(double buy, double sell, long buyWeek, long sellWeek, long craft) {
   }

   private record Entry<T>(T value, long at) {
   }

   /** What a batch needs to send for one item. */
   private record Pending(String key, JsonObject slot, JsonObject represent) {
   }

   private static final Map<String, Entry<Ah>> AH = new ConcurrentHashMap<>();
   private static final Map<String, Entry<Bz>> BZ = new ConcurrentHashMap<>();
   private static final Map<String, Entry<Long>> BZ_CRAFT = new ConcurrentHashMap<>();
   private static final Map<String, Pending> AH_PENDING = new ConcurrentHashMap<>();
   private static final Map<String, Pending> CRAFT_PENDING = new ConcurrentHashMap<>();
   private static final Set<String> BZ_PENDING = ConcurrentHashMap.newKeySet();
   private static volatile Set<String> bazaarTags = Set.of();
   private static volatile long tagsAt;
   private static volatile long pausedUntil;
   private static long prunedAt;
   private static final Deque<Long> SENT = new ArrayDeque<>();
   private static ScheduledExecutorService worker;

   private CoflPrices() {
   }

   static synchronized void start() {
      if (worker == null) {
         worker = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "FluffyAddons-Cofl");
            t.setDaemon(true);
            return t;
         });
         worker.scheduleWithFixedDelay(CoflPrices::tick, 0L, 400L, TimeUnit.MILLISECONDS);
      }
   }

   static void clear() {
      AH.clear();
      BZ.clear();
      BZ_CRAFT.clear();
      WORTH.clear();
      synchronized (QUOTES) {
         QUOTES.clear();
      }
      worthVersion++;
      tagsAt = 0L;
   }

   static int cached() {
      return AH.size() + BZ.size();
   }

   static boolean tagsLoaded() {
      return !bazaarTags.isEmpty();
   }

   static boolean onBazaar(String tag) {
      return tag != null && bazaarTags.contains(tag);
   }

   // ---- lookups (render thread) ----

   /** Cached estimate for an Auction House item, queuing a fetch when missing or stale. Null until loaded. */
   static Ah ah(ItemStack stack, String tag) {
      CompoundTag extra = ItemData.tag(stack);
      JsonObject plain = plain(extra, true);
      String key = tag + plain;
      Entry<Ah> e = AH.get(key);
      long now = System.currentTimeMillis();
      if ((e == null || now - e.at > (e.value == null ? FAIL_TTL : AH_TTL)) && !AH_PENDING.containsKey(key) && AH_PENDING.size() < MAX_PENDING) {
         AH_PENDING.put(key, new Pending(key, slot(stack, extra), represent(stack, tag, extra)));
      }
      return e == null ? null : e.value;
   }

   /** Cached Bazaar prices for a tag, queuing a fetch when missing or stale. Null until loaded. */
   static Bz bz(ItemStack stack, String tag) {
      long now = System.currentTimeMillis();
      Entry<Bz> e = BZ.get(tag);
      if ((e == null || now - e.at > BZ_TTL) && BZ_PENDING.size() < MAX_PENDING) {
         BZ_PENDING.add(tag);
      }
      Entry<Long> c = BZ_CRAFT.get(tag);
      if ((c == null || now - c.at > AH_TTL) && !CRAFT_PENDING.containsKey(tag) && CRAFT_PENDING.size() < MAX_PENDING) {
         CRAFT_PENDING.put(tag, new Pending(tag, null, represent(stack, tag, ItemData.tag(stack))));
      }
      if (e == null || e.value == null) {
         return null;
      }
      long craft = c == null || c.value == null ? -1L : c.value;
      Bz b = e.value;
      return craft == b.craft ? b : new Bz(b.buy, b.sell, b.buyWeek, b.sellWeek, craft);
   }

   // ---- worth of exact items (networth, storage and trade values) ----

   private static final long WORTH_TTL = 600_000L;
   /** The endpoint answers for 90 items at most. */
   private static final int WORTH_BATCH = 45;
   private static final Map<String, Entry<Long>> WORTH = new ConcurrentHashMap<>();
   private static final Map<ItemStack, Quote> QUOTES = new WeakHashMap<>();
   private static final ConcurrentLinkedQueue<Quote> ASKED = new ConcurrentLinkedQueue<>();
   private static volatile long worthPausedUntil;
   /** Goes up whenever new estimates arrived. */
   static volatile int worthVersion;

   private static final class Quote {
      final WeakReference<ItemStack> stack;
      volatile long value = -1L;
      volatile long at;
      volatile boolean queued = true;

      Quote(ItemStack stack) {
         this.stack = new WeakReference<>(stack);
      }
   }

   /** Cofl's estimate for one of this exact item (upgrades included), or -1 while unknown. Cheap: the work is on the worker. */
   static long worth(ItemStack stack) {
      synchronized (QUOTES) {
         Quote q = QUOTES.get(stack);
         if (q == null) {
            QUOTES.put(stack, q = new Quote(stack));
            ASKED.add(q);
         } else if (!q.queued && System.currentTimeMillis() - q.at > WORTH_TTL) {
            q.queued = true;
            ASKED.add(q);
         }
         return q.value;
      }
   }

   static boolean worthLoading() {
      return !ASKED.isEmpty() && System.currentTimeMillis() > worthPausedUntil;
   }

   private static void answer(Quote q, Entry<Long> e) {
      q.value = e.value;
      q.at = e.at;
      q.queued = false;
   }

   private static void flushWorth() {
      long now = System.currentTimeMillis();
      Map<String, List<Quote>> batch = new LinkedHashMap<>();
      JsonArray slots = new JsonArray();
      boolean news = false;
      for (Quote q; slots.size() < WORTH_BATCH && (q = ASKED.poll()) != null; ) {
         ItemStack st = q.stack.get();
         if (st == null) {
            continue; // the viewer or chest is closed already
         }
         CompoundTag extra = ItemData.tag(st);
         String key = plain(extra, true).toString();
         Entry<Long> known = WORTH.get(key);
         if (known != null && now - known.at < WORTH_TTL) {
            answer(q, known);
            news = true;
            continue;
         }
         List<Quote> same = batch.get(key);
         if (same == null) {
            batch.put(key, same = new ArrayList<>());
            slots.add(slot(st, extra));
         }
         same.add(q);
      }
      if (!batch.isEmpty()) {
         JsonArray est = null;
         try {
            JsonObject inv = new JsonObject();
            inv.add("slots", slots);
            JsonObject req = new JsonObject();
            req.addProperty("jsonNbt", GSON.toJson(inv));
            String body = post("/price/nbt", req);
            est = body == null ? null : GSON.fromJson(body, JsonArray.class);
         } catch (Exception ignored) {
         }
         if (est == null) {
            // Cofl can't be reached: callers keep using the price lists, and this batch is asked again in a minute.
            worthPausedUntil = now + FAIL_TTL;
            batch.values().forEach(ASKED::addAll);
         } else {
            boolean matches = est.size() == batch.size();
            int i = 0;
            for (Map.Entry<String, List<Quote>> b : batch.entrySet()) {
               JsonElement e = matches ? est.get(i++) : null;
               long v = e != null && e.isJsonObject() ? (long) num(e.getAsJsonObject(), "median") : 0L;
               Entry<Long> known = new Entry<>(v > 0L ? v : -1L, now);
               WORTH.put(b.getKey(), known);
               b.getValue().forEach(q -> answer(q, known));
            }
            news = true;
         }
      }
      if (news) {
         worthVersion++;
      }
   }

   // ---- worker ----

   private static void tick() {
      try {
         long now = System.currentTimeMillis();
         if (now < pausedUntil) {
            return;
         }
         if (now - prunedAt > 60_000L) {
            prunedAt = now;
            AH.values().removeIf(e -> now - e.at > 2 * AH_TTL);
            BZ.values().removeIf(e -> now - e.at > 10 * BZ_TTL);
            BZ_CRAFT.values().removeIf(e -> now - e.at > 2 * AH_TTL);
            WORTH.values().removeIf(e -> now - e.at > WORTH_TTL);
         }
         if (now - tagsAt > 3_600_000L && allow()) {
            tagsAt = now;
            loadTags();
            return;
         }
         if (!AH_PENDING.isEmpty() && allow(2)) {
            flushAh();
            return;
         }
         if (!BZ_PENDING.isEmpty() && allow()) {
            Iterator<String> it = BZ_PENDING.iterator();
            String tag = it.next();
            it.remove();
            loadSnapshot(tag);
            return;
         }
         if (!CRAFT_PENDING.isEmpty() && allow()) {
            flushCraft();
            return;
         }
         // Last and with a smaller share of the limit, so a big profile never holds up tooltips.
         if (!ASKED.isEmpty() && now > worthPausedUntil && allow(1, 10, 45)) {
            flushWorth();
         }
      } catch (Throwable ignored) {
      }
   }

   private static boolean allow() {
      return allow(1);
   }

   /** Local rate limit: at most 15 requests per 10 seconds and 60 per minute. */
   private static boolean allow(int n) {
      return allow(n, 15, 60);
   }

   private static synchronized boolean allow(int n, int per10s, int perMinute) {
      long now = System.currentTimeMillis();
      while (!SENT.isEmpty() && now - SENT.peekFirst() > 60_000L) {
         SENT.pollFirst();
      }
      int recent = 0;
      for (long t : SENT) {
         if (now - t <= 10_000L) {
            recent++;
         }
      }
      if (recent + n > per10s || SENT.size() + n > perMinute) {
         return false;
      }
      for (int i = 0; i < n; i++) {
         SENT.addLast(now);
      }
      return true;
   }

   private static String send(HttpRequest.Builder b) throws Exception {
      HttpResponse<String> r = HTTP.send(b.timeout(Duration.ofSeconds(20)).header("User-Agent", "FluffyAddons").build(),
         HttpResponse.BodyHandlers.ofString());
      if (r.statusCode() == 429) {
         long wait = r.headers().firstValue("Retry-After").map(v -> {
            try {
               return Long.parseLong(v.trim()) * 1000L;
            } catch (NumberFormatException e) {
               return 30_000L;
            }
         }).orElse(30_000L);
         pausedUntil = System.currentTimeMillis() + Math.max(10_000L, wait);
         return null;
      }
      return r.statusCode() == 200 ? r.body() : null;
   }

   private static String get(String path) throws Exception {
      return send(HttpRequest.newBuilder(URI.create(API + path)).GET());
   }

   private static String post(String path, JsonElement body) throws Exception {
      return send(HttpRequest.newBuilder(URI.create(API + path)).header("Content-Type", "application/json")
         .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body))));
   }

   private static void loadTags() {
      try {
         String body = get("/items/bazaar/tags");
         if (body != null) {
            Set<String> out = new HashSet<>();
            for (JsonElement e : GSON.fromJson(body, JsonArray.class)) {
               out.add(e.getAsString());
            }
            if (!out.isEmpty()) {
               bazaarTags = out;
               worthVersion++;
               return;
            }
         }
      } catch (Exception ignored) {
      }
      tagsAt = System.currentTimeMillis() - 3_540_000L; // retry in a minute
   }

   private static void loadSnapshot(String tag) {
      long now = System.currentTimeMillis();
      try {
         String body = get("/bazaar/" + tag + "/snapshot");
         if (body != null) {
            JsonObject o = GSON.fromJson(body, JsonObject.class);
            BZ.put(tag, new Entry<>(new Bz(num(o, "buyPrice"), num(o, "sellPrice"), (long) num(o, "buyMovingWeek"),
               (long) num(o, "sellMovingWeek"), -1L), now));
            return;
         }
      } catch (Exception ignored) {
      }
      Entry<Bz> old = BZ.get(tag);
      BZ.put(tag, new Entry<>(old == null ? null : old.value, now - BZ_TTL + FAIL_TTL / 2));
   }

   private static List<Pending> take(Map<String, Pending> pending) {
      List<Pending> batch = new ArrayList<>();
      for (Iterator<Pending> it = pending.values().iterator(); it.hasNext() && batch.size() < BATCH; ) {
         batch.add(it.next());
      }
      return batch;
   }

   private static void flushAh() {
      List<Pending> batch = take(AH_PENDING);
      long now = System.currentTimeMillis();
      JsonArray slots = new JsonArray();
      JsonArray reps = new JsonArray();
      for (Pending p : batch) {
         slots.add(p.slot);
         reps.add(p.represent);
      }
      JsonArray est = null;
      JsonArray craft = null;
      try {
         JsonObject inv = new JsonObject();
         inv.add("slots", slots);
         JsonObject req = new JsonObject();
         req.addProperty("jsonNbt", GSON.toJson(inv));
         String body = post("/price/nbt", req);
         est = body == null ? null : GSON.fromJson(body, JsonArray.class);
      } catch (Exception ignored) {
      }
      try {
         String body = post("/mod/pricing/breakdown", reps);
         craft = body == null ? null : GSON.fromJson(body, JsonArray.class);
      } catch (Exception ignored) {
      }
      for (int i = 0; i < batch.size(); i++) {
         Pending p = batch.get(i);
         AH_PENDING.remove(p.key);
         JsonElement e = est != null && i < est.size() ? est.get(i) : null;
         long craftCost = craft != null && i < craft.size() ? craftCost(craft.get(i)) : -1L;
         if (e == null || !e.isJsonObject()) {
            AH.put(p.key, new Entry<>(null, now));
            continue;
         }
         JsonObject o = e.getAsJsonObject();
         long median = (long) num(o, "median");
         AH.put(p.key, new Entry<>(new Ah((long) num(o, "lbin"), median, num(o, "volume"), craftCost), now));
         // Same question as the item's worth, so it needs no request of its own.
         WORTH.put(p.key.substring(p.key.indexOf('{')), new Entry<>(median > 0L ? median : -1L, now));
      }
   }

   private static void flushCraft() {
      List<Pending> batch = take(CRAFT_PENDING);
      long now = System.currentTimeMillis();
      JsonArray reps = new JsonArray();
      for (Pending p : batch) {
         reps.add(p.represent);
      }
      JsonArray craft = null;
      try {
         String body = post("/mod/pricing/breakdown", reps);
         craft = body == null ? null : GSON.fromJson(body, JsonArray.class);
      } catch (Exception ignored) {
      }
      for (int i = 0; i < batch.size(); i++) {
         Pending p = batch.get(i);
         CRAFT_PENDING.remove(p.key);
         long c = craft != null && i < craft.size() ? craftCost(craft.get(i)) : -1L;
         BZ_CRAFT.put(p.key, new Entry<>(c, craft == null ? now - AH_TTL + FAIL_TTL : now));
      }
   }

   /**
    * Full craft cost from a pricing breakdown: the cost to craft the base item (its "id" modifier, or the base item price
    * when it has no recipe) plus every modifier (reforge, stars, enchants, recomb, gems, scrolls, ...).
    */
   private static long craftCost(JsonElement e) {
      if (e == null || !e.isJsonObject() || !e.getAsJsonObject().has("craftPrice")) {
         return -1L;
      }
      long base = 0L;
      long id = -1L;
      long mods = 0L;
      for (JsonElement el : e.getAsJsonObject().getAsJsonArray("craftPrice")) {
         JsonObject p = el.getAsJsonObject();
         long price = (long) num(p, "price");
         JsonElement attr = p.get("attribute");
         if (attr == null || attr.isJsonNull()) {
            base = price;
         } else if ("id".equals(attr.getAsString())) {
            id = price;
         } else {
            mods += Math.max(0L, price);
         }
      }
      long total = (id > 0 ? id : base) + mods;
      return total > 0 ? total : -1L;
   }

   private static double num(JsonObject o, String k) {
      JsonElement e = o.get(k);
      return e == null || e.isJsonNull() ? 0.0 : e.getAsDouble();
   }

   // ---- item conversion ----

   /** The item as a mineflayer inventory slot, the format /api/price/nbt reads. */
   private static JsonObject slot(ItemStack stack, CompoundTag extra) {
      JsonObject display = new JsonObject();
      // Only the rarity line: prices don't depend on the rest, and names and lore can mention players.
      JsonArray lore = new JsonArray();
      List<String> lines = ItemData.lore(stack);
      for (int i = lines.size() - 1; i >= 0; i--) {
         if (RARITY.matcher(lines.get(i)).find()) {
            lore.add(lines.get(i));
            break;
         }
      }
      JsonObject loreList = new JsonObject();
      loreList.addProperty("type", "string");
      loreList.add("value", lore);
      display.add("Lore", typed("list", loreList));
      JsonObject root = new JsonObject();
      root.add("ExtraAttributes", typed(extra, true));
      root.add("display", typed("compound", display));
      JsonObject nbt = typed("compound", root);
      nbt.addProperty("name", "");
      JsonObject slot = new JsonObject();
      slot.addProperty("type", 1);
      slot.addProperty("count", 1);
      slot.addProperty("metadata", 0);
      slot.addProperty("name", "item");
      slot.add("nbt", nbt);
      return slot;
   }

   /** The item as an ItemRepresent, the format /api/mod/pricing/breakdown reads. */
   private static JsonObject represent(ItemStack stack, String tag, CompoundTag extra) {
      JsonObject o = new JsonObject();
      o.addProperty("itemName", stack.getHoverName().getString());
      o.addProperty("tag", tag);
      o.addProperty("count", 1);
      JsonObject attrs = plain(extra, true);
      o.add("extraAttributes", attrs);
      JsonElement ench = attrs.get("enchantments");
      o.add("enchantments", ench != null && ench.isJsonObject() ? ench : new JsonObject());
      return o;
   }

   private static boolean personal(String key) {
      return SKIP_KEYS.contains(key) || PERSONAL.matcher(key).find();
   }

   /** A string tag; pet data (JSON in a string) loses the pet's own ids, so equal pets also share one lookup. */
   private static String text(Tag t) {
      String s = t.asString().orElse("");
      if (s.startsWith("{") && s.contains("\"type\"")) {
         try {
            JsonObject o = GSON.fromJson(s, JsonObject.class);
            o.remove("uuid");
            o.remove("uniqueId");
            return GSON.toJson(o);
         } catch (RuntimeException ignored) {
         }
      }
      return s;
   }

   private static JsonObject typed(String type, JsonElement value) {
      JsonObject o = new JsonObject();
      o.addProperty("type", type);
      o.add("value", value);
      return o;
   }

   /** Prismarine-nbt style typed JSON ({type, value}) of a tag. */
   private static JsonObject typed(Tag t, boolean top) {
      return switch (t.getId()) {
         case Tag.TAG_BYTE -> typed("byte", new JsonPrimitive(t.asNumber().orElse(0).byteValue()));
         case Tag.TAG_SHORT -> typed("short", new JsonPrimitive(t.asNumber().orElse(0).shortValue()));
         case Tag.TAG_INT -> typed("int", new JsonPrimitive(t.asNumber().orElse(0).intValue()));
         case Tag.TAG_LONG -> {
            long v = t.asNumber().orElse(0).longValue();
            JsonArray a = new JsonArray();
            a.add((int) (v >> 32));
            a.add((int) v);
            yield typed("long", a);
         }
         case Tag.TAG_FLOAT -> typed("float", new JsonPrimitive(t.asNumber().orElse(0).floatValue()));
         case Tag.TAG_DOUBLE -> typed("double", new JsonPrimitive(t.asNumber().orElse(0).doubleValue()));
         case Tag.TAG_STRING -> typed("string", new JsonPrimitive(text(t)));
         case Tag.TAG_LIST -> {
            String inner = "end";
            JsonArray a = new JsonArray();
            if (t instanceof ListTag l) {
               for (Tag el : l) {
                  JsonObject te = typed(el, false);
                  if (te != null) {
                     inner = te.get("type").getAsString();
                     a.add(te.get("value"));
                  }
               }
            }
            JsonObject v = new JsonObject();
            v.addProperty("type", inner);
            v.add("value", a);
            yield typed("list", v);
         }
         case Tag.TAG_COMPOUND -> {
            JsonObject v = new JsonObject();
            if (t instanceof CompoundTag c) {
               for (String k : c.keySet()) {
                  Tag el = c.get(k);
                  if (el == null || top && personal(k)) {
                     continue;
                  }
                  JsonObject te = typed(el, false);
                  if (te != null) {
                     v.add(k, te);
                  }
               }
            }
            yield typed("compound", v);
         }
         default -> null;
      };
   }

   /** Plain JSON of a compound (numbers, strings, arrays, objects), sorted so it works as a cache key. */
   private static JsonObject plain(CompoundTag c, boolean top) {
      JsonObject o = new JsonObject();
      List<String> keys = new ArrayList<>(c.keySet());
      keys.sort(null);
      for (String k : keys) {
         if (top && personal(k)) {
            continue;
         }
         JsonElement e = plain(c.get(k));
         if (e != null) {
            o.add(k, e);
         }
      }
      return o;
   }

   private static JsonElement plain(Tag t) {
      if (t == null) {
         return null;
      }
      return switch (t.getId()) {
         case Tag.TAG_BYTE, Tag.TAG_SHORT, Tag.TAG_INT, Tag.TAG_LONG -> new JsonPrimitive(t.asNumber().orElse(0).longValue());
         case Tag.TAG_FLOAT, Tag.TAG_DOUBLE -> new JsonPrimitive(t.asNumber().orElse(0).doubleValue());
         case Tag.TAG_STRING -> new JsonPrimitive(text(t));
         case Tag.TAG_LIST -> {
            JsonArray a = new JsonArray();
            if (t instanceof ListTag l) {
               for (Tag el : l) {
                  JsonElement pe = plain(el);
                  a.add(pe == null ? JsonNull.INSTANCE : pe);
               }
            }
            yield a;
         }
         case Tag.TAG_COMPOUND -> t instanceof CompoundTag c ? plain(c, false) : null;
         default -> null;
      };
   }
}
