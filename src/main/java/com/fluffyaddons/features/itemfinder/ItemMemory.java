package com.fluffyaddons.features.itemfinder;

import com.fluffyaddons.core.FeatureConfig;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.ProfileLookup;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.TabLines;
import com.fluffyaddons.features.itemlist.ItemRepo;
import com.fluffyaddons.features.profileviewer.PvItems;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.LoggerFactory;

/**
 * What was last seen in each storage place, per account and SkyBlock profile. Everything here runs on the game thread,
 * except reading and writing the file and reading the profile from the server.
 *
 * <p>A place is "name|page" ("Ender Chest|2", "Wardrobe|1") or "@x y z" for an island chest.
 */
final class ItemMemory {
   static final String INVENTORY = "Inventory|1";
   private static final String SACKS = "Sacks|1";
   private static final Pattern PAGE = Pattern.compile("\\(?(\\d+)/\\d+\\)?");
   private static final Pattern BACKPACK = Pattern.compile("Backpack.*\\(Slot #(\\d+)\\)");
   private static final Pattern STORED = Pattern.compile("Stored: ([\\d,]+)");
   private static final Pattern GEM = Pattern.compile("^\\s*(Rough|Flawed|Fine)(?: Gemstones?)?: ([\\d,]+)");
   private static final Pattern PROFILE = Pattern.compile("Profile: ([A-Za-z]+)");
   /** Menus whose title starts with one of these hold your items. */
   private static final String[] MENUS = {"Accessory Bag", "Personal Vault", "Fishing Bag", "Potion Bag", "Quiver", "Rift Storage", "Sack of Sacks"};
   private static final long API_MS = 600_000L;
   private static final Gson GSON = new Gson();

   record Item(ItemStack stack, long count) {
   }

   /** @param at when it was seen, 0 for items from the profile on the server */
   record Place(long at, List<Item> items) {
   }

   private static final Map<String, Place> SEEN = new LinkedHashMap<>();
   private static final Map<String, JsonElement> ENCODED = new HashMap<>();
   /** From the server, only used for places not seen in game. */
   private static Map<String, Place> api = Map.of();
   private static long apiAt;
   static String apiState = "";

   private static String profile = "";
   /** Account and profile that SEEN belongs to. */
   private static String loaded = "";
   private static boolean loading;
   private static CompletableFuture<Void> writing = CompletableFuture.completedFuture(null);
   /** Goes up with every change, so the open search knows to refresh. */
   static int version;

   private ItemMemory() {
   }

   // ----- profile -----

   static void profile(String name) {
      profile = name;
   }

   private static String owner() {
      String tab = TabLines.find("Profile: ");
      if (tab != null) {
         Matcher m = PROFILE.matcher(tab);
         if (m.find()) profile = m.group(1);
      }
      var user = Minecraft.getInstance().player;
      return profile.isEmpty() || user == null ? "" : user.getUUID() + "-" + profile;
   }

   static String profileName() {
      return profile;
   }

   // ----- places -----

   /** The place a menu shows, or null when it isn't storage. */
   static String menuPlace(String title) {
      Matcher bp = BACKPACK.matcher(title);
      if (bp.find()) return "Backpack|" + bp.group(1);
      Matcher m = PAGE.matcher(title);
      int page = m.find() ? Integer.parseInt(m.group(1)) : 1;
      String name = PAGE.matcher(title).replaceAll("").trim();
      if (name.equals("Ender Chest")) return "Ender Chest|" + page;
      for (String menu : MENUS) if (name.startsWith(menu)) return menu + "|" + page;
      if (name.endsWith("Wardrobe")) return name + "|" + page;
      if (name.startsWith("Your Equipment")) return "Equipment|1";
      return name.endsWith(" Sack") || name.endsWith(" Sacks") ? SACKS : null;
   }

   static String chestPlace(BlockPos p) {
      return "@" + p.getX() + " " + p.getY() + " " + p.getZ();
   }

   /** Position of an island chest, null for other places. */
   static BlockPos chestPos(String place) {
      if (!place.startsWith("@")) return null;
      String[] n = place.substring(1).split(" ");
      return new BlockPos(Integer.parseInt(n[0]), Integer.parseInt(n[1]), Integer.parseInt(n[2]));
   }

