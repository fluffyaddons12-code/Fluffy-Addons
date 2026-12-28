package com.fluffyaddons.features.abilityalert;

import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudEditorScreen;
import com.fluffyaddons.core.hud.HudLayout;
import com.fluffyaddons.core.hud.Bubble;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.HudStyle;
import com.fluffyaddons.core.hud.PosElement;
import com.fluffyaddons.core.ui.Colors;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

/**
 * Mining Ability Alert: a big title and a sound when your pickaxe ability is ready again, plus an optional
 * cooldown HUD. Only the Heart of the Mountain pickaxe abilities count. The tab list widget says which one is selected
 * and how long is left; without it, chat and the pickaxe / drill lore say which one it is, and the cooldown starts when
 * chat says you used it, with the length from that lore (or the ability's base cooldown).
 */
public final class MiningAbilityAlert extends Feature {
   public static final MiningAbilityAlert INSTANCE = new MiningAbilityAlert();
   private static final Pattern USED = Pattern.compile("You used your (.+?) Pickaxe Ability!");
   /** Only the pickaxe message: items and weapons say "This ability is on cooldown", which must not count. */
   private static final Pattern ON_COOLDOWN = Pattern.compile("^Your pickaxe ability is on cooldown for ((?:\\d+\\s*[hms]\\s*)+)", Pattern.CASE_INSENSITIVE);
   private static final Pattern SELECTED = Pattern.compile("^You selected (.+?) as your Pickaxe Ability", Pattern.CASE_INSENSITIVE);
   private static final Pattern LORE_ABILITY = Pattern.compile("Ability: (.+?)(?:\\s{2,}|\\s+RIGHT CLICK|$)");
   private static final Pattern LORE_COOLDOWN = Pattern.compile("Cooldown: ((?:\\d+\\s*[hms]\\s*)+)");
   /** Tab widget line under "Pickaxe Ability:", e.g. "Mining Speed Boost: Available" or "Pickobulus: 1m 4s". */
   private static final Pattern TAB_ABILITY = Pattern.compile("^\\s*([A-Za-z' ]+?):\\s*(Available|READY|(?:\\d+\\s*[hms]\\s*)+)\\s*$", Pattern.CASE_INSENSITIVE);
   private static final Pattern TIME_PART = Pattern.compile("(\\d+)\\s*([hms])", Pattern.CASE_INSENSITIVE);
   private static final Pattern TAB_AREA = Pattern.compile("^\\s*Area:\\s*(.+)$");
   /** Every pickaxe ability and its base cooldown in seconds (at level 1), used until the tab or lore gives the real one. */
   private static final Map<String, Integer> ABILITIES = Map.of(
      "Mining Speed Boost", 120, "Pickobulus", 60, "Maniac Miner", 120, "Tunnel Vision", 120, "Gemstone Infusion", 120, "Sheer Force", 120
   );
   /** Sidebar sub-zones of the Dwarven Mines, Crystal Hollows, Glacite Tunnels and Mineshafts that don't name their island. */
   private static final List<String> MINING_ZONES = List.of(
      "mines", "crystal", "deep caverns", "glacite", "mineshaft", "dwarven", "base camp", "fossil research", "forge", "cliffside veins",
      "rampart", "far reserve", "goblin", "lava springs", "aristocrat passage", "palace bridge", "grand library", "hanging court",
      "divan", "great ice wall", "barracks of heroes", "miner's guild", "gates to the", "royal", "upper mines", "lava fields",
      "jungle", "magma fields", "precursor", "mithril deposits", "fairy grotto", "khazad", "dragon's lair", "crystal nucleus",
      "obsidian sanctuary", "lift", "gunpowder", "pigs' learning", "diamond reserve", "corpse"
   );
   private static final List<String> MINING_ISLANDS = List.of("Dwarven Mines", "Crystal Hollows", "Mineshaft", "Glacite", "Deep Caverns", "Gold Mine");
   private static final List<String> MINING_ISLANDS_LOWER = MINING_ISLANDS.stream().map(s -> s.toLowerCase(Locale.ROOT)).toList();

   /** Island from the tab list's "Area:" line, e.g. "Dwarven Mines", "Crystal Hollows", "Mineshaft". */
   private static String tabIsland = "";

