package com.fluffyaddons.features.profileviewer;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyBaseScreen;
import com.fluffyaddons.core.ui.Theme;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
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
final class PvScreen extends FluffyBaseScreen {
   private record Tab(String name, Item icon, String[] subs, Item[] subIcons) {
   }

   private static final Tab[] TABS = {
      new Tab("General", Items.PLAYER_HEAD, new String[]{"General"}, new Item[]{Items.PLAYER_HEAD}),
      new Tab("Skills", Items.DIAMOND_PICKAXE, new String[]{"Skills"}, new Item[]{Items.DIAMOND_PICKAXE}),
      new Tab("Dungeons", Items.WITHER_SKELETON_SKULL, new String[]{"Dungeons"}, new Item[]{Items.WITHER_SKELETON_SKULL}),
      new Tab("Slayer", Items.ROTTEN_FLESH, new String[]{"Slayer"}, new Item[]{Items.ROTTEN_FLESH}),
      new Tab("Inventories", Items.CHEST,
         new String[]{"Inventory", "Ender Chest", "Backpacks", "Wardrobe", "Accessories", "Potion Bag", "Fishing Bag", "Quiver"},
         new Item[]{Items.CHEST, Items.ENDER_CHEST, Items.BUNDLE, Items.LEATHER_CHESTPLATE, Items.GOLD_NUGGET, Items.POTION, Items.FISHING_ROD, Items.ARROW}),
      new Tab("Loadouts", Items.ARMOR_STAND, new String[]{"Loadout"}, new Item[]{Items.ARMOR_STAND}),
      new Tab("Pets", Items.BONE, new String[]{"Pets"}, new Item[]{Items.BONE}),
      new Tab("Collections", Items.WHEAT, new String[]{"Collections"}, new Item[]{Items.WHEAT}),
      new Tab("Bestiary", Items.ZOMBIE_HEAD, new String[]{"Bestiary", "Kills", "Deaths"}, new Item[]{Items.ZOMBIE_HEAD, Items.IRON_SWORD, Items.SKELETON_SKULL}),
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
   private int scroll;
   private boolean pickerOpen;
   private EditBox nameBox;
   private final Map<String, List<ItemStack>> items = new java.util.HashMap<>();
   private List<String> lines = List.of();
   private int linesKey = -1;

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
      super.init();
      int bw = 130;
      this.nameBox = new EditBox(this.font, this.px() + this.pw() - bw - 4, this.barY() + 2, bw, 14, Component.literal("Player"));
      this.nameBox.setMaxLength(16);
      this.nameBox.setHint(Component.literal("§8Search player..."));
      this.nameBox.setValue(this.data.get("name").getAsString());
      this.addRenderableWidget(this.nameBox);
   }

   // ----- json helpers -----
   private JsonObject prof() {
      return this.profiles.get(this.profile).getAsJsonObject();
   }

   private JsonObject member() {
      return this.prof().getAsJsonObject("member");
   }