   static List<String> chests() {
      List<String> out = new ArrayList<>();
      for (String k : SEEN.keySet()) if (k.startsWith("@")) out.add(k);
      return out;
   }

   static String label(String place) {
      if (place.startsWith("@")) return "Island chest " + place.substring(1).replace(" ", ", ");
      int bar = place.indexOf('|');
      String name = place.substring(0, bar), page = place.substring(bar + 1);
      boolean numbered = name.equals("Ender Chest") || name.equals("Backpack") || name.equals("Wardrobe") || !page.equals("1");
      return numbered ? name + " " + page : name;
   }

   /** The command that opens a place, or null. */
   static String command(String place) {
      int bar = place.indexOf('|');
      if (bar < 0) return null;
      String page = place.substring(bar + 1);
      return switch (place.substring(0, bar)) {
         case "Ender Chest" -> "enderchest " + page;
         case "Backpack" -> "backpack " + page;
         case "Accessory Bag" -> "accessories";
         case "Wardrobe" -> "wardrobe";
         case "Equipment", "Equipment Wardrobe" -> "equipment";
         case "Sacks", "Sack of Sacks" -> "sacks";
         case "Fishing Bag" -> "fishingbag";
         case "Potion Bag" -> "potionbag";
         case "Quiver" -> "quiver";
         default -> null;
      };
   }

   // ----- items -----

   private static final Pattern SPACES = Pattern.compile("\\s+");

   /** What an item is called in the search. Enchanted Books go by their first enchantment. */
   static String name(ItemStack st) {
      if (ItemData.id(st).equals("ENCHANTED_BOOK")) {
         List<String> lore = ItemData.lore(st);
         if (!lore.isEmpty() && !Skyblock.strip(lore.get(0)).isBlank()) return lore.get(0) + " §7(Book)";
      }
      return ItemData.formatted(st.getHoverName());
   }

   /** Same for every copy of an item, wherever it is. */
   static String key(ItemStack st) {
      if (ItemData.id(st).equals("ENCHANTED_BOOK")) return plain(name(st));
      return plain(PlainText.of(st.getHoverName()));
   }

   private static String plain(String s) {
      return SPACES.matcher(Skyblock.strip(s)).replaceAll(" ").trim().toLowerCase(Locale.ROOT);
   }

   private static long number(String s) {
      return Long.parseLong(s.replace(",", ""));
   }

   /** Remembers what a menu holds. Buttons and panes have no SkyBlock id, so only real items are kept. */
   static void capture(String place, AbstractContainerMenu menu, long openMs) {
      load();
      if (loaded.isEmpty()) return;
      boolean sack = place.equals(SACKS);
      List<Item> items = new ArrayList<>();
      boolean any = false;
      for (Slot slot : menu.slots) {
         if (slot.container instanceof Inventory) continue;
         ItemStack st = slot.getItem();
         if (st.isEmpty()) continue;
         any = true;
         if (sack) sackItem(st, items);
         else if (!ItemData.id(st).isEmpty()) items.add(new Item(st.copy(), st.getCount()));
      }
      // An empty menu is either an empty chest or one closed before its items arrived.
      if (!any && (!place.startsWith("@") || openMs < 500L)) return;
      if (sack) {
         if (items.isEmpty()) return;
         items = mergeSacks(items);
      }
      items.removeIf(i -> i.count <= 0);
      put(place, items);
   }

   private static void sackItem(ItemStack st, List<Item> out) {
      for (String l : ItemData.lore(st)) {
         String line = Skyblock.strip(l);
         Matcher m = STORED.matcher(line);
         if (m.find()) {
            out.add(new Item(st.copyWithCount(1), number(m.group(1))));
            return;
         }
         m = GEM.matcher(line);
         if (m.find()) {
            // One button holds three sizes of a gemstone.
            ItemStack gem = st.copyWithCount(1);
            String base = PlainText.trimmed(st.getHoverName()).replace("Gemstones", "Gemstone");
            gem.set(DataComponents.CUSTOM_NAME, Component.literal("§f" + m.group(1) + " " + base));
            gem.remove(DataComponents.CUSTOM_DATA);
            out.add(new Item(gem, number(m.group(2))));
         }
      }
   }

