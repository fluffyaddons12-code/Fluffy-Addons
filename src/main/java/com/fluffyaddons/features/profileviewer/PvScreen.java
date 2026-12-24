package com.fluffyaddons.features.profileviewer;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyBaseScreen;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Ui;
import com.fluffyaddons.core.ui.WindowScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.features.itemlist.ItemRepo;
import com.fluffyaddons.features.itemvalue.ItemValue;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The profile viewer window. The sidebar holds the player, the categories and the profile picker; the line above the
 * page holds the category's pages and the player search box. Drawing helpers are in {@link PvDraw}.
 */
final class PvScreen extends FluffyBaseScreen implements com.fluffyaddons.core.ui.SharpItems.Wanted {
   private record Tab(String name, PixelIcons icon, String[] subs, Item[] subIcons) {
   }

   private static final Tab[] TABS = {
      new Tab("Overview", PixelIcons.HOME, new String[]{"Overview", "Networth"}, new Item[]{Items.PLAYER_HEAD, Items.GOLD_INGOT}),
      new Tab("Skills", PixelIcons.EVENTS, new String[]{"Skills"}, new Item[]{Items.DIAMOND_PICKAXE}),
      new Tab("Dungeons", PixelIcons.DUNGEONS, new String[]{"Dungeons"}, new Item[]{Items.SKELETON_SKULL}),
      new Tab("Slayer", PixelIcons.SLAYERS, new String[]{"Slayer"}, new Item[]{Items.ROTTEN_FLESH}),
      new Tab("Inventories", PixelIcons.INVENTORY,
         new String[]{"Inventory", "Ender Chest", "Backpacks", "Wardrobe", "Accessories", "Potion Bag", "Fishing Bag", "Quiver", "Sacks"},
         new Item[]{Items.CHEST, Items.ENDER_CHEST, Items.BUNDLE, Items.LEATHER_CHESTPLATE, Items.GOLD_NUGGET, Items.POTION, Items.FISHING_ROD, Items.ARROW, Items.HAY_BLOCK}),
      new Tab("Loadouts", PixelIcons.LAYOUT, new String[]{"Loadout"}, new Item[]{Items.ARMOR_STAND}),
      new Tab("Pets", PixelIcons.COSMETICS, new String[]{"Pets"}, new Item[]{Items.BONE}),
      new Tab("Collections", PixelIcons.FARMING, new String[]{"Collections"}, new Item[]{Items.WHEAT}),
      new Tab("Bestiary", PixelIcons.COMBAT, new String[]{"Bestiary", "Kills", "Deaths"}, new Item[]{Items.ZOMBIE_HEAD, Items.IRON_SWORD, Items.SKELETON_SKULL}),
      new Tab("Crimson Isle", PixelIcons.EVENTS, new String[]{"Crimson Isle"}, new Item[]{Items.BLAZE_ROD}),
      new Tab("Rift", PixelIcons.RIFT, new String[]{"Rift", "Rift Inventory"}, new Item[]{Items.ENDER_EYE, Items.CHEST}),
   };
   private static final String[][] SKILLS = {
      {"farming", "Farming"}, {"mining", "Mining"}, {"combat", "Combat"}, {"foraging", "Foraging"}, {"fishing", "Fishing"},
      {"enchanting", "Enchanting"}, {"alchemy", "Alchemy"}, {"taming", "Taming"}, {"carpentry", "Carpentry"},
      {"runecrafting", "Runecrafting"}, {"social", "Social"}, {"hunting", "Hunting"}};
   private static final Item[] SKILL_ICONS = {Items.GOLDEN_HOE, Items.STONE_PICKAXE, Items.STONE_SWORD, Items.JUNGLE_SAPLING, Items.FISHING_ROD,
      Items.ENCHANTING_TABLE, Items.BREWING_STAND, Items.BONE, Items.CRAFTING_TABLE, Items.MAGMA_CREAM, Items.EMERALD, Items.LEAD};
   private static final String[][] SLAYERS = {{"zombie", "Revenant Horror", "§2"}, {"spider", "Tarantula Broodfather", "§4"}, {"wolf", "Sven Packmaster", "§f"},
      {"enderman", "Voidgloom Seraph", "§5"}, {"blaze", "Inferno Demonlord", "§6"}, {"vampire", "Riftstalker Bloodfiend", "§c"}};
   private static final Item[] SLAYER_ICONS = {Items.ROTTEN_FLESH, Items.SPIDER_EYE, Items.MUTTON, Items.ENDER_PEARL, Items.BLAZE_POWDER, Items.REDSTONE};
   private static final String[] ESSENCE = {"WITHER", "SPIDER", "UNDEAD", "DRAGON", "GOLD", "DIAMOND", "ICE", "CRIMSON"};
   private static final Item[] ESSENCE_ICONS = {Items.WITHER_ROSE, Items.COBWEB, Items.BONE_MEAL, Items.DRAGON_BREATH, Items.GOLD_INGOT, Items.DIAMOND, Items.PACKED_ICE, Items.NETHER_WART};
   private static final String[] RARITY_COLOR = {"COMMON", "§f", "UNCOMMON", "§a", "RARE", "§9", "EPIC", "§5", "LEGENDARY", "§6", "MYTHIC", "§d"};

   private final JsonObject data;
   private final JsonArray profiles;
   private int profile;
   private int tab;
   private int sub;
   private int pageIdx;
   private boolean textOn;
   private String island;
   private EditBox mobSearch;
   private record Zone(int x, int y, int w, int h, Runnable run) {
   }
   private final List<Zone> zones = new ArrayList<>();
   private boolean pickerOpen;
   private EditBox nameBox;
   private final Map<String, List<ItemStack>> items = new java.util.HashMap<>();

   PvScreen(JsonObject data) {
      super(Component.literal("Profile Viewer"), null);
      this.data = data;
      this.profiles = data.getAsJsonArray("profiles");
      com.fluffyaddons.features.itemlist.ItemRepo.load(false);
      for (int i = 0; i < this.profiles.size(); i++) {
         if (this.profiles.get(i).getAsJsonObject().get("selected").getAsBoolean()) {
            this.profile = i;
         }
      }
   }

   // ----- json helpers -----
   private JsonObject prof() {
      return this.profiles.get(this.profile).getAsJsonObject();
   }

   private JsonObject member() {
      return this.prof().getAsJsonObject("member");
   }

   static JsonElement at(JsonObject o, String path) {
      JsonElement e = o;
      for (String k : path.split("\\.")) {
         if (e == null || !e.isJsonObject()) {
            return null;
         }
         e = e.getAsJsonObject().get(k);
      }
      return e;
   }

   private double num(String path) {
      JsonElement e = at(this.member(), path);
      try {
         return e != null && e.isJsonPrimitive() ? e.getAsDouble() : 0;
      } catch (Exception ex) {
         return 0;
      }
   }

   private JsonObject obj(String path) {
      JsonElement e = at(this.member(), path);
      return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
   }

   /** Wardrobe in the game's layout: 9 sets per page, rows helmet / chestplate / leggings / boots. Old API field first, else loadout sets. */
   private List<ItemStack> wardrobe() {
      List<ItemStack> old = this.items("inventory.wardrobe_contents.data");
      if (!old.isEmpty()) {
         return old;
      }
      JsonObject o = this.obj("loadout.armor");
      int max = 0;
      for (String k : o.keySet()) {
         try {
            max = Math.max(max, Integer.parseInt(k));
         } catch (NumberFormatException ignored) {
         }
      }
      String eq = o.has("equipped_set") ? o.get("equipped_set").getAsString() : "";
      List<ItemStack> worn = this.items("inventory.inv_armor.data");
      String[] parts = {"HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS"};
      int pages = (max + 8) / 9;
      List<ItemStack> out = new ArrayList<>();
      for (int pg = 0; pg < pages; pg++) {
         for (int r = 0; r < 4; r++) {
            for (int c = 0; c < 9; c++) {
               String id = String.valueOf(pg * 9 + c + 1);
               ItemStack st = ItemStack.EMPTY;
               if (id.equals(eq) && worn.size() == 4) {
                  st = worn.get(3 - r);
               } else {
                  List<ItemStack> l = this.items("loadout.armor." + id + "." + parts[r] + ".data");
                  if (!l.isEmpty()) {
                     st = l.get(0);
                  }
               }
               out.add(st);
            }
         }
      }
      return out;
   }

   /** Donated museum items (needs the server's museum field; empty until the server is updated). Borrowed items are skipped. */
   private List<ItemStack> museum() {
      List<ItemStack> out = new ArrayList<>();
      JsonElement mu = this.prof().get("museum");
      if (mu == null || !mu.isJsonObject()) {
         return out;
      }
      JsonObject m = mu.getAsJsonObject();
      if (m.has("items") && m.get("items").isJsonObject()) {
         for (Map.Entry<String, JsonElement> e : m.getAsJsonObject("items").entrySet()) {
            JsonObject it = e.getValue().getAsJsonObject();
            if (it.has("borrowing") && it.get("borrowing").getAsBoolean()) {
               continue;
            }
            JsonElement d = at(it, "items.data");
            if (d != null && d.isJsonPrimitive()) {
               out.addAll(PvItems.decode(d.getAsString()));
            }
         }
      }
      if (m.has("special") && m.get("special").isJsonArray()) {
         for (JsonElement e : m.getAsJsonArray("special")) {
            JsonElement d = e.isJsonObject() ? at(e.getAsJsonObject(), "items.data") : null;
            if (d != null && d.isJsonPrimitive()) {
               out.addAll(PvItems.decode(d.getAsString()));
            }
         }
      }
      return out;
   }

   /** Items of all loadout sets of a kind (armor or equipment), except the equipped one (already in armor/equipment). */
   private List<ItemStack> loadout(String kind) {
      List<ItemStack> out = new ArrayList<>();
      JsonObject o = this.obj("loadout." + kind);
      String eq = o.has("equipped_set") ? o.get("equipped_set").getAsString() : "";
      for (Map.Entry<String, JsonElement> set : o.entrySet()) {
         if (!set.getValue().isJsonObject() || set.getKey().equals(eq)) {
            continue;
         }
         for (Map.Entry<String, JsonElement> slot : set.getValue().getAsJsonObject().entrySet()) {
            if (slot.getValue().isJsonObject() && slot.getValue().getAsJsonObject().has("data")) {
               out.addAll(this.items("loadout." + kind + "." + set.getKey() + "." + slot.getKey() + ".data"));
            }
         }
      }
      return out;
   }

   /** The tools stored in a farming or hunting toolkit; ones taken out are counted where they are now. */
   private List<ItemStack> toolkit(String path) {
      return this.items.computeIfAbsent(this.profile + ":" + path, k -> {
         List<ItemStack> out = new ArrayList<>();
         JsonObject kit = this.obj(path);
         JsonObject used = kit.has("IN_USE") && kit.get("IN_USE").isJsonObject() ? kit.getAsJsonObject("IN_USE") : new JsonObject();
         for (Map.Entry<String, JsonElement> e : kit.entrySet()) {
            if (!e.getValue().isJsonArray()) {
               continue;
            }
            JsonObject inUse = used.has(e.getKey()) && used.get(e.getKey()).isJsonObject() ? used.getAsJsonObject(e.getKey()) : new JsonObject();
            int i = 0;
            for (JsonElement tool : e.getValue().getAsJsonArray()) {
               JsonElement taken = inUse.get(String.valueOf(i++));
               JsonElement d = tool.isJsonObject() ? at(tool.getAsJsonObject(), "data") : null;
               if (d != null && d.isJsonPrimitive() && (taken == null || !taken.isJsonPrimitive() || !taken.getAsBoolean())) {
                  ItemStack s = PvItems.tool(d.getAsString());
                  if (!s.isEmpty()) {
                     out.add(s);
                  }
               }
            }
         }
         return out;
      });
   }

   /** The networth page's switch, kept for the next profile that is opened. */
   private static boolean nonCosmetic;
   private int itemsStamp = -1;

   /** Builds the items again once the item lists or packs that give them their look have loaded. */
   private void refreshLooks() {
      int stamp = PvModels.stamp() * 2 + (ItemRepo.ready() ? 1 : 0);
      if (stamp != this.itemsStamp) {
         this.itemsStamp = stamp;
         this.items.clear();
         this.tints.clear();
         this.petIcons.clear();
         this.collIcons.clear();
         this.nw = null;
      }
   }

   private List<ItemStack> items(String path) {
      String key = this.profile + ":" + path;
      return this.items.computeIfAbsent(key, k -> this.items0(path));
   }

   private List<ItemStack> items0(String path) {
      JsonElement e = at(this.member(), path);
      return PvItems.decode(e != null && e.isJsonPrimitive() ? e.getAsString() : null);
   }

   private double skillXp(String id) {
      return this.num("player_data.experience.SKILL_" + id.toUpperCase(Locale.ROOT));
   }

   private double skillLevel(String id) {
      double xp = this.skillXp(id);
      return switch (id) {
         case "runecrafting" -> PvLevels.level(xp, PvLevels.RUNECRAFTING, 25, 0);
         case "social" -> PvLevels.level(xp, PvLevels.SOCIAL, 25, 0);
         case "fishing", "alchemy", "carpentry", "taming", "hunting" -> PvLevels.level(xp, PvLevels.SKILL, 50, 0);
         case "foraging" -> PvLevels.level(xp, PvLevels.SKILL, 54, 0);
         default -> PvLevels.level(xp, PvLevels.SKILL, 60, 0);
      };
   }

   static String rarity(String r) {
      for (int i = 0; i < RARITY_COLOR.length; i += 2) {
         if (RARITY_COLOR[i].equals(r)) {
            return RARITY_COLOR[i + 1];
         }
      }
      return "§7";
   }

