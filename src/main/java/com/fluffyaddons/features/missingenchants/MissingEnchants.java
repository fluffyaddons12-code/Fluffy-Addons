// Which enchants fit which item type, and which exclude each other, come from the NotEnoughUpdates-REPO
// (constants/enchants.json), downloaded at runtime.
package com.fluffyaddons.features.missingenchants;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.FeatureConfig;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.Http;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Missing Enchants: lists, at the bottom of an item's lore, the enchants it can take but does not have. */
public final class MissingEnchants extends Feature {
   public static final MissingEnchants INSTANCE = new MissingEnchants();
   private static final String DATA_URL = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/enchants.json";
   /** The rarity line at the bottom of the lore, e.g. "MYTHIC DUNGEON SWORD". */
   private static final Pattern TYPE = Pattern.compile("(?:COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|SPECIAL|SUPREME|ADMIN) (?:DUNGEON )?"
      + "(SWORD|LONGSWORD|BOW|AXE|PICKAXE|DRILL|GAUNTLET|SHOVEL|HOE|FISHING ROD|FISHING WEAPON|HELMET|CHESTPLATE|LEGGINGS|BOOTS|CARNIVAL MASK|GLOVES|BELT|NECKLACE|BRACELET|CLOAK)\\b");
   /** Farming tools by part of their item id, and the only Turbo enchant each one takes. */
   private static final String[][] CROPS = {{"HOE_WHEAT", "turbo_wheat"}, {"HOE_CARROT", "turbo_carrot"}, {"HOE_POTATO", "turbo_potato"},
      {"HOE_CANE", "turbo_cane"}, {"HOE_WARTS", "turbo_warts"}, {"HOE_SUNFLOWER", "turbo_sunflower"}, {"HOE_WILD_ROSE", "turbo_rose"},
      {"MELON_DICER", "turbo_melon"}, {"PUMPKIN_DICER", "turbo_pumpkin"}, {"COCO_CHOPPER", "turbo_coco"}, {"CACTUS_KNIFE", "turbo_cactus"},
      {"FUNGI_CUTTER", "turbo_mushrooms"}};
   private static final Map<String, String> NAMES = Map.of("prosecute", "Prosecute", "aiming", "Dragon Tracer", "turbo_coco", "Turbo-Cocoa",
      "turbo_cactus", "Turbo-Cacti", "counter_strike", "Counter-Strike", "ultimate_reiterate", "Duplex", "ultimate_the_one", "The One",
      "ultimate_wise", "Ultimate Wise", "pristine", "Pristine", "luck_of_the_sea", "Luck of the Sea");
   private static volatile Data data;
   private static boolean loading;
   /** After a failed download, wait before the next try. */
   private static volatile long retryAt;
   // The hovered item's lines, so they are worked out once and not every frame.
   private static Object lastLore;
   private static CompoundTag lastTag;
   private static Data lastData;
   private static List<Component> last = List.of();

   private MissingEnchants() {
      super("missingenchants", "Missing Enchants", "Hover an item to see which enchants it still lacks", Category.LORE, true);
   }