   /** Each menu shows one sack, so the items of the others stay as they were. */
   private static List<Item> mergeSacks(List<Item> now) {
      Map<String, Item> all = new LinkedHashMap<>();
      Place old = SEEN.get(SACKS);
      if (old != null) for (Item i : old.items) all.put(key(i.stack), i);
      for (Item i : now) all.put(key(i.stack), i);
      return new ArrayList<>(all.values());
   }

   private static void put(String place, List<Item> items) {
      SEEN.put(place, new Place(System.currentTimeMillis(), items));
      ENCODED.remove(place);
      version++;
      save();
   }

   static void forget(String place) {
      if (SEEN.remove(place) != null) {
         ENCODED.remove(place);
         version++;
         save();
      }
   }

   static void clear() {
      load();
      SEEN.clear();
      ENCODED.clear();
      version++;
      save();
   }

   /** Every known place with its items: your inventory first, then what was seen last. */
   static Map<String, Place> all() {
      load();
      Map<String, Place> out = new LinkedHashMap<>();
      var player = Minecraft.getInstance().player;
      if (player != null && Opts.b(ItemFinder.ID, "worn", true)) {
         List<Item> own = new ArrayList<>();
         for (int i = 0; i <= 40; i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (!ItemData.id(st).isEmpty() && !ItemData.id(st).equals("SKYBLOCK_MENU")) own.add(new Item(st, st.getCount()));
         }
         out.put(INVENTORY, new Place(System.currentTimeMillis(), own));
      }
      if (loaded.isEmpty()) return out;
      SEEN.entrySet().stream().sorted((a, b) -> Long.compare(b.getValue().at, a.getValue().at)).forEach(e -> out.put(e.getKey(), e.getValue()));
      if (Opts.b(ItemFinder.ID, "api", true)) {
         for (Map.Entry<String, Place> e : api.entrySet()) {
            Place seen = SEEN.get(e.getKey());
            if (seen == null) {
               out.put(e.getKey(), e.getValue());
            } else if (e.getKey().equals(SACKS)) {
               // Only the sacks opened in game are known there; the rest comes from the profile.
               java.util.Set<String> known = new java.util.HashSet<>();
               for (Item i : seen.items) known.add(key(i.stack));
               List<Item> both = new ArrayList<>(seen.items);
               for (Item i : e.getValue().items) if (!known.contains(key(i.stack))) both.add(i);
               out.put(SACKS, new Place(seen.at, both));
            }
         }
      }
      return out;
   }

   // ----- file -----

   private static Path file(String owner) {
      return FeatureConfig.dir().resolve("itemfinder").resolve(owner + ".json");
   }

   private static RegistryOps<JsonElement> ops() {
      var level = Minecraft.getInstance().level;
      return level == null ? null : level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
   }

   /** Starts reading the file of the profile being played, if it isn't in memory yet. */
   static void load() {
      String owner = owner();
      if (owner.equals(loaded) || owner.isEmpty()) return;
      RegistryOps<JsonElement> ops = ops();
      if (ops == null) return;
      loaded = owner;
      SEEN.clear();
      ENCODED.clear();
      api = Map.of();
      apiAt = 0L;
      apiState = "";
      version++;
      loading = true;
      // After any write still going on, so it never reads half a file.
      CompletableFuture<Void> before = writing;
      before.handleAsync((x, t) -> read(file(owner), ops)).whenComplete((got, err) -> Minecraft.getInstance().execute(() -> {
         if (!owner.equals(loaded)) return;
         loading = false;
         if (err != null) LoggerFactory.getLogger("fluffyaddons").error("Item Finder could not read its file", err);
         // A menu closed while the file was read is newer.
         if (got != null) {
            boolean newer = !SEEN.isEmpty();
            got.forEach(SEEN::putIfAbsent);
            if (newer) save();
         }
         version++;
      }));
   }

   static boolean loading() {
      return loading;
   }