   static String nice(String id) {
      StringBuilder b = new StringBuilder();
      for (String w : id.toLowerCase(Locale.ROOT).split("_")) {
         if (!w.isEmpty()) {
            b.append(b.isEmpty() ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
         }
      }
      return b.toString();
   }

   private ItemStack head;

   /** The player's head with their real skin (fallback while the 3D model loads). */
   private ItemStack headItem() {
      if (this.head == null) {
         this.head = new ItemStack(Items.PLAYER_HEAD);
         java.util.UUID id = PvSkin.parse(this.data.has("uuid") ? this.data.get("uuid").getAsString() : "");
         if (id != null) {
            this.head.set(net.minecraft.core.component.DataComponents.PROFILE, net.minecraft.world.item.component.ResolvableProfile.createUnresolved(id));
         }
      }
      return this.head;
   }

   private String profileLabel(int i) {
      JsonObject pr = this.profiles.get(i).getAsJsonObject();
      String icon = switch (pr.get("mode").getAsString()) {
         case "ironman" -> " §7♲";
         case "island" -> " §b☀";
         case "bingo" -> " §eⒷ";
         default -> "";
      };
      return (pr.get("selected").getAsBoolean() ? "§a✦ §f" : "§f") + pr.get("cute").getAsString() + icon;
   }

   private boolean modelBroken;
   private PvNetworth nw;
   private int nwProfile = -1;
   private long nwAt;
   private int nwVersion;

   /** Networth of the selected profile, recomputed when the profile changes or new prices arrived (at most once a second). */
   private PvNetworth networth() {
      if (this.nw == null || this.nwProfile != this.profile
         || this.nwVersion != SkyNetworth.priceVersion() && System.currentTimeMillis() - this.nwAt > 1_000L) {
         PvNetworth n = new PvNetworth();
         this.nwVersion = SkyNetworth.priceVersion();
         SkyNetworth.ready();
         try {
            List<ItemStack> armor = this.items("inventory.inv_armor.data");
            n.items("Armor", armor);
            n.items("Equipment", this.items("inventory.equipment_contents.data"));
            n.items("Inventory", this.items("inventory.inv_contents.data"));
            n.items("Enderchest", this.items("inventory.ender_chest_contents.data"));
            n.items("Storage", this.backpacks());
            for (int i = 0; i < 18; i++) {
               n.items("Storage", this.items("inventory.backpack_icons." + i + ".data"));
            }
            n.items("Sacks Bag", this.items("inventory.bag_contents.sacks_bag.data"));
            n.items("Wardrobe", this.items("inventory.wardrobe_contents.data"));
            // Hypixel moved wardrobe and equipment sets to "loadout": count every set but the one being worn.
            n.items("Wardrobe", this.loadout("armor"));
            n.items("Equipment", this.loadout("equipment"));
            n.items("Museum", this.museum());
            n.items("Accessories", this.items("inventory.bag_contents.talisman_bag.data"));
            n.items("Personal Vault", this.items("inventory.personal_vault_contents.data"));
            n.items("Potion Bag", this.items("inventory.bag_contents.potion_bag.data"));
            n.items("Fishing Bag", this.items("inventory.bag_contents.fishing_bag.data"));
            n.items("Quiver", this.items("inventory.bag_contents.quiver.data"));
            n.items("Carnival Masks", this.items("shared_inventory.carnival_mask_inventory_contents.data"));
            n.items("Candy Bag", this.items("shared_inventory.candy_inventory_contents.data"));
            n.items("Farming Toolkit", this.toolkit("garden_player_data.farming_toolkit"));
            n.items("Hunting Toolkit", this.toolkit("foraging.hunting_toolkit"));
            n.add("Purse", this.num("currencies.coin_purse"));
            JsonElement bank = this.prof().get("bank");
            n.add("Bank", bank != null && bank.isJsonPrimitive() ? bank.getAsDouble() : 0);
            n.add("Personal Bank", this.num("profile.bank_account"));
            for (Sack s : this.sackList()) {
               n.add("Sacks", s.value());
            }
            for (String es : this.obj("currencies.essence").keySet()) {
               n.add("Essence", this.num("currencies.essence." + es + ".current") * PvNetworth.price("ESSENCE_" + es));
            }
            JsonElement arr = at(this.member(), "pets_data.pets");
            if (arr != null && arr.isJsonArray()) {
               for (JsonElement e : arr.getAsJsonArray()) {
                  JsonObject p = e.getAsJsonObject();
                  if (p.has("type") && p.has("tier")) {
                     int r = java.util.Arrays.asList(RARITIES).indexOf(p.get("tier").getAsString());
                     String ty = p.get("type").getAsString();
                     int lvl = p.has("exp") ? PvLevels.petLevel(p.get("exp").getAsDouble(), p.get("tier").getAsString(), ty.equals("GOLDEN_DRAGON") || ty.equals("JADE_DRAGON") ? 200 : 100) : 1;
                     double v = SkyNetworth.ready() ? SkyNetworth.petItem(p) : PvNetworth.pet(ty, Math.max(0, r), lvl);
                     if (SkyNetworth.ready()) {
                        n.add("Pets", v);
                        continue;
                     }
                     if (p.has("heldItem") && !p.get("heldItem").isJsonNull()) {
                        v += PvNetworth.price(p.get("heldItem").getAsString());
                     }
                     if (p.has("skin") && !p.get("skin").isJsonNull()) {
                        v += PvNetworth.price("PET_SKIN_" + p.get("skin").getAsString());
                     }
                     n.add("Pets", v);
                  }
               }
            }
         } catch (Exception ignored) {
         }
         n.done();
         this.nw = n;
         this.nwProfile = this.profile;
         this.nwAt = System.currentTimeMillis();
      }
      return this.nw;
   }

   /** 3D model with the real skin; if that fails, a flat front view drawn from the skin texture; else the head. */
   private void drawPlayer(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
      java.util.UUID id = PvSkin.parse(this.data.has("uuid") ? this.data.get("uuid").getAsString() : "");
      if (!this.modelBroken) {
         try {
            int size = Math.max(20, Math.min(h * 30 / 72, w * 30 / 36));
            if (PvSkin.draw(g, id, this.data.get("name").getAsString(), x, y, x + w, y + h, size, mx, my)) {
               return;
            }
         } catch (Throwable t) {
            this.modelBroken = true;
            org.slf4j.LoggerFactory.getLogger("fluffyaddons").warn("PV model render failed", t);
         }
      }
      net.minecraft.world.entity.player.PlayerSkin skin = PvSkin.skin(id);
      if (skin != null) {
         this.flatSkin(g, skin.body().texturePath(), x, y, w, h);
         return;
      }
      int s = Math.max(2, Math.min(w, h) / 24);
      g.pose().pushMatrix();
      g.pose().translate(x + w / 2F - 8 * s, y + h / 2F - 8 * s);
      g.pose().scale(s, s);
      g.item(this.headItem(), 0, 0);
      g.pose().popMatrix();
   }

   /** Front view of a 64x64 skin: head, body, arms and legs, each with its outer layer. */
   private void flatSkin(GuiGraphicsExtractor g, net.minecraft.resources.Identifier tex, int x, int y, int w, int h) {
      int s = Math.max(1, Math.min(h / 32, w / 16));
      int ox = x + (w - 16 * s) / 2, oy = y + (h - 32 * s) / 2;
      int[][] parts = {
         {8, 8, 8, 8, 4, 0}, {20, 20, 8, 12, 4, 8}, {44, 20, 4, 12, 0, 8}, {36, 52, 4, 12, 12, 8}, {4, 20, 4, 12, 4, 20}, {20, 52, 4, 12, 8, 20},
         {40, 8, 8, 8, 4, 0}, {20, 36, 8, 12, 4, 8}, {44, 36, 4, 12, 0, 8}, {52, 52, 4, 12, 12, 8}, {4, 36, 4, 12, 4, 20}, {4, 52, 4, 12, 8, 20}};
      for (int[] p : parts) {
         g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, ox + p[4] * s, oy + p[5] * s, p[0], p[1], p[2] * s, p[3] * s, p[2], p[3], 64, 64);
      }
   }

   /** What a page of items holds: text lines, filled slots, and the items worth most first. */
   private record Contents(List<String[]> lines, int filled, List<ItemStack> best, List<String> names, List<String> values) {
   }

   private static final String[] RARITY_NAMES = {"VERY SPECIAL", "SPECIAL", "DIVINE", "MYTHIC", "LEGENDARY", "EPIC", "RARE", "UNCOMMON", "COMMON"};
   private static final String[] RARITY_COLORS = {"§c", "§c", "§b", "§d", "§6", "§5", "§9", "§a", "§f"};
   private Contents contents;
   private String contentsOf = "";
   private long contentsAt;

   /** Read when a page opens, then once a second, since prices can still be coming in. */
   private Contents contents(List<ItemStack> list) {
      String key = this.profile + "/" + this.tab + "/" + this.sub + "/" + this.pageIdx;
      long now = System.currentTimeMillis();
      if (key.equals(this.contentsOf) && now - this.contentsAt < 1000L) {
         return this.contents;
      }
      this.contentsOf = key;
      this.contentsAt = now;
      int filled = 0, count = 0;
      double total = 0;
      int[] tiers = new int[RARITY_NAMES.length];
      Map<ItemStack, Double> worth = new java.util.IdentityHashMap<>();
      for (ItemStack s : list) {
         if (s.isEmpty()) {
            continue;
         }
         filled++;
         count += s.getCount();
         double v = SkyNetworth.item(s);
         total += v;
         if (v > 0) {
            worth.put(s, v);
         }
         int tier = tier(ItemData.lore(s));
         if (tier >= 0) {
            tiers[tier]++;
         }
      }
      List<String[]> l = new ArrayList<>();
      l.add(new String[]{"§7Value", "§6" + PvLevels.fmt(total)});
      l.add(new String[]{"§7Items", "§f" + String.format(Locale.ROOT, "%,d", count)});
      for (int t = 0; t < tiers.length; t++) {
         if (tiers[t] > 0) {
            l.add(new String[]{RARITY_COLORS[t] + nice(RARITY_NAMES[t]), "§f" + tiers[t]});
         }
      }
      l.add(new String[]{"§7Slots Used", "§f" + filled + "§8/" + list.size()});
      List<ItemStack> best = new ArrayList<>(worth.keySet());
      best.sort((a, b) -> Double.compare(worth.get(b), worth.get(a)));
      // The same item in several slots is one line
      Map<String, ItemStack> first = new java.util.LinkedHashMap<>();
      Map<String, Double> sums = new java.util.HashMap<>();
      for (ItemStack s : best) {
         String name = s.getHoverName().getString().replaceAll("(§.)*[✪➊➋➌➍➎]", "").trim();
         first.putIfAbsent(name, s);
         sums.merge(name, worth.get(s), Double::sum);
      }
      List<String> names = new ArrayList<>(first.keySet());
      names.sort((a, b) -> Double.compare(sums.get(b), sums.get(a)));
      names = new ArrayList<>(names.subList(0, Math.min(12, names.size())));
      List<ItemStack> icons = new ArrayList<>();
      List<String> values = new ArrayList<>();
      for (String name : names) {
         icons.add(first.get(name));
         values.add("§6" + PvLevels.fmt(sums.get(name)));
      }
      this.contents = new Contents(l, filled, icons, names, values);
      return this.contents;
   }

   /** Place in RARITY_NAMES of the rarity line at the end of an item's lore, or -1. */
   private static int tier(List<String> lore) {
      for (int i = lore.size() - 1; i >= Math.max(0, lore.size() - 4); i--) {
         for (int t = 0; t < RARITY_NAMES.length; t++) {
            if (lore.get(i).contains(RARITY_NAMES[t])) {
               return t;
            }
         }
      }
      return -1;
   }

   private List<ItemStack> riftInv() {
      List<ItemStack> inv = this.items("rift.inventory.inv_contents.data");
      if (inv.size() < 36) {
         return inv;
      }
      List<ItemStack> out = new ArrayList<>(inv.subList(9, 36));
      out.addAll(inv.subList(0, 9));
      return out;
   }

   private List<ItemStack> backpacks() {
      List<ItemStack> out = new ArrayList<>();
      for (int i = 0; i < 18; i++) {
         out.addAll(this.items("inventory.backpack_contents." + i + ".data"));
      }
      return out;
   }

   private List<ItemStack> inventory() {
      List<ItemStack> inv = this.items("inventory.inv_contents.data");
      if (inv.size() < 36) {
         return inv;
      }
      // Hypixel stores the hotbar first; show it below the main inventory like the game does.
      List<ItemStack> out = new ArrayList<>(inv.subList(9, 36));
      out.addAll(inv.subList(0, 9));
      return out;
   }

   private ItemStack or(ItemStack a, ItemStack b) {
      return a.isEmpty() ? b : a;
   }

   // ----- paged inventories, accessories, bestiary, crimson isle -----
   private List<List<ItemStack>> chunks(List<ItemStack> all, int size) {
      List<List<ItemStack>> out = new ArrayList<>();
      for (int i = 0; i < all.size(); i += size) {
         out.add(all.subList(i, Math.min(all.size(), i + size)));
      }
      return out;
   }

   private record Sack(String id, long count, double each, ItemStack icon, String name) {
      double value() {
         return this.count * this.each;
      }
   }

   private List<Sack> sacks = List.of();
   private String sacksKey = "";

   /** Everything in the sacks, most valuable first; rebuilt only when the profile, the prices or the item repo change. */
   private List<Sack> sackList() {
      String key = this.profile + ":" + this.itemsStamp + ":" + SkyNetworth.priceVersion() + ":" + ItemRepo.ready() + ":" + SkyNetworth.ready() + ":" + SkyNetworth.nonCosmetic;
      if (!key.equals(this.sacksKey)) {
         List<Sack> out = new ArrayList<>();
         for (Map.Entry<String, JsonElement> e : this.obj("inventory.sacks_counts").entrySet()) {
            if (!e.getValue().isJsonPrimitive() || !e.getValue().getAsJsonPrimitive().isNumber() || e.getValue().getAsLong() <= 0) {
               continue;
            }
            String id = e.getKey();
            int level = id.lastIndexOf('_');
            ItemRepo.Entry r = ItemRepo.get(id.startsWith("RUNE_") && level > 5 ? id.substring(5, level) + "_RUNE;" + id.substring(level + 1) : id.replace(':', '-'));
            double each = SkyNetworth.ready() ? SkyNetworth.sackItem(id) : PvNetworth.price(id);
            out.add(new Sack(id, e.getValue().getAsLong(), each, r != null ? r.stack() : SkyNetworth.look(id), r != null ? r.name : "§f" + nice(id.replace(':', '_'))));
         }
         out.sort((a, b) -> a.value() != b.value() ? Double.compare(b.value(), a.value()) : Long.compare(b.count(), a.count()));
         this.sacks = out;
         this.sacksKey = key;
      }
      return this.sacks;
   }

