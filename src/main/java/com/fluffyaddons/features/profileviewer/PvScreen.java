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
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The profile viewer window: profile picker on top, pages on the left, content on the right. */
final class PvScreen extends FluffyBaseScreen {
   private static final String[] PAGES = {"Overview", "Skills", "Dungeons", "Slayers", "Gear", "Inventory", "Ender Chest", "Accessories", "Pets", "Collections"};
   private static final String[][] SKILLS = {
      {"farming", "Farming"}, {"mining", "Mining"}, {"combat", "Combat"}, {"foraging", "Foraging"}, {"fishing", "Fishing"},
      {"enchanting", "Enchanting"}, {"alchemy", "Alchemy"}, {"taming", "Taming"}, {"carpentry", "Carpentry"},
      {"runecrafting", "Runecrafting"}, {"social", "Social"}, {"hunting", "Hunting"}};
   private static final String[] RARITY_COLOR = {"COMMON", "§f", "UNCOMMON", "§a", "RARE", "§9", "EPIC", "§5", "LEGENDARY", "§6", "MYTHIC", "§d"};

   private final JsonObject data;
   private final JsonArray profiles;
   private int profile;
   private int page;
   private int scroll;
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
      return Math.min(440, this.width - 20);
   }

   private int ph() {
      return Math.min(260, this.height - 20);
   }

   private int px() {
      return (this.width - this.pw()) / 2;
   }

   private int py() {
      return (this.height - this.ph()) / 2;
   }

   private static final int SIDE = 84;

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
      Theme.refresh();
      Theme.dim(g, this.width, this.height);
      int x = this.px(), y = this.py(), w = this.pw(), h = this.ph();
      Theme.panel(g, x, y, w, h);
      JsonObject p = this.prof();
      String mode = p.get("mode").getAsString();
      String icon = switch (mode) {
         case "ironman" -> " §7♲";
         case "island" -> " §b☀";
         case "bingo" -> " §eⒷ";
         default -> "";
      };
      g.text(this.font, Draw.title(this.data.get("name").getAsString()), x + 10, y + 8, 0xFFFFFFFF, true);
      // profile tabs
      int tx = x + SIDE + 4;
      for (int i = 0; i < this.profiles.size(); i++) {
         JsonObject pr = this.profiles.get(i).getAsJsonObject();
         String label = pr.get("cute").getAsString() + (i == this.profile ? icon : "");
         int tw = this.font.width(label) + 10;
         boolean hov = mx >= tx && mx < tx + tw && my >= y + 5 && my < y + 19;
         Draw.roundFill(g, tx, y + 5, tw, 14, 4, i == this.profile ? Theme.accent(0.45F) : hov ? 0x30FFFFFF : 0x18FFFFFF);
         g.text(this.font, label, tx + 5, y + 8, 0xFFFFFFFF, false);
         tx += tw + 3;
      }
      // pages
      for (int i = 0; i < PAGES.length; i++) {
         int ry = y + 26 + i * 16;
         boolean hov = mx >= x + 6 && mx < x + SIDE && my >= ry && my < ry + 14;
         if (i == this.page || hov) {
            Draw.roundFill(g, x + 6, ry, SIDE - 8, 14, 4, i == this.page ? Theme.accent(0.40F) : 0x22FFFFFF);
         }
         g.text(this.font, PAGES[i], x + 11, ry + 3, i == this.page ? 0xFFFFFFFF : 0xFFBBBBC4, false);
      }
      int cx = x + SIDE + 6, cy = y + 26, cw = w - SIDE - 14, ch = h - 32;
      Draw.roundFill(g, cx - 2, cy - 2, cw + 4, ch + 4, 5, 0x30000000);
      g.enableScissor(cx, cy, cx + cw, cy + ch);
      ItemStack hovered = ItemStack.EMPTY;
      int key = this.profile * 100 + this.page;
      boolean textPage = this.page == 0 || this.page == 2 || this.page == 3 || this.page == 8 || this.page == 9;
      List<String> lines = textPage && key == this.linesKey ? this.lines : new ArrayList<>();
      boolean build = !(textPage && key == this.linesKey);
      try {
      if (build || !textPage)
      switch (this.page) {
         case 0 -> this.overview(lines);
         case 1 -> this.skills(g, cx, cy - this.scroll, cw);
         case 2 -> this.dungeons(lines);
         case 3 -> this.slayers(lines);
         case 4 -> hovered = this.gear(g, cx, cy - this.scroll, mx, my);
         case 5 -> hovered = this.grid(g, cx, cy - this.scroll, mx, my, this.inventory(), 9);
         case 6 -> hovered = this.grid(g, cx, cy - this.scroll, mx, my, this.items("inventory.ender_chest_contents.data"), 9);
         case 7 -> hovered = this.grid(g, cx, cy - this.scroll, mx, my, this.items("inventory.bag_contents.talisman_bag.data"), 9);
         case 8 -> this.pets(lines);
         case 9 -> this.collections(lines);
         default -> {
         }
      }
      } catch (Exception ex) {
         lines.add("§8Nothing to show here for this profile.");
      }
      if (textPage) {
         this.lines = lines;
         this.linesKey = key;
      }
      int ly = cy + 2 - this.scroll;
      for (String l : lines) {
         g.text(this.font, l, cx + 4, ly, 0xFFFFFFFF, false);
         ly += 11;
      }
      g.disableScissor();
      if (!hovered.isEmpty() && my >= cy && my < cy + ch) {
         g.setTooltipForNextFrame(this.font, hovered, mx, my);
      }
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
      int x = this.px(), y = this.py();
      for (int i = 0; i < PAGES.length; i++) {
         int ry = y + 26 + i * 16;
         if (mx >= x + 6 && mx < x + SIDE && my >= ry && my < ry + 14) {
            this.page = i;
            this.scroll = 0;
            return true;
         }
      }
      int tx = x + SIDE + 4;
      for (int i = 0; i < this.profiles.size(); i++) {
         JsonObject pr = this.profiles.get(i).getAsJsonObject();
         int tw = this.font.width(pr.get("cute").getAsString() + (i == this.profile ? "   " : "")) + 10;
         if (mx >= tx && mx < tx + tw && my >= y + 5 && my < y + 19) {
            this.profile = i;
            this.scroll = 0;
            return true;
         }
         tx += tw + 3;
      }
      return super.mouseClicked(e, dbl);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      this.scroll = Math.max(0, Math.min(1200, this.scroll - (int) (sy * 12)));
      return true;
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      if (e.isEscape()) {
         this.onClose();
         return true;
      }
      return super.keyPressed(e);
   }

   @Override
   public void onClose() {
      Minecraft.getInstance().gui.setScreen(null);
   }
}