   private static Map<String, Place> read(Path f, RegistryOps<JsonElement> ops) {
      Map<String, Place> out = new LinkedHashMap<>();
      if (!Files.exists(f)) return out;
      JsonObject root;
      try {
         root = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
      } catch (Exception e) {
         throw new RuntimeException(e);
      }
      for (Map.Entry<String, JsonElement> e : root.entrySet()) {
         JsonObject p = e.getValue().getAsJsonObject();
         List<Item> items = new ArrayList<>();
         for (JsonElement el : p.getAsJsonArray("items")) {
            JsonObject o = el.getAsJsonObject();
            ItemStack.CODEC.parse(ops, o.get("item")).result().ifPresent(st -> items.add(new Item(st, o.get("n").getAsLong())));
         }
         out.put(e.getKey(), new Place(p.get("at").getAsLong(), items));
      }
      return out;
   }

   private static JsonElement encode(Place p, RegistryOps<JsonElement> ops) {
      JsonArray items = new JsonArray();
      for (Item i : p.items) {
         ItemStack.CODEC.encodeStart(ops, i.stack).result().ifPresent(el -> {
            JsonObject o = new JsonObject();
            o.addProperty("n", i.count);
            o.add("item", el);
            items.add(o);
         });
      }
      JsonObject o = new JsonObject();
      o.addProperty("at", p.at);
      o.add("items", items);
      return o;
   }