   static String dojoGrade(int p) {
      return p >= 1000 ? "§6(S)" : p >= 800 ? "§a(A)" : p >= 600 ? "§9(B)" : p >= 400 ? "§e(C)" : p >= 200 ? "§c(D)" : p > 0 ? "§7(F)" : "";
   }

   static String belt(int t) {
      return t >= 7000 ? "Black Belt" : t >= 6000 ? "Brown Belt" : t >= 4000 ? "Blue Belt" : t >= 2000 ? "Green Belt" : t >= 1000 ? "Yellow Belt" : "White Belt";
   }

   private String panelsKey = "";
   private List<PvPanels.Panel> panels = List.of();
   private List<List<String[]>> floors = List.of();
   private List<PvPanels.Count> counts = List.of();

   private PvPanels panelData() {
      return new PvPanels(this.member());
   }

   /** Boxes of a page, read from the profile once. */
   private List<PvPanels.Panel> panels(String page, java.util.function.Supplier<List<PvPanels.Panel>> read) {
      String key = this.profile + page;
      if (!key.equals(this.panelsKey)) {
         this.panelsKey = key;
         this.panels = read.get();
      }
      return this.panels;
   }

   private static final String[] RARITIES = {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC"};
   private final Map<String, ItemStack> petIcons = new java.util.HashMap<>();

   /** The pet's item from the item repo (PET_ID;rarity), wearing its pet skin's head texture if it has one. */
   private ItemStack petIcon(String type, String tier, String skin) {
      return this.petIcons.computeIfAbsent(type + tier + skin, k -> {
         int r = java.util.Arrays.asList(RARITIES).indexOf(tier);
         com.fluffyaddons.features.itemlist.ItemRepo.Entry e = null;
         for (int i = Math.max(0, r); i >= 0 && e == null; i--) {
            e = com.fluffyaddons.features.itemlist.ItemRepo.get(type + ";" + i);
         }
         ItemStack s = e != null ? e.stack().copy() : new ItemStack(Items.BONE);
         if (skin != null) {
            com.fluffyaddons.features.itemlist.ItemRepo.Entry se = com.fluffyaddons.features.itemlist.ItemRepo.get("PET_SKIN_" + skin);
            if (se != null && se.texture != null) {
               s = new ItemStack(Items.PLAYER_HEAD);
               s.set(net.minecraft.core.component.DataComponents.PROFILE, net.minecraft.world.item.component.ResolvableProfile.createResolved(new com.mojang.authlib.GameProfile(
                  java.util.UUID.nameUUIDFromBytes(se.texture.getBytes(java.nio.charset.StandardCharsets.UTF_8)), "FluffyPv",
                  new com.mojang.authlib.properties.PropertyMap(com.google.common.collect.ImmutableMultimap.of("textures", new com.mojang.authlib.properties.Property("textures", se.texture))))));
            }
         }
         return s;
      });
   }

   private final Map<String, ItemStack> collIcons = new java.util.HashMap<>();

   /** A collection's item as it looks in the game. */
   private ItemStack collIcon(String id) {
      return this.collIcons.computeIfAbsent(id, k -> {
         ItemRepo.Entry e = ItemRepo.get(k.replace(':', '-'));
         return e != null ? e.stack() : SkyNetworth.look(k);
      });
   }

   @Override
   public void removed() {
      SkyNetworth.nonCosmetic = false; // item values outside this screen always count skins and dyes
      if (this.textOn) {
         this.textOn = false;
         Minecraft.getInstance().textInputManager().stopTextInput(this);
      }
      super.removed();
   }

   @Override
   public void onClose() {
      Minecraft.getInstance().gui.setScreen(null);
   }

   // ----- window -----
   private static final int HEADER = Ui.HEAD + 2, MARGIN = 12;
   private final PvDraw d = new PvDraw();
   /** The page's area: left, top, width and height. */
   private int cx, cy, cw, ch;
   /** Where the pages of a category with many of them are listed: left edge, or -1 when they are tabs in the title bar. */
   private int listX = -1;
   private int scroll, maxScroll;
   /** The scroll position on screen, which glides to the wanted one. */
   private float shown;
   private long frameAt;
   private boolean dragging;

   private int winW() {
      return Math.min(700, this.width - 20);
   }

   private int winH() {
      return Math.min(456, this.height - 16);
   }

   private int winX() {
      return (this.width - this.winW()) / 2;
   }

   private int winY() {
      return (this.height - this.winH()) / 2;
   }

   /** Names next to the category icons, when the window is wide enough for them. */
   private boolean wide() {
      return this.winW() >= 520;
   }

   private int navW() {
      return this.wide() ? 108 : 30;
   }

   private int navTop() {
      return this.winY() + 40;
   }

   private int navStep() {
      return Math.min(21, (this.winH() - 40 - 32) / TABS.length);
   }

   private int pickerY() {
      return this.winY() + this.winH() - 28;
   }

   @Override
   protected void init() {
      SkyNetworth.nonCosmetic = nonCosmetic;
      super.init();
      this.nameBox = this.box(this.wide() ? "Look up a player" : "Player name", 16);
      this.mobSearch = this.box("Search mobs", 32);
      this.mobSearch.setResponder(v -> this.scrollTo(0));
   }

   private EditBox box(String hint, int max) {
      EditBox b = new EditBox(this.font, 0, 0, this.searchW() - 26, 12, Component.literal(hint));
      b.setMaxLength(max);
      b.setBordered(false);
      b.setHint(Component.literal(hint).withStyle(st -> st.withColor(FluffyScreen.TEXT_DIM & 0xFFFFFF)));
      return this.addWidget(b);
   }

   private int searchW() {
      return this.wide() ? 120 : 104;
   }

   /** Left edge of both search boxes. */
   private int searchX() {
      return this.winX() + this.winW() - MARGIN - this.searchW();
   }

   private void drawBox(GuiGraphicsExtractor g, EditBox b, int y, int h, int mx, int my, float pt) {
      Ui.search(g, this.searchX(), y, this.searchW(), h, b.isFocused());
      b.setX(this.searchX() + 20);
      b.setY(y + (h - 8) / 2);
      b.extractRenderState(g, mx, my, pt);
   }

   private void scrollTo(int to) {
      this.scroll = to;
      this.shown = to;
   }

   /** Opens a page from its top. */
   private void go(int tab, int sub) {
      this.tab = tab;
      this.sub = sub;
      this.pageIdx = 0;
      this.island = null;
      this.scrollTo(0);
   }

   /** Something on the page that can be clicked. */
   private void zone(int x, int y, int w, int h, Runnable run) {
      this.zones.add(new Zone(x, y, w, h, run));
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
      Theme.refresh();
      if (!ItemRepo.ready()) {
         ItemRepo.load(false); // pet, rune and collection icons come from it; tries at most every 5 minutes
      }
      SkyNetworth.ready();
      this.refreshLooks();
      Theme.dim(g, this.width, this.height);
      // MC 26.3 only delivers typed characters while text input is started.
      boolean typing = this.nameBox != null && this.nameBox.isFocused() || this.mobSearch != null && this.mobSearch.visible && this.mobSearch.isFocused();
      if (typing != this.textOn) {
         this.textOn = typing;
         if (typing) {
            Minecraft.getInstance().textInputManager().startTextInput(this);
         } else {
            Minecraft.getInstance().textInputManager().stopTextInput(this);
         }
      }
      long now = System.nanoTime();
      float dt = Math.min(0.1F, (now - this.frameAt) / 1e9F);
      this.frameAt = now;
      this.shown += (this.scroll - this.shown) * Theme.lerp(dt, 18F);
      if (Math.abs(this.scroll - this.shown) < 0.5F) {
         this.shown = this.scroll;
      }
      // Under the open profile list nothing else reacts to the mouse.
      int hx = this.pickerOpen ? -1000 : mx, hy = this.pickerOpen ? -1000 : my;
      int x = this.winX(), y = this.winY(), w = this.winW(), h = this.winH(), nav = this.navW();
      Theme.panel(g, x, y, w, h);
      this.d.begin(g, this.font, hx, hy, 0, this.height);
      this.sidebar(g, x, y, h, nav);
      Tab t = TABS[this.tab];
      boolean mobs = t.name().equals("Bestiary");
      this.mobSearch.visible = mobs;
      this.header(g, t, x + nav + MARGIN, y);
      this.drawBox(g, this.nameBox, y + 9, 18, mx, my, pt);
      this.cx = x + nav + MARGIN;
      this.cy = y + HEADER;
      this.cw = w - nav - 2 * MARGIN;
      this.listX = -1;
      if (this.listed(t)) {
         this.listX = this.cx;
         this.pageList(g, t);
         this.cx += LIST_W + 8;
         this.cw -= LIST_W + 8;
      }
      this.ch = h - HEADER - MARGIN;
      if (mobs) { // its search box has a line of its own
         this.cy += 24;
         this.ch -= 24;
         this.drawBox(g, this.mobSearch, y + HEADER, 18, mx, my, pt);
      }
      g.enableScissor(this.cx, this.cy, this.cx + this.cw, this.cy + this.ch);
      this.d.begin(g, this.font, hx, hy, this.cy, this.cy + this.ch);
      this.zones.clear();
      ItemStack hovered = ItemStack.EMPTY;
      int top = this.cy - Math.round(this.shown);
      try {
         hovered = this.page(g, t.name() + "/" + t.subs()[this.sub], this.cx, top, this.cw);
      } catch (Exception ex) {
         this.pageFailed(ex);
         this.d.nothing("Nothing to show here for this profile.", this.cx, this.cy, this.cw, this.ch);
      }
      g.disableScissor();
      this.maxScroll = Math.max(0, this.d.bottom - top - this.ch);
      if (this.scroll > this.maxScroll) {
         this.scrollTo(this.maxScroll);
      }
      if (mobs) {
         this.d.top = 0;
         this.mobLine(this.cx, y + HEADER + 1, this.searchX() - this.cx - 8);
      }
      if (this.maxScroll > 0) {
         int th = this.thumbH();
         int ty = this.cy + Math.round((this.ch - th) * Math.min(1F, this.shown / this.maxScroll));
         Draw.roundFill(g, x + w - 7, ty, 2, th, 1, this.dragging || this.d.over(x + w - MARGIN, this.cy, MARGIN, this.ch) ? Theme.accent() : Theme.raised());
      }
      if (!hovered.isEmpty() && hy >= this.cy && hy < this.cy + this.ch) {
         g.setTooltipForNextFrame(this.font, hovered, mx, my);
      }
      super.extractRenderState(g, mx, my, pt);
      if (this.pickerOpen) {
         g.nextStratum();
         this.d.begin(g, this.font, mx, my, 0, this.height);
         this.picker(g);
      }
   }

   private Class<?> failed;

   /** Logs a page that couldn't be drawn, once per kind of error. */
   private void pageFailed(Exception ex) {
      if (this.failed != ex.getClass()) {
         this.failed = ex.getClass();
         org.slf4j.LoggerFactory.getLogger("fluffyaddons").warn("PV page {}/{} failed", TABS[this.tab].name(), this.sub, ex);
      }
   }

   private int thumbH() {
      return Math.max(16, this.ch * this.ch / (this.ch + this.maxScroll));
   }

   private ItemStack page(GuiGraphicsExtractor g, String page, int x, int y, int w) {
      switch (page) {
         case "Overview/Overview" -> {
            return this.overviewPage(g, x, y, w);
         }
         case "Overview/Networth" -> {
            return this.networthPage(g, x, y, w);
         }
         case "Skills/Skills" -> this.skills(g, x, y, w);
         case "Dungeons/Dungeons" -> this.dungeons(g, x, y, w);
         case "Slayer/Slayer" -> this.slayers(g, x, y, w);
         case "Inventories/Inventory" -> {
            return this.invPage(g, x, y, w, this.inventory(), 9, "inventory.");
         }
         case "Inventories/Ender Chest" -> {
            return this.paged(g, x, y, w, this.chunks(this.items("inventory.ender_chest_contents.data"), 45), null, Items.ENDER_CHEST);
         }
         case "Inventories/Backpacks" -> {
            return this.backpackPage(g, x, y, w);
         }
         case "Inventories/Wardrobe" -> {
            return this.paged(g, x, y, w, this.chunks(this.wardrobe(), 36), null, Items.LEATHER_CHESTPLATE);
         }
         case "Inventories/Accessories" -> {
            return this.accessories(g, x, y, w);
         }
         case "Inventories/Potion Bag" -> {
            return this.invPage(g, x, y, w, this.items("inventory.bag_contents.potion_bag.data"), 9, "inventory.");
         }
         case "Inventories/Fishing Bag" -> {
            return this.invPage(g, x, y, w, this.items("inventory.bag_contents.fishing_bag.data"), 9, "inventory.");
         }
         case "Inventories/Quiver" -> {
            return this.invPage(g, x, y, w, this.items("inventory.bag_contents.quiver.data"), 9, "inventory.");
         }
         case "Inventories/Sacks" -> this.sacks(g, x, y, w);
         case "Loadouts/Loadout" -> {
            return this.gear(g, x, y, w);
         }
         case "Pets/Pets" -> this.pets(g, x, y, w);
         case "Collections/Collections" -> this.collections(g, x, y, w);
         case "Bestiary/Bestiary" -> {
            return this.bestiary(g, x, y, w);
         }
         case "Bestiary/Kills" -> this.countPage(g, "kills", "Kills", x, y, w);
         case "Bestiary/Deaths" -> this.countPage(g, "deaths", "Deaths", x, y, w);
         case "Crimson Isle/Crimson Isle" -> this.flow(this.panels("crimson", () -> this.panelData().crimson()), x, y, w);
         case "Rift/Rift" -> this.flow(this.panels("rift", () -> this.panelData().rift()), x, y, w);
         case "Rift/Rift Inventory" -> {
            return this.invPage(g, x, y, w, this.riftInv(), 9, "rift.inventory.");
         }
         default -> {
         }
      }
      return ItemStack.EMPTY;
   }

   /** The player on top, the categories, and the profile picker at the bottom. */
   private void sidebar(GuiGraphicsExtractor g, int x, int y, int h, int w) {
      int r = Theme.radius() + 1;
      Draw.roundFill(g, x + 1, y + 1, w, h - 2, r, Theme.sunken());
      g.fill(x + 1 + w - r, y + 1, x + 1 + w, y + h - 1, Theme.sunken());
      boolean wide = this.wide();
      String name = this.data.get("name").getAsString();
      int level = (int) (this.num("leveling.experience") / 100);
      WindowScreen.item(g, this.headItem(), x + (wide ? 9 : 6), y + 9, 20);
      if (wide) {
         if (Fonts.titleWidth(this.font, name, 1.1F) <= w - 38) {
            this.d.title(name, x + 35, y + 10, 1.1F);
         } else {
            this.d.fit(name, x + 35, y + 10, w - 38);
         }
         this.d.fit("§7Level " + level, x + 35, y + 21, w - 38);
      } else if (this.d.over(x, y, w, 32)) {
         this.d.tip(name, "§7Level " + level);
      }
      int step = this.navStep(), rowH = Math.min(19, step);
      for (int i = 0; i < TABS.length; i++) {
         int ty = this.navTop() + i * step;
         boolean sel = i == this.tab, hov = this.d.over(x + 5, ty, w - 8, rowH);
         if (sel || hov) {
            Draw.roundFill(g, x + 5, ty, w - 8, rowH, PvDraw.radius(5), sel ? Theme.cardHover() : Theme.card());
         }
         TABS[i].icon().centered(g, x + (wide ? 10 : 5), ty, wide ? 12 : w - 8, rowH, sel ? Theme.accentLight() : hov ? FluffyScreen.TEXT : FluffyScreen.TEXT_DIM);
         if (wide) {
            this.d.fit((sel || hov ? "" : "§7") + TABS[i].name(), x + 28, ty + (rowH - 7) / 2, w - 34);
         } else if (hov) {
            this.d.tip(TABS[i].name());
         }
      }
      int py = this.pickerY();
      boolean hov = this.d.over(x + 5, py, w - 8, 20);
      Draw.roundFill(g, x + 5, py, w - 8, 20, PvDraw.radius(5), hov || this.pickerOpen ? Theme.raised() : Theme.cardHover());
      if (wide) {
         this.d.fit(this.profileLabel(this.profile), x + 11, py + 6, w - 32);
         (this.pickerOpen ? PixelIcons.DOWN : PixelIcons.UP).centered(g, x + w - 17, py, 8, 20, FluffyScreen.TEXT_DIM);
      } else {
         PixelIcons.LIST.centered(g, x + 5, py, w - 8, 20, FluffyScreen.TEXT_DIM);
         if (hov) {
            this.d.tip(this.profileLabel(this.profile), "§7Click to change profile");
         }
      }
   }

   private static final int PICKER_W = 118, PICKER_ROW = 18;

   private int pickerTop() {
      return this.pickerY() - this.profiles.size() * PICKER_ROW - 8;
   }

   /** The open list of profiles, above its button. */
   private void picker(GuiGraphicsExtractor g) {
      int x = this.winX() + 5, y = this.pickerTop(), n = this.profiles.size();
      Theme.popup(g, x, y, PICKER_W, n * PICKER_ROW + 6);
      for (int i = 0; i < n; i++) {
         int ry = y + 3 + i * PICKER_ROW;
         boolean hov = this.d.over(x, ry, PICKER_W, PICKER_ROW);
         if (hov || i == this.profile) {
            Draw.roundFill(g, x + 3, ry, PICKER_W - 6, PICKER_ROW - 1, PvDraw.radius(4), i == this.profile ? Theme.raised() : Theme.cardHover());
         }
         this.d.fit(this.profileLabel(i), x + 9, ry + 5, PICKER_W - 18);
      }
   }

   private static final int LIST_W = 74;

   /** Whether the category's pages are listed beside them, because there are too many for the title bar. */
   private boolean listed(Tab t) {
      return t.subs().length > 3 && this.winW() - this.navW() - 2 * MARGIN >= LIST_W + 330;
   }

   private void pageList(GuiGraphicsExtractor g, Tab t) {
      for (int i = 0; i < t.subs().length; i++) {
         int ty = this.winY() + HEADER + i * 20;
         Ui.nav(g, this.font, this.listX, ty, LIST_W, 19, t.subs()[i], i == this.sub, this.d.over(this.listX, ty, LIST_W, 20) ? 1F : 0F);
      }
   }

   /** Where the page tabs start; a few are one choice bar, many are icons with only the open one's name. */
   private int[] tabsAt(Tab t) {
      int n = t.subs().length, w = 0;
      if (n > 1 && !this.listed(t)) {
         w = n <= 3 ? Ui.segWidth(this.font, t.subs()) : n * 21 - 2;
      }
      return new int[]{this.searchX() - 8 - w, w};
   }

   private void header(GuiGraphicsExtractor g, Tab t, int x, int y) {
      int[] at = this.tabsAt(t);
      boolean icons = at[1] > 0 && t.subs().length > 3;
      String title = icons ? t.subs()[this.sub] : t.name();
      int end = x + Fonts.titleWidth(this.font, title, Ui.H1);
      if (end < at[0]) {
         this.d.title(title, x, y + 13, Ui.H1);
      }
      if (icons) {
         for (int i = 0; i < t.subs().length; i++) {
            int tx = at[0] + i * 21;
            boolean sel = i == this.sub, hov = this.d.over(tx, y + 8, 19, 20);
            if (sel || hov) {
               Draw.roundFill(g, tx, y + 8, 19, 20, PvDraw.radius(5), sel ? Theme.raised() : Theme.cardHover());
            }
            g.item(new ItemStack(t.subIcons()[i]), tx + 1, y + 10);
            if (hov) {
               this.d.tip(t.subs()[i]);
            }
         }
      } else if (at[1] > 0) {
         Ui.seg(g, this.font, at[0], y + 9, at[1], 18, t.subs(), this.sub, this.d.mx, this.d.my);
      }
      if (ProfileViewer.loading && at[0] - end > 60) {
         this.d.text("§eLoading...", end + 8, y + 15);
      }
   }

   // ----- overview -----
   private record Overview(List<PvPanels.Tile> tiles, String[][] skills, double[] skillBars, String average, String[][] slayers, String slayerXp, String[][] essence, List<String[]> dungeons, List<String[]> about, List<String[]> purse, String cls) {
   }

   private Overview overview;
   private int overviewOf = -1;

   private static String whole(double v) {
      return String.format(Locale.ROOT, "%,.0f", v);
   }

   private Overview overview() {
      if (this.overview != null && this.overviewOf == this.profile) {
         return this.overview;
      }
      JsonObject p = this.prof();
      double sbXp = this.num("leveling.experience");
      long firstJoin = (long) this.num("profile.first_join");
      boolean cookie = at(this.member(), "profile.cookie_buff_active") instanceof JsonElement ce && ce.isJsonPrimitive() && ce.getAsBoolean();
      double avg = 0;
      int n = 0;
      String[][] skills = new String[SKILLS.length][];
      double[] bars = new double[SKILLS.length];
      for (int i = 0; i < SKILLS.length; i++) {
         String id = SKILLS[i][0];
         int cap = PvLevels.skillCap(id);
         if (!id.equals("runecrafting") && !id.equals("social") && !id.equals("hunting")) {
            avg += Math.min(cap, Math.floor(this.skillLevel(id)));
            n++;
         }
         double lvl = PvLevels.overflowLevel(this.skillXp(id), PvLevels.skillTable(id), cap);
         bars[i] = lvl >= cap ? 1 : lvl - (int) lvl;
         skills[i] = new String[]{SKILLS[i][1], (lvl >= cap ? "§6" : "") + (int) lvl, "§7" + whole(this.skillXp(id)) + " XP"};
      }
      long slayerXp = 0;
      String[][] slayers = new String[SLAYERS.length][];
      for (int i = 0; i < SLAYERS.length; i++) {
         double xp = this.num("slayer.slayer_bosses." + SLAYERS[i][0] + ".xp");
         slayerXp += (long) xp;
         slayers[i] = new String[]{SLAYERS[i][1], String.valueOf(PvLevels.slayerLevel(SLAYERS[i][0], xp)), "§7" + whole(xp) + " XP"};
      }
      String[][] essence = new String[ESSENCE.length][];
      for (int i = 0; i < ESSENCE.length; i++) {
         double v = this.num("currencies.essence." + ESSENCE[i] + ".current");
         essence[i] = new String[]{nice(ESSENCE[i]) + " Essence", PvLevels.fmt(v), "§7" + whole(v)};
      }
      double[] kd = new double[2];
      for (int i = 0; i < 2; i++) {
         for (Map.Entry<String, JsonElement> e : this.obj(i == 0 ? "player_stats.kills" : "player_stats.deaths").entrySet()) {
            kd[i] += e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber() ? e.getValue().getAsDouble() : 0;
         }
      }
      double cata = PvLevels.level(this.num("dungeons.dungeon_types.catacombs.experience"), PvLevels.DUNGEON, 99, 200_000_000L);
      String cls = at(this.member(), "dungeons.selected_dungeon_class") instanceof JsonElement e && e.isJsonPrimitive() ? nice(e.getAsString()) : "No class";
      List<PvPanels.Tile> tiles = List.of(
         new PvPanels.Tile("Level", String.valueOf((int) (sbXp / 100)), (int) (sbXp % 100) + " of 100 XP", -1),
         new PvPanels.Tile("Networth", "", "", -1),
         new PvPanels.Tile("Magical Power", whole(this.num("accessory_bag_storage.highest_magical_power")), this.power(), -1));
      List<String[]> dungeons = new ArrayList<>();
      dungeons.add(new String[]{"§7Catacombs", String.format(Locale.ROOT, "%.2f", cata)});
      dungeons.add(new String[]{"§7Secrets", PvLevels.fmt(this.num("dungeons.secrets"))});
      String best = "";
      double bestLevel = -1;
      for (String c : PvPanels.CLASSES) {
         double l = PvLevels.level(this.num("dungeons.player_classes." + c + ".experience"), PvLevels.DUNGEON, 50, 0);
         if (l > bestLevel) {
            bestLevel = l;
            best = nice(c);
         }
      }
      dungeons.add(new String[]{"§7Best class", best + " " + (int) bestLevel});
      int members = p.get("members").getAsInt();
      List<String[]> about = new ArrayList<>();
      about.add(new String[]{"§7Profile", p.get("cute").getAsString() + " §8" + nice(p.get("mode").getAsString())});
      about.add(new String[]{"§7Members", String.valueOf(members)});
      about.add(new String[]{"§7First Join", firstJoin > 0 ? new java.text.SimpleDateFormat("yyyy.MM.dd").format(new java.util.Date(firstJoin)) : "§8?"});
      about.add(new String[]{"§7Cookie Buff", cookie ? "§aActive" : "§cInactive"});
      about.add(new String[]{"§7Fairy Souls", String.valueOf((int) this.num("fairy_soul.total_collected"))});
      about.add(new String[]{"§7Power Stone", this.power()});
      about.add(new String[]{"§7Kills / Deaths", PvLevels.fmt(kd[0]) + " / " + PvLevels.fmt(kd[1]) + " §8" + String.format(Locale.ROOT, "%.2f", kd[1] == 0 ? kd[0] : kd[0] / kd[1])});
      List<String[]> purse = new ArrayList<>();
      purse.add(new String[]{"§7Purse", "§6" + whole(this.num("currencies.coin_purse"))});
      purse.add(new String[]{"§7Bank", p.get("bank").isJsonNull() ? "§8API off" : "§6" + whole(p.get("bank").getAsDouble())});
      purse.add(new String[]{"§7Motes", "§d" + whole(this.num("currencies.motes_purse"))});
      purse.add(new String[]{"§7Heart of the Mountain", String.valueOf((int) PvLevels.level(this.num("skill_tree.experience.mining"), PvPanels.HOTM, 10, 0))});
      for (String[] w : new String[][]{{"mithril", "§2"}, {"gemstone", "§d"}, {"glacite", "§b"}}) {
         double left = this.num("mining_core.powder_" + w[0]);
         purse.add(new String[]{"§7" + nice(w[0]) + " Powder", w[1] + PvLevels.fmt(left) + " §8/ " + PvLevels.fmt(left + this.num("mining_core.powder_spent_" + w[0]))});
      }
      this.overview = new Overview(tiles, skills, bars, String.format(Locale.ROOT, "%.2f", n == 0 ? 0 : avg / n), slayers, PvLevels.fmt(slayerXp), essence, dungeons, about, purse, cls);
      this.overviewOf = this.profile;
      return this.overview;
   }

   private String power() {
      return at(this.member(), "accessory_bag_storage.selected_power") instanceof JsonElement e && e.isJsonPrimitive() ? nice(e.getAsString()) : "§8None";
   }

   private static boolean pricesComing() {
      return !SkyNetworth.ready() || ItemValue.pricesLoading();
   }

   /** The page each overview tile opens: category and page. */
   private static final int[][] TILE_PAGES = {{-1, 0}, {0, 1}, {4, 4}};

   private ItemStack overviewPage(GuiGraphicsExtractor g, int x, int y, int w) {
      Overview o = this.overview();
      int mid = Math.max(104, Math.min(140, w / 4));
      // The player stays in view while the rest scrolls
      Draw.roundFill(g, x, this.cy, mid, this.ch, PvDraw.radius(6), Theme.sunken());
      if (!this.wide()) { // the sidebar has no room for it
         this.d.centered(this.data.get("name").getAsString(), x + 6, this.cy + 10, mid - 12);
      }
      this.drawPlayer(g, x + 4, this.cy + 24, mid - 8, this.ch - 88, this.d.mx < 0 ? x + mid / 2 : this.d.mx, this.d.my < 0 ? this.cy + this.ch / 2 : this.d.my);
      this.d.centered("§7" + o.cls(), x + 6, this.cy + this.ch - 62, mid - 12);
      ItemStack hov = this.grid(g, x + (mid - 4 * 24 + 2) / 2, this.cy + this.ch - 50, this.wornItems(), 4, 22);
      x += mid + PvDraw.GAP;
      w -= mid + PvDraw.GAP;
      // The three main figures
      int cw = (w - 2 * PvDraw.GAP) / 3;
      if (cw < 74) {
         cw = (w - PvDraw.GAP) / 2;
      }
      int cols = (w + PvDraw.GAP) / (cw + PvDraw.GAP);
      for (int i = 0; i < o.tiles().size(); i++) {
         PvPanels.Tile t = o.tiles().get(i);
         int tx = x + i % cols * (cw + PvDraw.GAP), ty = y + i / cols * (PvDraw.TILE_H + PvDraw.GAP);
         int[] to = TILE_PAGES[i];
         boolean over = to[0] >= 0 && this.d.overPage(tx, ty, cw, PvDraw.TILE_H);
         if (i == 1) {
            double nw = this.networth().total;
            t = new PvPanels.Tile("Networth", "§6" + PvLevels.fmt(nw), pricesComing() ? "Loading prices" : SkyNetworth.nonCosmetic ? "Without cosmetics" : "With cosmetics", -1);
            if (over) {
               this.d.tip("§6" + whole(nw) + " coins", pricesComing() ? "§8Prices are still loading" : "§8Click for details");
            }
         }
         this.d.tile(t, tx, ty, cw, over);
         if (to[0] >= 0) {
            this.zone(tx, ty, cw, PvDraw.TILE_H, () -> this.go(to[0], to[1]));
         }
      }
      y += (o.tiles().size() + cols - 1) / cols * (PvDraw.TILE_H + PvDraw.GAP);
      // Skills on the left, the rest beside it, or everything below each other without the room
      boolean two = w >= 270;
      int lw = two ? (w - PvDraw.GAP) / 2 : w, rx = two ? x + lw + PvDraw.GAP : x, rw = two ? w - lw - PvDraw.GAP : w;
      int essH = PvDraw.HEAD + (ESSENCE.length + 3) / 4 * 20 + 3;
      int right = 3 * PvDraw.GAP + 2 * (PvDraw.HEAD + 3) + (o.dungeons().size() + o.purse().size()) * PvDraw.LINE + SLAYER_H + PvDraw.HEAD + o.about().size() * PvDraw.LINE + 3;
      int skH = two ? right - essH - PvDraw.GAP : PvDraw.HEAD + SKILLS.length * 20 + 3, step = (skH - PvDraw.HEAD - 3) / SKILLS.length;
      boolean lit = this.d.overPage(x, y, lw, PvDraw.HEAD);
      this.d.card(x, y, lw, skH);
      this.d.box("Skills §7Average " + (lit ? "§f" : "") + o.average(), x, y, lw, skH);
      this.zone(x, y, lw, skH, () -> this.go(1, 0));
      for (int i = 0; i < SKILLS.length; i++) {
         int sx = x + PvDraw.PAD, sy = y + PvDraw.HEAD + i * step, sw = lw - 2 * PvDraw.PAD;
         if (this.d.hidden(sy, step)) {
            continue;
         }
         g.item(new ItemStack(SKILL_ICONS[i]), sx - 1, sy - 1);
         this.d.row(o.skills()[i][0], o.skills()[i][1], sx + 21, sy, sw - 21);
         this.d.bar(sx + 21, sy + 11, sw - 21, o.skillBars()[i]);
         if (this.d.overPage(sx, sy - 1, sw, 18)) {
            this.d.tip(o.skills()[i][0] + " " + o.skills()[i][1], o.skills()[i][2]);
         }
      }
      int ey = y + skH + PvDraw.GAP;
      this.d.box("Essence", x, ey, lw, essH);
      this.figures(g, ESSENCE_ICONS, o.essence(), x + PvDraw.PAD - 1, ey + PvDraw.HEAD - 1, lw - PvDraw.PAD, 4);
      int ry = two ? y : ey + essH + PvDraw.GAP;
      int dh = PvDraw.HEAD + o.dungeons().size() * PvDraw.LINE + 3;
      this.list("Dungeons", o.dungeons(), rx, ry, rw, dh);
      this.zone(rx, ry, rw, dh, () -> this.go(2, 0));
      ry += dh + PvDraw.GAP;
      this.d.box("Slayer §7" + o.slayerXp() + " XP", rx, ry, rw, SLAYER_H);
      this.zone(rx, ry, rw, SLAYER_H, () -> this.go(3, 0));
      int in = rw - 2 * PvDraw.PAD, n = SLAYERS.length;
      for (int i = 0; i < n; i++) {
         int sx = rx + PvDraw.PAD + i * (in + 3) / n, sw = rx + PvDraw.PAD + (i + 1) * (in + 3) / n - 3 - sx, sy = ry + PvDraw.HEAD - 1;
         if (this.d.hidden(sy, 34)) {
            continue;
         }
         Draw.roundFill(g, sx, sy, sw, 33, PvDraw.radius(5), Theme.cardHover());
         g.item(new ItemStack(SLAYER_ICONS[i]), sx + (sw - 16) / 2, sy + 4);
         this.d.centered(o.slayers()[i][1], sx, sy + 22, sw);
         if (this.d.overPage(sx, sy, sw, 33)) {
            this.d.tip(o.slayers()[i][0] + " " + o.slayers()[i][1], o.slayers()[i][2]);
         }
      }
      ry += SLAYER_H + PvDraw.GAP;
      int ph = PvDraw.HEAD + o.purse().size() * PvDraw.LINE + 3;
      this.list("Money and mining", o.purse(), rx, ry, rw, ph);
      ry += ph + PvDraw.GAP;
      this.list("Profile", o.about(), rx, ry, rw, PvDraw.HEAD + o.about().size() * PvDraw.LINE + 3);
      return hov;
   }

   private static final int SLAYER_H = PvDraw.HEAD + 40;

   /** Worn armor from the helmet down, then the equipment. */
   private List<ItemStack> wornItems() {
      return this.items.computeIfAbsent(this.profile + ":worn", k -> {
         List<ItemStack> armor = new ArrayList<>(this.items0("inventory.inv_armor.data")), out = new ArrayList<>();
         java.util.Collections.reverse(armor);
         List<ItemStack> equip = this.items0("inventory.equipment_contents.data");
         for (int i = 0; i < 8; i++) {
            List<ItemStack> l = i < 4 ? armor : equip;
            out.add(i % 4 < l.size() ? l.get(i % 4) : ItemStack.EMPTY);
         }
         return out;
      });
   }

   /** Icons with a figure next to each, in even columns; the mouse shows what they are. */
   private void figures(GuiGraphicsExtractor g, Item[] icons, String[][] what, int x, int y, int w, int cols) {
      int cw = w / cols;
      for (int i = 0; i < icons.length; i++) {
         int ix = x + i % cols * cw, iy = y + i / cols * 20;
         g.item(new ItemStack(icons[i]), ix, iy);
         this.d.text(what[i][1], ix + 18, iy + 4);
         if (this.d.overPage(ix, iy, cw, 18)) {
            this.d.tip(what[i][0] + " " + what[i][1], what[i][2]);
         }
      }
   }

   /** A card of "name ... value" lines. */
   private void list(String title, List<String[]> rows, int x, int y, int w, int h) {
      this.d.box(title, x, y, w, h);
      for (int i = 0; i < rows.size(); i++) {
         this.d.row(rows.get(i)[0], rows.get(i)[1], x + PvDraw.PAD, y + PvDraw.HEAD + i * PvDraw.LINE, w - 2 * PvDraw.PAD);
      }
   }

   // ----- networth -----
   private ItemStack networthPage(GuiGraphicsExtractor g, int x, int y, int w) {
      PvNetworth n = this.networth();
      int lw = Math.max(150, (w - PvDraw.GAP) * 3 / 8);
      List<Map.Entry<String, Double>> cats = new ArrayList<>(n.categories.entrySet());
      cats.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
      boolean bankOff = !this.prof().has("bank") || this.prof().get("bank").isJsonNull();
      // Total and the cosmetics switch
      this.d.card(x, y, lw, 62);
      this.d.fit("§7Networth", x + PvDraw.PAD, y + 8, lw - 16);
      this.d.big("§6" + PvLevels.fmt(n.total), x + PvDraw.PAD, y + 19);
      if (pricesComing()) {
         this.d.right("§8loading prices...", x + lw - PvDraw.PAD, y + 8);
      }
      if (this.d.overPage(x, y, lw, 36)) {
         this.d.tip("§6" + whole(n.total) + " coins", "§8Prices from SkyCofl");
      }
      Theme.toggle(g, x + PvDraw.PAD, y + 44, SkyNetworth.nonCosmetic ? 1 : 0);
      this.d.fit(this.d.overPage(x, y + 40, lw, 18) ? "Without cosmetics" : "§7Without cosmetics", x + PvDraw.PAD + 24, y + 45, lw - 40);
      this.zone(x, y + 40, lw, 18, () -> {
         SkyNetworth.nonCosmetic = nonCosmetic = !nonCosmetic;
         this.nw = null;
      });
      // Where it is
      int ly = y + 62 + PvDraw.GAP, rows = cats.size() + (bankOff ? 1 : 0);
      this.d.box("Breakdown", x, ly, lw, PvDraw.HEAD + rows * 17 + 3);
      int ry = ly + PvDraw.HEAD;
      for (Map.Entry<String, Double> c : cats) {
         this.d.row("§7" + c.getKey(), PvLevels.fmt(c.getValue()) + (c.getValue() < n.total / 100 ? " §8<1%" : String.format(Locale.ROOT, " §8%.0f%%", 100 * c.getValue() / n.total)), x + PvDraw.PAD, ry, lw - 2 * PvDraw.PAD);
         this.d.bar(x + PvDraw.PAD, ry + 10, lw - 2 * PvDraw.PAD, c.getValue() / cats.get(0).getValue() * 0.999);
         ry += 17;
      }
      if (bankOff) {
         this.d.row("§7Bank", "§8API off", x + PvDraw.PAD, ry, lw - 2 * PvDraw.PAD);
      }
      // What it's made of
      int gx = x + lw + PvDraw.GAP, gw = w - lw - PvDraw.GAP, cols = gw >= 320 ? 2 : 1, cw = (gw - 8) / cols;
      int lines = (n.top.size() + cols - 1) / cols;
      this.d.box("Most Valuable Items", gx, y, gw, PvDraw.HEAD + Math.max(1, lines) * 20 + 4);
      ItemStack hov = ItemStack.EMPTY;
      for (int i = 0; i < n.top.size(); i++) {
         PvNetworth.Valued v = n.top.get(i);
         int ix = gx + 4 + i % cols * cw, iy = y + PvDraw.HEAD - 2 + i / cols * 20;
         if (!this.d.hidden(iy, 20) && this.itemLine(g, v.stack(), v.stack().getHoverName().getString(), "§6" + PvLevels.fmt(v.value()), ix, iy, cw)) {
            hov = v.stack();
         }
      }
      if (n.top.isEmpty()) {
         this.d.text("§8Nothing with a price yet.", gx + PvDraw.PAD, y + PvDraw.HEAD + 4);
      }
      return hov;
   }

   /** Icon, name and worth of an item on one line; true when the mouse is on it. */
   private boolean itemLine(GuiGraphicsExtractor g, ItemStack s, String name, String value, int x, int y, int w) {
      boolean hov = this.d.overPage(x, y, w, 20);
      if (hov) {
         Draw.roundFill(g, x, y, w, 20, PvDraw.radius(4), Theme.cardHover());
      }
      g.item(s, x + 4, y + 2);
      int vw = this.d.width(value);
      this.d.fit(name, x + 25, y + 6, w - 36 - vw);
      this.d.right(value, x + w - 5, y + 6);
      return hov;
   }

   // ----- skills -----
   private void skills(GuiGraphicsExtractor g, int x, int y, int w) {
      int cols = Math.max(2, Math.min(4, (w + PvDraw.GAP) / 145)), cw = (w - (cols - 1) * PvDraw.GAP) / cols, h = 62;
      for (int i = 0; i < SKILLS.length; i++) {
         String id = SKILLS[i][0];
         int bx = x + i % cols * (cw + PvDraw.GAP), by = y + i / cols * (h + PvDraw.GAP);
         double xp = this.skillXp(id);
         int cap = PvLevels.skillCap(id);
         double lvl = PvLevels.overflowLevel(xp, PvLevels.skillTable(id), cap);
         int whole = (int) lvl;
         boolean maxed = whole >= cap;
         this.d.card(bx, by, cw, h);
         if (this.d.hidden(by, h)) {
            continue;
         }
         Draw.roundFill(g, bx + PvDraw.PAD, by + 8, 24, 24, PvDraw.radius(5), Theme.raised());
         g.item(new ItemStack(SKILL_ICONS[i]), bx + PvDraw.PAD + 4, by + 12);
         String level = (maxed ? "§6" : "") + Math.min(whole, cap);
         int lw = this.d.bigWidth(level), tx = bx + PvDraw.PAD + 31, tw = cw - PvDraw.PAD * 2 - 35 - lw, in = cw - 2 * PvDraw.PAD;
         this.d.big(level, bx + cw - PvDraw.PAD - lw, by + 13);
         this.d.fit(SKILLS[i][1], tx, by + 11, tw);
         this.d.fit(maxed ? whole > cap ? "§7Maxed, §d+" + (whole - cap) : "§7Maxed" : "§7" + (cap - whole) + " to go", tx, by + 22, tw);
         this.d.bar(bx + PvDraw.PAD, by + 39, in, maxed ? 1 : lvl - whole);
         String more = maxed ? "§d+" + PvLevels.fmt(PvLevels.overflowXp(xp, PvLevels.skillTable(id), cap)) : String.format(Locale.ROOT, "§7%.0f%%", 100 * (lvl - whole));
         this.d.row("§7" + PvLevels.fmt(xp) + " XP", more, bx + PvDraw.PAD, by + 47, in);
         if (this.d.overPage(bx, by, cw, h)) {
            if (maxed) {
               this.d.tip(SKILLS[i][1] + " §6" + cap, "§7Total: §f" + whole(xp) + " XP", "§7Overflow: §d" + whole(PvLevels.overflowXp(xp, PvLevels.skillTable(id), cap)) + " XP",
                  "§7Level with overflow: §f" + String.format(Locale.ROOT, "%.2f", lvl));
            } else {
               this.d.tip(SKILLS[i][1] + " " + String.format(Locale.ROOT, "%.2f", lvl), "§7Total: §f" + whole(xp) + " XP");
            }
         }
      }
      this.flow(this.panels("skills", () -> this.panelData().skills()), x, y + (SKILLS.length + cols - 1) / cols * (h + PvDraw.GAP), w);
   }

   // ----- items -----
   /** Rarity colors by item, 0 for none. */
   private final Map<ItemStack, Integer> tints = new java.util.IdentityHashMap<>();

   private static int tint(ItemStack s) {
      int t = tier(ItemData.lore(s));
      return t < 0 ? 0 : PvDraw.color(RARITY_COLORS[t].charAt(1));
   }

   /** Item slots with square cells of size s; the last row of a 36-slot inventory (the hotbar) stands apart. */
   private ItemStack grid(GuiGraphicsExtractor g, int x, int y, List<ItemStack> list, int cols, int s) {
      ItemStack hov = ItemStack.EMPTY;
      int step = s + 2, r = PvDraw.radius(4);
      float k = (s - 2) / 16F;
      for (int i = 0; i < list.size(); i++) {
         int sx = x + i % cols * step, sy = y + i / cols * step + (cols == 9 && list.size() == 36 && i >= 27 ? 5 : 0);
         if (this.d.hidden(sy, s)) {
            continue;
         }
         ItemStack st = list.get(i);
         boolean over = !st.isEmpty() && this.d.overPage(sx, sy, s, s);
         int tint = st.isEmpty() ? 0 : this.tints.computeIfAbsent(st, PvScreen::tint);
         Draw.roundFill(g, sx, sy, s, s, r, over ? Theme.raised() : tint == 0 ? Theme.card() : Theme.mix(Theme.card(), tint, 0.14F));
         if (st.isEmpty()) {
            continue;
         }
         g.pose().pushMatrix();
         g.pose().translate(sx + 1, sy + 1);
         g.pose().scale(k, k);
         g.item(st, 0, 0);
         g.itemDecorations(this.font, st, 0, 0);
         g.pose().popMatrix();
         if (over) {
            hov = st;
         }
      }
      return hov;
   }

   /** Worn armor and equipment, the slots, what they hold, and the items worth most below. */
   private ItemStack invPage(GuiGraphicsExtractor g, int x, int y, int w, List<ItemStack> list, int cols, String root) {
      boolean none = list.isEmpty();
      if (none) {
         list = java.util.Collections.nCopies(cols * 4, ItemStack.EMPTY);
      }
      final int infoW = 128, pad = 6;
      int rows = (list.size() + cols - 1) / cols, room = this.ch - (y - this.cy + Math.round(this.shown)); // height left on the page
      boolean worn = cols == 9, info = w >= 400;
      // As large as fits next to the other cards, with some room kept for the list below
      int across = (w - (info ? infoW + PvDraw.GAP : 0) - (worn ? PvDraw.GAP + 2 * pad : 0) - 2 * pad) / (cols + (worn ? 2 : 0)) - 2;
      int cell = Math.max(18, Math.min(32, Math.min(across, (room - 90) / rows - 2))), step = cell + 2;
      int gridW = cols * step - 2 + 2 * pad, gridH = rows * step - 2 + 2 * pad + (worn && list.size() == 36 ? 5 : 0), h = Math.max(gridH, 4 * step - 2 + 2 * pad);
      ItemStack hov = ItemStack.EMPTY;
      int gx = x;
      if (worn) {
         List<ItemStack> armor = new ArrayList<>(this.items(root + "inv_armor.data"));
         java.util.Collections.reverse(armor);
         List<ItemStack> equip = this.items(root + "equipment_contents.data");
         List<ItemStack> side = new ArrayList<>();
         for (int i = 0; i < 4; i++) {
            side.add(i < armor.size() ? armor.get(i) : ItemStack.EMPTY);
            side.add(i < equip.size() ? equip.get(i) : ItemStack.EMPTY);
         }
         int sideW = 2 * step - 2 + 2 * pad;
         this.slots(g, x, y, sideW, h);
         hov = this.grid(g, x + pad, y + pad, side, 2, cell);
         gx += sideW + PvDraw.GAP;
      }
      this.slots(g, gx, y, gridW, h);
      hov = this.or(hov, this.grid(g, gx + pad, y + pad, list, cols, cell));
      if (none) {
         this.d.centered("§7Nothing here, or this API is off.", gx + 6, y + h / 2 - 4, gridW - 12);
         return hov;
      }
      Contents c = this.contents(list);
      int left = gx + gridW - x, below = y + h + PvDraw.GAP;
      if (info) {
         int px = gx + gridW + PvDraw.GAP, pw = x + w - px, ph = Math.max(h, PvDraw.HEAD + c.lines().size() * PvDraw.LINE + 10);
         this.d.box("Contents", px, y, pw, ph);
         int ly = y + PvDraw.HEAD;
         for (String[] r : c.lines()) {
            this.d.row(r[0], r[1], px + PvDraw.PAD, ly, pw - 2 * PvDraw.PAD);
            ly += PvDraw.LINE;
         }
         this.d.bar(px + PvDraw.PAD, ly, pw - 2 * PvDraw.PAD, c.filled() / (double) list.size() * 0.999);
         if (ph > h) {
            return this.or(hov, this.valuables(g, c, x, below, left));
         }
      }
      return this.or(hov, this.valuables(g, c, x, below, w));
   }

   /** The sunken field that slots lie in. */
   private void slots(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      this.d.bottom = Math.max(this.d.bottom, y + h);
      if (!this.d.hidden(y, h)) {
         Draw.roundFill(g, x, y, w, h, PvDraw.radius(6), Theme.sunken());
      }
   }

   /** The items worth most. */
   private ItemStack valuables(GuiGraphicsExtractor g, Contents c, int x, int y, int w) {
      if (c.best().isEmpty()) {
         return ItemStack.EMPTY;
      }
      ItemStack hov = ItemStack.EMPTY;
      int cols = Math.max(1, Math.min(3, w / 170)), cw = (w - 8) / cols, rows = (c.best().size() + cols - 1) / cols;
      this.d.box("Most Valuable", x, y, w, PvDraw.HEAD + rows * 20 + 4);
      for (int i = 0; i < c.best().size(); i++) {
         if (this.itemLine(g, c.best().get(i), c.names().get(i), c.values().get(i), x + 4 + i % cols * cw, y + PvDraw.HEAD - 2 + i / cols * 20, cw)) {
            hov = c.best().get(i);
         }
      }
      return hov;
   }

   /** A row of page buttons on top, then the chosen page as an inventory. */
   private ItemStack paged(GuiGraphicsExtractor g, int x, int y, int w, List<List<ItemStack>> pages, List<ItemStack> icons, Item fallback) {
      if (pages.isEmpty()) {
         return this.invPage(g, x, y, w, List.of(), 9, "inventory.");
      }
      this.pageIdx = Math.min(this.pageIdx, pages.size() - 1);
      int bw = 28, per = Math.max(1, (w + 2) / (bw + 2)), rows = (pages.size() + per - 1) / per;
      ItemStack hov = ItemStack.EMPTY;
      for (int i = 0; i < pages.size(); i++) {
         int bx = x + i % per * (bw + 2), by = y + i / per * 24;
         boolean sel = i == this.pageIdx, over = this.d.overPage(bx, by, bw, 22), own = icons != null && i < icons.size() && !icons.get(i).isEmpty();
         Draw.roundFill(g, bx, by, bw, 22, PvDraw.radius(5), sel ? Theme.accent() : over ? Theme.raised() : Theme.card());
         String num = String.valueOf(i + 1);
         if (own) {
            g.item(icons.get(i), bx + 1, by + 3);
            this.d.right(sel || over ? num : "§7" + num, bx + bw - 3, by + 12);
         } else if (!this.d.hidden(by, 22)) {
            Fonts.text(g, this.font, num, bx + (bw - Fonts.width(this.font, num)) / 2, by + 8, sel ? Theme.onAccent() : over ? FluffyScreen.TEXT : FluffyScreen.TEXT_DIM, false);
         }
         if (over && own) {
            hov = icons.get(i);
         }
         int idx = i;
         this.zone(bx, by, bw, 22, () -> this.pageIdx = idx);
      }
      return this.or(hov, this.invPage(g, x, y + rows * 24 + 4, w, pages.get(this.pageIdx), 9, "inventory."));
   }

   private ItemStack backpackPage(GuiGraphicsExtractor g, int x, int y, int w) {
      List<List<ItemStack>> pages = new ArrayList<>();
      List<ItemStack> icons = new ArrayList<>();
      for (int i = 0; i < 18; i++) {
         if (at(this.member(), "inventory.backpack_contents." + i + ".data") == null) {
            continue;
         }
         pages.add(this.items("inventory.backpack_contents." + i + ".data"));
         List<ItemStack> ic = this.items("inventory.backpack_icons." + i + ".data");
         icons.add(ic.isEmpty() ? ItemStack.EMPTY : ic.get(0));
      }
      return this.paged(g, x, y, w, pages, icons, Items.CHEST);
   }

   private ItemStack accessories(GuiGraphicsExtractor g, int x, int y, int w) {
      StringBuilder tuning = new StringBuilder();
      for (Map.Entry<String, JsonElement> t : this.obj("accessory_bag_storage.tuning.slot_0").entrySet()) {
         if (t.getValue().isJsonPrimitive() && t.getValue().getAsJsonPrimitive().isNumber() && t.getValue().getAsInt() > 0) {
            tuning.append(tuning.isEmpty() ? "" : "  ").append("§7").append(nice(t.getKey())).append(" §f").append(t.getValue().getAsInt());
         }
      }
      List<ItemStack> acc = this.items("inventory.bag_contents.talisman_bag.data");
      int count = 0;
      for (ItemStack s : acc) {
         count += s.isEmpty() ? 0 : 1;
      }
      y += this.d.tiles(List.of(new PvPanels.Tile("Magical Power", whole(this.num("accessory_bag_storage.highest_magical_power")), "", -1),
         new PvPanels.Tile("Accessories", String.valueOf(count), "", -1), new PvPanels.Tile("Power Stone", this.power(), "", -1)), x, y, w);
      this.d.card(x, y, w, 22);
      this.d.row("§7Tuning", tuning.isEmpty() ? "§8None" : tuning.toString(), x + PvDraw.PAD, y + 7, w - 2 * PvDraw.PAD);
      return this.invPage(g, x, y + 22 + PvDraw.GAP, w, acc, w >= 400 ? Math.max(10, (w - 146) / 26) : Math.max(10, (w - 12) / 24), "inventory.");
   }

   private void sacks(GuiGraphicsExtractor g, int x, int y, int w) {
      List<Sack> list = this.sackList();
      if (list.isEmpty()) {
         this.d.nothing("Nothing here, or this API is off.", x, y, w, this.ch);
         return;
      }
      double total = 0;
      for (Sack s : list) {
         total += s.value();
      }
      int cols = Math.max(1, (w - 8) / 130), cw = (w - 8) / cols, rows = (list.size() + cols - 1) / cols;
      this.d.box("Sacks §8" + list.size() + " items, §6" + PvLevels.fmt(total) + " coins", x, y, w, PvDraw.HEAD + rows * 26 + 4);
      for (int i = 0; i < list.size(); i++) {
         int sx = x + 4 + i % cols * cw, sy = y + PvDraw.HEAD - 2 + i / cols * 26;
         if (this.d.hidden(sy, 26)) {
            continue; // scrolled out of view
         }
         Sack s = list.get(i);
         boolean hov = this.d.overPage(sx, sy, cw, 26);
         if (hov) {
            Draw.roundFill(g, sx, sy, cw, 26, PvDraw.radius(4), Theme.cardHover());
         }
         g.item(s.icon(), sx + 5, sy + 5);
         this.d.fit(s.name(), sx + 26, sy + 4, cw - 30);
         this.d.text("§7" + ItemValue.shortNum(s.count()) + (s.each() > 0 ? "  §6" + PvLevels.fmt(s.value()) : ""), sx + 26, sy + 15);
         if (hov) {
            this.d.tip(s.name(), "§7Amount: §f" + String.format(Locale.ROOT, "%,d", s.count()), "§7Price each: §6" + (s.each() > 0 ? ItemValue.shortNum(s.each()) : "unknown"),
               "§7Value: §6" + (s.each() > 0 ? whole(s.value()) + " coins" : "unknown"));
         }
      }
   }

   private ItemStack gear(GuiGraphicsExtractor g, int x, int y, int w) {
      List<ItemStack> armor = new ArrayList<>(this.items("inventory.inv_armor.data"));
      java.util.Collections.reverse(armor);
      List<ItemStack> equip = this.items("inventory.equipment_contents.data");
      List<ItemStack> weapons = new ArrayList<>();
      for (ItemStack s : this.items("inventory.inv_contents.data")) {
         String lore = s.isEmpty() ? "" : String.join("\n", ItemData.lore(s));
         if (lore.contains("SWORD") || lore.contains("BOW") || lore.contains("WAND") || lore.contains("PICKAXE") || lore.contains("DRILL") || lore.contains("ROD")
            || lore.contains("AXE") || lore.contains("HOE") || lore.contains("SHOVEL") || lore.contains("DUNGEON")) {
            weapons.add(s);
         }
      }
      String pet = "§8None";
      JsonElement arr = at(this.member(), "pets_data.pets");
      if (arr != null && arr.isJsonArray()) {
         for (JsonElement e : arr.getAsJsonArray()) {
            JsonObject p = e.getAsJsonObject();
            if (p.has("active") && p.get("active").getAsBoolean() && p.has("type")) {
               pet = rarity(p.has("tier") ? p.get("tier").getAsString() : "") + nice(p.get("type").getAsString());
            }
         }
      }
      int slot = (int) this.num("inventory.wardrobe_equipped_slot");
      int half = (w - PvDraw.GAP) / 2;
      ItemStack hov = ItemStack.EMPTY;
      for (int k = 0; k < 2; k++) {
         List<ItemStack> l = k == 0 ? armor : equip;
         int bx = x + k * (half + PvDraw.GAP), bw = k == 0 ? half : w - half - PvDraw.GAP;
         this.d.box(k == 0 ? "Armor" : "Equipment", bx, y, bw, PvDraw.HEAD + 4 * 20 + 4);
         int line = 0;
         for (ItemStack s : l) {
            if (!s.isEmpty() && this.itemLine(g, s, s.getHoverName().getString(), "", bx + 4, y + PvDraw.HEAD - 2 + line * 20, bw - 8)) {
               hov = s;
            }
            line += s.isEmpty() ? 0 : 1;
         }
         if (line == 0) {
            this.d.text("§8Nothing worn, or this API is off.", bx + PvDraw.PAD, y + PvDraw.HEAD + 4);
         }
      }
      y += PvDraw.HEAD + 4 * 20 + 4 + PvDraw.GAP;
      this.d.card(x, y, w, 24);
      int third = (w - 2 * PvDraw.PAD) / 3;
      String[][] facts = {{"Pet", pet}, {"Wardrobe Slot", slot > 0 ? String.valueOf(slot) : "§8None"}, {"Power Stone", this.power()}};
      for (int i = 0; i < 3; i++) {
         this.d.fit("§7" + facts[i][0] + "  §f" + facts[i][1], x + PvDraw.PAD + i * third, y + 8, third - 6);
      }
      y += 24 + PvDraw.GAP;
      int cols = Math.max(1, w / 190), cw = (w - 8) / cols, rows = Math.max(1, (weapons.size() + cols - 1) / cols);
      this.d.box("Weapons & Tools §8" + weapons.size(), x, y, w, PvDraw.HEAD + rows * 20 + 4);
      for (int i = 0; i < weapons.size(); i++) {
         ItemStack s = weapons.get(i);
         int iy = y + PvDraw.HEAD - 2 + i / cols * 20;
         if (!this.d.hidden(iy, 20) && this.itemLine(g, s, s.getHoverName().getString(), "", x + 4 + i % cols * cw, iy, cw)) {
            hov = s;
         }
      }
      if (weapons.isEmpty()) {
         this.d.text("§8Nothing here, or this API is off.", x + PvDraw.PAD, y + PvDraw.HEAD + 4);
      }
      return hov;
   }

   // ----- bestiary -----
   private String mobTitle = "";

   /** The line next to the mob search: a way back, or what the page adds up to. */
   private void mobLine(int x, int y, int w) {
      if (this.mobBack()) {
         boolean hov = this.d.over(x, y, 46, 16);
         Draw.roundFill(this.d.g, x, y, 46, 16, PvDraw.radius(5), hov ? Theme.raised() : Theme.cardHover());
         PixelIcons.LEFT.centered(this.d.g, x + 5, y, 6, 16, FluffyScreen.TEXT_DIM);
         this.d.text("Back", x + 16, y + 4);
         x += 54;
         w -= 54;
      }
      this.d.fit(this.mobTitle, x + 1, y + 4, w);
   }

   private boolean mobBack() {
      return TABS[this.tab].name().equals("Bestiary") && this.sub == 0 && (this.island != null || !this.mobQuery().isEmpty());
   }

   private String mobQuery() {
      return this.mobSearch.getValue().trim().toLowerCase(Locale.ROOT);
   }

   /** One card with an icon, two lines and a bar. */
   private boolean mobCard(GuiGraphicsExtractor g, ItemStack icon, String name, String note, double frac, int x, int y, int w) {
      boolean hov = this.d.overPage(x, y, w, 40);
      this.d.card(x, y, w, 40, hov);
      if (!this.d.hidden(y, 40)) {
         g.item(icon, x + 7, y + 7);
         this.d.fit(name, x + 29, y + 7, w - 36);
         this.d.fit(note, x + 29, y + 18, w - 36);
         this.d.bar(x + PvDraw.PAD, y + 31, w - 2 * PvDraw.PAD, frac);
      }
      return hov;
   }

   // Islands from the NEU repo's constants/bestiary.json, kills from the profile.
   private ItemStack bestiary(GuiGraphicsExtractor g, int x, int y, int w) {
      List<PvBestiary.Island> islands = PvBestiary.islands();
      this.mobTitle = "";
      if (islands.isEmpty()) {
         this.d.nothing("Loading bestiary data... (needs the Item List repo)", x, y, w, this.ch);
         return ItemStack.EMPTY;
      }
      JsonObject kills = this.obj("bestiary.kills");
      String q = this.mobQuery();
      int cols = Math.max(1, (w + PvDraw.GAP) / 146), cw = (w - (cols - 1) * PvDraw.GAP) / cols, step = 40 + PvDraw.GAP;
      if (q.isEmpty() && this.island == null) {
         int got = 0, all = 0;
         for (int i = 0; i < islands.size(); i++) {
            PvBestiary.Island is = islands.get(i);
            int done = 0, maxed = 0, tot = 0;
            for (PvBestiary.Mob m : is.mobs()) {
               int t = PvBestiary.tier(m, PvBestiary.kills(m, kills)), max = PvBestiary.maxTier(m);
               done += t;
               tot += max;
               maxed += t >= max ? 1 : 0;
            }
            got += done;
            all += tot;
            int bx = x + i % cols * (cw + PvDraw.GAP), by = y + i / cols * step;
            this.mobCard(g, is.icon(), is.name(), "§8" + maxed + "/" + is.mobs().size() + " maxed", tot == 0 ? 0 : done / (double) tot, bx, by, cw);
            String key = is.key();
            this.zone(bx, by, cw, 40, () -> {
               this.island = key;
               this.scrollTo(0);
            });
         }
         this.mobTitle = "Bestiary Level " + String.format(Locale.ROOT, "%.1f", got / 10.0) + "  §8" + got + "/" + all + " tiers";
         return ItemStack.EMPTY;
      }
      List<PvBestiary.Mob> mobs = new ArrayList<>();
      String title = "Results";
      for (PvBestiary.Island is : islands) {
         if (!q.isEmpty() || is.key().equals(this.island)) {
            if (q.isEmpty()) {
               title = is.name();
            }
            for (PvBestiary.Mob m : is.mobs()) {
               if (q.isEmpty() || m.plain().toLowerCase(Locale.ROOT).contains(q)) {
                  mobs.add(m);
               }
            }
         }
      }
      this.mobTitle = title + "  §8" + mobs.size() + " mobs";
      for (int i = 0; i < mobs.size(); i++) {
         PvBestiary.Mob m = mobs.get(i);
         long k = PvBestiary.kills(m, kills);
         int t = PvBestiary.tier(m, k), max = PvBestiary.maxTier(m);
         long next = PvBestiary.next(m, t);
         boolean full = t >= max;
         if (this.mobCard(g, m.icon(), m.name() + (full ? " §6" : " §8") + t + "/" + max, "§7" + PvLevels.fmt(k) + (full ? " kills" : " §8/ " + PvLevels.fmt(next) + " kills"),
            full ? 1 : next == 0 ? 0 : Math.min(0.999, k / (double) next), x + i % cols * (cw + PvDraw.GAP), y + i / cols * step, cw)) {
            this.d.tip(m.name(), "§7Kills: §f" + String.format(Locale.ROOT, "%,d", k), full ? "§6All " + max + " tiers done" : "§7Tier " + (t + 1) + " at §f" + String.format(Locale.ROOT, "%,d", next));
         }
      }
      if (mobs.isEmpty()) {
         this.d.nothing("No mob found.", x, y, w, this.ch);
      }
      return ItemStack.EMPTY;
   }

   /** Kills or deaths: a card for every mob, most first. */
   private void countPage(GuiGraphicsExtractor g, String page, String what, int x, int y, int w) {
      String key = this.profile + page + PvBestiary.islands().size();
      if (!key.equals(this.panelsKey)) {
         this.panelsKey = key;
         this.counts = this.panelData().counts("player_stats." + page);
      }
      this.mobTitle = "";
      if (this.counts.isEmpty()) {
         this.d.nothing("No " + page + " for this profile.", x, y, w, this.ch);
         return;
      }
      double sum = 0;
      for (PvPanels.Count c : this.counts) {
         sum += c.amount();
      }
      this.mobTitle = whole(sum) + " " + page + "  §8" + this.counts.size() + " kinds";
      String q = this.mobQuery();
      int cols = Math.max(1, (w + PvDraw.GAP) / 176), cw = (w - (cols - 1) * PvDraw.GAP) / cols, i = 0, rank = 0;
      double most = this.counts.get(0).amount();
      for (PvPanels.Count c : this.counts) {
         rank++;
         if (!q.isEmpty() && !c.name().toLowerCase(Locale.ROOT).contains(q)) {
            continue;
         }
         int bx = x + i % cols * (cw + PvDraw.GAP), by = y + i / cols * (30 + PvDraw.GAP);
         i++;
         boolean hov = this.d.overPage(bx, by, cw, 30);
         this.d.card(bx, by, cw, 30, hov);
         if (this.d.hidden(by, 30)) {
            continue; // scrolled out of view
         }
         g.item(c.icon(), bx + 7, by + 7);
         this.d.row(c.name(), PvLevels.fmt(c.amount()), bx + 29, by + 7, cw - 37);
         this.d.bar(bx + 29, by + 20, cw - 37, c.amount() / most * 0.999);
         if (hov) {
            this.d.tip(c.name() + " §8#" + rank, "§7" + what + ": §f" + whole(c.amount()), "§7Share: §f" + String.format(Locale.ROOT, "%.1f%%", 100 * c.amount() / sum));
         }
      }
      if (i == 0) {
         this.d.nothing("No mob found.", x, y, w, this.ch);
      }
   }

   // ----- cards from PvPanels -----
   private static int panelHeight(PvPanels.Panel p) {
      int h = PvDraw.HEAD + 3;
      for (PvPanels.Row r : p.rows()) {
         h += r.bar() >= 0 ? PvDraw.LINE + 5 : PvDraw.LINE;
      }
      return h;
   }

   /** Lays cards out in columns, always filling the shortest one. The last cards reach down to one line. */
   private void flow(List<PvPanels.Panel> list, int x, int y, int w) {
      int cols = Math.max(1, Math.min(3, (w + PvDraw.GAP) / 170)), cw = (w - (cols - 1) * PvDraw.GAP) / cols, n = list.size(), longest = 0;
      int[] end = new int[cols], col = new int[n], last = new int[cols];
      for (int i = 0; i < n; i++) {
         for (int c = 1; c < cols; c++) {
            col[i] = end[c] < end[col[i]] ? c : col[i];
         }
         end[col[i]] += panelHeight(list.get(i)) + PvDraw.GAP;
         last[col[i]] = i;
         longest = Math.max(longest, end[col[i]]);
      }
      java.util.Arrays.fill(end, 0);
      for (int i = 0; i < n; i++) {
         PvPanels.Panel p = list.get(i);
         int px = x + col[i] * (cw + PvDraw.GAP), at = end[col[i]], h = panelHeight(p), py = y + at;
         if (last[col[i]] == i && longest - at - h - PvDraw.GAP < 60) {
            h = longest - at - PvDraw.GAP;
         }
         end[col[i]] += h + PvDraw.GAP;
         this.d.box(p.title(), px, py, cw, h);
         if (this.d.hidden(py, h)) {
            continue;
         }
         int ly = py + PvDraw.HEAD;
         for (PvPanels.Row r : p.rows()) {
            this.d.row(r.left(), r.right(), px + PvDraw.PAD, ly, cw - 2 * PvDraw.PAD);
            if (r.bar() >= 0) {
               this.d.bar(px + PvDraw.PAD, ly + 11, cw - 2 * PvDraw.PAD, r.bar());
               ly += 5;
            }
            ly += PvDraw.LINE;
         }
      }
   }

   private List<PvPanels.Tile> dungeonTiles = List.of();

   private boolean masterFloors;
   private static final String[] FLOOR_KINDS = {"Normal", "Master"};
   private static final Item[] CLASS_ICONS = {Items.POTION, Items.BLAZE_ROD, Items.DIAMOND_SWORD, Items.BOW, Items.IRON_CHESTPLATE};

   private void dungeons(GuiGraphicsExtractor g, int x, int y, int w) {
      String key = this.profile + "dungeons";
      if (!key.equals(this.panelsKey)) {
         PvPanels p = this.panelData();
         this.floors = List.of(p.floors(false), p.floors(true));
         this.dungeonTiles = p.dungeonTiles();
      }
      // Classes, records and, if there are any, the last runs
      List<PvPanels.Panel> list = this.panels("dungeons", () -> {
         List<PvPanels.Panel> l = new ArrayList<>(this.panelData().dungeons());
         PvPanels.Panel recent = this.panelData().recentRuns();
         if (!recent.rows().isEmpty()) {
            l.add(recent);
         }
         return l;
      });
      y += this.d.tiles(this.dungeonTiles, x, y, w);
      boolean two = w >= 420;
      int lw = two ? (w - PvDraw.GAP) * 32 / 100 : w, rx = two ? x + lw + PvDraw.GAP : x, rw = two ? w - lw - PvDraw.GAP : w;
      PvPanels.Panel classes = list.get(0);
      int ch = PvDraw.HEAD + classes.rows().size() * 24 + 2;
      this.d.box(classes.title(), x, y, lw, ch);
      for (int i = 0; i < classes.rows().size(); i++) {
         PvPanels.Row r = classes.rows().get(i);
         int ry = y + PvDraw.HEAD + i * 24;
         if (this.d.hidden(ry, 20)) {
            continue;
         }
         g.item(new ItemStack(CLASS_ICONS[i]), x + PvDraw.PAD, ry);
         this.d.row(r.left(), r.right(), x + PvDraw.PAD + 23, ry + 1, lw - 2 * PvDraw.PAD - 23);
         this.d.bar(x + PvDraw.PAD + 23, ry + 13, lw - 2 * PvDraw.PAD - 23, r.bar());
      }
      this.flow(list.subList(1, 2), x, y + ch + PvDraw.GAP, lw);
      int left = this.d.bottom, ry = two ? y : left + PvDraw.GAP;
      List<String[]> floors = this.floors.get(this.masterFloors ? 1 : 0);
      int th = PvDraw.HEAD + 6 + 16 * (floors.size() + 1) + 2;
      this.d.box("Floors", rx, ry, rw, th);
      int sw = Ui.segWidth(this.font, FLOOR_KINDS), sx = rx + rw - PvDraw.PAD - sw, sy = ry + 6;
      if (!this.d.hidden(sy, 16)) {
         boolean in = this.d.my >= this.d.top && this.d.my < this.d.foot;
         Ui.seg(g, this.font, sx, sy, sw, 16, FLOOR_KINDS, this.masterFloors ? 1 : 0, in ? this.d.mx : -1, in ? this.d.my : -1);
      }
      this.zone(sx, sy, sw, 16, () -> this.masterFloors = !this.masterFloors);
      int fy = ry + PvDraw.HEAD + 5;
      this.floorRow(PvPanels.FLOOR_HEAD, rx, fy, rw);
      for (String[] r : floors) {
         fy += 16;
         this.floorRow(r, rx, fy, rw);
      }
      if (list.size() > 2) {
         this.flow(list.subList(2, 3), rx, ry + th + PvDraw.GAP, rw);
      }
   }

   /** Where each column of a floor table ends, in percent of the width. */
   private static final int[] FLOOR_ENDS = {0, 22, 36, 54, 68, 82, 100};

   /** The floor on the left, its numbers lined up on their right edge. */
   private void floorRow(String[] r, int x, int y, int w) {
      this.d.text(r[0], x + PvDraw.PAD, y);
      for (int i = 1; i < r.length; i++) {
         this.d.right(r[i], x + PvDraw.PAD + (w - 2 * PvDraw.PAD) * FLOOR_ENDS[i] / 100, y);
      }
   }

   private void slayers(GuiGraphicsExtractor g, int x, int y, int w) {
      int cols = w >= 480 ? 3 : 2, bw = (w - (cols - 1) * PvDraw.GAP) / cols, bh = 92;
      for (int i = 0; i < SLAYERS.length; i++) {
         int bx = x + i % cols * (bw + PvDraw.GAP), by = y + i / cols * (bh + PvDraw.GAP), in = bw - 2 * PvDraw.PAD;
         String[] b = SLAYERS[i];
         double xp = this.num("slayer.slayer_bosses." + b[0] + ".xp");
         int lvl = PvLevels.slayerLevel(b[0], xp);
         long[] table = PvLevels.slayerTable(b[0]);
         boolean max = lvl >= table.length;
         this.d.card(bx, by, bw, bh);
         g.item(new ItemStack(SLAYER_ICONS[i]), bx + PvDraw.PAD, by + 9);
         String level = (max ? "§6" : "") + lvl;
         int lw = this.d.bigWidth(level);
         this.d.big(level, bx + bw - PvDraw.PAD - lw, by + 10);
         this.d.fit(b[1], bx + 30, by + 8, bw - 44 - lw);
         this.d.fit("§8" + PvLevels.fmt(xp) + (max ? " XP" : " / " + PvLevels.fmt(table[lvl]) + " XP"), bx + 30, by + 19, bw - 44 - lw);
         this.d.bar(bx + PvDraw.PAD, by + 33, in, max ? 1 : Math.min(0.999, xp / table[lvl]));
         int kills = 0;
         for (int t = 0; t < 5; t++) {
            int k = (int) this.num("slayer.slayer_bosses." + b[0] + ".boss_kills_tier_" + t);
            kills += k;
            this.d.centered("§8T" + (t + 1), bx + PvDraw.PAD + t * in / 5, by + 43, in / 5);
            this.d.centered(k == 0 ? "§80" : PvLevels.fmt(k), bx + PvDraw.PAD + t * in / 5, by + 54, in / 5);
         }
         this.d.row("§7Total Kills", String.format(Locale.ROOT, "%,d", kills), bx + PvDraw.PAD, by + 72, in);
      }
   }

   private List<JsonObject> petList = List.of();
   private int petsOf = -1;

   private void pets(GuiGraphicsExtractor g, int x, int y, int w) {
      if (this.petsOf != this.profile) {
         this.petsOf = this.profile;
         JsonElement arr = at(this.member(), "pets_data.pets");
         List<JsonObject> l = new ArrayList<>();
         if (arr != null && arr.isJsonArray()) {
            arr.getAsJsonArray().forEach(e -> l.add(e.getAsJsonObject()));
         }
         l.removeIf(p -> !p.has("type") || !p.has("tier") || !p.has("exp"));
         l.sort((a, b) -> Double.compare(b.get("exp").getAsDouble(), a.get("exp").getAsDouble()));
         this.petList = l;
      }
      if (this.petList.isEmpty()) {
         this.d.nothing("No pets.", x, y, w, this.ch);
         return;
      }
      int cols = Math.max(2, (w + PvDraw.GAP) / 146), cw = (w - (cols - 1) * PvDraw.GAP) / cols, h = 40;
      for (int i = 0; i < this.petList.size(); i++) {
         JsonObject p = this.petList.get(i);
         int px = x + i % cols * (cw + PvDraw.GAP), py = y + i / cols * (h + PvDraw.GAP);
         if (this.d.hidden(py, h)) {
            this.d.bottom = Math.max(this.d.bottom, py + h);
            continue; // scrolled out of view
         }
         String type = p.get("type").getAsString(), tier = p.get("tier").getAsString(), name = rarity(tier) + nice(type);
         int max = type.equals("GOLDEN_DRAGON") || type.equals("JADE_DRAGON") ? 200 : 100;
         int lvl = PvLevels.petLevel(p.get("exp").getAsDouble(), tier, max);
         boolean active = p.has("active") && p.get("active").getAsBoolean();
         String skin = p.has("skin") && !p.get("skin").isJsonNull() ? p.get("skin").getAsString() : null;
         int candy = p.has("candyUsed") ? p.get("candyUsed").getAsInt() : 0;
         String note = "§7Lvl " + lvl + (active ? "  §aActive" : "") + (candy > 0 ? "  §d" + candy + " candy" : "") + (skin != null ? "  §bSkin" : "");
         boolean hov = this.mobCard(g, this.petIcon(type, tier, skin), name, note, lvl >= max ? 1 : (double) lvl / max, px, py, cw);
         if (active) {
            Draw.roundOutline(g, px, py, cw, h, PvDraw.radius(6), Theme.accent());
         }
         if (hov) {
            String held = p.has("heldItem") && !p.get("heldItem").isJsonNull() ? nice(p.get("heldItem").getAsString().replace("PET_ITEM_", "")) : "None";
            this.d.tip(name + " §7[Lvl " + lvl + "]", "§7XP: §f" + PvLevels.fmt(p.get("exp").getAsDouble()), "§7Held item: §f" + held, "§7Pet candy used: §f" + candy + "§8/10",
               "§7Skin: §f" + (skin == null ? "None" : nice(skin)));
         }
      }
   }

   private void collections(GuiGraphicsExtractor g, int x, int y, int w) {
      PvCollections.load();
      JsonObject have = this.obj("collection");
      if (have.isEmpty()) {
         this.d.nothing("Collections API is off for this player.", x, y, w, this.ch);
         return;
      }
      Map<String, List<PvCollections.Coll>> cats;
      synchronized (PvCollections.CATEGORIES) {
         cats = new java.util.LinkedHashMap<>(PvCollections.CATEGORIES);
      }
      if (cats.isEmpty()) {
         this.d.nothing("Loading collection tiers...", x, y, w, this.ch);
         return;
      }
      int cols = Math.max(2, Math.min(3, w / 180)), colW = (w - 2 * PvDraw.PAD - (cols - 1) * 14) / cols;
      for (Map.Entry<String, List<PvCollections.Coll>> cat : cats.entrySet()) {
         List<PvCollections.Coll> list = cat.getValue();
         int rows = (list.size() + cols - 1) / cols, h = PvDraw.HEAD + rows * 24 + 2, full = 0;
         for (PvCollections.Coll c : list) {
            full += c.tiers().length > 0 && have.has(c.id()) && have.get(c.id()).getAsLong() >= c.tiers()[c.tiers().length - 1] ? 1 : 0;
         }
         this.d.box(cat.getKey() + " §8" + full + "/" + list.size() + " maxed", x, y, w, h);
         for (int i = 0; i < list.size(); i++) {
            PvCollections.Coll c = list.get(i);
            int ix = x + PvDraw.PAD + i % cols * (colW + 14), iy = y + PvDraw.HEAD + i / cols * 24;
            if (this.d.hidden(iy, 20)) {
               continue;
            }
            long amt = have.has(c.id()) ? have.get(c.id()).getAsLong() : 0;
            int tier = 0;
            while (tier < c.tiers().length && amt >= c.tiers()[tier]) {
               tier++;
            }
            boolean maxed = tier >= c.tiers().length;
            g.item(this.collIcon(c.id()), ix, iy);
            this.d.row((amt == 0 ? "§8" : "§7") + c.name(), (maxed ? "§6" : amt == 0 ? "§8" : "") + PvLevels.fmt(amt), ix + 21, iy, colW - 21);
            this.d.bar(ix + 21, iy + 12, colW - 21, maxed ? 1 : Math.min(0.999, (double) amt / c.tiers()[tier]));
            if (this.d.overPage(ix, iy, colW, 18)) {
               this.d.tip(c.name(), "§7Collected: §f" + String.format(Locale.ROOT, "%,d", amt), maxed ? "§6All " + c.tiers().length + " tiers done"
                  : String.format(Locale.ROOT, "§7%.1f%% to tier %d §8(%,d)", 100.0 * amt / c.tiers()[tier], tier + 1, c.tiers()[tier]));
            }
         }
         y += h + PvDraw.GAP;
      }
   }

   // ----- input -----
   private boolean in(double mx, double my, int x, int y, int w, int h) {
      return mx >= x && mx < x + w && my >= y && my < y + h;
   }

   private void dragTo(double my) {
      int th = this.thumbH();
      double f = (my - this.cy - th / 2.0) / Math.max(1, this.ch - th);
      this.scrollTo((int) Math.round(Math.max(0, Math.min(1, f)) * this.maxScroll));
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
      double mx = e.x(), my = e.y();
      int x = this.winX(), y = this.winY(), w = this.navW();
      if (this.pickerOpen) {
         for (int i = 0; i < this.profiles.size(); i++) {
            if (this.in(mx, my, x + 5, this.pickerTop() + 3 + i * PICKER_ROW, PICKER_W, PICKER_ROW)) {
               this.profile = i;
               this.pageIdx = 0;
               this.scrollTo(0);
            }
         }
         this.pickerOpen = false;
         return true;
      }
      if (this.in(mx, my, x + 5, this.pickerY(), w - 8, 20)) {
         this.pickerOpen = true;
         return true;
      }
      int step = this.navStep();
      for (int i = 0; i < TABS.length; i++) {
         if (this.in(mx, my, x + 5, this.navTop() + i * step, w - 8, step)) {
            this.go(i, 0);
            return true;
         }
      }
      Tab t = TABS[this.tab];
      int sub = -1;
      if (this.listX >= 0 && this.in(mx, my, this.listX, y + HEADER, LIST_W, t.subs().length * 20)) {
         sub = (int) (my - y - HEADER) / 20;
      } else if (this.listX < 0 && t.subs().length > 1) {
         int[] at = this.tabsAt(t);
         if (t.subs().length <= 3) {
            sub = Ui.segAt(this.font, at[0], y + 9, at[1], 18, t.subs(), mx, my);
         } else if (this.in(mx, my, at[0], y + 8, at[1], 20)) {
            sub = (int) (mx - at[0]) / 21;
         }
      }
      if (sub >= 0) {
         this.go(this.tab, sub);
         return true;
      }
      if (this.mobBack() && this.in(mx, my, this.cx, y + HEADER + 1, 46, 16)) {
         this.island = null;
         this.mobSearch.setValue("");
         this.scrollTo(0);
         return true;
      }
      if (this.maxScroll > 0 && this.in(mx, my, x + this.winW() - MARGIN, this.cy, MARGIN, this.ch)) {
         this.dragging = true;
         this.dragTo(my);
         return true;
      }
      if (my >= this.cy && my < this.cy + this.ch) {
         for (Zone z : new ArrayList<>(this.zones)) {
            if (this.in(mx, my, z.x(), z.y(), z.w(), z.h())) {
               z.run().run();
               return true;
            }
         }
      }
      return super.mouseClicked(e, dbl);
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      if (this.dragging) {
         this.dragTo(e.y());
         return true;
      }
      return super.mouseDragged(e, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      this.dragging = false;
      return super.mouseReleased(e);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      this.scroll = Math.max(0, Math.min(this.maxScroll, this.scroll - (int) (sy * 24)));
      return true;
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      if (e.isEscape()) {
         this.onClose();
         return true;
      }
      if (this.nameBox != null && this.nameBox.isFocused() && (e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER)) {
         String n = this.nameBox.getValue().trim();
         if (n.matches("[A-Za-z0-9_]{1,16}")) {
            ProfileViewer.INSTANCE.open(n);
         }
         return true;
      }
      return super.keyPressed(e);
   }
}