   @Override
   public String icon() {
      return "✎";
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   private record Data(Map<String, List<String>> types, List<List<String>> pools) {
   }

   @Override
   public void init() {
      ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
         try {
            if (!this.isEnabled() || !Skyblock.inSkyblock() || Config.get().shiftOnly && !shift()) {
               return;
            }
            lines.addAll(linesFor(stack));
         } catch (Throwable ignored) {
         }
      });
   }

   private static boolean shift() {
      return InputConstants.isKeyDown(InputConstants.KEY_LSHIFT) || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
   }

   private static List<Component> linesFor(ItemStack stack) {
      CompoundTag tag = ItemData.tag(stack);
      String id = tag.getStringOr("id", "");
      Data d = id.isEmpty() ? null : data();
      if (d == null) {
         return List.of();
      }
      Object lore = stack.get(net.minecraft.core.component.DataComponents.LORE);
      if (lore != lastLore || tag != lastTag || d != lastData) {
         last = build(d, id, tag, ItemData.lore(stack));
         lastLore = lore;
         lastTag = tag;
         lastData = d;
      }
      return last;
   }

   private static List<Component> build(Data d, String id, CompoundTag tag, List<String> lore) {
      String type = null;
      for (int i = lore.size() - 1; i >= 0 && type == null; i--) {
         Matcher m = TYPE.matcher(Skyblock.strip(lore.get(i)));
         if (m.find()) {
            type = m.group(1);
         }
      }
      if (type == null) {
         return List.of();
      }
      String turbo = null;
      for (String[] crop : CROPS) {
         if (id.contains(crop[0])) {
            turbo = crop[1];
         }
      }
      Set<String> fits = new LinkedHashSet<>();
      if (turbo != null || type.equals("HOE")) {
         add(fits, d, "FARMING TOOL");
         add(fits, d, "FARMING_TOOL");
      }
      add(fits, d, type);
      Set<String> has = new LinkedHashSet<>();
      for (String e : tag.getCompoundOrEmpty("enchantments").keySet()) {
         has.add(normal(e));
      }
      if (turbo != null) {
         String own = turbo;
         fits.removeIf(e -> e.startsWith("turbo_") && !e.equals(own));
      }
      if (fits.isEmpty()) {
         return List.of();
      }
      // An enchant is not missing when the item has it, or has one that excludes it.
      boolean hasUltimate = has.stream().anyMatch(e -> e.startsWith("ultimate_"));
      fits.removeIf(e -> has.contains(e) || hasUltimate && e.startsWith("ultimate_")
         || d.pools.stream().anyMatch(p -> p.contains(e) && p.stream().anyMatch(has::contains)));
      List<String> normal = new ArrayList<>();
      List<String> ultimate = new ArrayList<>();
      Set<String> done = new LinkedHashSet<>();
      for (String e : fits) {
         if (done.contains(e)) {
            continue;
         }
         if (e.startsWith("ultimate_")) {
            String n = name(e);
            if (!ultimate.contains(n)) {
               ultimate.add(n);
            }
            continue;
         }
         // Enchants that exclude each other are listed as one choice: "Smite/..." style.
         List<String> choice = new ArrayList<>(List.of(e));
         for (List<String> pool : d.pools) {
            if (pool.contains(e) && !pool.contains("ultimate_one_for_all")) {
               for (String other : pool) {
                  if (!other.equals(e) && fits.contains(other) && !done.contains(other)) {
                     choice.add(other);
                  }
               }
            }
         }
         done.addAll(choice);
         normal.add(choice.size() > 1 && e.startsWith("turbo_") ? "a Turbo enchant"
            : String.join("/", choice.stream().map(MissingEnchants::name).toList()));
      }
      List<Component> out = new ArrayList<>();
      wrap(out, "§7Missing enchants: ", "§b", normal);
      if (Config.get().ultimates) {
         wrap(out, "§7Missing ultimate, one of: ", "§d", ultimate);
      }
      if (!out.isEmpty()) {
         out.add(0, Component.empty());
      }
      return out;
   }

   private static void add(Set<String> into, Data d, String type) {
      into.addAll(d.types.getOrDefault(type, List.of()));
   }

   /** A header line, then the names a few to a line so the tooltip stays narrow. */
   private static void wrap(List<Component> out, String header, String colour, List<String> names) {
      if (names.isEmpty()) {
         return;
      }
      out.add(Component.literal(header));
      StringBuilder line = new StringBuilder();
      for (String n : names) {
         if (line.length() > 0 && line.length() + n.length() > 40) {
            out.add(Component.literal(colour + line + ","));
            line.setLength(0);
         } else if (line.length() > 0) {
            line.append(", ");
         }
         line.append(n);
      }
      out.add(Component.literal(colour + line));
   }

   /** Item data and the repo spell a few enchants differently. */
   private static String normal(String e) {
      String k = e.toLowerCase(Locale.ROOT);
      return switch (k) {
         case "dragon_tracer" -> "aiming";
         case "turbo_cocoa" -> "turbo_coco";
         case "turbo_cacti" -> "turbo_cactus";
         default -> k;
      };
   }

   private static String name(String id) {
      String known = NAMES.get(id);
      if (known != null) {
         return known;
      }
      StringBuilder out = new StringBuilder();
      for (String word : id.replaceFirst("^ultimate_", "").split("_")) {
         if (!out.isEmpty()) {
            out.append(id.startsWith("turbo_") ? "-" : " ");
         }
         out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
      }
      return out.toString().replace(" Of ", " of ");
   }

   private static Data data() {
      if (data == null && !loading && System.currentTimeMillis() >= retryAt) {
         loading = true;
         CompletableFuture.runAsync(MissingEnchants::load);
      }
      return data;
   }

   private static void load() {
      Path cache = FeatureConfig.dir().resolve("missingenchants_cache.json");
      String json = null;
      try {
         HttpResponse<String> r = Http.CLIENT.send(HttpRequest.newBuilder(URI.create(DATA_URL)).timeout(Duration.ofSeconds(15)).GET().build(),
            HttpResponse.BodyHandlers.ofString());
         if (r.statusCode() == 200) {
            json = r.body();
            Files.createDirectories(FeatureConfig.dir());
            Files.writeString(cache, json);
         }
      } catch (Exception ignored) {
      }
      try {
         if (json == null) {
            json = Files.readString(cache);
         }
         JsonObject root = new Gson().fromJson(json, JsonObject.class);
         Map<String, List<String>> types = new HashMap<>();
         for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("enchants").entrySet()) {
            types.put(e.getKey(), strings(e.getValue().getAsJsonArray()));
         }
         List<List<String>> pools = new ArrayList<>();
         for (JsonElement pool : root.getAsJsonArray("enchant_pools")) {
            pools.add(strings(pool.getAsJsonArray()));
         }
         data = new Data(types, pools);
      } catch (Exception e) {
         retryAt = System.currentTimeMillis() + 60_000L;
         loading = false; // try again later
      }
   }

   private static List<String> strings(JsonArray a) {
      List<String> out = new ArrayList<>(a.size());
      for (JsonElement e : a) {
         out.add(normal(e.getAsString()));
      }
      return out;
   }

   public static final class Config {
      private static Config instance;
      public boolean shiftOnly = false;
      public boolean ultimates = true;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("missingenchants", Config.class, Config::new);
         }
         return instance;
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Missing Enchants", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Only while holding Shift", () -> c.shiftOnly, v -> c.shiftOnly = v));
         this.rows.add(new Toggle("Show ultimate enchants", () -> c.ultimates, v -> {
            c.ultimates = v;
            lastData = null;
         }));
      }

      @Override
      protected void save() {
         JsonConfig.save("missingenchants", Config.get());
      }
   }
}
