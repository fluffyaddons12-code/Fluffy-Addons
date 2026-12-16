package com.fluffyaddons.features.slayerprofit;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudEditorScreen;
import com.fluffyaddons.core.hud.HudLayout;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.HudStyle;
import com.fluffyaddons.core.hud.PosElement;
import com.fluffyaddons.core.ui.Colors;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.itemvalue.ItemValue;
import com.fluffyaddons.features.profittracker.ProfitTracker;
import com.fluffyaddons.features.tunnelmaps.Area;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;

/**
 * Slayer Profit Tracker: drops counted separately per boss type (Revenant drops only go to Revenant, and so on),
 * bosses done, spawn costs paid, priced with Item Value's cheapest price (instant sell / lowest BIN).
 * A "Reset" button above the player inventory resets the shown boss's session.
 */
public final class SlayerProfit extends Feature {
   private static final String[] BOSSES = {
      "Revenant Horror", "Tarantula Broodfather", "Sven Packmaster", "Voidgloom Seraph", "Inferno Demonlord", "Riftstalker Bloodfiend"
   };
   private static final String[] SHORT = {"Revenant", "Tarantula", "Sven", "Voidgloom", "Blaze", "Vampire"};
   /** Spawn cost in coins per tier (I..V). Vampire is paid in motes, so it costs no coins. */
   private static final long[][] COST = {
      {2_000, 7_500, 20_000, 50_000, 100_000},
      {2_000, 7_500, 20_000, 50_000, 100_000},
      {2_000, 7_500, 20_000, 50_000, 0},
      {2_000, 7_500, 20_000, 50_000, 0},
      {10_000, 25_000, 60_000, 150_000, 0},
      {0, 0, 0, 0, 0}
   };
   private static final Pattern SACK_LINE = Pattern.compile("^\\s*([+-])([\\d,]+) (.+?) \\(.+\\)\\s*$");
   /** Drops can land a few seconds after the quest completes. */
   private static final long GRACE_MS = 15_000L;
   /** Each boss's own drops (id prefixes); anything else gained during a quest is ignored. */
   private static final String[][] DROPS = {
      {"REVENANT_FLESH", "FOUL_FLESH", "REVENANT_VISCERA", "UNDEAD_CATALYST", "BEHEADED_HORROR", "REVENANT_CATALYST", "SCYTHE_BLADE",
         "SHARD_OF_THE_SHREDDED", "WARDEN_HEART", "SNAKE_RUNE", "PESTILENCE_RUNE", "DYE_MATCHA", "ENCHANTMENT_SMITE"},
      {"TARANTULA_WEB", "TOXIC_ARROW_POISON", "SPIDER_CATALYST", "BITE_RUNE", "FLY_SWATTER", "TARANTULA_TALISMAN", "DIGESTED_MOSQUITO",
         "SHRIVELED_WASP", "ENSNARED_SNAIL", "PRIMORDIAL_EYE", "VIAL_OF_VENOM", "TARANTULA_SILK", "DYE_BRICK_RED", "ENCHANTMENT_BANE_OF_ARTHROPODS"},
      {"WOLF_TOOTH", "HAMSTER_WHEEL", "SPIRIT_RUNE", "RED_CLAW_EGG", "COUTURE_RUNE", "GRIZZLY_BAIT", "OVERFLUX_CAPACITOR", "DYE_CELESTE",
         "ENCHANTMENT_CRITICAL"},
      {"NULL_SPHERE", "TWILIGHT_ARROW_POISON", "ENDERSNAKE_RUNE", "SUMMONING_EYE", "TRANSMISSION_TUNER", "NULL_ATOM", "HAZMAT_ENDERMAN",
         "POCKET_ESPRESSO_MACHINE", "END_RUNE", "HANDY_BLOOD_CHALICE", "SINFUL_DICE", "EXCEEDINGLY_RARE_ENDER_ARTIFACT_UPGRADER",
         "ETHERWARP_MERGER", "JUDGEMENT_CORE", "ENCHANT_RUNE", "DYE_BYZANTIUM", "NULL_OVOID", "RAW_SOULFLOW", "ENCHANTMENT_MANA_STEAL",
         "ENCHANTMENT_SMARTY_PANTS", "ENCHANTMENT_ENDER_SLAYER"},
      {"DERELICT_ASHE", "ENCHANTED_BLAZE_POWDER", "LAVATEARS_RUNE", "KELVIN_INVERTER", "BLAZE_ROD_DISTILLATE", "GLOWSTONE_DISTILLATE",
         "MAGMA_CREAM_DISTILLATE", "NETHER_STALK_DISTILLATE", "GABAGOOL_DISTILLATE", "SCORCHED_BOOKS", "ARCHFIEND_DICE", "HIGH_CLASS_ARCHFIEND_DICE",
         "FIERY_BURST_RUNE", "FLAWED_OPAL_GEM", "WILSON_ENGINEERING_PLANS", "SUBZERO_INVERTER", "MANA_DISINTEGRATOR", "DYE_FLAME",
         "ENCHANTMENT_FIRE_ASPECT", "ENCHANTMENT_ULTIMATE_REITERATE", "ENCHANTMENT_DUPLEX"},
      {"COVEN_SEAL", "UNFANGED_VAMPIRE_PART", "THE_ONE_BOOK", "BUBBA_BLISTER", "LUXURIOUS_SPOOL", "MCGRUBBER_BURGER", "FANGTASTIC_CHOCOLATE_CHIP",
         "GUARDIAN_LUCKY_BLOCK", "VAMPIRE_DENTIST_RELIC", "VAMPIRE_WITCH_MASK", "ENCHANTMENT_QUANTUM", "ENCHANTMENT_HARDENED_MANA",
         "ENCHANTMENT_STRONG_MANA", "ENCHANTMENT_MANA_VAMPIRE", "ENCHANTMENT_FEROCIOUS_MANA", "ENCHANTMENT_TRANSYLVANIAN"}
   };
   public static final SlayerProfit INSTANCE = new SlayerProfit();