   private static JsonElement at(JsonObject o, String path) {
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

   private static String rarity(String r) {
      for (int i = 0; i < RARITY_COLOR.length; i += 2) {
         if (RARITY_COLOR[i].equals(r)) {
            return RARITY_COLOR[i + 1];
         }
      }
      return "§7";
   }

   private static String nice(String id) {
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

   /** A titled box like the reference's panels: an accent header strip over a dark body. */
   private void box(GuiGraphicsExtractor g, String title, int x, int y, int w, int h) {
      Draw.roundFill(g, x, y, w, h, 4, 0x50000000);
      Draw.roundFill(g, x, y, w, 14, 4, Theme.accent(0.45F));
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
            Draw.roundFill(g, cx, cy, chipW, 18, 3, hov ? 0x40FFFFFF : 0x30000000);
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
      Theme.dim(g, this.width, this.height);
      int x = this.px(), y = this.py(), w = this.pw(), h = this.ph();
      // top category tabs
      for (int i = 0; i < TABS.length; i++) {
         int tx = x + 4 + i * (TAB + 2);
         boolean sel = i == this.tab, hov = this.in(mx, my, tx, y - TAB, TAB, TAB);
         Draw.roundFill(g, tx, y - TAB + (sel ? 0 : 2), TAB, TAB + (sel ? 3 : 0), 3, sel ? Theme.accent(0.55F) : hov ? 0x60303040 : 0x90202028);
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
            Draw.roundFill(g, x - TAB + (sel ? 0 : 2), sy, TAB + (sel ? 3 : 0), TAB, 3, sel ? Theme.accent(0.55F) : hov ? 0x60303040 : 0x90202028);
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
      int key = this.profile * 1000 + this.tab * 20 + this.sub;
      boolean textPage = page.startsWith("Bestiary");
      boolean cached = textPage && key == this.linesKey;
      List<String> lines = cached ? this.lines : new ArrayList<>();
      int sy = cy - this.scroll;
      try {
         switch (page) {
            case "General/General" -> this.general(g, cx, sy, cw, ch, mx, my);
            case "Skills/Skills" -> this.skills(g, cx, sy, cw);
            case "Inventories/Inventory" -> hovered = this.invPage(g, cx, sy, cw, mx, my, this.inventory(), 9);
            case "Inventories/Ender Chest" -> hovered = this.invPage(g, cx, sy, cw, mx, my, this.items("inventory.ender_chest_contents.data"), 9);
            case "Inventories/Backpacks" -> hovered = this.invPage(g, cx, sy, cw, mx, my, this.backpacks(), 9);
            case "Inventories/Wardrobe" -> hovered = this.invPage(g, cx, sy, cw, mx, my, this.items("inventory.wardrobe_contents.data"), 9);
            case "Inventories/Accessories" -> hovered = this.invPage(g, cx, sy, cw, mx, my, this.items("inventory.bag_contents.talisman_bag.data"), 9);
            case "Inventories/Potion Bag" -> hovered = this.invPage(g, cx, sy, cw, mx, my, this.items("inventory.bag_contents.potion_bag.data"), 9);
            case "Inventories/Fishing Bag" -> hovered = this.invPage(g, cx, sy, cw, mx, my, this.items("inventory.bag_contents.fishing_bag.data"), 9);
            case "Inventories/Quiver" -> hovered = this.invPage(g, cx, sy, cw, mx, my, this.items("inventory.bag_contents.quiver.data"), 9);
            case "Loadouts/Loadout" -> hovered = this.gear(g, cx, sy, mx, my);
            case "Dungeons/Dungeons" -> this.dungeons(g, cx, sy, cw, mx, my);
            case "Slayer/Slayer" -> this.slayers(g, cx, sy, cw, mx, my);
            case "Pets/Pets" -> this.pets(g, cx, sy, cw, mx, my);
            case "Collections/Collections" -> this.collections(g, cx, sy, cw, mx, my);
            case "Rift/Rift" -> this.rift(g, cx, sy, cw, mx, my);
            case "Rift/Rift Inventory" -> hovered = this.invPage(g, cx, sy, cw, mx, my, this.riftInv(), 9, "rift.inventory.");
            default -> {
               if (!cached) {
                  switch (page) {
                     case "Bestiary/Bestiary" -> this.counts(lines, "bestiary.kills", "§7Bestiary kills");
                     case "Bestiary/Kills" -> this.counts(lines, "player_stats.kills", "§7Kills");
                     case "Bestiary/Deaths" -> this.counts(lines, "player_stats.deaths", "§7Deaths");
                     default -> {
                     }
                  }
               }
            }
         }
      } catch (Exception ex) {
         lines.add("§8Nothing to show here for this profile.");
      }
      if (textPage) {
         this.lines = lines;
         this.linesKey = key;
         int ly = sy + 2;
         for (String l : lines) {
            this.fit(g, l, cx + 4, ly, cw - 8, false);
            ly += 11;
         }
      }
      g.disableScissor();
      if (!hovered.isEmpty() && my >= cy && my < cy + ch) {
         g.setTooltipForNextFrame(this.font, hovered, mx, my);
      }
      // bottom bar: profile picker, socials-style info, page name, search box (drawn by the widget)
      int by = this.barY();
      JsonObject p = this.prof();
      String label = "§n" + this.profileLabel(this.profile);
      Draw.roundFill(g, x, by, 100, 18, 4, this.in(mx, my, x, by, 100, 18) ? Theme.accent(0.45F) : 0xC0202028);
      this.fit(g, label, x + 5, by + 5, 82, true);
      g.text(this.font, this.pickerOpen ? "▼" : "▲", x + 90, by + 5, 0xFFAAAAAA, false);
      String pn = t.subs()[this.sub];
      g.text(this.font, pn, x + (w - this.font.width(pn)) / 2, by + 5, 0xFFCCCCCC, true);
      String hint = "§8Enter to search";
      g.text(this.font, hint, this.nameBox.getX() - this.font.width(hint) - 4, by + 5, 0xFFFFFFFF, false);
      super.extractRenderState(g, mx, my, pt);
      if (this.pickerOpen) {
         int n = this.profiles.size();
         int ly = by - 2 - n * 16;
         Draw.roundFill(g, x, ly - 2, 100, n * 16 + 2, 4, 0xF0181820);
         for (int i = 0; i < n; i++) {
            boolean hov = this.in(mx, my, x, ly + i * 16, 100, 16);
            if (hov || i == this.profile) {
               Draw.roundFill(g, x + 2, ly + i * 16, 96, 15, 3, i == this.profile ? Theme.accent(0.45F) : 0x30FFFFFF);
            }
            this.fit(g, this.profileLabel(i), x + 6, ly + i * 16 + 4, 88, false);
         }
      }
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

   private void general(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
      int side = (w - 12) * 2 / 5, mid = w - 2 * side - 12;
      // Info panel (left)
      List<String> info = new ArrayList<>();
      this.overview(info);
      this.box(g, "Info", x, y, side, 18 + info.size() * 10);
      int ly = y + 18;
      for (String l : info) {
         this.fit(g, l, x + 6, ly, side - 12, true);
         ly += 10;
      }
      // Player card (middle)
      int mxx = x + side + 6;
      Draw.roundFill(g, mxx, y + 30, mid, 120, 4, 0x50000000);
      String name = Draw.title(this.data.get("name").getAsString());
      g.pose().pushMatrix();
      float sc = Math.min(1.5F, (mid - 6) / (float) Math.max(1, this.font.width(name)));
      g.pose().translate(mxx + mid / 2F, y + 50);
      g.pose().scale(sc, sc);
      g.text(this.font, name, -this.font.width(name) / 2, 0, 0xFFFFFFFF, true);
      g.pose().popMatrix();
      net.minecraft.client.player.RemotePlayer model = PvSkin.model(PvSkin.parse(this.data.has("uuid") ? this.data.get("uuid").getAsString() : ""), this.data.get("name").getAsString());
      if (model != null) {
         net.minecraft.client.gui.screens.inventory.InventoryScreen.extractEntityInInventoryFollowsMouse(g, mxx + 4, y + 58, mxx + mid - 4, y + 132, 34, 0.0625F, mx, my, model);
      } else {
         g.pose().pushMatrix();
         g.pose().translate(mxx + mid / 2F - 16, y + 72);
         g.pose().scale(2F, 2F);
         this.icon(g, Items.PLAYER_HEAD, 0, 0);
         g.pose().popMatrix();
      }
      String cls = at(this.member(), "dungeons.selected_dungeon_class") instanceof JsonElement e && e.isJsonPrimitive() ? nice(e.getAsString()) : "No class";
      g.text(this.font, "§7" + cls, mxx + (mid - this.font.width(cls)) / 2, y + 138, 0xFFFFFFFF, false);
      // Skills / Slayer / Essence (right)
      int rx = x + side + mid + 12, ry = y;
      String[] sv = new String[SKILLS.length], st = new String[SKILLS.length];
      for (int i = 0; i < SKILLS.length; i++) {
         sv[i] = String.valueOf((int) this.skillLevel(SKILLS[i][0]));
         st[i] = SKILLS[i][1] + " " + sv[i] + " (" + PvLevels.fmt(this.skillXp(SKILLS[i][0])) + " xp)";
      }
      int hh = this.chipsHeight(sv, side);
      this.box(g, "Skills", rx, ry, side, 20 + hh);
      this.chips(g, rx, ry + 17, side, SKILL_ICONS, sv, st, mx, my);
      ry += 24 + hh;
      String[] lv = new String[SLAYERS.length], lt = new String[SLAYERS.length];
      for (int i = 0; i < SLAYERS.length; i++) {
         double xp = this.num("slayer.slayer_bosses." + SLAYERS[i][0] + ".xp");
         lv[i] = String.valueOf(PvLevels.slayerLevel(SLAYERS[i][0], xp));
         lt[i] = SLAYERS[i][1] + " " + lv[i] + " (" + PvLevels.fmt(xp) + " xp)";
      }
      hh = this.chipsHeight(lv, side);
      this.box(g, "Slayer", rx, ry, side, 20 + hh);
      this.chips(g, rx, ry + 17, side, SLAYER_ICONS, lv, lt, mx, my);
      ry += 24 + hh;
      String[] ev = new String[ESSENCE.length], et = new String[ESSENCE.length];
      for (int i = 0; i < ESSENCE.length; i++) {
         double v = this.num("currencies.essence." + ESSENCE[i] + ".current");
         ev[i] = PvLevels.fmt(v);
         et[i] = nice(ESSENCE[i]) + " Essence: " + PvLevels.fmt(v);
      }
      hh = this.chipsHeight(ev, side);
      this.box(g, "Essence", rx, ry, side, 20 + hh);
      this.chips(g, rx, ry + 17, side, ESSENCE_ICONS, ev, et, mx, my);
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
      List<ItemStack> armor = new ArrayList<>(this.items(root + "inv_armor.data"));
      java.util.Collections.reverse(armor);
      List<ItemStack> equip = this.items(root + "equipment_contents.data");
      List<ItemStack> side = new ArrayList<>();
      for (int i = 0; i < 4; i++) {
         side.add(i < armor.size() ? armor.get(i) : ItemStack.EMPTY);
         side.add(i < equip.size() ? equip.get(i) : ItemStack.EMPTY);
      }
      int gridW = cols * 19 + 8;
      int total = 2 * 19 + 8 + 10 + gridW;
      int ox = x + Math.max(0, (w - total) / 2);
      Draw.roundFill(g, ox, y + 2, 2 * 19 + 8, 4 * 19 + 8, 4, 0x50000000);
      ItemStack hov = this.grid(g, ox, y + 2, mx, my, side, 2);
      int gx = ox + 2 * 19 + 18;
      int rows = Math.max(1, (list.size() + cols - 1) / cols);
      Draw.roundFill(g, gx, y + 2, gridW, rows * 19 + 8 + (list.size() == 36 ? 5 : 0), 4, 0x50000000);
      return this.or(hov, this.grid(g, gx, y + 2, mx, my, list, cols));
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

   private void counts(List<String> l, String path, String title) {
      JsonObject o = this.obj(path);
      if (o.isEmpty()) {
         l.add("§8No data for this profile.");
         return;
      }
      List<Map.Entry<String, JsonElement>> list = new ArrayList<>(o.entrySet());
      list.removeIf(e -> !e.getValue().isJsonPrimitive() || !e.getValue().getAsJsonPrimitive().isNumber());
      list.sort((a, b) -> Double.compare(b.getValue().getAsDouble(), a.getValue().getAsDouble()));
      double sum = 0;
      for (Map.Entry<String, JsonElement> e : list) {
         sum += e.getValue().getAsDouble();
      }
      l.add(title + " §f" + PvLevels.fmt(sum));
      l.add("");
      for (Map.Entry<String, JsonElement> e : list) {
         l.add("§f" + nice(e.getKey()) + " §7" + PvLevels.fmt(e.getValue().getAsDouble()));
      }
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
      l.add("§7Mithril Powder §2" + PvLevels.fmt(this.num("mining_core.powder_mithril") + this.num("mining_core.powder_spent_mithril"))
         + " §7Gemstone §d" + PvLevels.fmt(this.num("mining_core.powder_gemstone") + this.num("mining_core.powder_spent_gemstone"))
         + " §7Glacite §b" + PvLevels.fmt(this.num("mining_core.powder_glacite") + this.num("mining_core.powder_spent_glacite")));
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

   private ItemStack gear(GuiGraphicsExtractor g, int x, int y, int mx, int my) {
      ItemStack hov = ItemStack.EMPTY;
      List<ItemStack> armor = new ArrayList<>(this.items("inventory.inv_armor.data"));
      java.util.Collections.reverse(armor);
      g.text(this.font, "§7Armor", x + 4, y + 2, 0xFFFFFFFF, false);
      hov = this.or(hov, this.grid(g, x, y + 12, mx, my, armor, 1));
      g.text(this.font, "§7Equipment", x + 40, y + 2, 0xFFFFFFFF, false);
      hov = this.or(hov, this.grid(g, x + 36, y + 12, mx, my, this.items("inventory.equipment_contents.data"), 1));
      List<ItemStack> inv = this.items("inventory.inv_contents.data");
      List<ItemStack> weapons = new ArrayList<>();
      for (ItemStack s : inv) {
         String lore = s.isEmpty() || s.get(net.minecraft.core.component.DataComponents.LORE) == null ? "" : s.get(net.minecraft.core.component.DataComponents.LORE).lines().toString();
         if (lore.contains("SWORD") || lore.contains("BOW") || lore.contains("WAND") || lore.contains("PICKAXE") || lore.contains("DRILL") || lore.contains("ROD")) {
            weapons.add(s);
         }
      }
      g.text(this.font, "§7Weapons & tools", x + 80, y + 2, 0xFFFFFFFF, false);
      hov = this.or(hov, this.grid(g, x + 76, y + 12, mx, my, weapons, 6));
      return hov;
   }

   private ItemStack or(ItemStack a, ItemStack b) {
      return a.isEmpty() ? b : a;
   }

   private ItemStack grid(GuiGraphicsExtractor g, int x, int y, int mx, int my, List<ItemStack> list, int cols) {
      ItemStack hov = ItemStack.EMPTY;
      if (list.isEmpty()) {
         g.text(this.font, "§8Nothing here, or the player has this API off.", x + 4, y + 4, 0xFFFFFFFF, false);
         return hov;
      }
      for (int i = 0; i < list.size(); i++) {
         int sx = x + 4 + (i % cols) * 19;
         int sy = y + 4 + (i / cols) * 19 + (cols == 9 && list.size() == 36 && i >= 27 ? 5 : 0);
         Draw.roundFill(g, sx, sy, 18, 18, 3, 0x40000000);
         ItemStack s = list.get(i);
         if (!s.isEmpty()) {
            g.item(s, sx + 1, sy + 1);
            g.itemDecorations(this.font, s, sx + 1, sy + 1);
            if (mx >= sx && mx < sx + 18 && my >= sy && my < sy + 18) {
               g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0x40FFFFFF);
               hov = s;
            }
         }
      }
      return hov;
   }

   // ----- panel pages -----
   private static final int GREEN = 0xFF55FF55, GOLD = 0xFFFFC94D;

   /** A thin progress bar; full bars turn gold. */
   private void bar(GuiGraphicsExtractor g, int x, int y, int w, double frac) {
      Draw.roundFill(g, x, y, w, 3, 1, 0x40FFFFFF);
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

   private void dungeons(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      int bw = (w - 16) / 3;
      double cataXp = this.num("dungeons.dungeon_types.catacombs.experience");
      double cata = PvLevels.level(cataXp, PvLevels.DUNGEON, 99, 200_000_000L);
      String[] classes = {"healer", "mage", "berserk", "archer", "tank"};
      double clsAvg = 0;
      for (String c : classes) {
         clsAvg += PvLevels.level(this.num("dungeons.player_classes." + c + ".experience"), PvLevels.DUNGEON, 50, 0);
      }
      int runs = 0;
      for (int f = 0; f <= 7; f++) {
         runs += (int) this.num("dungeons.dungeon_types.catacombs.tier_completions." + f) + (int) this.num("dungeons.dungeon_types.master_catacombs.tier_completions." + f);
      }
      double secrets = this.num("dungeons.secrets");
      String sel = at(this.member(), "dungeons.selected_dungeon_class") instanceof JsonElement e && e.isJsonPrimitive() ? nice(e.getAsString()) : "None";
      this.textBox(g, "Dungeon Info", x, y, bw, List.of(
         "§7Class Average: §e" + String.format(Locale.ROOT, "%.2f", clsAvg / 5),
         "§7Selected Class: §f" + sel,
         "§7Secrets: §f" + PvLevels.fmt(secrets),
         "§7Secrets/Run: §f" + String.format(Locale.ROOT, "%.2f", runs == 0 ? 0 : secrets / runs),
         "§7Total Runs: §f" + PvLevels.fmt(runs)));
      // Levels with bars
      int lx = x + bw + 8;
      this.box(g, "Dungeon Levels", lx, y, bw, 20 + 6 * 16);
      int ly = y + 18;
      this.fit(g, "§cCatacombs: " + (int) cata, lx + 6, ly, bw - 12, true);
      this.bar(g, lx + 6, ly + 10, bw - 12, cata >= 50 ? 1 : cata - (int) cata);
      ly += 16;
      for (String c : classes) {
         double lv = PvLevels.level(this.num("dungeons.player_classes." + c + ".experience"), PvLevels.DUNGEON, 50, 0);
         this.fit(g, (nice(c).equals(sel) ? "§a" : "§7") + nice(c) + ": " + (int) lv, lx + 6, ly, bw - 12, true);
         this.bar(g, lx + 6, ly + 10, bw - 12, lv >= 50 ? 1 : lv - (int) lv);
         ly += 16;
      }
      // Runs table
      int rx = lx + bw + 8;
      List<String> rows = new ArrayList<>();
      String[] fl = {"Entrance", "Bonzo", "Scarf", "Professor", "Thorn", "Livid", "Sadan", "Necron"};
      int tc = 0, tm = 0;
      for (int f = 0; f <= 7; f++) {
         int comps = (int) this.num("dungeons.dungeon_types.catacombs.tier_completions." + f);
         int mc = f == 0 ? 0 : (int) this.num("dungeons.dungeon_types.master_catacombs.tier_completions." + f);
         tc += comps;
         tm += mc;
         rows.add("§7" + fl[f] + "|§a" + comps + "|§c" + (f == 0 ? "-" : String.valueOf(mc)));
      }
      rows.add("§fTotal|§a" + tc + "|§c" + tm);
      int h = 30 + rows.size() * 10;
      this.box(g, "Dungeon Runs", rx, y, bw, h);
      int c1 = rx + bw / 2, c2 = rx + bw * 3 / 4;
      g.text(this.font, "§7Cata", c1 - this.font.width("Cata") / 2, y + 18, 0xFFFFFFFF, true);
      g.text(this.font, "§7Master", c2 - this.font.width("Master") / 2, y + 18, 0xFFFFFFFF, true);
      int ry = y + 29;
      for (String r : rows) {
         String[] p = r.split("\\|");
         this.fit(g, p[0], rx + 6, ry, bw / 2 - 18, true);
         g.text(this.font, p[1], c1 - this.font.width(p[1]) / 2 + 2, ry, 0xFFFFFFFF, true);
         g.text(this.font, p[2], c2 - this.font.width(p[2]) / 2 + 2, ry, 0xFFFFFFFF, true);
         ry += 10;
      }
      // Fastest S+ times under the tables
      List<String> best = new ArrayList<>();
      for (int f = 1; f <= 7; f++) {
         best.add("§7F" + f + " §b" + PvLevels.time((long) this.num("dungeons.dungeon_types.catacombs.fastest_time_s_plus." + f))
            + "  §7M" + f + " §b" + PvLevels.time((long) this.num("dungeons.dungeon_types.master_catacombs.fastest_time_s_plus." + f)));
      }
      this.textBox(g, "Fastest S+", x, y + 80, bw, best);
   }

   private void slayers(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      int bw = (w - 16) / 3, bh = 92;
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
      int cols = 4, cw = (w - (cols - 1) * 4) / cols, chh = 30;
      this.box(g, "Pets §7(" + pets.size() + ")", x, y, w, 20 + ((pets.size() + cols - 1) / cols) * (chh + 4));
      for (int i = 0; i < pets.size(); i++) {
         JsonObject p = pets.get(i);
         int px = x + 4 + (i % cols) * (cw + 2) - 2, py = y + 18 + (i / cols) * (chh + 4);
         String type = p.get("type").getAsString(), tier = p.get("tier").getAsString();
         int max = type.equals("GOLDEN_DRAGON") || type.equals("JADE_DRAGON") ? 200 : 100;
         int lvl = PvLevels.petLevel(p.get("exp").getAsDouble(), tier, max);
         boolean active = p.has("active") && p.get("active").getAsBoolean();
         boolean hov = this.in(mx, my, px, py, cw - 4, chh);
         Draw.roundFill(g, px, py, cw - 4, chh, 3, active ? Theme.accent(0.40F) : hov ? 0x40FFFFFF : 0x30000000);
         this.fit(g, rarity(tier) + nice(type), px + 4, py + 4, cw - 12, true);
         this.fit(g, "§7Lvl " + lvl + (active ? " §a(active)" : ""), px + 4, py + 15, cw - 12, true);
         this.bar(g, px + 4, py + 25, cw - 12, lvl >= max ? 1 : 0);
         if (hov) {
            String held = p.has("heldItem") && !p.get("heldItem").isJsonNull() ? nice(p.get("heldItem").getAsString().replace("PET_ITEM_", "")) : "None";
            g.setTooltipForNextFrame(this.font, List.of(Component.literal(rarity(tier) + nice(type) + " §7[Lvl " + lvl + "]").getVisualOrderText(),
               Component.literal("§7XP: §f" + PvLevels.fmt(p.get("exp").getAsDouble())).getVisualOrderText(),
               Component.literal("§7Held item: §f" + held).getVisualOrderText()), mx, my);
         }
      }
   }

   private static Item itemFor(String id) {
      String k = id.toLowerCase(Locale.ROOT).replace(":", "_");
      Item it = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(k));
      return it == null || it == Items.AIR ? Items.PAPER : it;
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
            this.icon(g, itemFor(c.id()), ix, iy);
            String right = maxed ? "§6Maxed" : String.format(Locale.ROOT, "§7%.1f%% to %d", 100.0 * amt / c.tiers()[tier], tier + 1);
            int rw = this.font.width(right);
            this.fit(g, "§f" + c.name() + ": §e" + PvLevels.fmt(amt), ix + 19, iy + 1, colW - 30 - rw, true);
            g.text(this.font, right, ix + colW - 8 - rw, iy + 1, 0xFFFFFFFF, true);
            this.bar(g, ix + 19, iy + 12, colW - 28, maxed ? 1 : (double) amt / c.tiers()[tier]);
         }
         cy += 24 + rows * 22;
      }
   }

   private void rift(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      int bw = (w - 16) / 3;
      this.textBox(g, "Rift Stats", x, y, bw, List.of(
         "§7Motes: §d" + PvLevels.fmt(this.num("currencies.motes_purse")),
         "§7Lifetime Motes: §d" + PvLevels.fmt(this.num("player_stats.rift.lifetime_motes_earned")),
         "§7Burgers: §6" + (int) this.num("rift.castle.grubber_stacks") + "§8/5"));
      int souls = this.size("rift.enigma.found_souls");
      this.box(g, "Enigma Souls", x + bw + 8, y, bw, 40);
      this.fit(g, "§5" + souls + "§8/52", x + bw + 14, y + 18, bw - 12, true);
      this.bar(g, x + bw + 14, y + 30, bw - 12, souls / 52.0);
      int charms = this.size("rift.gallery.secured_trophies");
      this.box(g, "Timecharms", x + 2 * bw + 16, y, bw, 40);
      this.fit(g, "§a" + charms + "§8/8", x + 2 * bw + 22, y + 18, bw - 12, true);
      this.bar(g, x + 2 * bw + 22, y + 30, bw - 12, charms / 8.0);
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
      for (int i = 0; i < TABS.length; i++) {
         if (this.in(mx, my, x + 4 + i * (TAB + 2), y - TAB, TAB, TAB)) {
            this.tab = i;
            this.sub = 0;
            this.scroll = 0;
            return true;
         }
      }
      Tab t = TABS[this.tab];
      if (t.subs().length > 1) {
         for (int i = 0; i < t.subs().length; i++) {
            if (this.in(mx, my, x - TAB, y + 8 + i * (TAB + 2), TAB, TAB)) {
               this.sub = i;
               this.scroll = 0;
               return true;
            }
         }
      }
      return super.mouseClicked(e, dbl);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      this.scroll = Math.max(0, Math.min(3000, this.scroll - (int) (sy * 12)));
      return true;
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      if (e.isEscape()) {
         this.onClose();
         return true;
      }
      if (this.nameBox != null && this.nameBox.isFocused() && (e.key() == 257 || e.key() == 335)) {
         String n = this.nameBox.getValue().trim();
         if (n.matches("[A-Za-z0-9_]{1,16}")) {
            ProfileViewer.INSTANCE.open(n);
         }
         return true;
      }
      return super.keyPressed(e);
   }

   @Override
   public void onClose() {
      Minecraft.getInstance().gui.setScreen(null);
   }
}
