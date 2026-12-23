package com.fluffyaddons.features.profileviewer;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyBaseScreen;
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
 * The profile viewer window. Icon tabs along the top pick a category, icon tabs down the left pick a page
 * inside it, and the bottom bar holds the profile picker, the page name and a player search box.
 */
final class PvScreen extends FluffyBaseScreen implements com.fluffyaddons.core.ui.SharpItems.Wanted {
   private record Tab(String name, Item icon, String[] subs, Item[] subIcons) {
   }

   private static final Tab[] TABS = {
      new Tab("General", Items.PLAYER_HEAD, new String[]{"General", "Networth"}, new Item[]{Items.PLAYER_HEAD, Items.GOLD_INGOT}),
      new Tab("Skills", Items.DIAMOND_PICKAXE, new String[]{"Skills"}, new Item[]{Items.DIAMOND_PICKAXE}),
      new Tab("Dungeons", Items.WITHER_SKELETON_SKULL, new String[]{"Dungeons"}, new Item[]{Items.WITHER_SKELETON_SKULL}),
      new Tab("Slayer", Items.ROTTEN_FLESH, new String[]{"Slayer"}, new Item[]{Items.ROTTEN_FLESH}),
      new Tab("Inventories", Items.CHEST,
         new String[]{"Inventory", "Ender Chest", "Backpacks", "Wardrobe", "Accessories", "Potion Bag", "Fishing Bag", "Quiver", "Sacks"},
         new Item[]{Items.CHEST, Items.ENDER_CHEST, Items.BUNDLE, Items.LEATHER_CHESTPLATE, Items.GOLD_NUGGET, Items.POTION, Items.FISHING_ROD, Items.ARROW, Items.HAY_BLOCK}),
      new Tab("Loadouts", Items.ARMOR_STAND, new String[]{"Loadout"}, new Item[]{Items.ARMOR_STAND}),
      new Tab("Pets", Items.BONE, new String[]{"Pets"}, new Item[]{Items.BONE}),
      new Tab("Collections", Items.WHEAT, new String[]{"Collections"}, new Item[]{Items.WHEAT}),
      new Tab("Bestiary", Items.ZOMBIE_HEAD, new String[]{"Bestiary", "Kills", "Deaths"}, new Item[]{Items.ZOMBIE_HEAD, Items.IRON_SWORD, Items.SKELETON_SKULL}),
      new Tab("Crimson Isle", Items.BLAZE_ROD, new String[]{"Crimson Isle"}, new Item[]{Items.BLAZE_ROD}),
      new Tab("Rift", Items.ENDER_EYE, new String[]{"Rift", "Rift Inventory"}, new Item[]{Items.ENDER_EYE, Items.CHEST}),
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
   private int contentH = 200;
   private EditBox mobSearch;
   private record Zone(int x, int y, int w, int h, Runnable run) {
   }
   private final List<Zone> zones = new ArrayList<>();
   private int scroll;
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

   @Override
   protected void init() {
      SkyNetworth.nonCosmetic = nonCosmetic;
      super.init();
      int bw = 130;
      this.nameBox = new EditBox(this.font, this.px() + this.pw() - bw - 4, this.barY() + 2, bw, 14, Component.literal("Player"));
      this.nameBox.setMaxLength(16);
      this.nameBox.setHint(Component.literal("§8Search player..."));
      this.nameBox.setValue(this.data.get("name").getAsString());
      this.addRenderableWidget(this.nameBox);
      this.mobSearch = new EditBox(this.font, this.px() + this.pw() - 150, this.py() + 8, 140, 14, Component.literal("Mob"));
      this.mobSearch.setMaxLength(32);
      this.mobSearch.setHint(Component.literal("§8Search mob..."));
      this.mobSearch.setResponder(v -> this.scroll = 0);
      this.addRenderableWidget(this.mobSearch);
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
         this.petIcons.clear();
         this.collIcons.clear();
         this.nw = null;
      }
   }

