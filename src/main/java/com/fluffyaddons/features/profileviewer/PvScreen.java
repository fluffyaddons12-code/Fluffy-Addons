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
      for (int i = 0; i < this.profiles.size(); i++) {
         if (this.profiles.get(i).getAsJsonObject().get("selected").getAsBoolean()) {
            this.profile = i;
         }
      }
   }

   @Override
   protected void init() {
      super.init();
      int bw = 110;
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
      return Math.min(480, this.width - 40);
   }

   private int ph() {
      return Math.min(290, this.height - 50);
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
      g.text(this.font, title, x + (w - this.font.width(title)) / 2, y + 3, 0xFFFFFFFF, true);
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
            g.text(this.font, vals[k], cx + 18, cy + 5, 0xFFFFFFFF, true);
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
      boolean textPage = !(page.startsWith("General") || page.startsWith("Skills") || page.startsWith("Inventories") || page.startsWith("Loadouts") || page.equals("Rift/Rift Inventory"));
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
            case "Rift/Rift Inventory" -> hovered = this.invPage(g, cx, sy, cw, mx, my, this.items("rift.inventory.inv_contents.data"), 9);
            default -> {
               if (!cached) {
                  switch (page) {
                     case "Dungeons/Dungeons" -> this.dungeons(lines);
                     case "Slayer/Slayer" -> this.slayers(lines);
                     case "Pets/Pets" -> this.pets(lines);
                     case "Collections/Collections" -> this.collections(lines);
                     case "Bestiary/Bestiary" -> this.counts(lines, "bestiary.kills", "§7Bestiary kills");
                     case "Bestiary/Kills" -> this.counts(lines, "player_stats.kills", "§7Kills");
                     case "Bestiary/Deaths" -> this.counts(lines, "player_stats.deaths", "§7Deaths");
                     case "Rift/Rift" -> this.rift(lines);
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
            g.text(this.font, l, cx + 4, ly, 0xFFFFFFFF, false);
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
      g.text(this.font, label, x + 5, by + 5, 0xFFFFFFFF, true);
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
            g.text(this.font, this.profileLabel(i), x + 6, ly + i * 16 + 4, 0xFFFFFFFF, false);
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
         g.text(this.font, l, x + 6, ly, 0xFFFFFFFF, true);
         ly += 10;
      }
      // Player card (middle)
      int mxx = x + side + 6;
      Draw.roundFill(g, mxx, y + 30, mid, 110, 4, 0x50000000);
      String name = Draw.title(this.data.get("name").getAsString());
      g.pose().pushMatrix();
      float sc = Math.min(1.5F, (mid - 6) / (float) Math.max(1, this.font.width(name)));
      g.pose().translate(mxx + mid / 2F, y + 50);
      g.pose().scale(sc, sc);
      g.text(this.font, name, -this.font.width(name) / 2, 0, 0xFFFFFFFF, true);
      g.pose().popMatrix();
      g.pose().pushMatrix();
      g.pose().translate(mxx + mid / 2F - 16, y + 72);
      g.pose().scale(2F, 2F);
      this.icon(g, Items.PLAYER_HEAD, 0, 0);
      g.pose().popMatrix();
      String cls = at(this.member(), "dungeons.selected_dungeon_class") instanceof JsonElement e && e.isJsonPrimitive() ? nice(e.getAsString()) : "No class";
      g.text(this.font, "§7" + cls, mxx + (mid - this.font.width(cls)) / 2, y + 112, 0xFFFFFFFF, false);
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
      List<ItemStack> armor = new ArrayList<>(this.items("inventory.inv_armor.data"));
      java.util.Collections.reverse(armor);
      List<ItemStack> equip = this.items("inventory.equipment_contents.data");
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
      list.removeIf(e -> !e.getValue().isJsonPrimitive());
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

   private void rift(List<String> l) {
      l.add("§7Motes §d" + PvLevels.fmt(this.num("currencies.motes_purse")));
      l.add("§7Lifetime Motes §d" + PvLevels.fmt(this.num("player_stats.rift.lifetime_motes_earned")));
      l.add("§7Enigma Souls §5" + this.size("rift.enigma.found_souls") + "§8/52");
      l.add("§7Timecharms §a" + this.size("rift.gallery.secured_trophies") + "§8/8");
      l.add("§7Burgers eaten §6" + (int) this.num("rift.castle.grubber_stacks") + "§8/5");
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
      for (int i = 0; i < SKILLS.length; i++) {
         int bx = x + 4 + (i % 2) * (colW + 4);
         int by = y + 2 + (i / 2) * 26;
         double lvl = this.skillLevel(SKILLS[i][0]);
         int whole = (int) lvl;
         double frac = lvl - whole;
         g.text(this.font, "§f" + SKILLS[i][1] + " §b" + whole, bx, by, 0xFFFFFFFF, false);
         String xp = "§7" + PvLevels.fmt(this.skillXp(SKILLS[i][0])) + " xp";
         g.text(this.font, xp, bx + colW - this.font.width(xp), by, 0xFFFFFFFF, false);
         Draw.roundFill(g, bx, by + 11, colW, 6, 3, 0x40FFFFFF);
         boolean max = frac == 0 && whole > 0;
         int fw = max ? colW : (int) (colW * frac);
         if (fw > 0) {
            Draw.roundFill(g, bx, by + 11, Math.max(6, fw), 6, 3, max ? 0xFFFFC94D : Theme.accentLight() | 0xFF000000);
         }
      }
   }

   private void dungeons(List<String> l) {
      double cata = PvLevels.level(this.num("dungeons.dungeon_types.catacombs.experience"), PvLevels.DUNGEON, 99, 200_000_000L);
      l.add("§7Catacombs §c" + String.format(Locale.ROOT, "%.2f", cata) + " §8(" + PvLevels.fmt(this.num("dungeons.dungeon_types.catacombs.experience")) + " xp)");
      l.add("§7Secrets §f" + PvLevels.fmt(this.num("dungeons.secrets")) + "   §7Selected class §f" + nice(at(this.member(), "dungeons.selected_dungeon_class") instanceof JsonElement e && e.isJsonPrimitive() ? e.getAsString() : "none"));
      StringBuilder cls = new StringBuilder("§7");
      double clsAvg = 0;
      for (String c : new String[]{"healer", "mage", "berserk", "archer", "tank"}) {
         double lv = PvLevels.level(this.num("dungeons.player_classes." + c + ".experience"), PvLevels.DUNGEON, 50, 0);
         clsAvg += lv;
         cls.append(nice(c)).append(" §e").append((int) lv).append("  §7");
      }
      l.add(cls.toString());
      l.add("§7Class Average §e" + String.format(Locale.ROOT, "%.2f", clsAvg / 5));
      l.add("");
      l.add("§fFloor   §7Comps   §7Best S+    §cMaster  §7Comps   §7Best S+");
      for (int f = 0; f <= 7; f++) {
         String k = String.valueOf(f);
         int comps = (int) this.num("dungeons.dungeon_types.catacombs.tier_completions." + k);
         long best = (long) this.num("dungeons.dungeon_types.catacombs.fastest_time_s_plus." + k);
         String line = String.format(Locale.ROOT, "§f%-7s §a%-7d §b%-9s", f == 0 ? "Entr" : "F" + f, comps, PvLevels.time(best));
         if (f > 0) {
            int mc = (int) this.num("dungeons.dungeon_types.master_catacombs.tier_completions." + k);
            long mb = (long) this.num("dungeons.dungeon_types.master_catacombs.fastest_time_s_plus." + k);
            line += String.format(Locale.ROOT, " §c%-7s §a%-7d §b%s", "M" + f, mc, PvLevels.time(mb));
         }
         l.add(line);
      }
   }

   private void slayers(List<String> l) {
      String[][] bosses = {{"zombie", "Revenant Horror", "§2"}, {"spider", "Tarantula Broodfather", "§4"}, {"wolf", "Sven Packmaster", "§f"},
         {"enderman", "Voidgloom Seraph", "§5"}, {"blaze", "Inferno Demonlord", "§6"}, {"vampire", "Riftstalker Bloodfiend", "§c"}};
      for (String[] b : bosses) {
         double xp = this.num("slayer.slayer_bosses." + b[0] + ".xp");
         l.add(b[2] + b[1] + " §7Level §f" + PvLevels.slayerLevel(b[0], xp) + " §8(" + PvLevels.fmt(xp) + " xp)");
         StringBuilder t = new StringBuilder("   §7Kills: ");
         for (int i = 0; i < 5; i++) {
            t.append("§8T").append(i + 1).append(" §f").append((int) this.num("slayer.slayer_bosses." + b[0] + ".boss_kills_tier_" + i)).append("  ");
         }
         l.add(t.toString());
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

   private void pets(List<String> l) {
      JsonElement arr = at(this.member(), "pets_data.pets");
      if (arr == null || !arr.isJsonArray() || arr.getAsJsonArray().isEmpty()) {
         l.add("§8No pets.");
         return;
      }
      List<JsonObject> pets = new ArrayList<>();
      arr.getAsJsonArray().forEach(e -> pets.add(e.getAsJsonObject()));
      pets.removeIf(p -> !p.has("type") || !p.has("tier") || !p.has("exp"));
      pets.sort((a, b) -> Double.compare(b.get("exp").getAsDouble(), a.get("exp").getAsDouble()));
      for (JsonObject p : pets) {
         String type = p.get("type").getAsString();
         String tier = p.get("tier").getAsString();
         int max = type.equals("GOLDEN_DRAGON") || type.equals("JADE_DRAGON") ? 200 : 100;
         int lvl = PvLevels.petLevel(p.get("exp").getAsDouble(), tier, max);
         boolean active = p.has("active") && p.get("active").getAsBoolean();
         String held = p.has("heldItem") && !p.get("heldItem").isJsonNull() ? " §8(" + nice(p.get("heldItem").getAsString().replace("PET_ITEM_", "")) + ")" : "";
         l.add((active ? "§a▶ " : "§8• ") + "§7[Lvl " + lvl + "] " + rarity(tier) + nice(type) + held);
      }
   }

   private void collections(List<String> l) {
      JsonObject c = this.obj("collection");
      if (c.isEmpty()) {
         l.add("§8Collections API is off for this player.");
         return;
      }
      List<Map.Entry<String, JsonElement>> list = new ArrayList<>(c.entrySet());
      list.sort((a, b) -> Long.compare(b.getValue().getAsLong(), a.getValue().getAsLong()));
      for (Map.Entry<String, JsonElement> e : list) {
         l.add("§f" + nice(e.getKey().replace(":", " ")) + " §7" + PvLevels.fmt(e.getValue().getAsDouble()));
      }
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