   static final class Session {
      final Map<String, long[]> drops = new LinkedHashMap<>();
      final Map<String, String> names = new HashMap<>();
      long bosses;
      long spent;
   }

   private final Session[] sessions = new Session[BOSSES.length];
   /** Boss type shown and credited with drops; -1 = none yet. */
   private int boss = -1;
   private int tier;
   private boolean quest;
   private long questEnd;
   private boolean chargePending;
   private boolean counted;
   private Map<String, Integer> lastInv;
   private boolean screenWasOpen;
   private int[] button = new int[4];

   private SlayerProfit() {
      super("slayerprofit", "Slayer Profit Tracker", "Tracks drops, bosses done and spawn costs for each slayer boss on its own", Category.SLAYERS, false);
      for (int i = 0; i < this.sessions.length; i++) {
         this.sessions[i] = new Session();
      }
   }

   @Override
   public String icon() {
      return "$";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAA00;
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
      HudPos def = new HudPos();
      def.copy(new Config().pos);
      HudLayout.register(new PosElement("Slayer Profit", () -> c().pos, def, () -> this.size(this.lines(true))[0], () -> this.size(this.lines(true))[1],
         g -> this.draw(g, true), () -> c().save(), this::isEnabled));
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, FluffyAddons.id("slayer_profit"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || this.boss < 0 || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         if (c().onlyDuringQuest && !this.quest) {
            return;
         }
         Config c = c();
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(c.pos.x(w), c.pos.y(h));
         g.pose().scale(c.pos.scale, c.pos.scale);
         this.draw(g, false);
         g.pose().popMatrix();
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.player == null || mc.level == null) {
            this.lastInv = null;
            return;
         }
         if (mc.player.tickCount % 10 == 0) {
            this.readSidebar();
         }
         this.diffInventory(mc);
      });
      com.fluffyaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled()) {
            try {
               this.onChat(message);
            } catch (Exception ignored) {
            }
         }
      });
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (!(screen instanceof InventoryScreen inv)) {
            return;
         }
         ScreenEvents.afterExtract(screen).register((s, g, mx, my, pt) -> {
            if (this.showButton()) {
               this.drawButton(inv, g, mx, my);
            }
         });
         ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> {
            if (!this.showButton()) {
               return true;
            }
            int[] b = this.button;
            if (e.x() >= b[0] && e.x() < b[0] + b[2] && e.y() >= b[1] && e.y() < b[1] + b[3]) {
               this.reset(this.boss);
               return false;
            }
            return true;
         });
      });
   }

   private boolean showButton() {
      return this.isEnabled() && c().resetButton && this.boss >= 0 && Skyblock.inSkyblock();
   }

   private void drawButton(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, int mx, int my) {
      Font f = Minecraft.getInstance().font;
      String label = "Reset " + SHORT[this.boss] + " session";
      int w = f.width(label) + 8;
      int h = 12;
      int x = s.leftPos + (s.width - 2 * s.leftPos - w) / 2;
      int y = s.topPos - h - 2;
      this.button = new int[]{x, y, w, h};
      boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
      g.fill(x, y, x + w, y + h, hover ? 0xE0553311 : 0xC0101016);
      g.fill(x, y, x + w, y + 1, 0xFFFFAA00);
      g.text(f, label, x + 4, y + 2, hover ? 0xFFFFFF55 : 0xFFFFAA00, false);
   }

   void reset(int b) {
      if (b >= 0) {
         this.sessions[b] = new Session();
      }
   }

   void resetAll() {
      for (int i = 0; i < this.sessions.length; i++) {
         this.sessions[i] = new Session();
      }
   }

   /** Drops count toward the current boss during its quest and a few seconds after it ends. */
   private boolean tracking() {
      return this.boss >= 0 && (this.quest || System.currentTimeMillis() - this.questEnd < GRACE_MS);
   }

   private void onChat(Component message) {
      String plain = Skyblock.strip(message.getString()).trim();
      if (plain.equals("SLAYER QUEST STARTED!")) {
         this.chargePending = true;
         this.counted = false;
      } else if (plain.equals("SLAYER QUEST COMPLETE!") || plain.equals("NICE! SLAYER BOSS SLAIN!")) {
         if (!this.counted && this.boss >= 0) {
            this.sessions[this.boss].bosses++;
            this.counted = true;
         }
         this.questEnd = System.currentTimeMillis();
      } else if (plain.startsWith("[Sacks]") && this.tracking() && c().sacks) {
         this.onSacks(message);
      }
   }

   private void readSidebar() {
      boolean q = false;
      int b = -1;
      int t = 0;
      for (String raw : Area.sidebarLines()) {
         String l = Skyblock.strip(raw).trim();
         if (l.equalsIgnoreCase("Slayer Quest")) {
            q = true;
         }
         for (int i = 0; i < BOSSES.length; i++) {
            if (l.startsWith(BOSSES[i])) {
               b = i;
               t = roman(l.substring(BOSSES[i].length()).trim());
            }
         }
      }
      if (q && b >= 0) {
         this.boss = b;
         this.tier = t;
         if (this.chargePending) {
            this.chargePending = false;
            Session s = this.sessions[b];
            if (t >= 1 && t <= 5) {
               s.spent += COST[b][t - 1];
            }
         }
      }
      if (this.quest && !q) {
         this.questEnd = System.currentTimeMillis();
      }
      this.quest = q && b >= 0;
   }

   private static int roman(String s) {
      return switch (s) {
         case "I" -> 1;
         case "II" -> 2;
         case "III" -> 3;
         case "IV" -> 4;
         case "V" -> 5;
         default -> 0;
      };
   }

   private void add(String key, String name, long count) {
      if (count <= 0 || key == null || !this.tracking() || !isDrop(this.boss, key)) {
         return;
      }
      Session s = this.sessions[this.boss];
      s.drops.computeIfAbsent(key, k -> new long[1])[0] += count;
      s.names.putIfAbsent(key, name);
   }

   private static boolean isDrop(int boss, String key) {
      for (String d : DROPS[boss]) {
         if (key.startsWith(d)) {
            return true;
         }
      }
      return false;
   }

   private void diffInventory(Minecraft mc) {
      if (mc.gui.screen() != null) {
         this.screenWasOpen = true;
         return;
      }
      Map<String, Integer> now = new HashMap<>();
      Map<String, String> names = new HashMap<>();
      for (int i = 0; i < 36; i++) {
         ItemStack st = mc.player.getInventory().getItem(i);
         if (st.isEmpty()) {
            continue;
         }
         String key = ItemValue.priceKey(st);
         if (key == null) {
            continue;
         }
         now.merge(key, st.getCount(), Integer::sum);
         names.putIfAbsent(key, Skyblock.strip(st.getHoverName().getString()));
      }
      if (this.lastInv != null && !this.screenWasOpen && c().inventory) {
         for (Map.Entry<String, Integer> e : now.entrySet()) {
            int before = this.lastInv.getOrDefault(e.getKey(), 0);
            if (e.getValue() > before) {
               this.add(e.getKey(), names.get(e.getKey()), e.getValue() - before);
            }
         }
      }
      this.screenWasOpen = false;
      this.lastInv = now;
   }

   private void onSacks(Component message) {
      List<Component> hovers = new ArrayList<>();
      collectHovers(message, hovers);
      Map<String, String> ids = ProfitTracker.names();
      for (Component hover : hovers) {
         for (String line : Skyblock.strip(hover.getString()).split("\n")) {
            Matcher m = SACK_LINE.matcher(line);
            if (!m.find() || !m.group(1).equals("+")) {
               continue;
            }
            String name = m.group(3).trim();
            String id = ids == null ? null : ids.get(name.toLowerCase(Locale.ROOT));
            if (id == null) {
               id = name.toUpperCase(Locale.ROOT).replace(' ', '_');
            }
            this.add(id, name, Long.parseLong(m.group(2).replace(",", "")));
         }
      }
   }

   private static void collectHovers(Component c, List<Component> out) {
      HoverEvent ev = c.getStyle().getHoverEvent();
      if (ev instanceof HoverEvent.ShowText st && !out.contains(st.value())) {
         out.add(st.value());
      }
      for (Component s : c.getSiblings()) {
         collectHovers(s, out);
      }
   }

   // ---------------------------------------------------------------- drawing

   static String coins(double v) {
      String sign = v < 0 ? "-" : "";
      v = Math.abs(v);
      if (v >= 1e9) return sign + String.format(Locale.ROOT, "%.2fB", v / 1e9);
      if (v >= 1e6) return sign + String.format(Locale.ROOT, "%.2fM", v / 1e6);
      if (v >= 1e3) return sign + String.format(Locale.ROOT, "%.1fk", v / 1e3);
      return sign + String.format(Locale.ROOT, "%.0f", v);
   }

   private List<Object[]> lines(boolean preview) {
      Config c = c();
      int b = this.boss;
      Session s = b >= 0 ? this.sessions[b] : null;
      if (preview && (s == null || s.drops.isEmpty())) {
         b = 3;
         s = new Session();
         s.drops.put("NULL_SPHERE", new long[]{212});
         s.names.put("NULL_SPHERE", "Null Sphere");
         s.drops.put("SUMMONING_EYE", new long[]{1});
         s.names.put("SUMMONING_EYE", "Summoning Eye");
         s.bosses = 14;
         s.spent = 700_000;
      }
      List<Object[]> items = new ArrayList<>();
      double total = 0.0;
      for (Map.Entry<String, long[]> e : s.drops.entrySet()) {
         double v = ItemValue.unitPrice(e.getKey(), false) * e.getValue()[0];
         total += v;
         items.add(new Object[]{e.getKey(), e.getValue()[0], v});
      }
      items.sort((x, y) -> Double.compare((double)y[2], (double)x[2]));
      List<Object[]> out = new ArrayList<>();
      out.add(new Object[]{SHORT[b] + " Profit" + (this.tier > 0 && b == this.boss ? " §7(T" + this.tier + ")" : ""), "", c.titleColor});
      int n = 0;
      for (Object[] it : items) {
         if (n++ >= c.maxItems) {
            break;
         }
         double v = (double)it[2];
         out.add(new Object[]{String.format(Locale.ROOT, "%,dx ", (long)it[1]) + s.names.getOrDefault((String)it[0], (String)it[0]),
            v > 0 ? " " + coins(v) : " ?", c.itemColor});
      }
      double profit = total - s.spent;
      out.add(new Object[]{"Bosses: ", String.format(Locale.ROOT, "%,d", s.bosses), c.itemColor});
      out.add(new Object[]{"Drops: ", coins(total), c.itemColor});
      out.add(new Object[]{"Spawn cost: ", "-" + coins(s.spent), c.itemColor});
      out.add(new Object[]{"Profit: ", coins(profit), c.totalColor});
      if (s.bosses > 0) {
         out.add(new Object[]{"Per boss: ", coins(profit / s.bosses), c.totalColor});
      }
      return out;
   }

   private int[] size(List<Object[]> ls) {
      Font f = Minecraft.getInstance().font;
      int w = 0;
      for (Object[] l : ls) {
         w = Math.max(w, Fonts.width(f, (String)l[0]) + Fonts.width(f, (String)l[1]) + 6);
      }
      return new int[]{w + HudStyle.padX() * 2, HudStyle.lineBoxH() + (ls.size() - 1) * 10};
   }

   private void draw(GuiGraphicsExtractor g, boolean preview) {
      Config c = c();
      Font f = Minecraft.getInstance().font;
      List<Object[]> ls = this.lines(preview);
      int[] sz = this.size(ls);
      if (c.background || HudStyle.themed()) {
         HudStyle.box(g, sz[0], sz[1], c.background ? c.opacity : 0, c.outline);
      }
      int y = HudStyle.textY(HudStyle.lineBoxH());
      for (Object[] l : ls) {
         String label = (String)l[0];
         String value = (String)l[1];
         text(g, f, label, HudStyle.padX(), y, Colors.argb((int)l[2]), c.textShadow);
         if (!value.isEmpty()) {
            text(g, f, value, sz[0] - HudStyle.padX() - Fonts.width(f, value), y, Colors.argb(c.valueColor), c.textShadow);
         }
         y += 10;
      }
   }

   private static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color, boolean shadow) {
      if (HudStyle.themed()) {
         HudStyle.text(g, f, s, x, y, color);
      } else {
         Fonts.text(g, f, s, x, y, color, shadow);
      }
   }

   public static final class Config {
      private static Config instance;
      public boolean inventory = true;
      public boolean sacks = true;
      public boolean resetButton = true;
      public boolean onlyDuringQuest = false;
      public int maxItems = 8;
      public int titleColor = 6;
      public int itemColor = 7;
      public int valueColor = 14;
      public int totalColor = 10;
      public boolean background = true;
      public int opacity = 60;
      public boolean outline = true;
      public boolean textShadow = true;
      public HudPos pos = new HudPos(0.78F, 0.45F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("slayerprofit", Config.class, Config::new);
            if (instance.pos == null) instance.pos = new Config().pos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("slayerprofit", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Slayer Profit Tracker", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Link("Reset all bosses", () -> "Reset", () -> {
            INSTANCE.resetAll();
            return null;
         }));
         this.rows.add(new Header("Tracking"));
         this.rows.add(new Toggle("Items in your inventory", () -> c.inventory, v -> c.inventory = v));
         this.rows.add(new Toggle("Items sent to sacks", () -> c.sacks, v -> c.sacks = v));
         this.rows.add(new Toggle("Reset button in inventory", () -> c.resetButton, v -> c.resetButton = v));
         this.rows.add(new Header("HUD"));
         this.rows.add(new Toggle("Only during a slayer quest", () -> c.onlyDuringQuest, v -> c.onlyDuringQuest = v));
         this.rows.add(new Slider("Items shown", 0.0, 20.0, 1.0, () -> c.maxItems, v -> c.maxItems = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         this.rows.add(new ColorPicker("Title colour", () -> c.titleColor, v -> c.titleColor = v));
         this.rows.add(new ColorPicker("Item colour", () -> c.itemColor, v -> c.itemColor = v));
         this.rows.add(new ColorPicker("Value colour", () -> c.valueColor, v -> c.valueColor = v));
         this.rows.add(new ColorPicker("Total colour", () -> c.totalColor, v -> c.totalColor = v));
         this.rows.add(new Toggle("Background", () -> c.background, v -> c.background = v));
         this.rows.add(new Slider("Background opacity", 0.0, 100.0, 5.0, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Outline", () -> c.outline, v -> c.outline = v));
         this.rows.add(new Toggle("Text shadow", () -> c.textShadow, v -> c.textShadow = v));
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