   private List<ItemStack> items(String path) {
      String key = this.profile + ":" + path;
      return this.items.computeIfAbsent(key, k -> {
         JsonElement e = at(this.member(), path);
         return PvItems.decode(e != null && e.isJsonPrimitive() ? e.getAsString() : null);
      });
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

   // ----- layout -----
   private int pw() {
      return Math.min(640, this.width - 60);
   }

   private int ph() {
      return Math.min(360, this.height - 56);
   }

   private int px() {
      return (this.width - this.pw()) / 2 + 10;
   }

   private int py() {
      return (this.height - this.ph()) / 2 + 4;
   }

   private int barY() {
      return this.py() + this.ph() + 3;
   }

   private static final int TAB = 20;

   private boolean in(double mx, double my, int x, int y, int w, int h) {
      return mx >= x && mx < x + w && my >= y && my < y + h;
   }

   private void icon(GuiGraphicsExtractor g, Item it, int x, int y) {
      g.item(new ItemStack(it), x, y);
   }

   /** Where the page being drawn ends, so it can't be scrolled out of sight. */
   private static int bottom;
   private int maxScroll;

   /** A raised card for one group of things. */
   private static void section(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      bottom = Math.max(bottom, y + h);
      int r = Math.min(Theme.radius(), 6);
      Draw.roundFill(g, x, y, w, h, r, 0x12E4DCFF);
      Draw.roundOutline(g, x, y, w, h, r, 0x14E4DCFF);
   }

   /** A page tab on the window's edge. */
   private static void pageTab(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean sel, boolean hov) {
      int r = Math.min(Theme.radius(), 5);
      Draw.roundFill(g, x, y, w, h, r, sel ? Theme.mix(Theme.bg(), Theme.accent(), 0.45F) : hov ? Theme.cardHover() : Theme.sunken());
      Draw.roundOutline(g, x, y, w, h, r, sel ? Theme.accent() : Theme.line());
   }

   /** A titled box like the reference's panels: a title over a hairline. */
   private void box(GuiGraphicsExtractor g, String title, int x, int y, int w, int h) {
      section(g, x, y, w, h);
      g.fill(x + 6, y + 14, x + w - 6, y + 15, Theme.line());
      int tw = Math.min(w - 8, this.font.width(title));
      this.fit(g, title, x + (w - tw) / 2, y + 3, w - 8, true);
   }

   /** Draws text, shrinking it so it never runs past maxW. */
   private void fit(GuiGraphicsExtractor g, String s, int x, int y, int maxW, boolean shadow) {
      int tw = this.font.width(s);
      if (tw <= maxW || maxW <= 0) {
         g.text(this.font, s, x, y, 0xFFFFFFFF, shadow);
         return;
      }
      float sc = maxW / (float) tw;
      g.pose().pushMatrix();
      g.pose().translate(x, y + 4 * (1 - sc));
      g.pose().scale(sc, sc);
      g.text(this.font, s, 0, 0, 0xFFFFFFFF, shadow);
      g.pose().popMatrix();
   }

   /** Rows of small "icon value" chips centred inside a box; returns the height used. */
   private int chips(GuiGraphicsExtractor g, int x, int y, int w, Item[] icons, String[] vals, String[] tips, int mx, int my) {
      int chipW = 0;
      for (String v : vals) {
         chipW = Math.max(chipW, 20 + this.font.width(v));
      }
      int per = Math.max(1, (w - 8) / (chipW + 3));
      int rows = (vals.length + per - 1) / per;
      for (int r = 0; r < rows; r++) {
         int n = Math.min(per, vals.length - r * per);
         int sx = x + (w - n * (chipW + 3)) / 2;
         for (int i = 0; i < n; i++) {
            int k = r * per + i;
            int cx = sx + i * (chipW + 3), cy = y + r * 20;
            boolean hov = this.in(mx, my, cx, cy, chipW, 18);
            Draw.roundFill(g, cx, cy, chipW, 18, 3, hov ? 0x2CE4DCFF : 0x14E4DCFF);
            this.icon(g, icons[k], cx + 1, cy + 1);
            this.fit(g, vals[k], cx + 18, cy + 5, chipW - 19, true);
            if (hov && tips != null) {
               g.setTooltipForNextFrame(this.font, Component.literal(tips[k]), mx, my);
            }
         }
      }
      return rows * 20;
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
      int x = this.px(), y = this.py(), w = this.pw(), h = this.ph();
      // top category tabs
      for (int i = 0; i < TABS.length; i++) {
         int tx = x + 4 + i * (TAB + 2);
         boolean sel = i == this.tab, hov = this.in(mx, my, tx, y - TAB, TAB, TAB);
         pageTab(g, tx, y - TAB + (sel ? 0 : 2), TAB, TAB + (sel ? 3 : 0), sel, hov);
         this.icon(g, TABS[i].icon(), tx + 2, y - TAB + 3);
         if (hov) {
            g.setTooltipForNextFrame(this.font, Component.literal(TABS[i].name()), mx, my);
         }
      }
      Theme.panel(g, x, y, w, h);
      // left sub-tabs (only when the category has more than one page)
      Tab t = TABS[this.tab];
      if (t.subs().length > 1) {
         for (int i = 0; i < t.subs().length; i++) {
            int sy = y + 8 + i * (TAB + 2);
            boolean sel = i == this.sub, hov = this.in(mx, my, x - TAB, sy, TAB, TAB);
            pageTab(g, x - TAB + (sel ? 0 : 2), sy, TAB + (sel ? 3 : 0), TAB, sel, hov);
            this.icon(g, t.subIcons()[i], x - TAB + 2, sy + 2);
            if (hov) {
               g.setTooltipForNextFrame(this.font, Component.literal(t.subs()[i]), mx, my);
            }
         }
      }
      // content
      int cx = x + 8, cy = y + 8, cw = w - 16, ch = h - 16;
      g.enableScissor(cx, cy, cx + cw, cy + ch);
      ItemStack hovered = ItemStack.EMPTY;
      String page = t.name() + "/" + t.subs()[this.sub];
      this.zones.clear();
      bottom = 0;
      this.contentH = ch;
      this.mobSearch.visible = t.name().equals("Bestiary");
      int sy = cy - this.scroll;
      try {
         switch (page) {
            case "General/General" -> this.general(g, cx, sy, cw, ch, mx, my);
            case "General/Networth" -> hovered = this.networthPage(g, cx, sy, cw, mx, my);
            case "Skills/Skills" -> this.skills(g, cx, sy, cw);
            case "Inventories/Inventory" -> hovered = this.invPage(g, cx, sy, cw, mx, my, this.inventory(), 9);
            case "Inventories/Ender Chest" -> hovered = this.paged(g, cx, sy, cw, mx, my, this.chunks(this.items("inventory.ender_chest_contents.data"), 45), null, Items.ENDER_CHEST);
            case "Inventories/Backpacks" -> hovered = this.backpackPage(g, cx, sy, cw, mx, my);
            case "Inventories/Wardrobe" -> hovered = this.paged(g, cx, sy, cw, mx, my, this.chunks(this.wardrobe(), 36), null, Items.LEATHER_CHESTPLATE);
            case "Inventories/Accessories" -> hovered = this.accessories(g, cx, sy, cw, mx, my);
            case "Inventories/Potion Bag" -> hovered = this.invPage(g, cx, sy, cw, mx, my, this.items("inventory.bag_contents.potion_bag.data"), 9);
            case "Inventories/Fishing Bag" -> hovered = this.invPage(g, cx, sy, cw, mx, my, this.items("inventory.bag_contents.fishing_bag.data"), 9);
            case "Inventories/Quiver" -> hovered = this.invPage(g, cx, sy, cw, mx, my, this.items("inventory.bag_contents.quiver.data"), 9);
            case "Inventories/Sacks" -> this.sacks(g, cx, sy, cw, cy, ch, mx, my);
            case "Loadouts/Loadout" -> hovered = this.gear(g, cx, sy, cw, mx, my);
            case "Bestiary/Bestiary" -> hovered = this.bestiary(g, cx, sy, cw, mx, my);
            case "Crimson Isle/Crimson Isle" -> this.crimson(g, cx, sy, cw);
            case "Dungeons/Dungeons" -> this.dungeons(g, cx, sy, cw, mx, my);
            case "Slayer/Slayer" -> this.slayers(g, cx, sy, cw, mx, my);
            case "Pets/Pets" -> this.pets(g, cx, sy, cw, mx, my);
            case "Collections/Collections" -> this.collections(g, cx, sy, cw, mx, my);
            case "Rift/Rift" -> this.rift(g, cx, sy, cw);
            case "Rift/Rift Inventory" -> hovered = this.invPage(g, cx, sy, cw, mx, my, this.riftInv(), 9, "rift.inventory.");
            case "Bestiary/Kills" -> this.countPage(g, "kills", "Kills", cx, sy, cw, mx, my);
            case "Bestiary/Deaths" -> this.countPage(g, "deaths", "Deaths", cx, sy, cw, mx, my);
            default -> {
            }
         }
      } catch (Exception ex) {
         this.fit(g, "§8Nothing to show here for this profile.", cx + 4, sy + 4, cw - 8, false);
      }
      for (Zone z : this.zones) {
         bottom = Math.max(bottom, z.y() + z.h());
      }
      this.maxScroll = Math.max(0, bottom - sy - ch);
      this.scroll = Math.min(this.scroll, this.maxScroll);
      g.disableScissor();
      if (!hovered.isEmpty() && my >= cy && my < cy + ch) {
         g.setTooltipForNextFrame(this.font, hovered, mx, my);
      }
      // bottom bar: profile picker, socials-style info, page name, search box (drawn by the widget)
      int by = this.barY();
      JsonObject p = this.prof();
      String label = "§n" + this.profileLabel(this.profile);
      Draw.roundFill(g, x, by, 100, 18, 4, this.in(mx, my, x, by, 100, 18) ? Theme.accent(0.45F) : Theme.card());
      this.fit(g, label, x + 5, by + 5, 82, true);
      g.text(this.font, this.pickerOpen ? "▼" : "▲", x + 90, by + 5, 0xFFAAAAAA, false);
      String pn = t.subs()[this.sub];
      g.text(this.font, pn, x + (w - this.font.width(pn)) / 2, by + 5, 0xFFCCCCCC, true);
      String hint = ProfileViewer.loading ? "§eLoading..." : "§8Enter to search";
      g.text(this.font, hint, this.nameBox.getX() - this.font.width(hint) - 4, by + 5, 0xFFFFFFFF, false);
      super.extractRenderState(g, mx, my, pt);
      if (this.pickerOpen) {
         int n = this.profiles.size();
         int ly = by - 2 - n * 16;
         Draw.roundFill(g, x, ly - 2, 100, n * 16 + 2, 4, Theme.bg());
         for (int i = 0; i < n; i++) {
            boolean hov = this.in(mx, my, x, ly + i * 16, 100, 16);
            if (hov || i == this.profile) {
               Draw.roundFill(g, x + 2, ly + i * 16, 96, 15, 3, i == this.profile ? Theme.accent(0.45F) : 0x30FFFFFF);
            }
            this.fit(g, this.profileLabel(i), x + 6, ly + i * 16 + 4, 88, false);
         }
      }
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

   /** The total, with a note while prices are still coming in. */
   private String networthLine() {
      double t = this.networth().total;
      return "§7" + (SkyNetworth.nonCosmetic ? "Non-cosmetic " : "") + "Networth: §6" + String.format(Locale.ROOT, "%,.0f", t) + " §8(" + PvLevels.fmt(t) + (SkyNetworth.ready() && !ItemValue.pricesLoading() ? ")" : ", loading prices...)");
   }

   private ItemStack networthPage(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      PvNetworth n = this.networth();
      int lw = (w - 8) / 3;
      List<String> lines = new ArrayList<>();
      lines.add(this.networthLine().replace("§7Networth: ", "").replace("§7Non-cosmetic Networth: ", ""));
      lines.add((SkyNetworth.nonCosmetic ? "§a[✔] " : "§7[ ] ") + "Non-cosmetic §8(click)");
      this.zones.add(new Zone(x, y + 27, lw, 10, () -> {
         SkyNetworth.nonCosmetic = nonCosmetic = !nonCosmetic;
         this.nw = null;
      }));

      lines.add("");
      List<Map.Entry<String, Double>> cats = new ArrayList<>(n.categories.entrySet());
      cats.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
      for (Map.Entry<String, Double> c : cats) {
         lines.add("§7" + c.getKey() + ": §6" + PvLevels.fmt(c.getValue()));
      }
      if (!this.prof().has("bank") || this.prof().get("bank").isJsonNull()) {
         lines.add("§7Bank: §8API off");
      }
      lines.add("");
      lines.add("§8Prices from SkyCofl.");
      this.textBox(g, "Networth", x, y, lw, lines);
      int gx = x + lw + 8, gw = w - lw - 8;
      int cols = Math.max(1, (gw - 8) / 22);
      List<ItemStack> top = new ArrayList<>();
      for (PvNetworth.Valued v : n.top) {
         top.add(v.stack());
      }
      int rows = Math.max(1, (top.size() + cols - 1) / cols);
      this.box(g, "Most valuable items", gx, y, gw, 22 + rows * 20);
      ItemStack hov = this.grid(g, gx, y + 16, mx, my, top, cols);
      if (!hov.isEmpty()) {
         for (PvNetworth.Valued v : n.top) {
            if (v.stack() == hov) {
               this.fit(g, "§7" + hov.getHoverName().getString() + " §8= §6" + String.format(Locale.ROOT, "%,.0f", v.value()) + " coins", gx + 6, y + 26 + rows * 20, gw - 12, true);
            }
         }
      }
      return hov;
   }

   private void general(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
      int side = (w - 16) * 3 / 8, mid = w - 2 * side - 16;
      JsonObject p = this.prof();
      // ---- left column: Info split into sections ----
      double sbXp = this.num("leveling.experience");
      long firstJoin = (long) this.num("profile.first_join");
      boolean cookie = at(this.member(), "profile.cookie_buff_active") instanceof JsonElement ce && ce.isJsonPrimitive() && ce.getAsBoolean();
      double avg = 0;
      int n = 0;
      for (String[] s : SKILLS) {
         if (!s[0].equals("runecrafting") && !s[0].equals("social") && !s[0].equals("hunting")) {
            avg += Math.min(PvLevels.skillCap(s[0]), Math.floor(this.skillLevel(s[0])));
            n++;
         }
      }
      double cata = PvLevels.level(this.num("dungeons.dungeon_types.catacombs.experience"), PvLevels.DUNGEON, 99, 200_000_000L);
      long slayerXp = 0;
      for (String[] b : SLAYERS) {
         slayerXp += (long) this.num("slayer.slayer_bosses." + b[0] + ".xp");
      }
      double kills = 0, deaths = 0;
      for (Map.Entry<String, JsonElement> e : this.obj("player_stats.kills").entrySet()) {
         kills += e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber() ? e.getValue().getAsDouble() : 0;
      }
      for (Map.Entry<String, JsonElement> e : this.obj("player_stats.deaths").entrySet()) {
         deaths += e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber() ? e.getValue().getAsDouble() : 0;
      }
      String power = at(this.member(), "accessory_bag_storage.selected_power") instanceof JsonElement e && e.isJsonPrimitive() ? nice(e.getAsString()) : "None";
      int members = p.get("members").getAsInt();
      List<List<String>> secs = List.of(
         List.of("§7SkyBlock Level: §b" + (int) (sbXp / 100) + " §8(" + (int) (sbXp % 100) + "/100)",
            "§7Profile: §f" + p.get("cute").getAsString() + " §8(" + p.get("mode").getAsString() + ", " + members + " member" + (members == 1 ? "" : "s") + ")",
            "§7First Join: §f" + (firstJoin > 0 ? new java.text.SimpleDateFormat("yyyy.MM.dd").format(new java.util.Date(firstJoin)) : "?"),
            "§7Cookie Buff: " + (cookie ? "§aActive" : "§cInactive")),
         List.of("§7Purse: §6" + String.format(Locale.ROOT, "%,.0f", this.num("currencies.coin_purse")),
            "§7Bank: §6" + (p.get("bank").isJsonNull() ? "§8API off" : String.format(Locale.ROOT, "%,.0f", p.get("bank").getAsDouble())),
            "§7Motes: §d" + String.format(Locale.ROOT, "%,.0f", this.num("currencies.motes_purse")),
            this.networthLine()),
         List.of("§7Skill Average: §a" + String.format(Locale.ROOT, "%.2f", n == 0 ? 0 : avg / n),
            "§7Catacombs: §c" + String.format(Locale.ROOT, "%.2f", cata),
            "§7Slayer XP: §5" + String.format(Locale.ROOT, "%,d", slayerXp),
            "§7Fairy Souls: §d" + (int) this.num("fairy_soul.total_collected"),
            "§7K/D: §f" + PvLevels.fmt(kills) + "/" + PvLevels.fmt(deaths) + " §8(" + String.format(Locale.ROOT, "%.2f", deaths == 0 ? kills : kills / deaths) + ")"),
         List.of("§7Magical Power: §b" + String.format(Locale.ROOT, "%,d", (int) this.num("accessory_bag_storage.highest_magical_power")),
            "§7Power Stone: §f" + power,
            "§7HOTM: §2" + (int) PvLevels.level(this.num("skill_tree.experience.mining"), new long[]{0, 3000, 9000, 25000, 60000, 100000, 150000, 210000, 290000, 400000}, 10, 0),
            "§7Powder: §2" + PvLevels.fmt(this.num("mining_core.powder_mithril")) + "§7/§2" + PvLevels.fmt(this.num("mining_core.powder_mithril") + this.num("mining_core.powder_spent_mithril"))
               + " §d" + PvLevels.fmt(this.num("mining_core.powder_gemstone")) + "§7/§d" + PvLevels.fmt(this.num("mining_core.powder_gemstone") + this.num("mining_core.powder_spent_gemstone"))
               + " §b" + PvLevels.fmt(this.num("mining_core.powder_glacite")) + "§7/§b" + PvLevels.fmt(this.num("mining_core.powder_glacite") + this.num("mining_core.powder_spent_glacite"))));
      String[] titles = {"Profile", "Wealth", "Stats", "Gear & Mining"};
      int lines = 0;
      for (List<String> l : secs) {
         lines += l.size();
      }
      // spread the boxes over the full height: extra space goes between lines
      int gaps = (secs.size() - 1) * 6, fixed = secs.size() * 20;
      int lh = Math.max(10, Math.min(16, (h - gaps - fixed) / Math.max(1, lines)));
      int ly = y;
      for (int i = 0; i < secs.size(); i++) {
         List<String> l = secs.get(i);
         int bh = 20 + l.size() * lh;
         this.box(g, titles[i], x, ly, side, bh);
         int ty = ly + 18 + (lh - 10) / 2;
         for (String s : l) {
            this.fit(g, s, x + 6, ty, side - 12, true);
            ty += lh;
         }
         ly += bh + 6;
      }
      // ---- middle: player card, full height ----
      int mxx = x + side + 8;
      section(g, mxx, y, mid, h);
      String name = Draw.title(this.data.get("name").getAsString());
      g.pose().pushMatrix();
      float sc = Math.min(1.5F, (mid - 8) / (float) Math.max(1, this.font.width(name)));
      g.pose().translate(mxx + mid / 2F, y + 10);
      g.pose().scale(sc, sc);
      g.text(this.font, name, -this.font.width(name) / 2, 0, 0xFFFFFFFF, true);
      g.pose().popMatrix();
      int top = y + 28, bot = y + h - 22;
      this.drawPlayer(g, mxx + 4, top, mid - 8, bot - top, mx, my);
      String cls = at(this.member(), "dungeons.selected_dungeon_class") instanceof JsonElement e && e.isJsonPrimitive() ? nice(e.getAsString()) : "No class";
      g.text(this.font, "§7" + cls, mxx + (mid - this.font.width(cls)) / 2, y + h - 14, 0xFFFFFFFF, true);
      // ---- right column: Skills / Slayer / Essence, spread over the height ----
      int rx = mxx + mid + 8, ry = y;
      String[] sv = new String[SKILLS.length], st = new String[SKILLS.length];
      for (int i = 0; i < SKILLS.length; i++) {
         sv[i] = String.valueOf((int) PvLevels.overflowLevel(this.skillXp(SKILLS[i][0]), PvLevels.skillTable(SKILLS[i][0]), PvLevels.skillCap(SKILLS[i][0])));
         st[i] = SKILLS[i][1] + " " + sv[i] + " (" + PvLevels.fmt(this.skillXp(SKILLS[i][0])) + " xp)";
      }
      String[] lv = new String[SLAYERS.length], lt = new String[SLAYERS.length];
      for (int i = 0; i < SLAYERS.length; i++) {
         double xp = this.num("slayer.slayer_bosses." + SLAYERS[i][0] + ".xp");
         lv[i] = String.valueOf(PvLevels.slayerLevel(SLAYERS[i][0], xp));
         lt[i] = SLAYERS[i][1] + " " + lv[i] + " (" + PvLevels.fmt(xp) + " xp)";
      }
      String[] ev = new String[ESSENCE.length], et = new String[ESSENCE.length];
      for (int i = 0; i < ESSENCE.length; i++) {
         double v = this.num("currencies.essence." + ESSENCE[i] + ".current");
         ev[i] = PvLevels.fmt(v);
         et[i] = nice(ESSENCE[i]) + " Essence: " + String.format(Locale.ROOT, "%,.0f", v);
      }
      int h1 = this.chipsHeight(sv, side), h2 = this.chipsHeight(lv, side), h3 = this.chipsHeight(ev, side);
      int spare = Math.max(0, h - (h1 + h2 + h3 + 3 * 22 + 12)) / 3;
      this.box(g, "Skills", rx, ry, side, 22 + h1 + spare);
      this.chips(g, rx, ry + 18 + spare / 2, side, SKILL_ICONS, sv, st, mx, my);
      ry += 28 + h1 + spare;
      this.box(g, "Slayer", rx, ry, side, 22 + h2 + spare);
      this.chips(g, rx, ry + 18 + spare / 2, side, SLAYER_ICONS, lv, lt, mx, my);
      ry += 28 + h2 + spare;
      this.box(g, "Essence", rx, ry, side, 22 + h3 + spare);
      this.chips(g, rx, ry + 18 + spare / 2, side, ESSENCE_ICONS, ev, et, mx, my);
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

   private int chipsHeight(String[] vals, int w) {
      int chipW = 0;
      for (String v : vals) {
         chipW = Math.max(chipW, 20 + this.font.width(v));
      }
      int per = Math.max(1, (w - 8) / (chipW + 3));
      return (vals.length + per - 1) / per * 20;
   }

   /** Armor + equipment column on the left, the item grid on the right, like the reference layout. */
   private ItemStack invPage(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my, List<ItemStack> list, int cols) {
      return this.invPage(g, x, y, w, mx, my, list, cols, "inventory.");
   }

   private ItemStack invPage(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my, List<ItemStack> list, int cols, String root) {
      boolean none = list.isEmpty();
      if (none) {
         list = java.util.Collections.nCopies(45, ItemStack.EMPTY);
      }
      int rows = Math.max(1, (list.size() + cols - 1) / cols);
      int room = this.contentH - (y - this.py() - 8 + this.scroll); // height left on the page
      boolean wide = cols > 9, info = w >= 400;
      int cell = Math.max(18, Math.min(34, Math.min((w - (info ? 126 : 0) - 36) / (cols + (wide ? 0 : 2)) - 2, (room - 13) / Math.max(4, rows) - 2)));
      int step = cell + 2, sideW = wide ? -8 : 2 * step + 6, gridW = cols * step + 6;
      int used = sideW + 8 + gridW, gridH = rows * step + 6 + (list.size() == 36 ? 5 : 0);
      int ox = info ? x : x + Math.max(0, (w - used) / 2);
      ItemStack hov = ItemStack.EMPTY;
      int left = room - gridH - 8;
      boolean strip = info && left >= 40;
      if (!wide) {
         List<ItemStack> armor = new ArrayList<>(this.items(root + "inv_armor.data"));
         java.util.Collections.reverse(armor);
         List<ItemStack> equip = this.items(root + "equipment_contents.data");
         List<ItemStack> side = new ArrayList<>();
         for (int i = 0; i < 4; i++) {
            side.add(i < armor.size() ? armor.get(i) : ItemStack.EMPTY);
            side.add(i < equip.size() ? equip.get(i) : ItemStack.EMPTY);
         }
         section(g, ox, y, sideW, Math.max(gridH, 4 * step + 6));
         hov = this.grid(g, ox, y, mx, my, side, 2, cell);
      }
      int gx = ox + sideW + 8;
      section(g, gx, y, gridW, gridH);
      hov = this.or(hov, this.grid(g, gx, y, mx, my, list, cols, cell));
      if (none) {
         String t = "§7Nothing here, or the player has this API off.";
         this.fit(g, t, gx + Math.max(4, (gridW - this.font.width(t)) / 2), y + gridH / 2 - 4, gridW - 8, true);
      }
      if (info) {
         Contents c = this.contents(list);
         int px = gx + gridW + 8, pw = x + w - px, ph = Math.max(room, gridH);
         if (strip) {
            hov = this.or(hov, this.valuables(g, c, x, y + gridH + 8, used, left, mx, my));
         }
         this.box(g, "Overview", px, y, pw, ph);
         int ly = y + 19, lh = strip ? Math.max(11, Math.min(26, (ph - 24) / (c.lines().size() + 1))) : 11;
         for (String[] r : c.lines()) {
            int rw = this.font.width(r[1]);
            this.fit(g, r[0], px + 6, ly, pw - 16 - rw, true);
            g.text(this.font, r[1], px + pw - 6 - rw, ly, 0xFFFFFFFF, true);
            ly += lh;
         }
         this.bar(g, px + 6, ly + 1, pw - 12, c.filled() / (double) list.size() * 0.999);
         if (!strip && y + ph - ly - 13 >= 40) {
            hov = this.or(hov, this.valuables(g, c, px + 4, ly + 9, pw - 8, y + ph - ly - 13, mx, my));
         }
      }
      return hov;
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

   /** The items worth most, as many as fit in the box. */
   private ItemStack valuables(GuiGraphicsExtractor g, Contents c, int x, int y, int w, int h, int mx, int my) {
      this.box(g, "Most Valuable", x, y, w, h);
      if (c.best().isEmpty()) {
         this.fit(g, "§8Nothing with a price here.", x + 6, y + 20, w - 12, false);
         return ItemStack.EMPTY;
      }
      ItemStack hov = ItemStack.EMPTY;
      int cols = Math.max(1, w / 190), rows = Math.max(1, (h - 18) / 19), cw = (w - 8) / cols, lh = Math.min(26, (h - 18) / rows);
      for (int i = 0; i < Math.min(cols * rows, c.best().size()); i++) {
         int bx = x + 4 + i % cols * cw, by = y + 17 + i / cols * lh;
         g.item(c.best().get(i), bx + 1, by);
         String v = c.values().get(i);
         int vw = this.font.width(v);
         this.fit(g, c.names().get(i), bx + 20, by + 5, cw - 30 - vw, true);
         g.text(this.font, v, bx + cw - 6 - vw, by + 5, 0xFFFFFFFF, true);
         if (this.in(mx, my, bx, by, cw - 4, 17)) {
            hov = c.best().get(i);
         }
      }
      return hov;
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

   private int size(String path) {
      JsonElement e = at(this.member(), path);
      return e != null && e.isJsonArray() ? e.getAsJsonArray().size() : 0;
   }

   private void overview(List<String> l) {
      JsonObject p = this.prof();
      double sbXp = this.num("leveling.experience");
      double avg = 0;
      int n = 0;
      for (String[] s : SKILLS) {
         if (!s[0].equals("runecrafting") && !s[0].equals("social") && !s[0].equals("hunting")) {
            avg += Math.floor(this.skillLevel(s[0]));
            n++;
         }
      }
      double cata = PvLevels.level(this.num("dungeons.dungeon_types.catacombs.experience"), PvLevels.DUNGEON, 99, 200_000_000L);
      l.add("§7SkyBlock Level §b" + (int) (sbXp / 100) + " §8(" + (int) (sbXp % 100) + "/100)");
      l.add("§7Profile §f" + p.get("cute").getAsString() + " §8(" + p.get("mode").getAsString() + ", " + p.get("members").getAsInt() + " member" + (p.get("members").getAsInt() == 1 ? "" : "s") + ")");
      l.add("");
      l.add("§7Purse §6" + PvLevels.fmt(this.num("currencies.coin_purse")));
      l.add("§7Bank §6" + (p.get("bank").isJsonNull() ? "§8API off" : PvLevels.fmt(p.get("bank").getAsDouble())));
      l.add("§7Motes §d" + PvLevels.fmt(this.num("currencies.motes_purse")));
      l.add("");
      l.add("§7Skill Average §a" + String.format(Locale.ROOT, "%.2f", n == 0 ? 0 : avg / n));
      l.add("§7Catacombs §c" + String.format(Locale.ROOT, "%.2f", cata));
      int slayerXp = 0;
      for (Map.Entry<String, JsonElement> e : this.obj("slayer.slayer_bosses").entrySet()) {
         JsonElement xp = e.getValue().getAsJsonObject().get("xp");
         slayerXp += xp == null ? 0 : xp.getAsInt();
      }
      l.add("§7Slayer XP §5" + PvLevels.fmt(slayerXp));
      l.add("§7Fairy Souls §d" + (int) this.num("fairy_soul.total_collected"));
      l.add("§7Magical Power §b" + (int) this.num("accessory_bag_storage.highest_magical_power"));
      String power = at(this.member(), "accessory_bag_storage.selected_power") instanceof JsonElement e && e.isJsonPrimitive() ? nice(e.getAsString()) : "None";
      l.add("§7Power Stone §f" + power);
      l.add("§7Heart of the Mountain §2" + (int) PvLevels.level(this.num("skill_tree.experience.mining"), new long[]{0, 3000, 9000, 25000, 60000, 100000, 150000, 210000, 290000, 400000}, 10, 0));
      l.add("§7Mithril Powder §2" + PvLevels.fmt(this.num("mining_core.powder_mithril")) + "§7/§2" + PvLevels.fmt(this.num("mining_core.powder_mithril") + this.num("mining_core.powder_spent_mithril"))
         + " §7Gemstone §d" + PvLevels.fmt(this.num("mining_core.powder_gemstone")) + "§7/§d" + PvLevels.fmt(this.num("mining_core.powder_gemstone") + this.num("mining_core.powder_spent_gemstone"))
         + " §7Glacite §b" + PvLevels.fmt(this.num("mining_core.powder_glacite")) + "§7/§b" + PvLevels.fmt(this.num("mining_core.powder_glacite") + this.num("mining_core.powder_spent_glacite")));
   }

   private void skills(GuiGraphicsExtractor g, int x, int y, int w) {
      int colW = (w - 12) / 2;
      this.box(g, "Skills §7(with overflow XP)", x, y, w, 22 + ((SKILLS.length + 1) / 2) * 30);
      for (int i = 0; i < SKILLS.length; i++) {
         String id = SKILLS[i][0];
         int bx = x + 6 + (i % 2) * (colW + 2);
         int by = y + 18 + (i / 2) * 30;
         double xp = this.skillXp(id);
         int cap = PvLevels.skillCap(id);
         double lvl = PvLevels.overflowLevel(xp, PvLevels.skillTable(id), cap);
         int whole = (int) lvl;
         boolean maxed = whole >= cap;
         this.icon(g, SKILL_ICONS[i], bx, by + 2);
         String head = "§f" + SKILLS[i][1] + " " + (maxed ? "§6" + cap + (whole > cap ? " §d(+" + (whole - cap) + ")" : "") : "§b" + whole);
         String xpS = "§7" + PvLevels.fmt(xp) + " xp";
         int xw = this.font.width(xpS);
         this.fit(g, head, bx + 19, by, colW - 30 - xw, true);
         g.text(this.font, xpS, bx + colW - 8 - xw, by, 0xFFFFFFFF, true);
         this.bar(g, bx + 19, by + 11, colW - 28, maxed ? 1 : lvl - whole);
         if (maxed) {
            double over = PvLevels.overflowXp(xp, PvLevels.skillTable(id), cap);
            this.fit(g, "§dOverflow: §f" + PvLevels.fmt(over) + " xp §8(lvl " + String.format(Locale.ROOT, "%.2f", lvl) + ")", bx + 19, by + 17, colW - 28, false);
         }
      }
      int h = 22 + ((SKILLS.length + 1) / 2) * 30 + 8;
      this.flow(g, this.panels("skills", () -> this.panelData().skills()), x, y + h, w, this.contentH - h);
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

   private ItemStack gear(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      ItemStack hov = ItemStack.EMPTY;
      List<ItemStack> armor = new ArrayList<>(this.items("inventory.inv_armor.data"));
      java.util.Collections.reverse(armor);
      List<ItemStack> equip = this.items("inventory.equipment_contents.data");
      List<ItemStack> weapons = new ArrayList<>();
      for (ItemStack s : this.items("inventory.inv_contents.data")) {
         String lore = s.isEmpty() || s.get(net.minecraft.core.component.DataComponents.LORE) == null ? "" : s.get(net.minecraft.core.component.DataComponents.LORE).lines().toString();
         if (lore.contains("SWORD") || lore.contains("BOW") || lore.contains("WAND") || lore.contains("PICKAXE") || lore.contains("DRILL") || lore.contains("ROD")
            || lore.contains("AXE") || lore.contains("HOE") || lore.contains("SHOVEL") || lore.contains("DUNGEON")) {
            weapons.add(s);
         }
      }
      int cols = 6;
      int cell = Math.max(18, Math.min(36, (w - 24 - 3 * 8) / (cols + 2) - 2));
      int step = cell + 2;
      int colW = step + 8;
      int ww = w - 2 * colW - 16;
      int bh = 18 + 4 * step + 8;
      this.box(g, "Armor", x, y, colW, bh);
      hov = this.or(hov, this.grid(g, x, y + 16, mx, my, armor, 1, cell));
      this.box(g, "Equipment", x + colW + 8, y, colW, bh);
      hov = this.or(hov, this.grid(g, x + colW + 8, y + 16, mx, my, equip, 1, cell));
      int wc = Math.max(1, (ww - 8) / step);
      int wr = Math.max(1, (weapons.size() + wc - 1) / wc);
      this.box(g, "Weapons & Tools §7(" + weapons.size() + ")", x + 2 * colW + 16, y, ww, Math.max(bh, 18 + wr * step + 8));
      hov = this.or(hov, this.grid(g, x + 2 * colW + 16, y + 16, mx, my, weapons, wc, cell));
      // Active pet and wardrobe slot under the panels
      int ly = y + Math.max(bh, 18 + wr * step + 8) + 8;
      String pet = "None";
      JsonElement arr = at(this.member(), "pets_data.pets");
      if (arr != null && arr.isJsonArray()) {
         for (JsonElement e : arr.getAsJsonArray()) {
            JsonObject p = e.getAsJsonObject();
            if (p.has("active") && p.get("active").getAsBoolean() && p.has("type")) {
               pet = rarity(p.has("tier") ? p.get("tier").getAsString() : "") + nice(p.get("type").getAsString());
            }
         }
      }
      this.textBox(g, "Loadout", x, ly, w, List.of(
         "§7Active Pet: " + pet,
         "§7Wardrobe Slot: §f" + (int) this.num("inventory.wardrobe_equipped_slot"),
         "§7Power Stone: §f" + (at(this.member(), "accessory_bag_storage.selected_power") instanceof JsonElement e && e.isJsonPrimitive() ? nice(e.getAsString()) : "None")));
      return hov;
   }

   private ItemStack or(ItemStack a, ItemStack b) {
      return a.isEmpty() ? b : a;
   }

   private ItemStack grid(GuiGraphicsExtractor g, int x, int y, int mx, int my, List<ItemStack> list, int cols) {
      return this.grid(g, x, y, mx, my, list, cols, 18);
   }

   /** Item grid with square cells of size s (items scale up with the cell). */
   private ItemStack grid(GuiGraphicsExtractor g, int x, int y, int mx, int my, List<ItemStack> list, int cols, int s) {
      ItemStack hov = ItemStack.EMPTY;
      if (list.isEmpty()) {
         g.text(this.font, "§8Nothing here, or the player has this API off.", x + 4, y + 4, 0xFFFFFFFF, false);
         return hov;
      }
      int step = s + 2;
      for (int i = 0; i < list.size(); i++) {
         int sx = x + 4 + (i % cols) * step;
         int sy = y + 4 + (i / cols) * step + (cols == 9 && list.size() == 36 && i >= 27 ? 5 : 0);
         Draw.roundFill(g, sx, sy, s, s, 3, 0x18E4DCFF);
         ItemStack st = list.get(i);
         if (!st.isEmpty()) {
            float k = (s - 2) / 16F;
            g.pose().pushMatrix();
            g.pose().translate(sx + 1, sy + 1);
            g.pose().scale(k, k);
            g.item(st, 0, 0);
            g.itemDecorations(this.font, st, 0, 0);
            g.pose().popMatrix();
            if (mx >= sx && mx < sx + s && my >= sy && my < sy + s) {
               g.fill(sx + 1, sy + 1, sx + s - 1, sy + s - 1, 0x40FFFFFF);
               hov = st;
            }
         }
      }
      return hov;
   }

   // ----- paged inventories, accessories, bestiary, crimson isle -----
   private List<List<ItemStack>> chunks(List<ItemStack> all, int size) {
      List<List<ItemStack>> out = new ArrayList<>();
      for (int i = 0; i < all.size(); i += size) {
         out.add(all.subList(i, Math.min(all.size(), i + size)));
      }
      return out;
   }

   /** A row of numbered page buttons on top, then the chosen page as an inventory. */
   private ItemStack paged(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my, List<List<ItemStack>> pages, List<ItemStack> icons, Item fallback) {
      if (pages.isEmpty()) {
         return this.invPage(g, x, y, w, mx, my, List.of(), 9);
      }
      this.pageIdx = Math.min(this.pageIdx, pages.size() - 1);
      int bw = 22, per = Math.max(1, (w + 2) / (bw + 2));
      int rows = (pages.size() + per - 1) / per;
      ItemStack hov = ItemStack.EMPTY;
      for (int i = 0; i < pages.size(); i++) {
         int n = Math.min(per, pages.size() - (i / per) * per);
         int bx = x + (w - n * (bw + 2)) / 2 + (i % per) * (bw + 2), by = y + (i / per) * (bw + 2);
         boolean sel = i == this.pageIdx, h = this.in(mx, my, bx, by, bw, bw);
         Draw.roundFill(g, bx, by, bw, bw, 3, sel ? Theme.accent(0.55F) : h ? 0x30E4DCFF : 0x14E4DCFF);
         ItemStack ic = icons != null && i < icons.size() && !icons.get(i).isEmpty() ? icons.get(i) : new ItemStack(fallback);
         g.item(ic, bx + 3, by + 3);
         String num = String.valueOf(i + 1);
         g.text(this.font, num, bx + bw - 2 - this.font.width(num), by + bw - 9, 0xFFFFFFFF, true);
         if (h && icons != null && i < icons.size() && !icons.get(i).isEmpty()) {
            hov = icons.get(i);
         }
         int idx = i;
         this.zones.add(new Zone(bx, by - 0, bw, bw, () -> this.pageIdx = idx));
      }
      int top = rows * (bw + 2) + 4;
      return this.or(hov, this.invPage(g, x, y + top, w, mx, my, pages.get(this.pageIdx), 9));
   }

   private ItemStack backpackPage(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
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
      return this.paged(g, x, y, w, mx, my, pages, icons, Items.CHEST);
   }

   private ItemStack accessories(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      int mp = (int) this.num("accessory_bag_storage.highest_magical_power");
      String power = at(this.member(), "accessory_bag_storage.selected_power") instanceof JsonElement e && e.isJsonPrimitive() ? nice(e.getAsString()) : "None";
      StringBuilder tuning = new StringBuilder();
      for (Map.Entry<String, JsonElement> t : this.obj("accessory_bag_storage.tuning.slot_0").entrySet()) {
         if (t.getValue().isJsonPrimitive() && t.getValue().getAsJsonPrimitive().isNumber() && t.getValue().getAsInt() > 0) {
            tuning.append(nice(t.getKey())).append(" ").append(t.getValue().getAsInt()).append("  ");
         }
      }
      List<ItemStack> acc = this.items("inventory.bag_contents.talisman_bag.data");
      int count = 0;
      for (ItemStack s : acc) {
         count += s.isEmpty() ? 0 : 1;
      }
      int bw = (w - 16) / 3;
      this.box(g, "Magical Power", x, y, bw, 32);
      this.fit(g, "§b" + String.format(Locale.ROOT, "%,d", mp) + " Magical Power", x + 6, y + 18, bw - 12, true);
      this.box(g, "Power Stone", x + bw + 8, y, bw, 32);
      this.fit(g, "§f" + power + "  §7(" + count + " accessories)", x + bw + 14, y + 18, bw - 12, true);
      this.box(g, "Tuning", x + 2 * bw + 16, y, bw, 32);
      this.fit(g, tuning.isEmpty() ? "§8None" : "§a" + tuning.toString().trim(), x + 2 * bw + 22, y + 18, bw - 12, true);
      return this.invPage(g, x, y + 40, w, mx, my, acc, w >= 400 ? Math.max(9, (w - 170) / 26) : 9);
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

   private void sacks(GuiGraphicsExtractor g, int x, int y, int w, int top, int h, int mx, int my) {
      List<Sack> list = this.sackList();
      if (list.isEmpty()) {
         this.fit(g, "§8Nothing here, or the player has this API off.", x + 4, y + 4, w, false);
         return;
      }
      double total = 0;
      for (Sack s : list) {
         total += s.value();
      }
      int cell = 44; // as large as fits without scrolling, small when there is a lot
      while (cell > 24 && (list.size() + (w - 10) / (cell + 2) - 1) / ((w - 10) / (cell + 2)) * (cell + 2) + 24 > h) {
         cell -= 2;
      }
      int step = cell + 2, cols = Math.max(1, (w - 10) / step), rows = (list.size() + cols - 1) / cols;
      float big = (cell - 8) / 16F;
      this.box(g, "Sacks §7(" + list.size() + " items) §6" + PvLevels.fmt(total) + " coins", x, y, w, Math.max(h, 24 + rows * step));
      int ox = x + (w - cols * step + 2) / 2;
      for (int i = 0; i < list.size(); i++) {
         int sx = ox + i % cols * step, sy = y + 20 + i / cols * step;
         if (sy + cell < top || sy > top + h) {
            continue; // scrolled out of view
         }
         Sack s = list.get(i);
         boolean hov = my >= top && my < top + h && this.in(mx, my, sx, sy, cell, cell);
         Draw.roundFill(g, sx, sy, cell, cell, 3, hov ? 0x40E4DCFF : 0x18E4DCFF);
         g.pose().pushMatrix();
         g.pose().translate(sx + 4, sy + 1);
         g.pose().scale(big, big);
         g.item(s.icon(), 0, 0);
         g.pose().popMatrix();
         String n = ItemValue.shortNum(s.count());
         float k = Math.min(0.75F, (cell - 2F) / this.font.width(n));
         g.pose().pushMatrix();
         g.pose().translate(sx + cell - 1 - this.font.width(n) * k, sy + cell - 8 * k);
         g.pose().scale(k, k);
         g.text(this.font, n, 0, 0, 0xFFFFFFFF, true);
         g.pose().popMatrix();
         if (hov) {
            g.setTooltipForNextFrame(this.font, List.of(Component.literal(s.name()).getVisualOrderText(),
               Component.literal("§7Amount: §f" + String.format(Locale.ROOT, "%,d", s.count())).getVisualOrderText(),
               Component.literal("§7Price each: §6" + (s.each() > 0 ? ItemValue.shortNum(s.each()) : "unknown")).getVisualOrderText(),
               Component.literal("§7Value: §6" + (s.each() > 0 ? String.format(Locale.ROOT, "%,.0f coins", s.value()) : "unknown")).getVisualOrderText()), mx, my);
         }
      }
   }

   private void crimson(GuiGraphicsExtractor g, int x, int y, int w) {
      this.flow(g, this.panels("crimson", () -> this.panelData().crimson()), x, y, w, this.contentH);
   }

   static String dojoGrade(int p) {
      return p >= 1000 ? "§6(S)" : p >= 800 ? "§a(A)" : p >= 600 ? "§9(B)" : p >= 400 ? "§e(C)" : p >= 200 ? "§c(D)" : p > 0 ? "§7(F)" : "";
   }

   static String belt(int t) {
      return t >= 7000 ? "Black Belt" : t >= 6000 ? "Brown Belt" : t >= 4000 ? "Blue Belt" : t >= 2000 ? "Green Belt" : t >= 1000 ? "Yellow Belt" : "White Belt";
   }

   // Bestiary: islands from the NEU repo's constants/bestiary.json, kills from the profile.
   private ItemStack bestiary(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      List<PvBestiary.Island> islands = PvBestiary.islands();
      if (islands.isEmpty()) {
         this.fit(g, "§7Loading bestiary data... (needs the Item List repo)", x + 4, y + 4, w - 160, false);
         return ItemStack.EMPTY;
      }
      JsonObject kills = this.obj("bestiary.kills");
      String q = this.mobSearch.getValue().trim().toLowerCase(Locale.ROOT);
      ItemStack hov = ItemStack.EMPTY;
      if (q.isEmpty() && this.island == null) {
         int got = 0, all = 0;
         for (PvBestiary.Island is : islands) {
            for (PvBestiary.Mob m : is.mobs()) {
               all += PvBestiary.maxTier(m);
               got += PvBestiary.tier(m, PvBestiary.kills(m, kills));
            }
         }
         this.fit(g, "§7Bestiary Level §a" + String.format(Locale.ROOT, "%.1f", got / 10.0) + " §8(" + got + "/" + all + " tiers)  §7Click an island to open it.", x + 4, y + 4, w - 160, true);
         int cols = Math.max(1, (w + 6) / 130), cw = (w - (cols - 1) * 6) / cols;
         for (int i = 0; i < islands.size(); i++) {
            PvBestiary.Island is = islands.get(i);
            int bx = x + (i % cols) * (cw + 6), by = y + 22 + (i / cols) * 40;
            int done = 0, maxed = 0;
            for (PvBestiary.Mob m : is.mobs()) {
               int t = PvBestiary.tier(m, PvBestiary.kills(m, kills));
               done += t;
               maxed += t >= PvBestiary.maxTier(m) ? 1 : 0;
            }
            int tot = 0;
            for (PvBestiary.Mob m : is.mobs()) {
               tot += PvBestiary.maxTier(m);
            }
            boolean h = this.in(mx, my, bx, by, cw, 36);
            Draw.roundFill(g, bx, by, cw, 36, 4, h ? 0x30E4DCFF : 0x14E4DCFF);
            g.item(is.icon(), bx + 4, by + 4);
            this.fit(g, "§f" + is.name(), bx + 24, by + 5, cw - 28, true);
            this.fit(g, "§7" + maxed + "/" + is.mobs().size() + " maxed", bx + 24, by + 16, cw - 28, true);
            this.bar(g, bx + 4, by + 29, cw - 8, tot == 0 ? 0 : done / (double) tot);
            String key = is.key();
            this.zones.add(new Zone(bx, by, cw, 36, () -> {
               this.island = key;
               this.scroll = 0;
            }));
         }
         return hov;
      }
      List<PvBestiary.Mob> mobs = new ArrayList<>();
      String title = "Search: " + q;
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
      // back button
      boolean bh = this.in(mx, my, x, y + 2, 50, 14);
      Draw.roundFill(g, x, y + 2, 50, 14, 3, bh ? Theme.accent(0.55F) : 0x14E4DCFF);
      g.text(this.font, "◀ Back", x + 6, y + 5, 0xFFFFFFFF, true);
      this.zones.add(new Zone(x, y + 2, 50, 14, () -> {
         this.island = null;
         this.mobSearch.setValue("");
         this.scroll = 0;
      }));
      this.fit(g, "§f" + title + " §7(" + mobs.size() + " mobs)", x + 56, y + 5, w - 220, true);
      int cols = Math.max(1, (w + 6) / 150), cw = (w - (cols - 1) * 6) / cols;
      for (int i = 0; i < mobs.size(); i++) {
         PvBestiary.Mob m = mobs.get(i);
         int bx = x + (i % cols) * (cw + 6), by = y + 22 + (i / cols) * 40;
         long k = PvBestiary.kills(m, kills);
         int t = PvBestiary.tier(m, k), max = PvBestiary.maxTier(m);
         long next = PvBestiary.next(m, t);
         Draw.roundFill(g, bx, by, cw, 36, 4, t >= max ? 0x40FFC94D : 0x14E4DCFF);
         g.item(m.icon(), bx + 4, by + 4);
         this.fit(g, m.name() + " §7" + t + "/" + max, bx + 24, by + 5, cw - 28, true);
         this.fit(g, "§7Kills: §f" + PvLevels.fmt(k) + (t >= max ? " §6Maxed" : " §8/ " + PvLevels.fmt(next)), bx + 24, by + 16, cw - 28, true);
         this.bar(g, bx + 4, by + 29, cw - 8, t >= max ? 1 : next == 0 ? 0 : k / (double) next);
         if (this.in(mx, my, bx, by, cw, 36)) {
            hov = m.icon();
         }
      }
      return hov;
   }

   // ----- panel pages -----
   private static final int GREEN = 0xFF55FF55, GOLD = 0xFFFFC94D;

   /** A thin progress bar; full bars turn gold. */
   private void bar(GuiGraphicsExtractor g, int x, int y, int w, double frac) {
      Draw.roundFill(g, x, y, w, 3, 1, 0x24E4DCFF);
      int fw = (int) (w * Math.max(0, Math.min(1, frac)));
      if (fw > 0) {
         Draw.roundFill(g, x, y, Math.max(2, fw), 3, 1, frac >= 1 ? GOLD : GREEN);
      }
   }

   /** Draws a titled box holding text lines; returns its height. */
   private int textBox(GuiGraphicsExtractor g, String title, int x, int y, int w, List<String> lines) {
      int h = 20 + lines.size() * 10;
      this.box(g, title, x, y, w, h);
      int ly = y + 18;
      for (String l : lines) {
         this.fit(g, l, x + 6, ly, w - 12, true);
         ly += 10;
      }
      return h;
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

   private static int panelHeight(PvPanels.Panel p, int gap) {
      int h = 20;
      for (PvPanels.Row r : p.rows()) {
         h += (r.bar() >= 0 ? 15 : 10) + gap;
      }
      return h;
   }

   /** Lays boxes out in columns, always filling the shortest one; lines spread out when the page has room left. */
   private void flow(GuiGraphicsExtractor g, List<PvPanels.Panel> list, int x, int y, int w, int room) {
      int cols = Math.max(1, Math.min(4, (w + 8) / 170)), cw = (w - (cols - 1) * 8) / cols;
      int[] end = new int[cols];
      int[] col = new int[list.size()];
      for (int i = 0; i < col.length; i++) {
         for (int c = 1; c < cols; c++) {
            col[i] = end[c] < end[col[i]] ? c : col[i];
         }
         end[col[i]] += panelHeight(list.get(i), 0) + 8;
      }
      int target = room;
      for (int c = 0; c < cols; c++) {
         target = Math.max(target, end[c] - 8);
      }
      int[] gaps = new int[cols], last = new int[cols];
      for (int c = 0; c < cols; c++) {
         int lines = 0;
         for (int i = 0; i < col.length; i++) {
            if (col[i] == c) {
               lines += list.get(i).rows().size();
               last[c] = i;
            }
         }
         gaps[c] = Math.max(0, Math.min(14, (target - end[c] + 8) / Math.max(1, lines)));
      }
      java.util.Arrays.fill(end, y);
      int top = this.py(), foot = top + this.ph();
      for (int i = 0; i < col.length; i++) {
         PvPanels.Panel p = list.get(i);
         int gap = gaps[col[i]], px = x + col[i] * (cw + 8), py = end[col[i]], h = panelHeight(p, gap);
         if (last[col[i]] == i && y + target - py - h < 60) {
            h = Math.max(h, y + target - py); // columns end on one line
         }
         end[col[i]] += h + 8;
         if (py > foot || py + h < top) {
            bottom = Math.max(bottom, py + h);
            continue; // scrolled out of view
         }
         this.box(g, p.title(), px, py, cw, h);
         int ly = py + 18 + gap / 2;
         for (PvPanels.Row r : p.rows()) {
            int rw = this.font.width(r.right());
            this.fit(g, r.left(), px + 6, ly, cw - 16 - Math.min(rw, cw / 2), true);
            this.fit(g, r.right(), px + cw - 6 - Math.min(rw, cw / 2), ly, cw / 2, true);
            if (r.bar() >= 0) {
               this.bar(g, px + 6, ly + 10, cw - 12, r.bar());
               ly += 5;
            }
            ly += 10 + gap;
         }
      }
   }

   private void dungeons(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      String key = this.profile + "dungeons";
      if (!key.equals(this.panelsKey)) {
         PvPanels d = this.panelData();
         this.floors = List.of(d.floors(false), d.floors(true));
      }
      List<PvPanels.Panel> list = this.panels("dungeons", () -> {
         List<PvPanels.Panel> l = new ArrayList<>(this.panelData().dungeons());
         PvPanels.Panel recent = this.panelData().recentRuns();
         if (!recent.rows().isEmpty()) {
            l.add(recent);
         }
         return l;
      });
      // Both floor tables first, side by side
      int tw = (w - 8) / 2, th = 32 + 9 * 10;
      for (int t = 0; t < 2; t++) {
         int tx = x + t * (tw + 8);
         this.box(g, t == 0 ? "Catacombs Floors" : "Master Mode Floors", tx, y, tw, th);
         this.floorRow(g, PvPanels.FLOOR_HEAD, tx, y + 18, tw);
         int ry = y + 29;
         for (String[] r : this.floors.get(t)) {
            this.floorRow(g, r, tx, ry, tw);
            ry += 10;
         }
      }
      this.flow(g, list, x, y + th + 8, w, this.contentH - th - 8);
   }

   private void floorRow(GuiGraphicsExtractor g, String[] r, int x, int y, int w) {
      int first = 34, cw = (w - first - 8) / (r.length - 1);
      this.fit(g, r[0], x + 6, y, first - 6, true);
      for (int i = 1; i < r.length; i++) {
         int tw = Math.min(cw - 3, this.font.width(r[i]));
         this.fit(g, r[i], x + first + (i - 1) * cw + (cw - tw) / 2, y, cw - 3, true);
      }
   }

   /** Kills or deaths: the total on top, then a card for every mob. */
   private void countPage(GuiGraphicsExtractor g, String page, String what, int x, int y, int w, int mx, int my) {
      String key = this.profile + page + PvBestiary.islands().size();
      if (!key.equals(this.panelsKey)) {
         this.panelsKey = key;
         this.counts = this.panelData().counts("player_stats." + page);
      }
      double sum = 0;
      for (PvPanels.Count c : this.counts) {
         sum += c.amount();
      }
      if (this.counts.isEmpty()) {
         this.fit(g, "§8No " + page + " for this profile.", x + 4, y + 4, w, false);
         return;
      }
      this.fit(g, "§7Total " + what + " §f" + String.format(Locale.ROOT, "%,.0f", sum) + "  §8" + this.counts.size() + " kinds", x + 4, y + 4, w - 160, true);
      String q = this.mobSearch.getValue().trim().toLowerCase(Locale.ROOT);
      int cols = Math.max(1, (w + 6) / 170), cw = (w - (cols - 1) * 6) / cols, i = 0, rank = 0;
      double most = this.counts.get(0).amount();
      int top = this.py(), foot = top + this.ph();
      for (PvPanels.Count c : this.counts) {
         rank++;
         if (!q.isEmpty() && !c.name().toLowerCase(Locale.ROOT).contains(q)) {
            continue;
         }
         int bx = x + (i % cols) * (cw + 6), by = y + 22 + (i / cols) * 30;
         i++;
         bottom = Math.max(bottom, by + 26);
         if (by > foot || by + 26 < top) {
            continue; // scrolled out of view
         }
         boolean hov = this.in(mx, my, bx, by, cw, 26);
         Draw.roundFill(g, bx, by, cw, 26, 3, hov ? 0x2CE4DCFF : 0x14E4DCFF);
         g.item(c.icon(), bx + 4, by + 5);
         String n = "§e" + PvLevels.fmt(c.amount());
         int nw = this.font.width(n);
         this.fit(g, "§f" + c.name(), bx + 25, by + 5, cw - 36 - nw, true);
         g.text(this.font, n, bx + cw - 6 - nw, by + 5, 0xFFFFFFFF, true);
         this.bar(g, bx + 25, by + 18, cw - 31, c.amount() / most * 0.999);
         if (hov && my >= top + 8 && my < foot - 8) {
            g.setTooltipForNextFrame(this.font, List.of(Component.literal("§f" + c.name() + " §8#" + rank).getVisualOrderText(),
               Component.literal("§7" + what + ": §e" + String.format(Locale.ROOT, "%,.0f", c.amount())).getVisualOrderText(),
               Component.literal("§7Share: §f" + String.format(Locale.ROOT, "%.1f%%", 100 * c.amount() / sum)).getVisualOrderText()), mx, my);
         }
      }
      if (i == 0) {
         this.fit(g, "§8No mob found.", x + 4, y + 24, w, false);
      }
   }

   private void slayers(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      int bw = (w - 16) / 3, bh = Math.max(92, (this.contentH - 8) / 2);
      for (int i = 0; i < SLAYERS.length; i++) {
         int bx = x + (i % 3) * (bw + 8), by = y + (i / 3) * (bh + 8);
         String[] b = SLAYERS[i];
         double xp = this.num("slayer.slayer_bosses." + b[0] + ".xp");
         int lvl = PvLevels.slayerLevel(b[0], xp);
         this.box(g, b[2] + b[1], bx, by, bw, bh);
         this.icon(g, SLAYER_ICONS[i], bx + 6, by + 18);
         this.fit(g, "§7Level §f" + lvl, bx + 26, by + 18, bw - 32, true);
         this.fit(g, "§7XP §d" + PvLevels.fmt(xp), bx + 26, by + 28, bw - 32, true);
         int kills = 0;
         StringBuilder t1 = new StringBuilder(), t2 = new StringBuilder();
         for (int t = 0; t < 5; t++) {
            int k = (int) this.num("slayer.slayer_bosses." + b[0] + ".boss_kills_tier_" + t);
            kills += k;
            (t < 3 ? t1 : t2).append("§7T").append(t + 1).append(" §f").append(PvLevels.fmt(k)).append("  ");
         }
         this.fit(g, t1.toString(), bx + 6, by + 44, bw - 12, true);
         this.fit(g, t2.toString(), bx + 6, by + 54, bw - 12, true);
         this.fit(g, "§7Total Kills §f" + PvLevels.fmt(kills), bx + 6, by + 66, bw - 12, true);
         this.bar(g, bx + 6, by + 80, bw - 12, lvl >= 9 ? 1 : (lvl / 9.0));
      }
   }

   private void pets(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      JsonElement arr = at(this.member(), "pets_data.pets");
      List<JsonObject> pets = new ArrayList<>();
      if (arr != null && arr.isJsonArray()) {
         arr.getAsJsonArray().forEach(e -> pets.add(e.getAsJsonObject()));
      }
      pets.removeIf(p -> !p.has("type") || !p.has("tier") || !p.has("exp"));
      pets.sort((a, b) -> Double.compare(b.get("exp").getAsDouble(), a.get("exp").getAsDouble()));
      if (pets.isEmpty()) {
         this.fit(g, "§8No pets.", x + 4, y + 4, w, false);
         return;
      }
      int cols = Math.max(2, w / 150), cw = (w - (cols - 1) * 4) / cols, chh = 36;
      this.box(g, "Pets §7(" + pets.size() + ")", x, y, w, 20 + ((pets.size() + cols - 1) / cols) * (chh + 4));
      for (int i = 0; i < pets.size(); i++) {
         JsonObject p = pets.get(i);
         int px = x + 4 + (i % cols) * (cw + 2) - 2, py = y + 18 + (i / cols) * (chh + 4);
         String type = p.get("type").getAsString(), tier = p.get("tier").getAsString();
         int max = type.equals("GOLDEN_DRAGON") || type.equals("JADE_DRAGON") ? 200 : 100;
         int lvl = PvLevels.petLevel(p.get("exp").getAsDouble(), tier, max);
         boolean active = p.has("active") && p.get("active").getAsBoolean();
         boolean hov = this.in(mx, my, px, py, cw - 4, chh);
         Draw.roundFill(g, px, py, cw - 4, chh, 3, active ? Theme.accent(0.40F) : hov ? 0x2CE4DCFF : 0x14E4DCFF);
         String skin = p.has("skin") && !p.get("skin").isJsonNull() ? p.get("skin").getAsString() : null;
         int candy = p.has("candyUsed") ? p.get("candyUsed").getAsInt() : 0;
         g.item(petIcon(type, tier, skin), px + 4, py + 4);
         this.fit(g, rarity(tier) + nice(type), px + 24, py + 4, cw - 32, true);
         this.fit(g, "§7Lvl " + lvl + (active ? " §a(active)" : "") + (candy > 0 ? " §dCandy " + candy : "") + (skin != null ? " §b✦" : ""), px + 24, py + 15, cw - 32, true);
         this.bar(g, px + 4, py + 29, cw - 12, lvl >= max ? 1 : (double) lvl / max);
         if (hov) {
            String held = p.has("heldItem") && !p.get("heldItem").isJsonNull() ? nice(p.get("heldItem").getAsString().replace("PET_ITEM_", "")) : "None";
            g.setTooltipForNextFrame(this.font, List.of(Component.literal(rarity(tier) + nice(type) + " §7[Lvl " + lvl + "]").getVisualOrderText(),
               Component.literal("§7XP: §f" + PvLevels.fmt(p.get("exp").getAsDouble())).getVisualOrderText(),
               Component.literal("§7Held item: §f" + held).getVisualOrderText(),
               Component.literal("§7Pet candy used: §f" + candy + "§8/10").getVisualOrderText(),
               Component.literal("§7Skin: §f" + (skin == null ? "None" : nice(skin))).getVisualOrderText()), mx, my);
         }
      }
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

   private void collections(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      PvCollections.load();
      JsonObject have = this.obj("collection");
      if (have.isEmpty()) {
         this.fit(g, "§8Collections API is off for this player.", x + 4, y + 4, w, false);
         return;
      }
      Map<String, List<PvCollections.Coll>> cats;
      synchronized (PvCollections.CATEGORIES) {
         cats = new java.util.LinkedHashMap<>(PvCollections.CATEGORIES);
      }
      if (cats.isEmpty()) {
         this.fit(g, "§7Loading collection tiers...", x + 4, y + 4, w, false);
         return;
      }
      int colW = (w - 8) / 2, cy = y;
      for (Map.Entry<String, List<PvCollections.Coll>> cat : cats.entrySet()) {
         List<PvCollections.Coll> list = cat.getValue();
         int rows = (list.size() + 1) / 2;
         this.box(g, cat.getKey(), x, cy, w, 20 + rows * 22);
         for (int i = 0; i < list.size(); i++) {
            PvCollections.Coll c = list.get(i);
            int ix = x + 6 + (i % 2) * (colW + 4), iy = cy + 18 + (i / 2) * 22;
            long amt = have.has(c.id()) ? have.get(c.id()).getAsLong() : 0;
            int tier = 0;
            while (tier < c.tiers().length && amt >= c.tiers()[tier]) {
               tier++;
            }
            boolean maxed = tier >= c.tiers().length;
            g.item(this.collIcon(c.id()), ix, iy);
            String right = maxed ? "§6Maxed" : String.format(Locale.ROOT, "§7%.1f%% to %d", 100.0 * amt / c.tiers()[tier], tier + 1);
            int rw = this.font.width(right);
            this.fit(g, "§f" + c.name() + ": §e" + PvLevels.fmt(amt), ix + 19, iy + 1, colW - 30 - rw, true);
            g.text(this.font, right, ix + colW - 8 - rw, iy + 1, 0xFFFFFFFF, true);
            this.bar(g, ix + 19, iy + 12, colW - 28, maxed ? 1 : (double) amt / c.tiers()[tier]);
         }
         cy += 24 + rows * 22;
      }
   }

   private void rift(GuiGraphicsExtractor g, int x, int y, int w) {
      this.flow(g, this.panels("rift", () -> this.panelData().rift()), x, y, w, this.contentH);
   }

   // ----- input -----
   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
      double mx = e.x(), my = e.y();
      int x = this.px(), y = this.py(), by = this.barY();
      if (this.pickerOpen) {
         int n = this.profiles.size();
         int ly = by - 2 - n * 16;
         for (int i = 0; i < n; i++) {
            if (this.in(mx, my, x, ly + i * 16, 100, 16)) {
               this.profile = i;
               this.scroll = 0;
            }
         }
         this.pickerOpen = false;
         return true;
      }
      if (this.in(mx, my, x, by, 100, 18)) {
         this.pickerOpen = true;
         return true;
      }
      for (Zone z : new ArrayList<>(this.zones)) {
         if (this.in(mx, my, z.x(), z.y(), z.w(), z.h())) {
            z.run().run();
            return true;
         }
      }
      for (int i = 0; i < TABS.length; i++) {
         if (this.in(mx, my, x + 4 + i * (TAB + 2), y - TAB, TAB, TAB)) {
            this.tab = i;
            this.sub = 0;
            this.pageIdx = 0;
            this.island = null;
            this.scroll = 0;
            return true;
         }
      }
      Tab t = TABS[this.tab];
      if (t.subs().length > 1) {
         for (int i = 0; i < t.subs().length; i++) {
            if (this.in(mx, my, x - TAB, y + 8 + i * (TAB + 2), TAB, TAB)) {
               this.sub = i;
               this.pageIdx = 0;
               this.island = null;
               this.scroll = 0;
               return true;
            }
         }
      }
      return super.mouseClicked(e, dbl);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      this.scroll = Math.max(0, Math.min(this.maxScroll, this.scroll - (int) (sy * 12)));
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
}