   /** Only the place that changed is encoded again; the text is put together and written off the game thread. */
   private static void save() {
      RegistryOps<JsonElement> ops = ops();
      if (ops == null || loaded.isEmpty() || loading) return;
      JsonObject root = new JsonObject();
      SEEN.forEach((k, p) -> root.add(k, ENCODED.computeIfAbsent(k, x -> encode(p, ops))));
      Path f = file(loaded);
      writing = writing.handleAsync((x, t) -> {
         try {
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(root));
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
         } catch (Exception e) {
            LoggerFactory.getLogger("fluffyaddons").error("Item Finder could not save", e);
         }
         return null;
      });
   }

   static void finish() {
      writing.join();
   }

   // ----- your profile on the server -----

   /** Asks for your profile, so places you haven't opened yet can be searched too. At most every ten minutes. */
   static void fetch() {
      long now = System.currentTimeMillis();
      if (loaded.isEmpty() || !Opts.b(ItemFinder.ID, "api", true) || now - apiAt < API_MS) return;
      apiAt = now;
      apiState = "Loading your profile...";
      String owner = loaded, cute = profile;
      ProfileLookup.get(Minecraft.getInstance().getUser().getName()).thenApplyAsync(res -> {
         ItemRepo.load(false);
         return fromProfile(res.body(), cute);
      }).whenComplete((got, err) -> Minecraft.getInstance().execute(() -> {
         if (!owner.equals(loaded)) return;
         if (err != null || got == null) {
            apiState = "Your profile couldn't be loaded";
            apiAt = System.currentTimeMillis() - API_MS + 60_000L;
         } else {
            apiState = got.isEmpty() ? "Your inventory API is off" : "";
            api = got;
         }
         version++;
      }));
   }

   private static JsonElement at(JsonObject o, String path) {
      JsonElement e = o;
      for (String k : path.split("\\.")) {
         if (e == null || !e.isJsonObject()) return null;
         e = e.getAsJsonObject().get(k);
      }
      return e;
   }

   private static List<ItemStack> stacks(JsonObject member, String path) {
      JsonElement e = at(member, path + ".data");
      return e != null && e.isJsonPrimitive() ? PvItems.decode(e.getAsString()) : List.of();
   }

   /** Cuts a list into the pages the game shows, so a page seen in game replaces exactly that part. */
   private static void pages(Map<String, Place> out, String name, List<ItemStack> all, int size) {
      for (int from = 0, page = 1; from < all.size(); from += size, page++) {
         List<Item> items = new ArrayList<>();
         for (ItemStack st : all.subList(from, Math.min(all.size(), from + size))) {
            if (!ItemData.id(st).isEmpty()) items.add(new Item(st, st.getCount()));
         }
         if (!items.isEmpty()) out.put(name + "|" + page, new Place(0L, items));
      }
   }

   /** Null when the answer isn't this profile. */
   static Map<String, Place> fromProfile(String body, String cute) {
      JsonObject root = JsonParser.parseString(body).getAsJsonObject();
      if (!root.has("ok") || !root.get("ok").getAsBoolean()) return null;
      JsonObject mem = null;
      for (JsonElement e : root.getAsJsonArray("profiles")) {
         JsonObject p = e.getAsJsonObject();
         if (p.has("cute") && p.get("cute").getAsString().equalsIgnoreCase(cute) && p.has("member") && p.get("member").isJsonObject()) mem = p.getAsJsonObject("member");
      }
      if (mem == null) return null;
      Map<String, Place> out = new LinkedHashMap<>();
      pages(out, "Ender Chest", stacks(mem, "inventory.ender_chest_contents"), 45);
      for (int i = 0; i < 18; i++) {
         Map<String, Place> one = new HashMap<>();
         pages(one, "x", stacks(mem, "inventory.backpack_contents." + i), 54);
         if (one.containsKey("x|1")) out.put("Backpack|" + (i + 1), one.get("x|1"));
      }
      pages(out, "Accessory Bag", stacks(mem, "inventory.bag_contents.talisman_bag"), 45);
      pages(out, "Personal Vault", stacks(mem, "inventory.personal_vault_contents"), 54);
      pages(out, "Fishing Bag", stacks(mem, "inventory.bag_contents.fishing_bag"), 54);
      pages(out, "Potion Bag", stacks(mem, "inventory.bag_contents.potion_bag"), 54);
      pages(out, "Quiver", stacks(mem, "inventory.bag_contents.quiver"), 54);
      pages(out, "Sack of Sacks", stacks(mem, "inventory.bag_contents.sacks_bag"), 54);
      pages(out, "Equipment", stacks(mem, "inventory.equipment_contents"), 54);
      pages(out, "Wardrobe", stacks(mem, "inventory.wardrobe_contents"), 36);
      sets(out, mem, "armor", "Wardrobe");
      sets(out, mem, "equipment", "Equipment Wardrobe");
      JsonElement counts = at(mem, "inventory.sacks_counts");
      if (counts != null && counts.isJsonObject()) {
         List<Item> items = new ArrayList<>();
         for (Map.Entry<String, JsonElement> e : counts.getAsJsonObject().entrySet()) {
            if (!e.getValue().isJsonPrimitive() || !e.getValue().getAsJsonPrimitive().isNumber() || e.getValue().getAsLong() <= 0) continue;
            String id = e.getKey();
            int level = id.lastIndexOf('_');
            ItemRepo.Entry r = ItemRepo.get(id.startsWith("RUNE_") && level > 5 ? id.substring(5, level) + "_RUNE;" + id.substring(level + 1) : id.replace(':', '-'));
            ItemStack st;
            if (r != null) {
               st = r.stack().copyWithCount(1);
            } else {
               st = new ItemStack(Items.PAPER);
               st.set(DataComponents.CUSTOM_NAME, Component.literal("§f" + words(id)));
            }
            items.add(new Item(st, e.getValue().getAsLong()));
         }
         if (!items.isEmpty()) out.put(SACKS, new Place(0L, items));
      }
      return out;
   }

   /** Wardrobe sets as Hypixel stores them now: one entry per set, nine sets on a page. */
   private static void sets(Map<String, Place> out, JsonObject mem, String kind, String name) {
      JsonElement sets = at(mem, "loadout." + kind);
      if (sets == null || !sets.isJsonObject()) return;
      Map<Integer, List<Item>> pages = new java.util.TreeMap<>();
      for (Map.Entry<String, JsonElement> set : sets.getAsJsonObject().entrySet()) {
         if (!set.getValue().isJsonObject() || !set.getKey().matches("\\d{1,3}")) continue;
         int page = (Integer.parseInt(set.getKey()) - 1) / 9 + 1;
         JsonObject parts = set.getValue().getAsJsonObject();
         for (String part : parts.keySet()) {
            for (ItemStack st : stacks(parts, part)) {
               if (!ItemData.id(st).isEmpty()) pages.computeIfAbsent(page, k -> new ArrayList<>()).add(new Item(st, st.getCount()));
            }
         }
      }
      pages.forEach((page, items) -> out.putIfAbsent(name + "|" + page, new Place(0L, items)));
   }

   private static String words(String id) {
      StringBuilder b = new StringBuilder();
      for (String w : id.toLowerCase(Locale.ROOT).split("[_:]")) {
         if (!w.isEmpty()) b.append(b.isEmpty() ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
      }
      return b.toString();
   }
}