   private String ability = "";
   /** Cooldown seen in a tool's lore, per ability. */
   private final Map<String, Integer> loreCooldowns = new HashMap<>();
   /** System time the ability is ready again; 0 = ready / unknown. */
   private long readyAt;
   private long usedAt;
   /** Bubble notification: ability name and when it was shown (nanoTime), -1 = none. */
   private String bubbleName = "";
   private long bubbleAt = -1L;
   private long lastAlertAt;
   /** Tab widget showed a cooldown last read, so its flip to "Available" means the ability just came back. */
   private boolean tabCooling;

   private MiningAbilityAlert() {
      super("abilityalert", "Mining Ability Alert", "Bubble popup or title, sound and an optional cooldown HUD when your mining ability is ready", Category.MINING, false);
   }

   @Override
   public String icon() {
      return "⛏";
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
      HudLayout.register(new PosElement("Ability Cooldown", () -> c().pos, def, () -> this.size()[0], () -> this.size()[1],
         g -> this.draw(g, true), () -> c().save(), () -> this.isEnabled() && c().hud));
      Guard.hudAfter(VanillaHudElements.OVERLAY_MESSAGE, FluffyAddons.id("ability_cooldown"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || !c().hud || mc.player == null || mc.gui.screen() instanceof HudEditorScreen || !this.shouldShow()) {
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
      HudPos bdef = new HudPos();
      bdef.copy(new Config().bubblePos);
      HudLayout.register(new PosElement("Ability Ready Bubble", () -> c().bubblePos, bdef, () -> this.bubbleSize()[0], () -> this.bubbleSize()[1],
         g -> this.drawBubble(g, "Mining Speed Boost", 1.0F), () -> c().save(), () -> this.isEnabled() && c().title && c().alertStyle == Config.BUBBLE).asPopup());
      Guard.hudAfter(VanillaHudElements.OVERLAY_MESSAGE, FluffyAddons.id("ability_bubble"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (this.bubbleAt < 0L || !this.isEnabled() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         Config c = c();
         float age = (System.nanoTime() - this.bubbleAt) / 1.0E9F;
         float hold = Math.max(0.5F, c.bubbleSeconds);
         if (age > hold + Bubble.FADE) {
            this.bubbleAt = -1L;
            return;
         }
         int sw = mc.getWindow().getGuiScaledWidth();
         int sh = mc.getWindow().getGuiScaledHeight();
         int[] sz = this.bubbleSize();
         float sc = c.bubblePos.scale;
         g.pose().pushMatrix();
         g.pose().translate(c.bubblePos.x(sw), c.bubblePos.y(sh));
         g.pose().scale(sc, sc);
         this.drawBubble(g, this.bubbleName, Bubble.alpha(age, hold));
         Bubble.flash(g, sz[0], sz[1], 4, age);
         g.pose().popMatrix();
      });
      Guard.endTick(mc -> {
         if (this.isEnabled() && mc.player != null && mc.player.tickCount % 10 == 0) {
            if (mc.player.tickCount % 20 == 0) {
               this.readTool(mc.player);
            }
            this.readTab(mc);
         }
      });
      com.fluffyaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled()) {
            this.onChat(message);
         }
      });
   }

   private void onChat(Component message) {
      String plain = PlainText.trimmed(message);
      Matcher used = USED.matcher(plain);
      if (used.find()) {
         this.ability = used.group(1);
         String known = known(this.ability);
         int secs = this.loreCooldowns.getOrDefault(this.ability, known == null ? 120 : ABILITIES.get(known));
         this.usedAt = System.currentTimeMillis();
         this.readyAt = this.usedAt + secs * 1000L;
         return;
      }
      Matcher cd = ON_COOLDOWN.matcher(plain);
      if (cd.find()) {
         this.readyAt = System.currentTimeMillis() + seconds(cd.group(1)) * 1000L;
         return;
      }
      Matcher selected = SELECTED.matcher(plain);
      if (selected.find()) {
         String name = known(selected.group(1));
         if (name != null && !name.equals(this.ability)) {
            this.ability = name;
            this.readyAt = 0L;
            this.tabCooling = false;
         }
         return;
      }
      if (plain.endsWith(" is now available!")) {
         String name = plain.substring(0, plain.length() - " is now available!".length()).trim();
         // Only pickaxe abilities: other items announce their abilities the same way.
         if (known(name) != null || (!name.isEmpty() && name.equals(this.ability))) {
            this.ability = name;
            this.readyAt = 0L;
            this.alert(name);
         }
      }
   }

