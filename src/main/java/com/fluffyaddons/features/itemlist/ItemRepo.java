package com.fluffyaddons.features.itemlist;

import com.fluffyaddons.core.FeatureConfig;
import com.fluffyaddons.core.util.Http;
import com.google.common.collect.ImmutableMultimap;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Every SkyBlock item with its recipes, read from the public NEU item repository (downloaded once, refreshed when
 * the repository changes). Loaded on a background thread; {@link #ready()} says when it can be used.
 */
public final class ItemRepo {
   static final Logger LOG = LoggerFactory.getLogger("Fluffy-Addons/Item List");
   private static final String REPO = "NotEnoughUpdates/NotEnoughUpdates-REPO";
   private static final Pattern MODEL = Pattern.compile("ItemModel:\"([^\"]+)\"");
   private static final Pattern TEXTURE = Pattern.compile("Value:\"([A-Za-z0-9+/=]+)\"");

   public enum Kind { ITEM, PET, MOB, NPC, ENCHANT, RUNE }

   public static final class Entry {
      public final String id;
      public final String name;
      public final String plainName;
      public final String itemId;
      public final int damage;
      public final List<String> lore;
      final ItemSearch.Text searchText;
      public final String texture;
      public final boolean glint;
      public final Kind kind;
      public final String wiki;
      public final List<Recipe> recipes = new ArrayList<>();
      public String requires = "";
      /** Leather dye colour from the repo's nbt, or -1. */
      public int color = -1;
      /** The item model the repo lists, or null. */
      private String model;
      private ItemStack stack;
      private int looks;

      Entry(String id, String name, String itemId, int damage, List<String> lore, String texture, boolean glint, Kind kind, String wiki) {
         this.id = id;
         this.name = name;
         this.plainName = name.replaceAll("§.", "").toLowerCase(Locale.ROOT);
         this.itemId = itemId;
         this.damage = damage;
         this.lore = lore;
         this.searchText = ItemSearch.Text.of(lore, switch (kind) {
            case PET -> "pet";
            case MOB -> "mob";
            case NPC -> "npc";
            case ENCHANT -> "enchantment";
            case RUNE -> "rune";
            default -> "";
         });
         this.texture = texture;
         this.glint = glint;
         this.kind = kind;
         this.wiki = wiki;
      }

      public ItemStack stack() {
         // Built again when the pack that has the item's own model has loaded since.
         int looks = com.fluffyaddons.features.profileviewer.PvModels.stamp();
         if (this.stack == null || this.looks != looks) {
            this.looks = looks;
            this.stack = build(this);
         }
         return this.stack;
      }
   }

   public enum RecipeType { CRAFTING, FORGE, NPC_SHOP, TRADE, KAT, DROPS }

   /** One way to get an item: inputs (id + amount), the output and extra text (time, coins, mob level). */
   public static final class Recipe {
      public final RecipeType type;
      public final List<Stack> inputs;
      public final Stack output;
      public final String note;
      public final String source;

      Recipe(RecipeType type, List<Stack> inputs, Stack output, String note, String source) {
         this.type = type;
         this.inputs = inputs;
         this.output = output;
         this.note = note;
         this.source = source;
      }
   }

   public record Stack(String id, double amount) {
      static Stack parse(String s) {
         if (s == null || s.isEmpty()) {
            return null;
         }
         int i = s.lastIndexOf(':');
         if (i > 0) {
            try {
               return new Stack(s.substring(0, i), Double.parseDouble(s.substring(i + 1)));
            } catch (NumberFormatException ignored) {
            }
         }
         return new Stack(s, 1);
      }
   }

   private static volatile Map<String, Entry> items = Map.of();
   private static volatile List<Entry> sorted = List.of();
   private static volatile Map<String, List<Recipe>> usages = Map.of();
   private static final Pattern COLOR = Pattern.compile("color:(\\d+)");
   private static volatile boolean loading;
   private static volatile String status = "Not loaded";

   private ItemRepo() {
   }

   public static boolean ready() {
      return !sorted.isEmpty();
   }

   public static String status() {
      return status;
   }

   /** A file from the repo's constants folder (e.g. "bestiary.json"), or null if the repo isn't downloaded yet. */
   public static String constant(String name) {
      Path zip = dir().resolve("repo.zip");
      if (!Files.exists(zip)) {
         load(false);
         return null;
      }
      try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(zip.toFile())) {
         var en = z.entries();
         while (en.hasMoreElements()) {
            ZipEntry e = en.nextElement();
            if (e.getName().endsWith("/constants/" + name)) {
               return new String(z.getInputStream(e).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            }
         }
      } catch (Exception ignored) {
      }
      return null;
   }

   /** The text of every items/*_NPC.json file, or null if the repo isn't downloaded yet. Call off the main thread. */
   public static List<String> npcFiles() {
      Path zip = dir().resolve("repo.zip");
      if (!Files.exists(zip)) {
         load(false);
         return null;
      }
      try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(zip.toFile())) {
         List<String> out = new ArrayList<>();
         var en = z.entries();
         while (en.hasMoreElements()) {
            ZipEntry e = en.nextElement();
            if (e.getName().contains("/items/") && e.getName().endsWith("_NPC.json")) {
               out.add(new String(z.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8));
            }
         }
         return out;
      } catch (Exception e) {
         return null;
      }
   }

   public static Entry get(String id) {
      return items.get(id);
   }

   public static List<Entry> all() {
      return sorted;
   }

   public static List<Recipe> usages(String id) {
      return usages.getOrDefault(id, List.of());
   }

   private static Path dir() {
      return FeatureConfig.dir().resolve("itemlist");
   }

   /** Loads the cached copy, then checks GitHub for a newer one. */
   private static long lastAttempt;

   public static synchronized void load(boolean forceDownload) {
      if (loading || (!forceDownload && System.currentTimeMillis() - lastAttempt < 300_000L)) {
         return;
      }
      lastAttempt = System.currentTimeMillis();
      loading = true;
      Thread t = new Thread(() -> {
         try {
            Path zip = dir().resolve("repo.zip");
            Path shaFile = dir().resolve("repo.sha");
            Files.createDirectories(dir());
            if (Files.exists(zip) && !forceDownload) {
               status = "Loading items...";
               parse(zip);
            }
            // Check GitHub for a newer copy at most once a day: the repo changes often and the download is large.
            boolean fresh = Files.exists(zip) && System.currentTimeMillis() - Files.getLastModifiedTime(zip).toMillis() < 86_400_000L;
            if (fresh && !forceDownload) {
               return;
            }
            String latest = latestSha();
            String have = Files.exists(shaFile) ? Files.readString(shaFile).trim() : "";
            if (Files.exists(zip) && !forceDownload && (latest == null || latest.equals(have))) {
               Files.setLastModifiedTime(zip, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()));
            }
            if (forceDownload || !Files.exists(zip) || (latest != null && !latest.equals(have))) {
               status = "Downloading items...";
               HttpRequest req = HttpRequest.newBuilder(URI.create("https://github.com/" + REPO + "/archive/refs/heads/master.zip"))
                  .timeout(Duration.ofMinutes(5)).header("User-Agent", "Fluffy-Addons").GET().build();
               Path tmp = dir().resolve("repo.zip.part");
               HttpResponse<Path> res = Http.CLIENT.send(req, HttpResponse.BodyHandlers.ofFile(tmp));
               if (res.statusCode() == 200) {
                  Files.move(tmp, zip, StandardCopyOption.REPLACE_EXISTING);
                  if (latest != null) {
                     Files.writeString(shaFile, latest);
                  }
                  Files.setLastModifiedTime(zip, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()));
                  status = "Loading items...";
                  parse(zip);
               } else {
                  Files.deleteIfExists(tmp);
                  status = ready() ? status : "Download failed (" + res.statusCode() + ")";
               }
            }
         } catch (Exception e) {
            LOG.error("Item repo load failed", e);
            if (!ready()) {
               status = "Couldn't load items: " + e.getMessage();
            }
         } finally {
            loading = false;
         }
      }, "Fluffy-Addons Item List");
      t.setDaemon(true);
      t.start();
   }

   private static String latestSha() {
      try {
         HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.github.com/repos/" + REPO + "/commits/master"))
            .timeout(Duration.ofSeconds(15)).header("Accept", "application/vnd.github.sha").header("User-Agent", "Fluffy-Addons").GET().build();
         HttpResponse<String> res = Http.CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
         return res.statusCode() == 200 ? res.body().trim() : null;
      } catch (Exception e) {
         return null;
      }
   }

   private static void parse(Path zip) throws Exception {
      Map<String, Entry> map = new HashMap<>();
      Map<String, JsonObject> raw = new HashMap<>();
      JsonObject petnums = new JsonObject();
      try (ZipInputStream in = new ZipInputStream(new java.io.BufferedInputStream(Files.newInputStream(zip), 1 << 16))) {
         ZipEntry e;
         while ((e = in.getNextEntry()) != null) {
            String n = e.getName();
            if (n.endsWith("/constants/petnums.json")) {
               try {
                  petnums = JsonParser.parseReader(new InputStreamReader(new NonClosing(in), StandardCharsets.UTF_8)).getAsJsonObject();
               } catch (Exception ignored) {
               }
               continue;
            }
            int i = n.indexOf("/items/");
            if (i < 0 || !n.endsWith(".json") || n.indexOf('/', i + 7) >= 0) {
               continue;
            }
            try {
               JsonObject o = JsonParser.parseReader(new InputStreamReader(new NonClosing(in), StandardCharsets.UTF_8)).getAsJsonObject();
               String id = str(o, "internalname");
               if (!id.isEmpty()) {
                  raw.put(id, o);
               }
            } catch (Exception ignored) {
            }
         }
      }
      for (Map.Entry<String, JsonObject> en : raw.entrySet()) {
         JsonObject o = en.getValue();
         String id = en.getKey();
         List<String> lore = new ArrayList<>();
         if (o.get("lore") instanceof JsonArray a) {
            a.forEach(x -> lore.add(x.getAsString()));
         }
         String nbt = str(o, "nbttag");
         Matcher m = TEXTURE.matcher(nbt);
         // Runes, books and attribute shards have a ";" in their id too, only pets have a level.
         Kind kind = id.contains(";") && str(o, "displayname").contains("[Lvl") ? Kind.PET : Kind.ITEM;
         if (id.endsWith("_MONSTER") || id.endsWith("_MINIBOSS") || id.endsWith("_BOSS") || id.endsWith("_SC") || id.endsWith("_ANIMAL")) {
            kind = Kind.MOB;
         } else if (id.endsWith("_NPC")) {
            kind = Kind.NPC;
         } else if (id.startsWith("ENCHANTMENT_") || (id.contains(";") && str(o, "itemid").contains("enchanted_book"))) {
            kind = Kind.ENCHANT;
         } else if (id.contains("_RUNE;")) {
            kind = Kind.RUNE;
         }
         String name = str(o, "displayname");
         if (kind == Kind.PET) {
            PetLevels levels = PetLevels.of(petnums, id);
            name = levels.fill(name);
            levels.fill(lore);
         }
         String wiki = o.get("info") instanceof JsonArray a && !a.isEmpty() ? a.get(0).getAsString() : null;
         Entry ent = new Entry(id, name, str(o, "itemid"), o.has("damage") ? o.get("damage").getAsInt() : 0, lore,
            m.find() ? m.group(1) : null, nbt.contains("ench:[") || nbt.contains("ench:{"), kind, wiki);
         Matcher im = MODEL.matcher(nbt);
         if (im.find()) {
            ent.model = im.group(1);
         }
         Matcher cm = COLOR.matcher(nbt);
         if (cm.find()) {
            try {
               ent.color = Integer.parseInt(cm.group(1));
            } catch (NumberFormatException ignored) {
            }
         }
         ent.requires = str(o, "crafttext").replaceAll("§.", "");
         map.put(id, ent);
      }
      Map<String, List<Recipe>> uses = new HashMap<>();
      for (Map.Entry<String, JsonObject> en : raw.entrySet()) {
         Entry ent = map.get(en.getKey());
         JsonObject o = en.getValue();
         if (o.get("recipe") instanceof JsonObject r) {
            ent.recipes.add(crafting(r, ent.id));
         }
         if (o.get("recipes") instanceof JsonArray arr) {
            for (JsonElement el : arr) {
               try {
                  Recipe r = recipe(el.getAsJsonObject(), ent);
                  if (r != null) {
                     ent.recipes.add(r);
                  }
               } catch (RuntimeException ex) {
                  // One recipe we can't read must not cost the whole item list.
               }
            }
         }
      }
      // A mob's drops are a way to get each dropped item, so list them on the item too.
      for (Entry ent : map.values()) {
         for (Recipe r : new ArrayList<>(ent.recipes)) {
            if (r.type == RecipeType.DROPS) {
               for (Stack s : r.inputs) {
                  Entry target = map.get(s.id());
                  if (target != null && target != ent) {
                     target.recipes.add(r);
                  }
               }
            } else {
               // Shops, trades, Kat and forge recipes live on the NPC or another item: list them on what they make too.
               if (r.output != null && !r.output.id().equals(ent.id)) {
                  Entry target = map.get(r.output.id());
                  if (target != null && !target.recipes.contains(r)) {
                     target.recipes.add(r);
                  }
               }
               for (Stack s : r.inputs) {
                  if (s != null && !s.id().equals("SKYBLOCK_COIN")) {
                     uses.computeIfAbsent(s.id(), k -> new ArrayList<>()).add(r);
                  }
               }
            }
         }
      }
      // The repo often lists the same recipe more than once: keep each distinct recipe only once.
      for (Entry ent : map.values()) {
         dedupe(ent.recipes);
      }
      uses.values().forEach(ItemRepo::dedupe);
      List<Entry> list = new ArrayList<>(map.values());
      list.sort((a, b) -> {
         int k = a.kind.compareTo(b.kind);
         return k != 0 ? k : a.plainName.compareTo(b.plainName);
      });
      items = map;
      usages = uses;
      sorted = Collections.unmodifiableList(list);
      status = list.size() + " items";
      LOG.info("Item List loaded {} items", list.size());
   }

   private static Recipe crafting(JsonObject r, String out) {
      List<Stack> in = new ArrayList<>();
      for (String row : new String[]{"A", "B", "C"}) {
         for (int c = 1; c <= 3; c++) {
            in.add(Stack.parse(str(r, row + c)));
         }
      }
      int count = r.has("count") ? r.get("count").getAsInt() : 1;
      return new Recipe(RecipeType.CRAFTING, in, new Stack(r.has("overrideOutputId") ? str(r, "overrideOutputId") : out, count), "", null);
   }

   private static Recipe recipe(JsonObject r, Entry ent) {
      String type = str(r, "type");
      switch (type) {
         case "crafting":
            return crafting(r, ent.id);
         case "forge": {
            List<Stack> in = new ArrayList<>();
            if (r.get("inputs") instanceof JsonArray a) {
               a.forEach(x -> in.add(Stack.parse(x.getAsString())));
            }
            long secs = r.has("duration") ? r.get("duration").getAsLong() : 0;
            return new Recipe(RecipeType.FORGE, in, new Stack(r.has("overrideOutputId") ? str(r, "overrideOutputId") : ent.id, r.has("count") ? r.get("count").getAsDouble() : 1),
               duration(secs), null);
         }
         case "npc_shop": {
            List<Stack> in = new ArrayList<>();
            if (r.get("cost") instanceof JsonArray a) {
               a.forEach(x -> in.add(Stack.parse(x.getAsString())));
            }
            return new Recipe(RecipeType.NPC_SHOP, in, Stack.parse(str(r, "result")), "Sold by " + ent.name.replaceAll("§.", ""), ent.id);
         }
         case "trade":
            return new Recipe(RecipeType.TRADE, List.of(Stack.parse(str(r, "cost"))), Stack.parse(str(r, "result")), "Trade", null);
         case "katgrade": {
            List<Stack> in = new ArrayList<>();
            in.add(Stack.parse(str(r, "input")));
            if (r.get("items") instanceof JsonArray a) {
               a.forEach(x -> in.add(Stack.parse(x.getAsString())));
            }
            if (r.has("coins")) {
               in.add(new Stack("SKYBLOCK_COIN", r.get("coins").getAsDouble()));
            }
            return new Recipe(RecipeType.KAT, in, Stack.parse(str(r, "output")), "Kat upgrade: " + duration(r.has("time") ? r.get("time").getAsLong() : 0), null);
         }
         case "drops": {
            List<Stack> in = new ArrayList<>();
            StringBuilder chances = new StringBuilder();
            if (r.get("drops") instanceof JsonArray a) {
               for (JsonElement x : a) {
                  JsonObject d = x.getAsJsonObject();
                  Stack s = Stack.parse(str(d, "id"));
                  if (s != null) {
                     in.add(s);
                     chances.append(s.id()).append('=').append(str(d, "chance")).append(';');
                  }
               }
            }
            String mob = r.has("name") ? str(r, "name") : ent.name;
            String lvl = r.has("level") ? " §7Lvl " + r.get("level").getAsInt() : "";
            return new Recipe(RecipeType.DROPS, in, new Stack(ent.id, 1), mob + lvl + "|" + chances, ent.id);
         }
         default:
            return null;
      }
   }

   private static void dedupe(List<Recipe> list) {
      java.util.Set<String> seen = new java.util.HashSet<>();
      list.removeIf(r -> !seen.add(r.type + "|" + r.inputs + "|" + r.output + "|" + r.note));
   }

   static String duration(long secs) {
      if (secs <= 0) return "instant";
      long d = secs / 86400, h = secs % 86400 / 3600, m = secs % 3600 / 60;
      StringBuilder b = new StringBuilder();
      if (d > 0) b.append(d).append("d ");
      if (h > 0) b.append(h).append("h ");
      if (m > 0 || b.isEmpty()) b.append(m).append("m");
      return b.toString().trim();
   }

   private static String str(JsonObject o, String k) {
      JsonElement e = o.get(k);
      return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
   }

   // ----- building item stacks -----
   private static final Map<String, Item> LEGACY = new HashMap<>();
   private static final String[] COLORS = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"};
   private static final String[] DYES = {"ink_sac", "red_dye", "green_dye", "cocoa_beans", "lapis_lazuli", "purple_dye", "cyan_dye", "light_gray_dye", "gray_dye", "pink_dye", "lime_dye", "yellow_dye", "light_blue_dye", "magenta_dye", "orange_dye", "bone_meal"};

   static {
      String[][] simple = {{"skull", "player_head"}, {"golden_sword", "golden_sword"}, {"gold_sword", "golden_sword"}, {"gold_pickaxe", "golden_pickaxe"},
         {"gold_axe", "golden_axe"}, {"gold_spade", "golden_shovel"}, {"gold_hoe", "golden_hoe"}, {"wood_sword", "wooden_sword"}, {"wood_pickaxe", "wooden_pickaxe"},
         {"wood_axe", "wooden_axe"}, {"wood_spade", "wooden_shovel"}, {"wood_hoe", "wooden_hoe"}, {"iron_spade", "iron_shovel"}, {"stone_spade", "stone_shovel"},
         {"diamond_spade", "diamond_shovel"}, {"gold_helmet", "golden_helmet"}, {"gold_chestplate", "golden_chestplate"}, {"gold_leggings", "golden_leggings"},
         {"gold_boots", "golden_boots"}, {"gold_ingot", "gold_ingot"}, {"gold_nugget", "gold_nugget"}, {"gold_block", "gold_block"}, {"gold_ore", "gold_ore"},
         {"speckled_melon", "glistering_melon_slice"}, {"melon", "melon_slice"}, {"melon_block", "melon"}, {"red_rose", "poppy"}, {"yellow_flower", "dandelion"},
         {"reeds", "sugar_cane"}, {"nether_stalk", "nether_wart"}, {"netherbrick", "nether_brick"}, {"quartz_ore", "nether_quartz_ore"}, {"web", "cobweb"},
         {"fireworks", "firework_rocket"}, {"firework_charge", "firework_star"}, {"exp_bottle", "experience_bottle"}, {"carrot_item", "carrot"},
         {"potato_item", "potato"}, {"raw_fish", "cod"}, {"cooked_fish", "cooked_cod"}, {"pork", "porkchop"}, {"grilled_pork", "cooked_porkchop"},
         {"raw_beef", "beef"}, {"raw_chicken", "chicken"}, {"mushroom_soup", "mushroom_stew"}, {"monster_egg", "infested_stone"}, {"lit_pumpkin", "jack_o_lantern"},
         {"snow_ball", "snowball"}, {"boat", "oak_boat"}, {"sign", "oak_sign"}, {"wooden_door", "oak_door"}, {"fence", "oak_fence"}, {"fence_gate", "oak_fence_gate"},
         {"trap_door", "oak_trapdoor"}, {"wooden_button", "oak_button"}, {"wooden_pressure_plate", "oak_pressure_plate"}, {"wooden_slab", "oak_slab"},
         {"stone_slab", "smooth_stone_slab"}, {"brick_block", "bricks"}, {"nether_brick", "nether_bricks"}, {"stonebrick", "stone_bricks"}, {"mob_spawner", "spawner"},
         {"enchanting_table", "enchanting_table"}, {"workbench", "crafting_table"}, {"noteblock", "note_block"}, {"golden_rail", "powered_rail"},
         {"piston", "piston"}, {"sticky_piston", "sticky_piston"}, {"tallgrass", "short_grass"}, {"deadbush", "dead_bush"}, {"waterlily", "lily_pad"},
         {"redstone_lamp", "redstone_lamp"}, {"slime", "slime_block"}, {"hardened_clay", "terracotta"}, {"clay", "clay"}, {"end_stone", "end_stone"},
         {"magma_cream", "magma_cream"}, {"carrot_on_a_stick", "carrot_on_a_stick"}, {"leather", "leather"}, {"book", "book"}, {"map", "map"},
         {"filled_map", "filled_map"}, {"emerald", "emerald"}, {"name_tag", "name_tag"}, {"lead", "lead"}, {"leash", "lead"}, {"command_block", "command_block"},
         {"diode", "repeater"}, {"comparator", "comparator"}, {"cake", "cake"}, {"bed", "red_bed"}, {"skull_item", "player_head"}, {"banner", "white_banner"},
         {"prismarine", "prismarine"}, {"sea_lantern", "sea_lantern"}, {"chorus_fruit_popped", "popped_chorus_fruit"}, {"mycelium", "mycelium"},
         {"snow", "snow_block"}, {"snow_layer", "snow"}, {"grass", "grass_block"}, {"double_plant", "sunflower"}, {"cooked_beef", "cooked_beef"},
         {"brown_mushroom_block", "brown_mushroom_block"}, {"red_mushroom_block", "red_mushroom_block"}, {"quartz_block", "quartz_block"}};
      for (String[] s : simple) {
         Item it = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(s[1]));
         if (it != Items.AIR) {
            LEGACY.put(s[0], it);
         }
      }
   }

   private static final String[] DYES_BANNER = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"};

   /** Items of the first item of each 1.8 numeric id: blocks 1-197, items 256-425, records 2256-2267 ("" = not an item). */
   private static final String[] BLOCK_IDS = ("stone grass dirt cobblestone planks sapling bedrock _ _ _ _ sand gravel gold_ore iron_ore coal_ore log leaves sponge glass lapis_ore "
      + "lapis_block dispenser sandstone noteblock _ golden_rail detector_rail sticky_piston web tallgrass deadbush piston _ wool _ yellow_flower red_flower brown_mushroom "
      + "red_mushroom gold_block iron_block stone_slab stone_slab brick_block tnt bookshelf mossy_cobblestone obsidian torch _ mob_spawner oak_stairs chest _ diamond_ore "
      + "diamond_block crafting_table _ _ furnace _ _ _ ladder rail stone_stairs _ lever stone_pressure_plate _ wooden_pressure_plate redstone_ore _ _ redstone_torch "
      + "stone_button snow_layer ice snow cactus clay _ jukebox fence pumpkin netherrack soul_sand glowstone _ lit_pumpkin _ _ _ stained_glass trapdoor monster_egg stonebrick "
      + "brown_mushroom_block red_mushroom_block iron_bars glass_pane melon_block _ _ vine fence_gate brick_stairs stone_brick_stairs mycelium waterlily nether_brick "
      + "nether_brick_fence nether_brick_stairs _ enchanting_table _ _ _ end_portal_frame end_stone dragon_egg redstone_lamp _ _ wooden_slab _ sandstone_stairs emerald_ore "
      + "ender_chest tripwire_hook _ emerald_block spruce_stairs birch_stairs jungle_stairs command_block beacon cobblestone_wall _ _ _ wooden_button _ anvil trapped_chest "
      + "light_weighted_pressure_plate heavy_weighted_pressure_plate _ _ daylight_detector redstone_block quartz_ore hopper quartz_block quartz_stairs activator_rail dropper "
      + "stained_hardened_clay stained_glass_pane leaves2 log2 acacia_stairs dark_oak_stairs slime barrier iron_trapdoor prismarine sea_lantern hay_block carpet hardened_clay "
      + "coal_block packed_ice double_plant _ _ _ red_sandstone red_sandstone_stairs _ stone_slab2 spruce_fence_gate birch_fence_gate jungle_fence_gate dark_oak_fence_gate "
      + "acacia_fence_gate spruce_fence birch_fence jungle_fence dark_oak_fence acacia_fence").split(" ");
   private static final String[] ITEM_IDS = ("iron_shovel iron_pickaxe iron_axe flint_and_steel apple bow arrow coal diamond iron_ingot gold_ingot iron_sword wooden_sword "
      + "wooden_shovel wooden_pickaxe wooden_axe stone_sword stone_shovel stone_pickaxe stone_axe diamond_sword diamond_shovel diamond_pickaxe diamond_axe stick bowl "
      + "mushroom_stew golden_sword golden_shovel golden_pickaxe golden_axe string feather gunpowder wooden_hoe stone_hoe iron_hoe diamond_hoe golden_hoe wheat_seeds wheat bread "
      + "leather_helmet leather_chestplate leather_leggings leather_boots chainmail_helmet chainmail_chestplate chainmail_leggings chainmail_boots iron_helmet iron_chestplate "
      + "iron_leggings iron_boots diamond_helmet diamond_chestplate diamond_leggings diamond_boots golden_helmet golden_chestplate golden_leggings golden_boots flint porkchop "
      + "cooked_porkchop painting golden_apple sign wooden_door bucket water_bucket lava_bucket minecart saddle iron_door redstone snowball boat leather milk_bucket brick "
      + "clay_ball reeds paper book slime_ball chest_minecart furnace_minecart egg compass fishing_rod clock glowstone_dust fish cooked_fish dye bone sugar cake bed repeater "
      + "cookie filled_map shears melon pumpkin_seeds melon_seeds beef cooked_beef chicken cooked_chicken rotten_flesh ender_pearl blaze_rod ghast_tear gold_nugget nether_wart "
      + "potion glass_bottle spider_eye fermented_spider_eye blaze_powder magma_cream brewing_stand cauldron ender_eye speckled_melon spawn_egg experience_bottle fire_charge "
      + "writable_book written_book emerald item_frame flower_pot carrot potato baked_potato poisonous_potato map golden_carrot skull carrot_on_a_stick nether_star pumpkin_pie "
      + "fireworks firework_charge enchanted_book comparator netherbrick quartz tnt_minecart hopper_minecart prismarine_shard prismarine_crystals rabbit cooked_rabbit "
      + "rabbit_stew rabbit_foot rabbit_hide armor_stand iron_horse_armor golden_horse_armor diamond_horse_armor lead name_tag command_block_minecart mutton cooked_mutton "
      + "banner").split(" ");
   private static final String[] RECORD_IDS = "13 cat blocks chirp far mall mellohi stal strad ward 11 wait".split(" ");

   /** The modern item for a 1.8 numeric id and damage (Hypixel's API still sends those), or null if there is none. */
   public static Item legacy(int id, int damage) {
      String n = id >= 1 && id <= BLOCK_IDS.length ? BLOCK_IDS[id - 1]
         : id >= 256 && id < 256 + ITEM_IDS.length ? ITEM_IDS[id - 256] : id >= 2256 && id < 2256 + RECORD_IDS.length ? "record_" + RECORD_IDS[id - 2256] : "_";
      return n.equals("_") ? null : item(n, damage);
   }

   /** The modern item for a Hypixel id like INK_SACK:4 or LOG:2, or paper when it isn't a vanilla item. */
   public static Item vanilla(String sbId) {
      String[] p = sbId.toLowerCase(Locale.ROOT).split("[:-]", 2);
      int dmg = 0;
      try {
         dmg = p.length > 1 ? Integer.parseInt(p[1]) : 0;
      } catch (NumberFormatException ignored) {
      }
      String n = switch (p[0]) {
         case "ink_sack" -> "dye";
         case "raw_fish" -> "fish";
         case "log_2" -> "log2";
         case "leaves_2" -> "leaves2";
         case "ender_stone" -> "end_stone";
         case "sulphur" -> "gunpowder";
         case "seeds" -> "wheat_seeds";
         case "watch" -> "clock";
         case "stained_clay" -> "stained_hardened_clay";
         case "hard_clay" -> "hardened_clay";
         case "step" -> "stone_slab";
         case "wood_step" -> "wooden_slab";
         case "firework" -> "fireworks";
         case "carrot_stick" -> "carrot_on_a_stick";
         case "eye_of_ender" -> "ender_eye";
         case "redstone_lamp_off" -> "redstone_lamp";
         case "empty_map" -> "map";
         case "map" -> "filled_map";
         case "gold_barding" -> "golden_horse_armor";
         case "iron_barding" -> "iron_horse_armor";
         case "diamond_barding" -> "diamond_horse_armor";
         case "book_and_quill" -> "writable_book";
         case "nether_fence" -> "nether_brick_fence";
         case "nether_brick_item" -> "netherbrick";
         case "clay_brick" -> "brick";
         case "mushroom_soup" -> "mushroom_stew";
         case "fireball" -> "fire_charge";
         case "flower_pot_item" -> "flower_pot";
         case "cauldron_item" -> "cauldron";
         case "brewing_stand_item" -> "brewing_stand";
         case "redstone_torch_on" -> "redstone_torch";
         case "redstone_comparator" -> "comparator";
         case "storage_minecart" -> "chest_minecart";
         case "smooth_brick" -> "stonebrick";
         case "smooth_stairs" -> "stone_brick_stairs";
         case "wood" -> "planks";
         case "ender_portal_frame" -> "end_portal_frame";
         case "piston_base" -> "piston";
         case "thin_glass" -> "glass_pane";
         case "iron_fence" -> "iron_bars";
         case "mycel" -> "mycelium";
         case "water_lily" -> "waterlily";
         case "long_grass" -> "tallgrass";
         case "huge_mushroom_1" -> "brown_mushroom_block";
         case "huge_mushroom_2" -> "red_mushroom_block";
         case "enchantment_table" -> "enchanting_table";
         case "leash" -> "lead";
         case "cobble_wall" -> "cobblestone_wall";
         case "powered_rail" -> "golden_rail";
         default -> p[0];
      };
      return item(n, dmg);
   }

   private static String egg(int damage) {
      return switch (damage) {
         case 50 -> "creeper";
         case 51 -> "skeleton";
         case 52 -> "spider";
         case 54 -> "zombie";
         case 55 -> "slime";
         case 56 -> "ghast";
         case 57 -> "zombified_piglin";
         case 58 -> "enderman";
         case 59 -> "cave_spider";
         case 60 -> "silverfish";
         case 61 -> "blaze";
         case 62 -> "magma_cube";
         case 65 -> "bat";
         case 66 -> "witch";
         case 67 -> "endermite";
         case 68 -> "guardian";
         case 91 -> "sheep";
         case 92 -> "cow";
         case 93 -> "chicken";
         case 94 -> "squid";
         case 95 -> "wolf";
         case 96 -> "mooshroom";
         case 98 -> "ocelot";
         case 100 -> "horse";
         case 101 -> "rabbit";
         case 120 -> "villager";
         default -> "pig";
      };
   }

   private static Item item(String itemId, int damage) {
      String n = itemId.startsWith("minecraft:") ? itemId.substring(10) : itemId;
      int d = Math.max(0, Math.min(15, damage));
      String mod = switch (n) {
         case "dye" -> DYES[d];
         case "wool" -> COLORS[d] + "_wool";
         case "stained_glass" -> COLORS[d] + "_stained_glass";
         case "stained_glass_pane" -> COLORS[d] + "_stained_glass_pane";
         case "stained_hardened_clay" -> COLORS[d] + "_terracotta";
         case "carpet" -> COLORS[d] + "_carpet";
         case "log" -> new String[]{"oak_log", "spruce_log", "birch_log", "jungle_log"}[d & 3];
         case "log2" -> (d & 1) == 0 ? "acacia_log" : "dark_oak_log";
         case "planks" -> new String[]{"oak_planks", "spruce_planks", "birch_planks", "jungle_planks", "acacia_planks", "dark_oak_planks"}[Math.min(5, d)];
         case "sapling" -> new String[]{"oak_sapling", "spruce_sapling", "birch_sapling", "jungle_sapling", "acacia_sapling", "dark_oak_sapling"}[Math.min(5, d)];
         case "leaves" -> new String[]{"oak_leaves", "spruce_leaves", "birch_leaves", "jungle_leaves"}[d & 3];
         case "leaves2" -> (d & 1) == 0 ? "acacia_leaves" : "dark_oak_leaves";
         case "red_flower" -> new String[]{"poppy", "blue_orchid", "allium", "azure_bluet", "red_tulip", "orange_tulip", "white_tulip", "pink_tulip", "oxeye_daisy"}[Math.min(8, d)];
         case "sand" -> d == 1 ? "red_sand" : "sand";
         case "stone" -> new String[]{"stone", "granite", "polished_granite", "diorite", "polished_diorite", "andesite", "polished_andesite"}[Math.min(6, d)];
         case "fish" -> new String[]{"cod", "salmon", "tropical_fish", "pufferfish"}[d & 3];
         case "cooked_fish" -> d == 1 ? "cooked_salmon" : "cooked_cod";
         case "golden_apple" -> d == 1 ? "enchanted_golden_apple" : "golden_apple";
         case "coal" -> d == 1 ? "charcoal" : "coal";
         case "sponge" -> d == 1 ? "wet_sponge" : "sponge";
         case "prismarine" -> new String[]{"prismarine", "prismarine_bricks", "dark_prismarine"}[Math.min(2, d)];
         case "stonebrick" -> new String[]{"stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks", "chiseled_stone_bricks"}[d & 3];
         case "spawn_egg" -> egg(damage) + "_spawn_egg";
         case "double_plant" -> new String[]{"sunflower", "lilac", "tall_grass", "large_fern", "rose_bush", "peony"}[Math.min(5, d)];
         case "banner" -> DYES_BANNER[15 - d] + "_banner";
         case "bed" -> "red_bed";
         case "stone_slab2" -> "red_sandstone_slab";
         case "trapdoor" -> "oak_trapdoor";
         case "skull" -> new String[]{"skeleton_skull", "wither_skeleton_skull", "zombie_head", "player_head", "creeper_head", "player_head"}[Math.min(5, d)];
         case "potion" -> (damage & 0x4000) != 0 ? "splash_potion" : "potion";
         default -> null;
      };
      if (mod != null) {
         Item it = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(mod));
         if (it != Items.AIR) return it;
      }
      if (n.startsWith("record_")) {
         Item disc = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace("music_disc_" + n.substring(7)));
         if (disc != Items.AIR) return disc;
      }
      Item it = LEGACY.get(n);
      if (it != null) return it;
      Identifier rl = Identifier.tryParse(n.contains(":") ? n : "minecraft:" + n);
      if (rl != null) {
         Item direct = BuiltInRegistries.ITEM.getValue(rl);
         if (direct != Items.AIR) return direct;
      }
      return Items.PAPER;
   }

   static ItemStack build(Entry e) {
      Item it = item(e.itemId, e.damage);
      ItemStack s = new ItemStack(it);
      try {
         s.set(DataComponents.CUSTOM_NAME, Component.literal("§r" + e.name));
         List<Component> lines = new ArrayList<>();
         for (String l : e.lore) {
            lines.add(Component.literal("§r" + l));
         }
         s.set(DataComponents.LORE, new ItemLore(lines));
         if (e.texture != null && it == Items.PLAYER_HEAD) {
            s.set(DataComponents.PROFILE, ResolvableProfile.createResolved(new GameProfile(
               UUID.nameUUIDFromBytes(e.texture.getBytes(StandardCharsets.UTF_8)), "FluffyItem",
               new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", e.texture))))));
         }
         if (e.glint) {
            s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
         }
         net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
         tag.putString("id", e.id);
         s.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
         if (e.color >= 0) {
            s.set(DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(e.color));
         }
         // SkyBlock pack model for this id (when the pack is loaded); Pack Disabler maps it back when that is on.
         net.minecraft.resources.Identifier model = com.fluffyaddons.features.profileviewer.PvModels.find(e.id.replace(':', '-'));
         if (model != null) {
            s.set(DataComponents.ITEM_MODEL, model);
         } else if (it == Items.PAPER && e.model != null) {
            s = com.fluffyaddons.features.profileviewer.PvModels.standIn(s, e.id, e.model);
         }
      } catch (Exception ignored) {
      }
      return s;
   }

   /** Stack for a recipe slot, with the amount on it. */
   static ItemStack stack(Stack st) {
      if (st == null) {
         return ItemStack.EMPTY;
      }
      if (st.id().equals("SKYBLOCK_COIN")) {
         ItemStack c = new ItemStack(Items.GOLD_NUGGET);
         c.set(DataComponents.CUSTOM_NAME, Component.literal("§6" + ItemListCalc.format(st.amount()) + " Coins"));
         return c;
      }
      Entry e = get(st.id());
      ItemStack s = e != null ? e.stack().copy() : named(st.id());
      int n = (int) Math.max(1, Math.min(99, st.amount()));
      s.setCount(n);
      return s;
   }

   private static ItemStack named(String id) {
      ItemStack s = new ItemStack(Items.PAPER);
      s.set(DataComponents.CUSTOM_NAME, Component.literal("§f" + id));
      return s;
   }

   /** SkyBlock id of a stack (our own or one from the game). */
   static String idOf(ItemStack s) {
      String id = com.fluffyaddons.core.util.ItemData.id(s);
      if (id == null || id.isEmpty()) {
         return null;
      }
      if (id.equals("PET")) {
         try {
            com.google.gson.JsonObject pi = JsonParser.parseString(com.fluffyaddons.core.util.ItemData.tag(s).getStringOr("petInfo", "{}")).getAsJsonObject();
            int tier = java.util.List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC").indexOf(str(pi, "tier"));
            return str(pi, "type") + ";" + Math.max(0, tier);
         } catch (Exception e) {
            return null;
         }
      }
      return id;
   }

   private static final class NonClosing extends InputStream {
      private final InputStream in;

      NonClosing(InputStream in) {
         this.in = in;
      }

      @Override
      public int read() throws java.io.IOException {
         return this.in.read();
      }

      @Override
      public int read(byte[] b, int off, int len) throws java.io.IOException {
         return this.in.read(b, off, len);
      }

      @Override
      public void close() {
      }
   }

   static Map<String, String> dropChances(Recipe r) {
      Map<String, String> m = new LinkedHashMap<>();
      int i = r.note.indexOf('|');
      if (i >= 0) {
         for (String p : r.note.substring(i + 1).split(";")) {
            int eq = p.indexOf('=');
            if (eq > 0) m.put(p.substring(0, eq), p.substring(eq + 1));
         }
      }
      return m;
   }
}