   /** Title or bubble + sound, once per ready event (chat and the tab widget can both report it). */
   private void alert(String name) {
      long now = System.currentTimeMillis();
      if (now - this.lastAlertAt < 5000L) {
         return;
      }
      if (!holdingAbilityTool()) {
         return;
      }
      this.lastAlertAt = now;
      if (!c().title) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> {
         if (c().alertStyle == Config.TITLE) {
            mc.gui.hud.setTimes(0, 50, 10);
            mc.gui.hud.setTitle(Component.literal("§6" + name.toUpperCase(Locale.ROOT) + "!"));
         } else {
            this.bubbleName = name;
            this.bubbleAt = System.nanoTime();
         }
         if (c().sound) {
            ModSounds.play("abilityalert", SoundEvents.EXPERIENCE_ORB_PICKUP, 0.5F, 1.0F);
         }
      });
   }

   /**
    * Hypixel's tab list has the island ("Area: Crystal Hollows") and, on mining islands, a "Pickaxe Ability:" widget with the
    * selected ability and its live cooldown. That is the source of truth: abilities are picked in HOTM, not on the tool.
    */
   private void readTab(Minecraft mc) {
      if (mc.getConnection() == null) {
         return;
      }
      List<String> lines = com.fluffyaddons.core.util.TabLines.plain();
      String island = "";
      String abilityLine = null;
      for (int i = 0; i < lines.size(); i++) {
         String l = lines.get(i);
         Matcher a = TAB_AREA.matcher(l);
         if (island.isEmpty() && a.find()) {
            island = a.group(1).trim();
         }
         if (abilityLine == null && l.trim().toLowerCase(Locale.ROOT).startsWith("pickaxe ability") && i + 1 < lines.size()) {
            abilityLine = lines.get(i + 1);
         }
      }
      tabIsland = island;
      if (abilityLine == null) {
         // Widget header not found (tab sorted differently): take any line naming a known ability with a timer.
         for (String l : lines) {
            Matcher m = TAB_ABILITY.matcher(l);
            if (m.find() && known(m.group(1)) != null) {
               abilityLine = l;
               break;
            }
         }
      }
      if (abilityLine == null) {
         return;
      }
      Matcher m = TAB_ABILITY.matcher(abilityLine);
      if (!m.find()) {
         return;
      }
      String name = m.group(1).trim();
      String state = m.group(2).trim();
      this.ability = name;
      if (state.equalsIgnoreCase("Available") || state.equalsIgnoreCase("READY")) {
         if (this.tabCooling) {
            this.tabCooling = false;
            this.alert(name);
         }
         // Keep a chat-started timer for a few seconds while the tab catches up.
         if (System.currentTimeMillis() - this.usedAt > 3000L) {
            this.readyAt = 0L;
         }
         return;
      }
      this.tabCooling = true;
      int secs = seconds(state);
      // Tab updates about once a second; only correct drift larger than that so the HUD counts down smoothly.
      if (secs > 0 && Math.abs(secs - this.remaining()) > 1) {
         this.readyAt = System.currentTimeMillis() + secs * 1000L;
      }
   }

   /** Ability name and cooldown from the held tool, or any mining tool on the hotbar. */
   private void readTool(LocalPlayer p) {
      if (this.scan(p.getMainHandItem())) {
         return;
      }
      for (int i = 0; i < 9; i++) {
         if (this.scan(p.getInventory().getItem(i))) {
            return;
         }
      }
   }

   private boolean scan(ItemStack st) {
      if (st.isEmpty()) {
         return false;
      }
      List<String> lore = ItemData.lore(st);
      if (lore.stream().noneMatch(line -> line.contains("Breaking Power"))) {
         return false;
      }
      String name = null;
      for (String line : lore) {
         String l = Skyblock.strip(line).trim();
         Matcher a = LORE_ABILITY.matcher(l);
         if (a.find()) {
            // The cooldown that counts is the one under a pickaxe ability, not under anything else the tool does.
            name = known(a.group(1));
            if (name != null && (this.ability.isEmpty() || this.readyAt == 0L)) {
               this.ability = name;
            }
            continue;
         }
         Matcher m = LORE_COOLDOWN.matcher(l);
         if (name != null && m.find()) {
            this.loreCooldowns.put(name, seconds(m.group(1)));
            return true;
         }
      }
      return false;
   }

   /** The pickaxe ability with this name, or null when it isn't one. */
   private static String known(String name) {
      for (String n : ABILITIES.keySet()) {
         if (n.equalsIgnoreCase(name.trim())) {
            return n;
         }
      }
      return null;
   }

   /** "2m", "1m 48s" or "47s" in seconds. */
   private static int seconds(String text) {
      int secs = 0;
      Matcher t = TIME_PART.matcher(text);
      while (t.find()) {
         int n = Integer.parseInt(t.group(1));
         switch (Character.toLowerCase(t.group(2).charAt(0))) {
            case 'h' -> secs += n * 3600;
            case 'm' -> secs += n * 60;
            default -> secs += n;
         }
      }
      return secs;
   }

   private int remaining() {
      long left = this.readyAt - System.currentTimeMillis();
      return left <= 0 ? 0 : (int)Math.ceil(left / 1000.0);
   }

   /** True while the held item can use a pickaxe ability (pickaxe, drill, gauntlet: anything with Breaking Power). */
   private static boolean holdingAbilityTool() {
      LocalPlayer p = Minecraft.getInstance().player;
      if (p == null) return false;
      ItemStack st = p.getMainHandItem();
      if (st.isEmpty()) return false;
      String n = Skyblock.strip(st.getHoverName().getString()).toLowerCase(Locale.ROOT);
      if (n.contains("pickaxe") || n.contains("drill") || n.contains("gauntlet") || n.contains("pickonimbus")) return true;
      for (String line : ItemData.lore(st)) {
         String l = Skyblock.strip(line);
         if (l.contains("Breaking Power")) return true;
      }
      return false;
   }

   private boolean shouldShow() {
      if (!holdingAbilityTool()) {
         return false;
      }
      Config c = c();
      if (c.miningOnly && !inMiningArea()) {
         return false;
      }
      return !(c.hideWhenReady && this.remaining() == 0);
   }

   /** Dwarven Mines (incl. Base Camp and Glacite Tunnels), Crystal Hollows and every Mineshaft. */
   private static boolean inMiningArea() {
      if (!tabIsland.isEmpty()) {
         String lower = tabIsland.toLowerCase(Locale.ROOT);
         for (String island : MINING_ISLANDS_LOWER) {
            if (lower.contains(island)) {
               return true;
            }
         }
         return false;
      }
      String a = Skyblock.area().toLowerCase(Locale.ROOT);
      if (a.isEmpty()) {
         return false;
      }
      for (String z : MINING_ZONES) {
         if (a.contains(z)) {
            return true;
         }
      }
      return false;
   }

   private String[] parts(boolean preview) {
      String name = this.ability.isEmpty() ? (preview ? "Mining Speed Boost" : "Pickaxe Ability") : this.ability;
      int left = preview && this.ability.isEmpty() ? 42 : this.remaining();
      // No ability seen yet (tab widget off, not used yet): state is unknown, not ready.
      String state = left > 0 ? left + "s" : !preview && this.ability.isEmpty() ? "?" : "READY";
      return new String[]{c().showName ? name + ": " : "", state};
   }

   private int[] size() {
      Font f = Minecraft.getInstance().font;
      String[] p = this.parts(true);
      return new int[]{Fonts.width(f, p[0] + p[1]) + HudStyle.padX() * 2, HudStyle.lineBoxH()};
   }

   private void draw(GuiGraphicsExtractor g, boolean preview) {
      Config c = c();
      Font f = Minecraft.getInstance().font;
      String[] p = this.parts(preview);
      int w = Fonts.width(f, p[0] + p[1]) + HudStyle.padX() * 2;
      int h = HudStyle.lineBoxH();
      if (c.background || HudStyle.themed()) {
         HudStyle.box(g, w, h, c.background ? c.opacity : 0, c.outline);
      }
      int x = HudStyle.padX();
      int y = HudStyle.textY(h);
      boolean ready = p[1].equals("READY");
      if (!p[0].isEmpty()) {
         text(g, f, p[0], x, y, Colors.argb(c.nameColor), c.textShadow);
         x += Fonts.width(f, p[0]);
      }
      text(g, f, p[1], x, y, Colors.argb(ready ? c.readyColor : c.cooldownColor), c.textShadow);
   }

   private String bubbleLine(String name) {
      Config c = c();
      String top = name.isEmpty() ? "Pickaxe Ability" : name;
      top += " ready";
      return c.bubbleUpper ? top.toUpperCase(Locale.ROOT) : top;
   }

   private int[] bubbleSize() {
      Font f = Minecraft.getInstance().font;
      String line = this.bubbleLine(this.bubbleName.isEmpty() ? "Mining Speed Boost" : this.bubbleName);
      return new int[]{Fonts.width(f, line) + (HudStyle.padX() + 2) * 2, 20};
   }

   /** Bubble in the HUD style with the ability's name. {@code alpha} fades it. */
   private void drawBubble(GuiGraphicsExtractor g, String name, float alpha) {
      Config c = c();
      Font f = Minecraft.getInstance().font;
      int[] sz = this.bubbleSize();
      int w = sz[0];
      int h = sz[1];
      int a = Math.round(alpha * 255.0F);
      HudStyle.box(g, 0, 0, w, h, Math.round(c.opacity * alpha), c.outline);
      text(g, f, this.bubbleLine(name), HudStyle.padX() + 2, HudStyle.textY(h), withAlpha(Colors.argb(c.nameColor), a), c.textShadow);
   }

   private static int withAlpha(int argb, int a) {
      int base = argb >>> 24;
      if (base == 0) {
         base = 255;
      }
      return (Math.max(4, a * base / 255) << 24) | (argb & 0xFFFFFF);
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
      public boolean title = true;
      public boolean sound = true;
      public boolean hud = true;
      public boolean showName = true;
      public boolean hideWhenReady = false;
      public boolean miningOnly = true;
      public int nameColor = 6;
      public int cooldownColor = 12;
      public int readyColor = 10;
      public boolean background = true;
      public int opacity = 60;
      public boolean outline = true;
      public boolean textShadow = true;
      public HudPos pos = new HudPos(0.45F, 0.62F);
      public static final int BUBBLE = 0;
      public static final int TITLE = 1;
      public static final String[] STYLES = {"Bubble", "Title"};
      public int alertStyle = BUBBLE;
      public float bubbleSeconds = 3.0F;
      public boolean bubbleUpper = false;
      public HudPos bubblePos = new HudPos(0.42F, 0.18F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("abilityalert", Config.class, Config::new);
            if (instance.pos == null) instance.pos = new Config().pos;
            if (instance.bubblePos == null) instance.bubblePos = new Config().bubblePos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("abilityalert", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Mining Ability Alert", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Alert"));
         this.rows.add(new Toggle("Alert when ready", () -> c.title, v -> c.title = v));
         this.rows.add(new Dropdown("Alert style", Config.STYLES, () -> c.alertStyle, v -> c.alertStyle = v));
         this.rows.add(new Toggle("Sound", () -> c.sound, v -> c.sound = v));
         this.rows.add(new Header("Bubble"));
         this.rows.add(new Link("Move / resize bubble", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Slider("Show for", 1.0, 10.0, 0.5, () -> c.bubbleSeconds, v -> c.bubbleSeconds = (float)v, v -> String.format(Locale.ROOT, "%.1fs", v)));
         this.rows.add(new Toggle("Uppercase name", () -> c.bubbleUpper, v -> c.bubbleUpper = v));
         this.rows.add(new Link("Preview bubble", () -> "Close menu & show", () -> {
            Config.get().save();
            INSTANCE.bubbleName = INSTANCE.ability.isEmpty() ? "Mining Speed Boost" : INSTANCE.ability;
            INSTANCE.bubbleAt = System.nanoTime();
            Minecraft.getInstance().gui.setScreen(null);
            return null;
         }));
         this.rows.add(new Header("Cooldown HUD"));
         this.rows.add(new Toggle("Show cooldown HUD", () -> c.hud, v -> c.hud = v));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Toggle("Show ability name", () -> c.showName, v -> c.showName = v));
         this.rows.add(new Toggle("Hide when ready", () -> c.hideWhenReady, v -> c.hideWhenReady = v));
         this.rows.add(new Toggle("Only in mining areas", () -> c.miningOnly, v -> c.miningOnly = v));
         this.rows.add(new ColorPicker("Name color", () -> c.nameColor, v -> c.nameColor = v));
         this.rows.add(new ColorPicker("Cooldown color", () -> c.cooldownColor, v -> c.cooldownColor = v));
         this.rows.add(new ColorPicker("Ready color", () -> c.readyColor, v -> c.readyColor = v));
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
